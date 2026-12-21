package caro.server.controller;

import caro.common.protocol.Message;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;
import caro.server.net.ClientHandler;
import caro.server.net.CommandDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** CHAT (FE-15) qua CommandDispatcher + RoomManager thật. */
class ChatTest {
    static class Client extends RemotePlayer {
        final List<String> lines = new ArrayList<>();
        Client() { super(new ClientHandler(null, null)); }
        @Override public synchronized void send(Message msg) { lines.add(msg.format()); }
        synchronized String last() { return lines.isEmpty() ? null : lines.get(lines.size() - 1); }
        synchronized void clear() { lines.clear(); }
    }

    private RoomManager rooms;
    private PlayerRegistry registry;
    private CommandDispatcher dispatcher;
    private Client an;
    private Client binh;

    @BeforeEach
    void setUp() {
        rooms = new RoomManager();
        registry = new PlayerRegistry();
        dispatcher = new CommandDispatcher(null, rooms, registry);
        dispatcher.register(new GameCommandController(rooms, registry));
        an = loggedIn("an");
        binh = loggedIn("binh");
    }

    private Client loggedIn(String name) {
        Client c = new Client();
        c.login(name);
        registry.add(c);
        return c;
    }

    private void send(Client c, String line) { dispatcher.dispatch(c, Message.parse(line)); }

    private void startHumanGame() {
        Room room = rooms.createRoom(an);
        rooms.startGame(room, binh);
        an.clear();
        binh.clear();
    }

    @Test
    void bothPlayersReceiveTheMessageIncludingSender() {
        startHumanGame();
        send(an, "CHAT|xin chào");
        assertEquals("CHAT_MSG|an|xin chào", an.last());
        assertEquals("CHAT_MSG|an|xin chào", binh.last());
        assertEquals(1, an.lines.size());
        assertEquals(1, binh.lines.size());
    }

    @Test
    void replyGoesBothWays() {
        startHumanGame();
        send(an, "CHAT|hi");
        send(binh, "CHAT|chào bạn");
        assertEquals(List.of("CHAT_MSG|an|hi", "CHAT_MSG|binh|chào bạn"), an.lines);
        assertEquals(List.of("CHAT_MSG|an|hi", "CHAT_MSG|binh|chào bạn"), binh.lines);
    }

    @Test
    void chatStillWorksAfterGameEnded() {
        startHumanGame();
        send(an, "SURRENDER");
        an.clear();
        binh.clear();
        send(binh, "CHAT|gg");
        assertEquals("CHAT_MSG|binh|gg", an.last());
    }

    @Test
    void waitingRoomEchoesToSender() {
        rooms.createRoom(an);
        send(an, "CHAT|alo");
        assertEquals("CHAT_MSG|an|alo", an.last());
        assertTrue(binh.lines.isEmpty());
    }

    @Test
    void pipeInTextIsJoinedWithSlash() {
        startHumanGame();
        send(an, "CHAT|a|b|c");
        assertEquals("CHAT_MSG|an|a/b/c", binh.last());
    }

    @Test
    void textIsTrimmed() {
        startHumanGame();
        send(an, "CHAT|   hi   ");
        assertEquals("CHAT_MSG|an|hi", binh.last());
    }

    @Test
    void notInRoomIsRejected() {
        send(an, "CHAT|hi");
        assertTrue(an.last().startsWith("ERROR|NOT_IN_ROOM|"));
        assertTrue(binh.lines.isEmpty());
    }

    @Test
    void botRoomIsRejected() {
        send(an, "PLAY_BOT|1");
        an.clear();
        send(an, "CHAT|hi");
        assertEquals(1, an.lines.size());
        assertTrue(an.last().startsWith("ERROR|NOT_IN_ROOM|"));
    }

    @Test
    void emptyTextIsBadMessageAndOpponentGetsNothing() {
        startHumanGame();
        for (String line : List.of("CHAT", "CHAT|", "CHAT|   ")) {
            an.clear();
            send(an, line);
            assertTrue(an.last().startsWith("ERROR|BAD_MESSAGE|"), line + " → " + an.last());
        }
        assertTrue(binh.lines.isEmpty());
    }

    @Test
    void guestCannotChat() {
        Client guest = new Client();
        send(guest, "CHAT|hi");
        assertTrue(guest.last().startsWith("ERROR|NOT_LOGGED_IN|"));

        send(guest, "PLAY_BOT|1");
        guest.clear();
        send(guest, "CHAT|hi");
        assertTrue(guest.last().startsWith("ERROR|NOT_LOGGED_IN|"));
    }

    @Test
    void otherRoomsDoNotReceive() {
        startHumanGame();
        Client carol = loggedIn("carol");
        Client dung = loggedIn("dung");
        Room r2 = rooms.createRoom(carol);
        rooms.startGame(r2, dung);
        carol.clear();
        dung.clear();

        send(an, "CHAT|riêng tư");

        assertTrue(carol.lines.isEmpty());
        assertTrue(dung.lines.isEmpty());
    }
}
