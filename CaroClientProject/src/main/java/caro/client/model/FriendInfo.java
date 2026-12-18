package caro.client.model;

/**
 * Thông tin một người bạn hoặc lời mời kết bạn trên Client.
 */
public record FriendInfo(String username, String email, boolean online) {
    public String displayText() {
        String statusDot = online ? "🟢" : "⚪";
        String emailPart = (email != null && !email.isBlank()) ? " (" + email + ")" : "";
        return statusDot + " " + username + emailPart;
    }
}
