package caro.server.controller;

import caro.common.protocol.Message;
import caro.server.model.dao.FriendDao;
import caro.server.model.dao.PlayerDao;
import caro.server.model.dao.PlayerDao.PlayerRecord;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;
import caro.server.net.ClientHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FriendCommandControllerTest {

    private static class TestPlayer extends RemotePlayer {
        final List<Message> inbox = new ArrayList<>();
        private final String name;

        TestPlayer(String name) {
            super(new ClientHandler(null, null));
            this.name = name;
        }

        @Override public String getName() { return name; }
        @Override public boolean isLoggedIn() { return true; }
        @Override public synchronized void send(Message msg) { inbox.add(msg); }

        Message last() { return inbox.isEmpty() ? null : inbox.get(inbox.size() - 1); }
    }

    private static class FakePlayerDao extends PlayerDao {
        final Map<Integer, PlayerRecord> byId = new HashMap<>();

        FakePlayerDao() {
            super(null);
            byId.put(1, new PlayerRecord(1, "an", new byte[32], new byte[16], "an@example.com"));
            byId.put(2, new PlayerRecord(2, "binh", new byte[32], new byte[16], "binh@example.com"));
        }

        @Override
        public Optional<PlayerRecord> findByUsername(String username) {
            return byId.values().stream().filter(p -> p.username().equalsIgnoreCase(username)).findFirst();
        }

        @Override
        public Optional<PlayerRecord> findByEmail(String email) {
            return byId.values().stream()
                    .filter(p -> p.email() != null && p.email().equalsIgnoreCase(email.trim()))
                    .findFirst();
        }
    }

    private static class FakeFriendDao extends FriendDao {
        final Map<String, String> statusMap = new HashMap<>();
        final Map<String, Integer> actionByMap = new HashMap<>();
        private final FakePlayerDao playerDao;

        FakeFriendDao(FakePlayerDao playerDao) {
            super(null);
            this.playerDao = playerDao;
        }

        private String key(int a, int b) { return Math.min(a, b) + ":" + Math.max(a, b); }

        @Override
        public RequestResult sendRequest(int fromId, int toId) {
            String k = key(fromId, toId);
            if ("ACCEPTED".equals(statusMap.get(k))) return RequestResult.ALREADY_FRIENDS;
            if ("PENDING".equals(statusMap.get(k))) {
                if (actionByMap.get(k) == fromId) return RequestResult.ALREADY_PENDING;
                statusMap.put(k, "ACCEPTED");
                actionByMap.put(k, fromId);
                return RequestResult.AUTO_ACCEPTED;
            }
            statusMap.put(k, "PENDING");
            actionByMap.put(k, fromId);
            return RequestResult.SENT;
        }

        @Override
        public boolean acceptRequest(int userId, int fromId) {
            String k = key(userId, fromId);
            if ("PENDING".equals(statusMap.get(k)) && actionByMap.get(k) == fromId) {
                statusMap.put(k, "ACCEPTED");
                actionByMap.put(k, userId);
                return true;
            }
            return false;
        }

        @Override
        public List<PlayerRecord> listFriends(int userId) {
            List<PlayerRecord> res = new ArrayList<>();
            for (var entry : statusMap.entrySet()) {
                if (!"ACCEPTED".equals(entry.getValue())) continue;
                String[] parts = entry.getKey().split(":");
                int u1 = Integer.parseInt(parts[0]), u2 = Integer.parseInt(parts[1]);
                if (u1 == userId) res.add(playerDao.byId.get(u2));
                else if (u2 == userId) res.add(playerDao.byId.get(u1));
            }
            return res;
        }

        @Override
        public List<PlayerRecord> listPendingRequests(int userId) {
            List<PlayerRecord> res = new ArrayList<>();
            for (var entry : statusMap.entrySet()) {
                if (!"PENDING".equals(entry.getValue())) continue;
                String[] parts = entry.getKey().split(":");
                int u1 = Integer.parseInt(parts[0]), u2 = Integer.parseInt(parts[1]);
                int actor = actionByMap.get(entry.getKey());
                if ((u1 == userId || u2 == userId) && actor != userId) {
                    res.add(playerDao.byId.get(actor));
                }
            }
            return res;
        }
    }

    private FakePlayerDao playerDao;
    private FakeFriendDao friendDao;
    private PlayerRegistry registry;
    private RoomManager rooms;
    private FriendCommandController controller;

    @BeforeEach
    void setUp() {
        playerDao = new FakePlayerDao();
        friendDao = new FakeFriendDao(playerDao);
        registry = new PlayerRegistry();
        rooms = new RoomManager();
        controller = new FriendCommandController(playerDao, friendDao, registry, rooms);
    }

    @Test
    void addFriendByEmailAndAcceptUpdatesBothPlayers() {
        TestPlayer an = new TestPlayer("an");
        TestPlayer binh = new TestPlayer("binh");
        registry.add(an);
        registry.add(binh);

        controller.handle(an, new Message("ADD_FRIEND", "binh@example.com"));
        assertTrue(binh.inbox.stream().anyMatch(m -> "FRIEND_REQUEST".equals(m.command()) && "an".equals(m.arg(0))));

        controller.handle(binh, new Message("ACCEPT_FRIEND", "an"));
        assertTrue(an.inbox.stream().anyMatch(m -> "FRIEND_ADDED".equals(m.command()) && "binh".equals(m.arg(0))));
        assertTrue(binh.inbox.stream().anyMatch(m -> "FRIEND_ADDED".equals(m.command()) && "an".equals(m.arg(0))));
        assertTrue(an.last().arg(0).contains("binh:binh@example.com:ONLINE"));
    }

    @Test
    void addFriendNotFoundReturnsError() {
        TestPlayer an = new TestPlayer("an");
        registry.add(an);

        controller.handle(an, new Message("ADD_FRIEND", "khongco@example.com"));
        assertEquals("ERROR", an.last().command());
        assertEquals("FRIEND_NOT_FOUND", an.last().arg(0));
    }

    @Test
    void inviteFriendSendsRoomInvite() {
        TestPlayer an = new TestPlayer("an");
        TestPlayer binh = new TestPlayer("binh");
        registry.add(an);
        registry.add(binh);

        Room room = rooms.createRoom(an);
        controller.handle(an, new Message("INVITE_FRIEND", "binh", room.getId()));

        assertNotNull(binh.last());
        assertEquals("ROOM_INVITE", binh.last().command());
        assertEquals(room.getId(), binh.last().arg(0));
        assertEquals("an", binh.last().arg(1));
    }

    @Test
    void inviteOfflineFriendReturnsError() {
        TestPlayer an = new TestPlayer("an");
        registry.add(an);
        Room room = rooms.createRoom(an);

        controller.handle(an, new Message("INVITE_FRIEND", "binh", room.getId()));
        assertEquals("ERROR", an.last().command());
        assertEquals("FRIEND_OFFLINE", an.last().arg(0));
    }

    @Test
    void notifyFriendsStatusChangedPushesOnlineAndOfflineUpdates() {
        TestPlayer an = new TestPlayer("an");
        TestPlayer binh = new TestPlayer("binh");
        registry.add(an);
        friendDao.sendRequest(1, 2);
        friendDao.acceptRequest(2, 1);
        an.inbox.clear();

        // binh vừa đăng nhập -> an nhận FRIEND_LIST có binh [ONLINE]
        registry.add(binh);
        controller.notifyFriendsStatusChanged("binh");
        assertNotNull(an.last());
        assertEquals("FRIEND_LIST", an.last().command());
        assertTrue(an.last().arg(0).contains("binh:binh@example.com:ONLINE"));

        // binh đăng xuất / mất kết nối -> an nhận FRIEND_LIST có binh [OFFLINE]
        registry.remove(binh);
        controller.notifyFriendsStatusChanged("binh");
        assertTrue(an.last().arg(0).contains("binh:binh@example.com:OFFLINE"));
    }
}
