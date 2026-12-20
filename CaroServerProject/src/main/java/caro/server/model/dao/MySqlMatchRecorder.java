package caro.server.model.dao;

import caro.common.model.GameResult;
import caro.common.model.Symbol;
import caro.server.model.dao.PlayerDao.PlayerRecord;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Lưu kết quả ván cờ vào bảng {@code matches} (FE-20) và bảng {@code match_history} (lịch sử riêng từng người chơi).
 *
 * <p>Nếu MySQL mất kết nối hoặc có lỗi SQL (NF-07 / T-17), lỗi chỉ được ghi ra log console,
 * ván đấu vẫn kết thúc bình thường ở phía client và server.
 */
public class MySqlMatchRecorder implements MatchRecorder {
    private final PlayerDao playerDao;
    private final MatchDao matchDao;
    private final HistoryDao historyDao;

    public MySqlMatchRecorder(Database db) {
        this(new PlayerDao(Objects.requireNonNull(db, "db")), new MatchDao(db), new HistoryDao(db));
    }

    public MySqlMatchRecorder(PlayerDao playerDao, MatchDao matchDao) {
        this(playerDao, matchDao, null);
    }

    public MySqlMatchRecorder(PlayerDao playerDao, MatchDao matchDao, HistoryDao historyDao) {
        this.playerDao = Objects.requireNonNull(playerDao, "playerDao");
        this.matchDao = Objects.requireNonNull(matchDao, "matchDao");
        this.historyDao = historyDao;
    }

    @Override
    public void record(String playerX, String playerO, boolean vsBot, int botLevel,
                       GameResult result, int moveCount, Instant startedAt, Instant endedAt) {
        if (result == null) {
            System.out.println("[DB] Bỏ qua lưu trận đấu vì GameResult null.");
            return;
        }
        try {
            Optional<PlayerRecord> xRec = playerDao.findByUsername(playerX);
            if (xRec.isEmpty()) {
                System.out.println("[DB] Không thể lưu trận đấu: không tìm thấy tài khoản X '" + playerX + "'");
                return;
            }

            Integer oId = null;
            if (!vsBot) {
                Optional<PlayerRecord> oRec = playerDao.findByUsername(playerO);
                if (oRec.isEmpty()) {
                    System.out.println("[DB] Không thể lưu trận đấu: không tìm thấy tài khoản O '" + playerO + "'");
                    return;
                }
                oId = oRec.get().id();
            }

            String winner = result.winner() == null ? "DRAW" : result.winner().name();
            String reason = result.reason().name();
            Integer level = (vsBot && botLevel > 0) ? botLevel : null;

            try {
                matchDao.insert(xRec.get().id(), oId, vsBot, level, winner, reason, moveCount, startedAt, endedAt);
            } catch (SQLException | RuntimeException e) {
                System.out.println("[DB] Lỗi ghi bảng matches: " + e.getMessage());
            }

            if (historyDao != null) {
                String xOutcome = outcomeFor(Symbol.X, result.winner());
                historyDao.insert(xRec.get().id(), playerO, "X", xOutcome, reason, vsBot, level, moveCount, endedAt);
                if (!vsBot && oId != null) {
                    String oOutcome = outcomeFor(Symbol.O, result.winner());
                    historyDao.insert(oId, playerX, "O", oOutcome, reason, false, null, moveCount, endedAt);
                }
            }

            System.out.println("[DB] Đã lưu kết quả trận: " + playerX + " vs " + playerO
                    + " -> " + winner + " (" + reason + ", " + moveCount + " nước)");
        } catch (SQLException | RuntimeException e) {
            System.out.println("[DB] Lỗi ghi kết quả trận đấu (ván vẫn kết thúc bình thường): " + e.getMessage());
        }
    }

    private static String outcomeFor(Symbol playerSymbol, Symbol winner) {
        if (winner == null) return "DRAW";
        return winner == playerSymbol ? "WIN" : "LOSS";
    }
}
