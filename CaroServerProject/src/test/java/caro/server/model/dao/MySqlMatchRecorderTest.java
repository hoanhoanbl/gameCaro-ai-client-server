package caro.server.model.dao;

import caro.common.model.EndReason;
import caro.common.model.GameResult;
import caro.common.model.Symbol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MySqlMatchRecorderTest {

    private record RecordedRow(int xId, Integer oId, boolean vsBot, Integer botLevel,
                               String winner, String reason, int moveCount,
                               Instant startedAt, Instant endedAt) { }

    private static class FakePlayerDao extends PlayerDao {
        private final Map<String, PlayerRecord> players = new HashMap<>();
        boolean throwOnFind = false;

        FakePlayerDao() {
            super(null);
            players.put("an", new PlayerRecord(1, "an", new byte[32], new byte[16], "an@example.com"));
            players.put("binh", new PlayerRecord(2, "binh", new byte[32], new byte[16], "binh@example.com"));
        }

        @Override
        public Optional<PlayerRecord> findByUsername(String username) throws SQLException {
            if (throwOnFind) throw new SQLException("Mất kết nối MySQL giả lập");
            return Optional.ofNullable(username == null ? null : players.get(username.toLowerCase()));
        }
    }

    private static class FakeMatchDao extends MatchDao {
        final List<RecordedRow> rows = new ArrayList<>();
        boolean throwOnInsert = false;

        FakeMatchDao() { super(null); }

        @Override
        public void insert(int playerXId, Integer playerOId, boolean vsBot, Integer botLevel,
                           String winner, String reason, int moveCount,
                           Instant startedAt, Instant endedAt) throws SQLException {
            if (throwOnInsert) throw new SQLException("MySQL server has gone away");
            rows.add(new RecordedRow(playerXId, playerOId, vsBot, botLevel, winner, reason, moveCount, startedAt, endedAt));
        }
    }

    private FakePlayerDao playerDao;
    private FakeMatchDao matchDao;
    private MySqlMatchRecorder recorder;

    @BeforeEach
    void setUp() {
        playerDao = new FakePlayerDao();
        matchDao = new FakeMatchDao();
        recorder = new MySqlMatchRecorder(playerDao, matchDao);
    }

    @Test
    void recordHumanVsHumanWin() {
        Instant start = Instant.now().minusSeconds(60);
        Instant end = Instant.now();
        GameResult result = GameResult.five(Symbol.X, List.of(new int[]{7, 7}));

        recorder.record("an", "binh", false, 0, result, 15, start, end);

        assertEquals(1, matchDao.rows.size());
        RecordedRow row = matchDao.rows.get(0);
        assertEquals(1, row.xId());
        assertEquals(2, row.oId());
        assertFalse(row.vsBot());
        assertNull(row.botLevel());
        assertEquals("X", row.winner());
        assertEquals("FIVE", row.reason());
        assertEquals(15, row.moveCount());
    }

    @Test
    void recordHumanVsBotDraw() {
        Instant start = Instant.now().minusSeconds(120);
        Instant end = Instant.now();
        GameResult result = GameResult.draw();

        recorder.record("an", "BOT", true, 3, result, 225, start, end);

        assertEquals(1, matchDao.rows.size());
        RecordedRow row = matchDao.rows.get(0);
        assertEquals(1, row.xId());
        assertNull(row.oId());
        assertTrue(row.vsBot());
        assertEquals(3, row.botLevel());
        assertEquals("DRAW", row.winner());
        assertEquals("FULL", row.reason());
        assertEquals(225, row.moveCount());
    }

    @Test
    void recordWhenSqlErrorOnInsertDoesNotThrow() {
        matchDao.throwOnInsert = true;
        GameResult result = GameResult.win(Symbol.O, EndReason.SURRENDER);

        assertDoesNotThrow(() ->
                recorder.record("an", "binh", false, 0, result, 10, Instant.now(), Instant.now()));
        assertTrue(matchDao.rows.isEmpty());
    }

    @Test
    void recordWhenSqlErrorOnFindDoesNotThrow() {
        playerDao.throwOnFind = true;
        GameResult result = GameResult.win(Symbol.X, EndReason.LEFT);

        assertDoesNotThrow(() ->
                recorder.record("an", "binh", false, 0, result, 8, Instant.now(), Instant.now()));
        assertTrue(matchDao.rows.isEmpty());
    }

    @Test
    void recordWhenPlayerMissingSkipsInsertSafely() {
        GameResult result = GameResult.win(Symbol.X, EndReason.FIVE);

        assertDoesNotThrow(() ->
                recorder.record("khong_ton_tai", "binh", false, 0, result, 9, Instant.now(), Instant.now()));
        assertTrue(matchDao.rows.isEmpty());
    }
}
