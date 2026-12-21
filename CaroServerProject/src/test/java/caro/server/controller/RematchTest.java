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

/** REMATCH và BACK_TO_LOBBY (FE-14) qua CommandDispatcher + RoomManager thật. */
class RematchTest {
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
        synchronized void clear() { lines.clear(); }
    }

    private final List<String> recorded = new ArrayList<>();
    private RoomManager rooms;
    private PlayerRegistry registry;
    private CommandDispatcher dispatcher;
    private Client an;
    private Client binh;
    private Room room;

    @BeforeEach
    void setUp() {
        MatchRecorder rec = new MatchRecorder() {
            @Override public synchronized void record(String x, String o, boolean vsBot, int level, GameResult r,
                                                      int moves, Instant s, Instant e) {
                recorded.add(x + "-" + o + ":" + vsBot);
            }
        };
        rooms = new RoomManager(rec);
        registry = new PlayerRegistry();
        dispatcher = new CommandDispatcher(null, rooms, registry);
        dispatcher.register(new GameCommandController(rooms, registry));
        an = loggedIn("an");
        binh = loggedIn("binh");
        room = rooms.createRoom(an);
        rooms.startGame(room, binh);
        send(an, "MOVE|7|7");
        send(binh, "SURRENDER");               // ván 1 kết thúc, An (X) thắng
        an.clear();
        binh.clear();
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
    void roomIsFinishedAfterGame() {
        assertEquals(Room.Status.FINISHED, room.getStatus());
    }

    @Test
    void rematchNeedsBothPlayersAndSwapsSides() {
        send(an, "REMATCH");
        assertEquals("REMATCH_REQUESTED|an", binh.last());
        assertTrue(an.lines.isEmpty());
        assertEquals(Room.Status.FINISHED, room.getStatus());

        send(binh, "REMATCH");
        assertEquals("GAME_START|" + room.getId() + "|X|an|X", binh.last());
        assertEquals("GAME_START|" + room.getId() + "|O|binh|X", an.last());
        assertEquals(Room.Status.PLAYING, room.getStatus());
        assertFalse(room.getSession().isFinished());
    }

    @Test
    void newGameUsesNewSides() {
        send(an, "REMATCH");
        send(binh, "REMATCH");
        an.clear();
        binh.clear();

        send(an, "MOVE|7|7");
        assertTrue(an.last().startsWith("ERROR|NOT_YOUR_TURN|"));
        send(binh, "MOVE|7|7");
        assertEquals("MOVED|X|7|7|O", an.last());
    }

    @Test
    void rematchWhileGameRunningIsRejected() {
        send(an, "REMATCH");
        send(binh, "REMATCH");
        an.clear();
        send(an, "REMATCH");
        assertTrue(an.last().startsWith("ERROR|IN_GAME|"));
    }

    @Test
    void rematchWithArgumentsIsBadMessage() {
        send(an, "REMATCH|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"));
    }

    @Test
    void backToLobbyNotifiesOpponentAndRemovesRoom() {
        send(an, "BACK_TO_LOBBY");

        assertEquals("ROOM_LIST|", an.last());
        assertEquals("OPPONENT_LEFT_ROOM", binh.last());
        assertNull(rooms.findRoomById(room.getId()));
        assertNull(rooms.findRoomOf(an));
    }

    @Test
    void remainingPlayerRematchGetsOpponentGone() {
        send(an, "BACK_TO_LOBBY");
        binh.clear();
        send(binh, "REMATCH");
        assertTrue(binh.last().startsWith("ERROR|OPPONENT_GONE|"));
    }

    @Test
    void remainingPlayerCanStillGoToLobby() {
        send(an, "BACK_TO_LOBBY");
        binh.clear();
        send(binh, "BACK_TO_LOBBY");
        assertEquals("ROOM_LIST|", binh.last());
    }

    @Test
    void rematchAfterOpponentDisconnectedGetsOpponentGone() {
        rooms.onDisconnect(an);                // phần dọn phòng của dispatcher.onDisconnect (không cần AuthService)
        binh.clear();
        send(binh, "REMATCH");
        assertTrue(binh.last().startsWith("ERROR|OPPONENT_GONE|"));
    }

    @Test
    void backToLobbyDuringRematchedGameIsRejected() {
        send(an, "REMATCH");
        send(binh, "REMATCH");
        an.clear();
        send(an, "BACK_TO_LOBBY");
        assertTrue(an.last().startsWith("ERROR|IN_GAME|"));
        assertNotNull(rooms.findRoomOf(an));
    }

    @Test
    void rematchWithBotSwapsSidesAndBotOpens() {
        Client carol = loggedIn("carol");
        send(carol, "PLAY_BOT|1");
        send(carol, "SURRENDER");
        carol.clear();

        send(carol, "REMATCH");

        assertTrue(carol.any(l -> l.matches("GAME_START\\|BOT_\\d+\\|O\\|BOT\\|X")), carol.lines.toString());
        awaitAny(carol, l -> l.startsWith("MOVED|X|"), "nước mở màn của bot");
    }

    @Test
    void guestRematchWithBotThenLeave() {
        Client guest = new Client();
        send(guest, "PLAY_BOT|1");
        send(guest, "SURRENDER");
        send(guest, "REMATCH");
        awaitAny(guest, l -> l.startsWith("MOVED|X|"), "nước mở màn của bot");
        send(guest, "SURRENDER");
        send(guest, "BACK_TO_LOBBY");

        assertEquals("BACK_TO_LOGIN", guest.last());
        assertTrue(recorded.stream().noneMatch(r -> r.contains("Khách")), recorded.toString());
    }

    @Test
    void rematchWithoutAnyRoomIsOpponentGone() {
        Client la = loggedIn("la");
        send(la, "REMATCH");
        assertTrue(la.last().startsWith("ERROR|OPPONENT_GONE|"));
    }
}
