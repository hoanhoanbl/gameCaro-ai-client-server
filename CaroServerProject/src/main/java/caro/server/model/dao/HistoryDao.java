package caro.server.model.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Truy cập bảng {@code match_history} (lưu lịch sử chơi riêng của từng người chơi và hỗ trợ xóa).
 */
public class HistoryDao {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    public record HistoryEntry(
            int id,
            String opponentName,
            String mySymbol,
            String result,
            String reason,
            boolean vsBot,
            int botLevel,
            int moveCount,
            String playedAt
    ) {
        public String encode() {
            String safeOpp = opponentName != null ? opponentName.replace(',', '_').replace(';', '_') : "Unknown";
            return id + "," + safeOpp + "," + mySymbol + "," + result + "," + reason + ","
                    + vsBot + "," + botLevel + "," + moveCount + "," + playedAt;
        }
    }

    private final Database db;

    public HistoryDao(Database db) {
        this.db = db;
    }

    /** Tự động tạo bảng {@code match_history} nếu CSDL đã khởi tạo từ trước. */
    public void ensureTable() {
        if (db == null) return;
        String sql = """
                CREATE TABLE IF NOT EXISTS match_history (
                    id            INT AUTO_INCREMENT PRIMARY KEY,
                    player_id     INT NOT NULL,
                    opponent_name VARCHAR(32) NOT NULL,
                    my_symbol     ENUM('X','O') NOT NULL,
                    result        ENUM('WIN','LOSS','DRAW') NOT NULL,
                    reason        ENUM('FIVE','SURRENDER','LEFT','FULL','AGREED','TIMEOUT') NOT NULL,
                    vs_bot        BOOLEAN NOT NULL DEFAULT FALSE,
                    bot_level     TINYINT NULL,
                    move_count    INT NOT NULL,
                    played_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    CONSTRAINT fk_history_player FOREIGN KEY (player_id) REFERENCES players(id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.execute();
        } catch (SQLException e) {
            System.out.println("[DB] Không thể kiểm tra/tạo bảng match_history: " + e.getMessage());
            return;
        }
        // Bảng tạo từ trước chưa có lý do AGREED (hòa theo thỏa thuận) hoặc TIMEOUT (hết giờ): mở rộng ENUM, chạy lại nhiều lần vẫn an toàn.
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(
                "ALTER TABLE match_history MODIFY reason ENUM('FIVE','SURRENDER','LEFT','FULL','AGREED','TIMEOUT') NOT NULL")) {
            ps.execute();
        } catch (SQLException e) {
            System.out.println("[DB] Không thể mở rộng cột reason của bảng match_history: " + e.getMessage());
        }
    }

    public void insert(int playerId, String opponentName, String mySymbol, String result, String reason,
                       boolean vsBot, Integer botLevel, int moveCount, Instant playedAt) throws SQLException {
        if (db == null) return;
        String sql = "INSERT INTO match_history "
                + "(player_id, opponent_name, my_symbol, result, reason, vs_bot, bot_level, move_count, played_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, playerId);
            ps.setString(2, opponentName);
            ps.setString(3, mySymbol);
            ps.setString(4, result);
            ps.setString(5, reason);
            ps.setBoolean(6, vsBot);
            if (vsBot && botLevel != null && botLevel > 0) {
                ps.setInt(7, botLevel);
            } else {
                ps.setNull(7, Types.TINYINT);
            }
            ps.setInt(8, moveCount);
            ps.setTimestamp(9, Timestamp.from(playedAt != null ? playedAt : Instant.now()));
            ps.executeUpdate();
        }
    }

    public List<HistoryEntry> listByPlayer(int playerId) throws SQLException {
        if (db == null) return List.of();
        String sql = "SELECT id, opponent_name, my_symbol, result, reason, vs_bot, bot_level, move_count, played_at "
                + "FROM match_history WHERE player_id = ? ORDER BY played_at DESC, id DESC LIMIT 50";
        List<HistoryEntry> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("played_at");
                    String timeStr = ts != null ? TIME_FMT.format(ts.toInstant()) : "";
                    list.add(new HistoryEntry(
                            rs.getInt("id"),
                            rs.getString("opponent_name"),
                            rs.getString("my_symbol"),
                            rs.getString("result"),
                            rs.getString("reason"),
                            rs.getBoolean("vs_bot"),
                            rs.getInt("bot_level"),
                            rs.getInt("move_count"),
                            timeStr
                    ));
                }
            }
        }
        return list;
    }

    public boolean deleteById(int historyId, int playerId) throws SQLException {
        if (db == null) return false;
        String sql = "DELETE FROM match_history WHERE id = ? AND player_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, historyId);
            ps.setInt(2, playerId);
            return ps.executeUpdate() > 0;
        }
    }

    public int deleteAllByPlayer(int playerId) throws SQLException {
        if (db == null) return 0;
        String sql = "DELETE FROM match_history WHERE player_id = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, playerId);
            return ps.executeUpdate();
        }
    }
}
