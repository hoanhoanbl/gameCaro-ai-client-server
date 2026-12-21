package caro.server.controller;

import caro.common.protocol.Message;
import caro.server.model.dao.HistoryDao;
import caro.server.model.dao.HistoryDao.HistoryEntry;
import caro.server.model.dao.PlayerDao;
import caro.server.model.dao.PlayerDao.PlayerRecord;
import caro.server.model.player.RemotePlayer;
import caro.server.net.ClientHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class HistoryCommandControllerTest {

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
        FakePlayerDao() { super(null); }

        @Override
        public Optional<PlayerRecord> findByUsername(String username) {
            if ("an".equalsIgnoreCase(username)) {
                return Optional.of(new PlayerRecord(1, "an", new byte[32], new byte[16], "an@example.com"));
            }
            return Optional.empty();
        }
    }

    private static class FakeHistoryDao extends HistoryDao {
        final List<HistoryEntry> entries = new ArrayList<>();

        FakeHistoryDao() {
            super(null);
            entries.add(new HistoryEntry(10, "binh", "X", "WIN", "FIVE", false, 0, 15, "20/12/2026 10:00"));
            entries.add(new HistoryEntry(11, "BOT", "X", "LOSS", "SURRENDER", true, 2, 12, "20/12/2026 10:15"));
        }

        @Override
        public List<HistoryEntry> listByPlayer(int playerId) {
            return playerId == 1 ? new ArrayList<>(entries) : List.of();
        }

        @Override
        public boolean deleteById(int historyId, int playerId) {
            if (playerId != 1) return false;
            return entries.removeIf(e -> e.id() == historyId);
        }

        @Override
        public int deleteAllByPlayer(int playerId) {
            if (playerId != 1) return 0;
            int count = entries.size();
            entries.clear();
            return count;
        }
    }

    private FakeHistoryDao historyDao;
    private HistoryCommandController controller;

    @BeforeEach
    void setUp() {
        historyDao = new FakeHistoryDao();
        controller = new HistoryCommandController(new FakePlayerDao(), historyDao);
    }

    @Test
    void listHistoryReturnsEncodedEntries() {
        TestPlayer an = new TestPlayer("an");
        controller.handle(an, new Message("LIST_HISTORY"));

        assertEquals("HISTORY_LIST", an.last().command());
        assertTrue(an.last().arg(0).contains("10,binh,X,WIN,FIVE,false,0,15,20/12/2026 10:00"));
        assertTrue(an.last().arg(0).contains("11,BOT,X,LOSS,SURRENDER,true,2,12,20/12/2026 10:15"));
    }

    @Test
    void deleteHistoryByIdRemovesEntryAndRefreshes() {
        TestPlayer an = new TestPlayer("an");
        controller.handle(an, new Message("DELETE_HISTORY", "10"));

        assertTrue(an.inbox.stream().anyMatch(m -> "HISTORY_DELETED".equals(m.command()) && "10".equals(m.arg(0))));
        assertEquals("HISTORY_LIST", an.last().command());
        assertFalse(an.last().arg(0).contains("10,binh"));
        assertTrue(an.last().arg(0).contains("11,BOT"));
    }

    @Test
    void deleteHistoryAllClearsAll() {
        TestPlayer an = new TestPlayer("an");
        controller.handle(an, new Message("DELETE_HISTORY", "ALL"));

        assertTrue(an.inbox.stream().anyMatch(m -> "HISTORY_DELETED".equals(m.command()) && "ALL".equals(m.arg(0))));
        assertEquals("HISTORY_LIST", an.last().command());
        assertEquals("", an.last().arg(0));
    }

    @Test
    void deleteHistoryNotFoundReturnsError() {
        TestPlayer an = new TestPlayer("an");
        controller.handle(an, new Message("DELETE_HISTORY", "999"));

        assertEquals("ERROR", an.last().command());
        assertEquals("HISTORY_NOT_FOUND", an.last().arg(0));
    }
}
