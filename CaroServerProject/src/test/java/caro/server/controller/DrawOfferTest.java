package caro.server.controller;

import caro.common.model.GameResult;
import caro.common.protocol.Message;
import caro.server.model.dao.MatchRecorder;
import caro.server.model.game.GameSession;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;
import caro.server.net.ClientHandler;
import caro.server.net.CommandDispatcher;
import caro.server.net.Permissions;
import caro.common.protocol.Command;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Cầu hòa theo thỏa thuận (DRAW_OFFER / DRAW_ACCEPT / DRAW_DECLINE) qua CommandDispatcher + RoomManager thật. */
class DrawOfferTest {
    static class Client extends RemotePlayer {
        final List<String> lines = new ArrayList<>();
        Client() { super(new ClientHandler(null, null)); }
        @Override public synchronized void send(Message msg) { lines.add(msg.format()); }
        synchronized String last() { return lines.isEmpty() ? null : lines.get(lines.size() - 1); }
        synchronized boolean any(Predicate<String> p) { return lines.stream().anyMatch(p); }
        synchronized void clear() { lines.clear(); }
    }

    private final List<String> recorded = new ArrayList<>();
    private RoomManager rooms;
    private PlayerRegistry registry;
    private CommandDispatcher dispatcher;
    private Client an;      // X
    private Client binh;    // O
    private Room room;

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
        an = loggedIn("an");
        binh = loggedIn("binh");
        room = rooms.createRoom(an);
        rooms.startGame(room, binh);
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
    void offerIsDeliveredToOpponentOnly() {
        send(an, "DRAW_OFFER");
        assertEquals("DRAW_OFFERED|an", binh.last());
        assertTrue(an.lines.isEmpty());
        assertFalse(room.getSession().isFinished());
    }

    @Test
    void acceptEndsGameAsAgreedDrawAndRecordsOnce() {
        send(an, "DRAW_OFFER");
        send(binh, "DRAW_ACCEPT");

        assertEquals("GAME_OVER|DRAW|AGREED|", an.last());
        assertEquals("GAME_OVER|DRAW|AGREED|", binh.last());
        assertTrue(room.getSession().isFinished());
        assertEquals(Room.Status.FINISHED, room.getStatus());
        assertEquals(List.of("an-binh:null:AGREED"), recorded);
    }

    @Test
    void offerCanComeFromTheSideNotOnTurn() {
        send(binh, "DRAW_OFFER");          // X đang tới lượt, O vẫn cầu hòa được
        assertEquals("DRAW_OFFERED|binh", an.last());
        send(an, "DRAW_ACCEPT");
        assertEquals("GAME_OVER|DRAW|AGREED|", binh.last());
    }

    @Test
    void declineNotifiesOfferer_gameContinues_andOpponentCanOfferBack() {
        send(an, "DRAW_OFFER");
        send(binh, "DRAW_DECLINE");
        assertEquals("DRAW_DECLINED|binh", an.last());
        assertFalse(room.getSession().isFinished());

        an.clear();
        send(binh, "DRAW_OFFER");
        assertEquals("DRAW_OFFERED|binh", an.last());
    }

    @Test
    void secondOfferWhilePendingIsRejected() {
        send(an, "DRAW_OFFER");
        an.clear();
        binh.clear();
        send(binh, "DRAW_OFFER");
        assertTrue(binh.last().startsWith("ERROR|DRAW_PENDING|"));
        assertTrue(an.lines.isEmpty());
        send(an, "DRAW_OFFER");
        assertTrue(an.last().startsWith("ERROR|DRAW_PENDING|"));
    }

    @Test
    void cannotAcceptOwnOfferOrWithoutOffer() {
        send(an, "DRAW_ACCEPT");
        assertTrue(an.last().startsWith("ERROR|NO_DRAW_OFFER|"));
        send(binh, "DRAW_DECLINE");
        assertTrue(binh.last().startsWith("ERROR|NO_DRAW_OFFER|"));

        send(an, "DRAW_OFFER");
        an.clear();
        send(an, "DRAW_ACCEPT");
        assertTrue(an.last().startsWith("ERROR|NO_DRAW_OFFER|"));
        send(an, "DRAW_DECLINE");
        assertTrue(an.last().startsWith("ERROR|NO_DRAW_OFFER|"));
        assertFalse(room.getSession().isFinished());
    }

    @Test
    void moveCancelsPendingOffer() {
        send(an, "DRAW_OFFER");
        an.clear();
        binh.clear();

        send(an, "MOVE|7|7");

        assertEquals(List.of("MOVED|X|7|7|O", "DRAW_CANCELLED", "TURN_TIMER|O|30"), an.lines);
        assertEquals(List.of("MOVED|X|7|7|O", "DRAW_CANCELLED", "TURN_TIMER|O|30"), binh.lines);
        send(binh, "DRAW_ACCEPT");
        assertTrue(binh.last().startsWith("ERROR|NO_DRAW_OFFER|"));
        assertFalse(room.getSession().isFinished());
    }

    @Test
    void rejectedMoveKeepsPendingOffer() {
        send(an, "DRAW_OFFER");
        send(binh, "MOVE|7|7");            // chưa tới lượt O → bị từ chối, đề nghị giữ nguyên
        assertTrue(binh.last().startsWith("ERROR|NOT_YOUR_TURN|"));
        send(binh, "DRAW_ACCEPT");
        assertEquals("GAME_OVER|DRAW|AGREED|", an.last());
    }

    @Test
    void eachSideHasThreeOffersPerGame() {
        for (int i = 0; i < GameSession.MAX_DRAW_OFFERS; i++) {
            send(an, "DRAW_OFFER");
            send(binh, "DRAW_DECLINE");
        }
        an.clear();
        binh.clear();

        send(an, "DRAW_OFFER");
        assertTrue(an.last().startsWith("ERROR|DRAW_LIMIT|"));
        assertTrue(binh.lines.isEmpty());

        send(binh, "DRAW_OFFER");          // bộ đếm tính riêng từng bên
        assertEquals("DRAW_OFFERED|binh", an.last());
    }

    @Test
    void rematchResetsOfferLimit() {
        for (int i = 0; i < GameSession.MAX_DRAW_OFFERS; i++) {
            send(an, "DRAW_OFFER");
            send(binh, "DRAW_DECLINE");
        }
        send(binh, "SURRENDER");
        send(an, "REMATCH");
        send(binh, "REMATCH");             // ván mới, đổi bên
        an.clear();
        binh.clear();

        send(an, "DRAW_OFFER");
        assertEquals("DRAW_OFFERED|an", binh.last());
    }

    @Test
    void pendingOfferDoesNotSurviveRematch() {
        send(an, "DRAW_OFFER");
        send(binh, "SURRENDER");           // ván kết thúc khi đề nghị còn chờ
        send(an, "REMATCH");
        send(binh, "REMATCH");
        binh.clear();

        send(binh, "DRAW_ACCEPT");
        assertTrue(binh.last().startsWith("ERROR|NO_DRAW_OFFER|"));
    }

    @Test
    void offerAfterGameOverIsNoGame() {
        send(an, "SURRENDER");
        an.clear();
        send(an, "DRAW_OFFER");
        assertTrue(an.last().startsWith("ERROR|NO_GAME|"));
        send(binh, "DRAW_ACCEPT");
        assertTrue(binh.last().startsWith("ERROR|NO_GAME|"));
    }

    @Test
    void offerWithoutGameIsNoGame() {
        Client la = loggedIn("la");
        send(la, "DRAW_OFFER");
        assertTrue(la.last().startsWith("ERROR|NO_GAME|"));
    }

    @Test
    void extraArgumentsAreBadMessage() {
        send(an, "DRAW_OFFER|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"));
        send(an, "DRAW_ACCEPT|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"));
        send(an, "DRAW_DECLINE|x");
        assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"));
        assertTrue(binh.lines.isEmpty());
    }

    @Test
    void drawIsNotAllowedAgainstBot() {
        Client carol = loggedIn("carol");
        send(carol, "PLAY_BOT|1");
        carol.clear();

        send(carol, "DRAW_OFFER");
        assertTrue(carol.last().startsWith("ERROR|DRAW_NOT_ALLOWED|"), carol.lines.toString());
        send(carol, "SURRENDER");
        awaitAny(carol, l -> l.startsWith("GAME_OVER|"), "kết thúc ván");
        assertTrue(carol.any(l -> l.startsWith("GAME_OVER|O|SURRENDER")));
    }

    @Test
    void disconnectWithPendingOfferStillGivesOpponentTheWin() {
        send(an, "DRAW_OFFER");
        rooms.onDisconnect(an);
        assertEquals("GAME_OVER|O|LEFT|", binh.last());
        assertEquals(List.of("an-binh:O:LEFT"), recorded);
    }

    @Test
    void spectatorDoesNotSeeDrawTraffic() {
        Client khan = loggedIn("khan");
        send(an, "MOVE|7|7");
        room.addSpectator(khan);
        room.getSession().addSpectator(khan);
        khan.clear();

        send(an, "DRAW_OFFER");
        send(binh, "DRAW_DECLINE");
        assertTrue(khan.lines.isEmpty(), khan.lines.toString());
    }

    @Test
    void guestsCannotSendDrawCommands() {
        for (Command c : new Command[] {Command.DRAW_OFFER, Command.DRAW_ACCEPT, Command.DRAW_DECLINE}) {
            assertTrue(Permissions.isClientCommand(c), c + " phải là lệnh client");
            assertTrue(Permissions.allowed(Permissions.State.LOGGED_IN, c));
            assertFalse(Permissions.allowed(Permissions.State.GUEST_IN_BOT_GAME, c));
            assertFalse(Permissions.allowed(Permissions.State.ANONYMOUS, c));
        }
        for (Command c : new Command[] {Command.DRAW_OFFERED, Command.DRAW_DECLINED, Command.DRAW_CANCELLED}) {
            assertFalse(Permissions.isClientCommand(c), c + " phải là lệnh server → client");
        }
    }
}
