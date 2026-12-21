package caro.server.model.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;

/**
 * Truy cập bảng {@code matches} trong MySQL (FE-20, FE-21).
 */
public class MatchDao {
    /** Thống kê cá nhân (thắng / thua / hòa) tính trực tiếp từ bảng {@code matches} (FE-21). */
    public record PlayerStats(int wins, int losses, int draws) {
        public int total() { return wins + losses + draws; }
    }

    private final Database db;

    public MatchDao(Database db) {
        this.db = db;
    }

    /** Tự động tạo bảng {@code matches} nếu CSDL đã khởi tạo từ GĐ1 (chỉ có bảng players). */
    public void ensureTable() {
        if (db == null) return;
        String sql = """
                CREATE TABLE IF NOT EXISTS matches (
                    id          INT AUTO_INCREMENT PRIMARY KEY,
                    player_x_id INT NOT NULL,
                    player_o_id INT NULL,
                    vs_bot      BOOLEAN NOT NULL DEFAULT FALSE,
                    bot_level   TINYINT NULL,
                    winner      ENUM('X','O','DRAW') NOT NULL,
                    reason      ENUM('FIVE','SURRENDER','LEFT','FULL','AGREED','TIMEOUT') NOT NULL,
                    move_count  INT NOT NULL,
                    started_at  DATETIME NOT NULL,
                    ended_at    DATETIME NOT NULL,
                    CONSTRAINT fk_match_x FOREIGN KEY (player_x_id) REFERENCES players(id),
                    CONSTRAINT fk_match_o FOREIGN KEY (player_o_id) REFERENCES players(id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.execute();
        } catch (SQLException e) {
            System.out.println("[DB] Không thể kiểm tra/tạo bảng matches: " + e.getMessage());
            return;
        }
        // Bảng tạo từ trước chưa có lý do AGREED (hòa theo thỏa thuận) hoặc TIMEOUT (hết giờ): mở rộng ENUM, chạy lại nhiều lần vẫn an toàn.
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(
                "ALTER TABLE matches MODIFY reason ENUM('FIVE','SURRENDER','LEFT','FULL','AGREED','TIMEOUT') NOT NULL")) {
            ps.execute();
        } catch (SQLException e) {
            System.out.println("[DB] Không thể mở rộng cột reason của bảng matches: " + e.getMessage());
        }
    }

    /**
     * Lưu một trận đấu đã kết thúc vào bảng {@code matches}.
     *
     * @param playerXId id người chơi quân X (NOT NULL)
     * @param playerOId id người chơi quân O, hoặc {@code null} nếu đối thủ là Bot
     * @param vsBot     true nếu đấu với Bot
     * @param botLevel  mức độ Bot (1..3), hoặc {@code null} nếu đấu với người
     * @param winner    {@code "X"}, {@code "O"}, hoặc {@code "DRAW"}
     * @param reason    {@code "FIVE"}, {@code "SURRENDER"}, {@code "LEFT"}, {@code "FULL"}, {@code "AGREED"}, hoặc {@code "TIMEOUT"}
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

    /**
     * Truy vấn tổng số trận thắng, thua, hòa của một người chơi từ bảng {@code matches} (FE-21).
     */
    public PlayerStats getStats(int playerId) throws SQLException {
        if (db == null) return new PlayerStats(0, 0, 0);
        String sql = """
                SELECT
                    COALESCE(SUM(CASE WHEN (player_x_id = ? AND winner = 'X') OR (player_o_id = ? AND winner = 'O') THEN 1 ELSE 0 END), 0) AS wins,
                    COALESCE(SUM(CASE WHEN (player_x_id = ? AND winner = 'O') OR (player_o_id = ? AND winner = 'X') THEN 1 ELSE 0 END), 0) AS losses,
                    COALESCE(SUM(CASE WHEN winner = 'DRAW' THEN 1 ELSE 0 END), 0) AS draws
                FROM matches
                WHERE player_x_id = ? OR player_o_id = ?
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 1; i <= 6; i++) {
                ps.setInt(i, playerId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return new PlayerStats(0, 0, 0);
                return new PlayerStats(rs.getInt("wins"), rs.getInt("losses"), rs.getInt("draws"));
            }
        }
    }
}
