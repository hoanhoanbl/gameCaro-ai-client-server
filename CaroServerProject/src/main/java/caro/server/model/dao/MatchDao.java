package caro.server.model.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;

/**
 * Truy cập bảng {@code matches} trong MySQL (FE-20).
 */
public class MatchDao {
    private final Database db;

    public MatchDao(Database db) {
        this.db = db;
    }

    /**
     * Lưu một trận đấu đã kết thúc vào bảng {@code matches}.
     *
     * @param playerXId id người chơi quân X (NOT NULL)
     * @param playerOId id người chơi quân O, hoặc {@code null} nếu đối thủ là Bot
     * @param vsBot     true nếu đấu với Bot
     * @param botLevel  mức độ Bot (1..3), hoặc {@code null} nếu đấu với người
     * @param winner    {@code "X"}, {@code "O"}, hoặc {@code "DRAW"}
     * @param reason    {@code "FIVE"}, {@code "SURRENDER"}, {@code "LEFT"}, hoặc {@code "FULL"}
     * @param moveCount tổng số nước đã đánh
     * @param startedAt thời điểm bắt đầu ván
     * @param endedAt   thời điểm kết thúc ván
     */
    public void insert(int playerXId, Integer playerOId, boolean vsBot, Integer botLevel,
                       String winner, String reason, int moveCount,
                       Instant startedAt, Instant endedAt) throws SQLException {
        String sql = "INSERT INTO matches "
                + "(player_x_id, player_o_id, vs_bot, bot_level, winner, reason, move_count, started_at, ended_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, playerXId);
            if (playerOId != null) {
                ps.setInt(2, playerOId);
            } else {
                ps.setNull(2, Types.INTEGER);
            }
            ps.setBoolean(3, vsBot);
            if (vsBot && botLevel != null && botLevel > 0) {
                ps.setInt(4, botLevel);
            } else {
                ps.setNull(4, Types.TINYINT);
            }
            ps.setString(5, winner);
            ps.setString(6, reason);
            ps.setInt(7, moveCount);
            ps.setTimestamp(8, Timestamp.from(startedAt != null ? startedAt : Instant.now()));
            ps.setTimestamp(9, Timestamp.from(endedAt != null ? endedAt : Instant.now()));
            ps.executeUpdate();
        }
    }
}
