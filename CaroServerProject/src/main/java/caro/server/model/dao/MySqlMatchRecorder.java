package caro.server.model.dao;

import caro.common.model.GameResult;
import caro.server.model.dao.PlayerDao.PlayerRecord;

import java.sql.SQLException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Lưu kết quả ván cờ vào MySQL qua {@link MatchDao} (FE-20 / 3.P.1).
 *
 * <p>Nếu MySQL mất kết nối hoặc có lỗi SQL (NF-07 / T-17), lỗi chỉ được ghi ra log console,
 * ván đấu vẫn kết thúc bình thường ở phía client và server.
 */
public class MySqlMatchRecorder implements MatchRecorder {
    private final PlayerDao playerDao;
    private final MatchDao matchDao;

    public MySqlMatchRecorder(Database db) {
        this(new PlayerDao(Objects.requireNonNull(db, "db")), new MatchDao(db));
    }

    public MySqlMatchRecorder(PlayerDao playerDao, MatchDao matchDao) {
        this.playerDao = Objects.requireNonNull(playerDao, "playerDao");
        this.matchDao = Objects.requireNonNull(matchDao, "matchDao");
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

            matchDao.insert(xRec.get().id(), oId, vsBot, level, winner, reason, moveCount, startedAt, endedAt);
            System.out.println("[DB] Đã lưu kết quả trận: " + playerX + " vs " + playerO
                    + " -> " + winner + " (" + reason + ", " + moveCount + " nước)");
        } catch (SQLException | RuntimeException e) {
            System.out.println("[DB] Lỗi ghi kết quả trận đấu (ván vẫn kết thúc bình thường): " + e.getMessage());
        }
    }
}
