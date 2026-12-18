package caro.server.model.dao;

import caro.server.model.dao.PlayerDao.PlayerRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Truy cập bảng {@code friendships} trong MySQL (quản lý kết bạn qua email).
 */
public class FriendDao {
    public enum RequestResult {
        SENT, AUTO_ACCEPTED, ALREADY_FRIENDS, ALREADY_PENDING
    }

    private final Database db;

    public FriendDao(Database db) {
        this.db = db;
    }

    /** Tự động tạo bảng {@code friendships} nếu CSDL đã khởi tạo từ trước khi có tính năng bạn bè. */
    public void ensureTable() {
        if (db == null) return;
        String sql = """
                CREATE TABLE IF NOT EXISTS friendships (
                    id         INT AUTO_INCREMENT PRIMARY KEY,
                    user_id_1  INT NOT NULL,
                    user_id_2  INT NOT NULL,
                    status     ENUM('PENDING','ACCEPTED') NOT NULL DEFAULT 'PENDING',
                    action_by  INT NOT NULL,
                    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE KEY uq_friendship_pair (user_id_1, user_id_2),
                    CONSTRAINT fk_friend_1 FOREIGN KEY (user_id_1) REFERENCES players(id) ON DELETE CASCADE,
                    CONSTRAINT fk_friend_2 FOREIGN KEY (user_id_2) REFERENCES players(id) ON DELETE CASCADE,
                    CONSTRAINT fk_friend_action FOREIGN KEY (action_by) REFERENCES players(id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.execute();
        } catch (SQLException e) {
            System.out.println("[DB] Không thể kiểm tra/tạo bảng friendships: " + e.getMessage());
        }
    }

    /**
     * Gửi lời mời kết bạn từ {@code fromId} tới {@code toId}.
     * Nếu {@code toId} đã gửi lời mời trước đó thì tự động chấp nhận thành bạn bè.
     */
    public RequestResult sendRequest(int fromId, int toId) throws SQLException {
        int u1 = Math.min(fromId, toId);
        int u2 = Math.max(fromId, toId);

        String checkSql = "SELECT status, action_by FROM friendships WHERE user_id_1 = ? AND user_id_2 = ?";
        try (Connection c = db.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement(checkSql)) {
                ps.setInt(1, u1);
                ps.setInt(2, u2);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String status = rs.getString("status");
                        int actionBy = rs.getInt("action_by");
                        if ("ACCEPTED".equals(status)) return RequestResult.ALREADY_FRIENDS;
                        if (actionBy == fromId) return RequestResult.ALREADY_PENDING;

                        // Đối phương đã gửi lời mời trước -> tự động kết bạn
                        String acceptSql = "UPDATE friendships SET status = 'ACCEPTED', action_by = ? WHERE user_id_1 = ? AND user_id_2 = ?";
                        try (PreparedStatement ups = c.prepareStatement(acceptSql)) {
                            ups.setInt(1, fromId);
                            ups.setInt(2, u1);
                            ups.setInt(3, u2);
                            ups.executeUpdate();
                            return RequestResult.AUTO_ACCEPTED;
                        }
                    }
                }
            }

            String insertSql = "INSERT INTO friendships (user_id_1, user_id_2, status, action_by) VALUES (?, ?, 'PENDING', ?)";
            try (PreparedStatement ips = c.prepareStatement(insertSql)) {
                ips.setInt(1, u1);
                ips.setInt(2, u2);
                ips.setInt(3, fromId);
                ips.executeUpdate();
                return RequestResult.SENT;
            }
        }
    }

    /** Chấp nhận lời mời kết bạn từ {@code fromId} gửi cho {@code userId}. */
    public boolean acceptRequest(int userId, int fromId) throws SQLException {
        int u1 = Math.min(userId, fromId);
        int u2 = Math.max(userId, fromId);
        String sql = "UPDATE friendships SET status = 'ACCEPTED', action_by = ? "
                + "WHERE user_id_1 = ? AND user_id_2 = ? AND status = 'PENDING' AND action_by = ?";
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, u1);
            ps.setInt(3, u2);
            ps.setInt(4, fromId);
            return ps.executeUpdate() > 0;
        }
    }

    /** Danh sách bạn bè đã kết bạn ({@code ACCEPTED}) của {@code userId}. */
    public List<PlayerRecord> listFriends(int userId) throws SQLException {
        String sql = """
                SELECT p.id, p.username, p.password_hash, p.password_salt, p.email
                FROM friendships f
                JOIN players p ON p.id = CASE WHEN f.user_id_1 = ? THEN f.user_id_2 ELSE f.user_id_1 END
                WHERE (f.user_id_1 = ? OR f.user_id_2 = ?) AND f.status = 'ACCEPTED'
                ORDER BY p.username ASC
                """;
        List<PlayerRecord> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new PlayerRecord(rs.getInt("id"), rs.getString("username"),
                            rs.getBytes("password_hash"), rs.getBytes("password_salt"), rs.getString("email")));
                }
            }
        }
        return list;
    }

    /** Danh sách lời mời kết bạn đang chờ {@code userId} chấp nhận. */
    public List<PlayerRecord> listPendingRequests(int userId) throws SQLException {
        String sql = """
                SELECT p.id, p.username, p.password_hash, p.password_salt, p.email
                FROM friendships f
                JOIN players p ON p.id = f.action_by
                WHERE (f.user_id_1 = ? OR f.user_id_2 = ?) AND f.status = 'PENDING' AND f.action_by <> ?
                ORDER BY f.created_at DESC
                """;
        List<PlayerRecord> list = new ArrayList<>();
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new PlayerRecord(rs.getInt("id"), rs.getString("username"),
                            rs.getBytes("password_hash"), rs.getBytes("password_salt"), rs.getString("email")));
                }
            }
        }
        return list;
    }
}
