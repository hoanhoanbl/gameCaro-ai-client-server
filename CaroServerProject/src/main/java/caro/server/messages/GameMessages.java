package caro.server.messages;

import caro.common.model.GameResult;
import caro.common.model.Symbol;
import caro.common.protocol.Message;

import java.util.List;
import java.util.stream.Collectors;

/** "View" của ván cờ phía server: tạo các thông điệp gửi về client (mục 10.3). */
public final class GameMessages {
    public static final String DRAW = "DRAW";

    private GameMessages() { }

    public static Message gameStart(String roomId, String mySymbol, String opponent, String first) {
        return new Message("GAME_START", roomId, mySymbol, opponent, first);
    }

    public static Message gameStart(String roomId, Symbol mySymbol, String opponent, Symbol first) {
        return gameStart(roomId, mySymbol.name(), opponent, first.name());
    }

    /** {@code SPECTATE_START|roomId|playerX|playerO|turn|encodedMoves}. */
    public static Message spectateStart(String roomId, String playerX, String playerO, String turn, String encodedMoves) {
        return new Message("SPECTATE_START", roomId, playerX, playerO, turn, encodedMoves == null ? "" : encodedMoves);
    }

    public static Message moved(String symbol, int row, int col, String next) {
        return new Message("MOVED", symbol, String.valueOf(row), String.valueOf(col), next);
    }

    public static Message moved(Symbol symbol, int row, int col, Symbol next) {
        return moved(symbol.name(), row, col, next.name());
    }

    public static Message gameOver(String winner, String reason, String cells) {
        return new Message("GAME_OVER", winner, reason, cells);
    }

    /** {@code GAME_OVER|X/O/DRAW|reason|r,c;r,c;…} (cells rỗng nếu không có đường thắng). */
    public static Message gameOver(GameResult result) {
        String winner = result.isDraw() ? DRAW : result.winner().name();
        return gameOver(winner, result.reason().name(), formatCells(result.winLine()));
    }

    /** Ô dạng {@code r,c;r,c;…}. */
    public static String formatCells(List<int[]> cells) {
        return cells.stream().map(c -> c[0] + "," + c[1]).collect(Collectors.joining(";"));
    }

    public static Message rematchRequested(String fromName) { return new Message("REMATCH_REQUESTED", fromName); }
    /** {@code DRAW_OFFERED|fromName}: đối thủ đề nghị hòa. */
    public static Message drawOffered(String fromName) { return new Message("DRAW_OFFERED", fromName); }
    /** {@code DRAW_DECLINED|byName}: đối thủ từ chối hòa. */
    public static Message drawDeclined(String byName) { return new Message("DRAW_DECLINED", byName); }
    /** {@code DRAW_CANCELLED}: đề nghị hòa đang chờ bị hủy do có nước đi mới. */
    public static Message drawCancelled() { return new Message("DRAW_CANCELLED"); }
    /** {@code TURN_TIMER|symbol|secondsLeft}: bên {@code symbol} đang có {@code secondsLeft} giây để đánh. */
    public static Message turnTimer(Symbol turn, int secondsLeft) {
        return new Message("TURN_TIMER", turn.name(), String.valueOf(secondsLeft));
    }
    /** {@code TURN_SKIPPED|skipped|next|consecutive}: {@code skipped} hết giờ bị bỏ lượt lần thứ {@code consecutive} liên tiếp. */
    public static Message turnSkipped(Symbol skipped, Symbol next, int consecutive) {
        return new Message("TURN_SKIPPED", skipped.name(), next.name(), String.valueOf(consecutive));
    }
    /** {@code UNDO_REQUESTED|fromName}: đối thủ xin đi lại. */
    public static Message undoRequested(String fromName) { return new Message("UNDO_REQUESTED", fromName); }
    /** {@code UNDO_DECLINED|byName}: đối thủ từ chối cho đi lại. */
    public static Message undoDeclined(String byName) { return new Message("UNDO_DECLINED", byName); }
    /** {@code UNDO_CANCELLED}: yêu cầu đi lại đang chờ bị hủy do có nước đi mới hoặc lượt bỏ qua. */
    public static Message undoCancelled() { return new Message("UNDO_CANCELLED"); }
    /** {@code UNDONE|symbol|steps|next}: ván được thu hồi {@code steps} mục (nước + lượt bỏ qua), lượt của {@code next}. */
    public static Message undone(Symbol symbol, int steps, Symbol next) {
        return new Message("UNDONE", symbol.name(), String.valueOf(steps), next.name());
    }
    public static Message chatMsg(String fromName, String text) { return new Message("CHAT_MSG", fromName, text); }
    public static Message backToLogin() { return new Message("BACK_TO_LOGIN"); }
    public static Message opponentLeftRoom() { return new Message("OPPONENT_LEFT_ROOM"); }
}
