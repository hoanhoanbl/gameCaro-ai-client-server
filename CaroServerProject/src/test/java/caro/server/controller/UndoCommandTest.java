package caro.server.controller;

import caro.common.model.GameResult;
import caro.common.protocol.Message;
import caro.server.model.dao.MatchRecorder;
import caro.server.model.game.GameSession;
import caro.server.model.player.Player;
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

import static org.junit.jupiter.api.Assertions.*;

/** Lệnh UNDO_* qua CommandDispatcher + RoomManager thật. */
class UndoCommandTest {
    static class Client extends RemotePlayer {
        final List<String> lines = new ArrayList<>();
        Client() { super(new ClientHandler(null, null)); }
        @Override public synchronized void send(Message msg) { lines.add(msg.format()); }
        synchronized String last() { return lines.isEmpty() ? null : lines.get(lines.size() - 1); }
        synchronized void clear() { lines.clear(); }
    }

    /** Bot giả: không tự đánh, test điều khiển bằng tay. */
    static class FakeBot implements Player {
        @Override public String getName() { return "BOT"; }
        @Override public boolean isBot() { return true; }
        @Override public boolean isGuest() { return false; }
        @Override public void send(Message msg) { }
    }

    private final List<String> recorded = new ArrayList<>();
    private RoomManager rooms;
    private PlayerRegistry registry;
    private CommandDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        MatchRecorder rec = new MatchRecorder() {
            @Override public synchronized void record(String x, String o, boolean vsBot, int level, GameResult r,
                                                      int moves, Instant s, Instant e) {
                recorded.add(x + "-" + o + ":" + r.winner() + ":" + r.reason());
            }
        };
        rooms = new RoomManager(rec);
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

    @Test
    void peerUndoThroughCommands() {
        Client an = loggedIn("an");
        Client binh = loggedIn("binh");
        Room room = rooms.createRoom(an);
        rooms.startGame(room, binh);
        send(an, "MOVE|7|7");
        an.clear();
        binh.clear();

        send(an, "UNDO_REQUEST");
        assertEquals("UNDO_REQUESTED|an", binh.last());
        send(binh, "UNDO_ACCEPT");
        assertTrue(an.lines.contains("UNDONE|X|1|X"));
        assertTrue(binh.lines.contains("UNDONE|X|1|X"));
        assertEquals(0, room.getSession().moveCount());
    }

    @Test
    void rejectsArgumentsAndMissingGame() {
        Client an = loggedIn("an");
        send(an, "UNDO_REQUEST");
        assertTrue(an.last().startsWith("ERROR|NO_GAME|"), an.last());
        send(an, "UNDO_ACCEPT|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"), an.last());
    }

    @Test
    void loseToBotThenUndoReopensRoom_andLeavingCommitsOnce() {
        Client an = loggedIn("an");
        FakeBot bot = new FakeBot();
        Room room = rooms.createRoom(an);
        rooms.startGame(room, bot);
        GameSession session = room.getSession();
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 0, i * 2);
            session.handleMove(bot, 7, 3 + i);
        }
        session.handleMove(an, 0, 8);
        session.handleMove(bot, 7, 7);
        assertTrue(session.isFinished());
        assertEquals(Room.Status.FINISHED, room.getStatus());
        assertEquals(List.of(), recorded);

        send(an, "UNDO_REQUEST");
        assertFalse(session.isFinished());
        assertEquals(Room.Status.PLAYING, room.getStatus());

        // thua lại sau khi đã dùng quyền → ghi ngay; BACK_TO_LOBBY không ghi thêm
        session.handleMove(an, 0, 8);
        session.handleMove(bot, 7, 7);
        assertEquals(List.of("an-BOT:O:FIVE"), recorded);
        send(an, "BACK_TO_LOBBY");
        assertEquals(List.of("an-BOT:O:FIVE"), recorded);
    }

    @Test
    void leavingAfterLossCommitsDeferredResult() {
        Client an = loggedIn("an");
        FakeBot bot = new FakeBot();
        Room room = rooms.createRoom(an);
        rooms.startGame(room, bot);
        GameSession session = room.getSession();
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 0, i * 2);
            session.handleMove(bot, 7, 3 + i);
        }
        session.handleMove(an, 0, 8);
        session.handleMove(bot, 7, 7);
        assertEquals(List.of(), recorded);

        send(an, "BACK_TO_LOBBY");
        assertEquals(List.of("an-BOT:O:FIVE"), recorded);
        assertNull(rooms.findRoomOf(an));
    }

    @Test
    void disconnectAfterLossCommitsDeferredResult() {
        Client an = loggedIn("an");
        FakeBot bot = new FakeBot();
        Room room = rooms.createRoom(an);
        rooms.startGame(room, bot);
        GameSession session = room.getSession();
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 0, i * 2);
            session.handleMove(bot, 7, 3 + i);
        }
        session.handleMove(an, 0, 8);
        session.handleMove(bot, 7, 7);

        rooms.onDisconnect(an);
        assertEquals(List.of("an-BOT:O:FIVE"), recorded);
    }

    @Test
    void shutdownCommitsPendingResults() {
        Client an = loggedIn("an");
        FakeBot bot = new FakeBot();
        Room room = rooms.createRoom(an);
        rooms.startGame(room, bot);
        GameSession session = room.getSession();
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 0, i * 2);
            session.handleMove(bot, 7, 3 + i);
        }
        session.handleMove(an, 0, 8);
        session.handleMove(bot, 7, 7);

        rooms.commitPendingResults();
        rooms.commitPendingResults();
        assertEquals(List.of("an-BOT:O:FIVE"), recorded);
    }
}
