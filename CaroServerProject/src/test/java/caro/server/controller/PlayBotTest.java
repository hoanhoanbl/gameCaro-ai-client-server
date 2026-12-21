package caro.server.controller;

import caro.common.model.GameResult;
import caro.common.protocol.Message;
import caro.server.model.dao.MatchRecorder;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;
import caro.server.net.ClientHandler;
import caro.server.net.CommandDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** PLAY_BOT và BACK_TO_LOBBY đi qua CommandDispatcher + RoomManager thật, bot chạy trên BotExecutor thật. */
class PlayBotTest {
    static class Client extends RemotePlayer {
        final List<String> lines = new ArrayList<>();

        Client() { super(new ClientHandler(null, null)); }

        @Override public synchronized void send(Message msg) { lines.add(msg.format()); }

        /** Dòng cuối, không tính {@code TURN_TIMER} (đồng bộ đồng hồ gửi kèm sau mỗi lượt). */
        synchronized String last() {
            for (int i = lines.size() - 1; i >= 0; i--) {
                if (!lines.get(i).startsWith("TURN_TIMER|")) return lines.get(i);
            }
            return null;
        }
        synchronized boolean any(Predicate<String> p) { return lines.stream().anyMatch(p); }
    }

    record Record(String x, String o, boolean vsBot, int botLevel, GameResult result) { }

    static class RecordingRecorder implements MatchRecorder {
        final List<Record> records = new ArrayList<>();
        @Override public synchronized void record(String playerX, String playerO, boolean vsBot, int botLevel,
                                                  GameResult result, int moveCount, Instant startedAt, Instant endedAt) {
            records.add(new Record(playerX, playerO, vsBot, botLevel, result));
        }
    }

    private RecordingRecorder recorder;
    private RoomManager rooms;
    private PlayerRegistry registry;
    private CommandDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        recorder = new RecordingRecorder();
        rooms = new RoomManager(recorder);
        registry = new PlayerRegistry();
        dispatcher = new CommandDispatcher(null, rooms, registry);
        dispatcher.register(new GameCommandController(rooms, registry));
    }

    private Client loggedIn(String name) {
        Client c = new Client();
        c.login(name);
        registry.add(c);
        return c;
    }

    private void send(Client c, String line) { dispatcher.dispatch(c, Message.parse(line)); }

    private void awaitAny(Client c, Predicate<String> p, String what) {
        long end = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < end) {
            if (c.any(p)) return;
            try { Thread.sleep(10); } catch (InterruptedException e) { Thread.currentThread().interrupt(); fail(); }
        }
        fail("Không thấy " + what + " trong " + c.lines);
    }

    @Test
    void loggedInPlayerStartsBotGame() {
        Client an = loggedIn("an");
        send(an, "PLAY_BOT|2");

        assertTrue(an.last().matches("GAME_START\\|BOT_\\d+\\|X\\|BOT\\|X"), an.last());
        assertEquals("", rooms.encodeRoomList(), "phòng bot không hiện ở sảnh");
        assertNotNull(rooms.findSessionOf(an));
    }

    @Test
    void botAnswersHumanMove() {
        Client an = loggedIn("an");
        send(an, "PLAY_BOT|1");
        send(an, "MOVE|7|7");

        awaitAny(an, l -> l.equals("MOVED|X|7|7|O"), "nước của người");
        awaitAny(an, l -> l.startsWith("MOVED|O|"), "nước của bot");
    }

    @Test
    void guestPlaysWithGuestName() {
        Client guest = new Client();
        send(guest, "PLAY_BOT|1");

        assertTrue(guest.isGuest());
        assertEquals("Khách-1", guest.getName());
        assertTrue(guest.last().matches("GAME_START\\|BOT_\\d+\\|X\\|BOT\\|X"), guest.last());
    }

    @Test
    void invalidLevelIsRejectedAndGuestStaysAnonymous() {
        for (String level : List.of("0", "4", "-1", "abc", "", "1.5")) {
            Client guest = new Client();
            send(guest, "PLAY_BOT|" + level);
            assertTrue(guest.last().startsWith("ERROR|INVALID_LEVEL|"), level + " → " + guest.last());
            assertNull(guest.getName(), level);
        }
        assertTrue(rooms.allRooms().isEmpty());
    }

    @Test
    void wrongArgumentCountIsBadMessage() {
        Client guest = new Client();
        send(guest, "PLAY_BOT");
        assertTrue(guest.last().startsWith("ERROR|BAD_MESSAGE|"));
        send(guest, "PLAY_BOT|1|2");
        assertTrue(guest.last().startsWith("ERROR|BAD_MESSAGE|"));
        assertNull(guest.getName());
    }

    @Test
    void secondPlayBotWhileInGameIsRejected() {
        Client an = loggedIn("an");
        send(an, "PLAY_BOT|1");
        int rooms1 = rooms.allRooms().size();
        send(an, "PLAY_BOT|1");
        assertTrue(an.last().startsWith("ERROR|ALREADY_IN_GAME|"));
        assertEquals(rooms1, rooms.allRooms().size());

        Client guest = new Client();
        send(guest, "PLAY_BOT|1");
        send(guest, "PLAY_BOT|1");
        assertTrue(guest.last().startsWith("ERROR|ALREADY_IN_GAME|"));
    }

    @Test
    void playerInWaitingRoomCannotPlayBot() {
        Client an = loggedIn("an");
        rooms.createRoom(an);
        send(an, "PLAY_BOT|1");
        assertTrue(an.last().startsWith("ERROR|ALREADY_IN_GAME|"));
    }

    @Test
    void guestGameIsNotRecorded() {
        Client guest = new Client();
        send(guest, "PLAY_BOT|1");
        send(guest, "SURRENDER");

        assertEquals("GAME_OVER|O|SURRENDER|", guest.last());
        assertTrue(recorder.records.isEmpty());
    }

    @Test
    void loggedInGameIsRecordedAsVsBot() {
        Client an = loggedIn("an");
        send(an, "PLAY_BOT|2");
        send(an, "SURRENDER");

        assertEquals(1, recorder.records.size());
        Record r = recorder.records.get(0);
        assertTrue(r.vsBot());
        assertEquals(2, r.botLevel());
        assertEquals("an", r.x());
        assertEquals("BOT", r.o());
    }

    @Test
    void guestBackToLobbyGoesToLogin() {
        Client guest = new Client();
        send(guest, "PLAY_BOT|1");
        send(guest, "SURRENDER");
        send(guest, "BACK_TO_LOBBY");

        assertEquals("BACK_TO_LOGIN", guest.last());
        assertFalse(guest.isGuest());
        assertNull(guest.getName());
        assertTrue(rooms.allRooms().isEmpty());

        send(guest, "PLAY_BOT|1");   // chơi lại được với tên khách mới
        assertEquals("Khách-2", guest.getName());
        assertTrue(guest.last().startsWith("GAME_START|"));
    }

    @Test
    void loggedInBackToLobbyGetsRoomList() {
        Client an = loggedIn("an");
        Client binh = loggedIn("binh");
        Room open = rooms.createRoom(binh);
        send(an, "PLAY_BOT|1");
        send(an, "SURRENDER");
        send(an, "BACK_TO_LOBBY");

        assertEquals("ROOM_LIST|" + open.getId() + ":binh:WAITING", an.last());
        assertNull(rooms.findRoomOf(an));
        assertTrue(an.isLoggedIn());
    }

    @Test
    void backToLobbyDuringGameIsRejected() {
        Client an = loggedIn("an");
        send(an, "PLAY_BOT|1");
        send(an, "BACK_TO_LOBBY");

        assertTrue(an.last().startsWith("ERROR|IN_GAME|"));
        assertNotNull(rooms.findRoomOf(an));
    }

    @Test
    void loggedInBackToLobbyWithoutRoomGetsRoomList() {
        Client an = loggedIn("an");
        send(an, "BACK_TO_LOBBY");
        assertEquals("ROOM_LIST|", an.last());
    }

    @Test
    void backToLobbyInWaitingRoomIsNoGame() {
        Client an = loggedIn("an");
        rooms.createRoom(an);
        send(an, "BACK_TO_LOBBY");
        assertTrue(an.last().startsWith("ERROR|NO_GAME|"));
    }

    @Test
    void backToLobbyWithArgumentsIsBadMessage() {
        Client an = loggedIn("an");
        send(an, "BACK_TO_LOBBY|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"));
    }

    @Test
    void guestDisconnectCleansBotRoom() {
        Client guest = new Client();
        send(guest, "PLAY_BOT|1");
        dispatcher.onDisconnect(guest);
        assertTrue(rooms.allRooms().isEmpty() || rooms.findRoomOf(guest) == null);
        assertTrue(recorder.records.isEmpty());
    }
}
