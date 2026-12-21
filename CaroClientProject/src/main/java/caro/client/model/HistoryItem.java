package caro.client.model;

/**
 * Một dòng lịch sử trận đấu hiển thị ở Sảnh.
 */
public record HistoryItem(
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
    public String getOpponentDisplay() {
        return vsBot ? ("BOT (Mức " + botLevel + ")") : opponentName;
    }

    public String getResultDisplay() {
        return switch (result) {
            case "WIN" -> "Thắng";
            case "LOSS" -> "Thua";
            case "DRAW" -> "Hòa";
            default -> result;
        };
    }

    public String getReasonDisplay() {
        return switch (reason) {
            case "FIVE" -> "5 quân";
            case "SURRENDER" -> "Đầu hàng";
            case "LEFT" -> "Thoát trận";
            case "FULL" -> "Đầy bàn";
            case "AGREED" -> "Hòa thuận";
            case "TIMEOUT" -> "Hết giờ";
            default -> reason;
        };
    }
}
