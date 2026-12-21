package caro.client.model;

import caro.common.model.Board;
import caro.common.model.EndReason;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;

import java.util.ArrayList;
import java.util.List;

/**
 * Ván hai người trên cùng một máy (offline): tự kiểm tra luật thay cho server rồi ghi vào {@link GameModel}
 * bằng đúng các hàm mà ván online dùng ({@code start}, {@code applyMove}, {@code finish}).
 * <p>
 * Trong chế độ này "mình" luôn là bên đang tới lượt: {@code model.mySymbol} được giữ bằng
 * {@code model.currentTurn} để {@code BoardCanvas} vẽ quân xem trước đúng X hoặc O.
 */
public class LocalGame {
    /** Thời gian mỗi lượt (giây) và số lần bỏ lượt liên tiếp dẫn tới thua, giống ván online. */
    public static final int TURN_SECONDS = 30;
    public static final int MAX_CONSECUTIVE_SKIPS = 3;

    private final GameModel model;
    private Symbol firstPlayer = Symbol.X;
    private int skipsX, skipsO;   // số lần bỏ lượt liên tiếp của mỗi bên
    private boolean undoUsed;     // ván này đã đi lại (một lần mỗi ván)

    public LocalGame(GameModel model) {
        this.model = model;
        newGame();
    }

    public GameModel model() { return model; }

    public Symbol firstPlayer() { return firstPlayer; }

    /** Bàn trống, người đi trước hiện tại cầm lượt. */
    public void newGame() {
        skipsX = skipsO = 0;
        undoUsed = false;
        model.start(firstPlayer, "", firstPlayer);
    }

    /** Đổi người đi trước giữa X và O rồi bắt đầu ván mới. */
    public void swapFirstPlayer() {
        firstPlayer = other(firstPlayer);
        newGame();
    }

    /** Ván đang dở: chưa kết thúc và đã có ít nhất một nước. */
    public boolean isInProgress() {
        return !model.isOver() && model.getPlayedMoves() > 0;
    }

    /**
     * Bên đang tới lượt đánh vào ô (row, col).
     *
     * @return true nếu nước đi được chấp nhận
     */
    public boolean tryMove(int row, int col) {
        if (model.isOver()) return false;
        if (!Board.isInside(row, col)) {
            model.errorMessage.set("Ô nằm ngoài bàn cờ.");
            return false;
        }
        if (!model.board.isEmpty(row, col)) {
            model.errorMessage.set("Ô này đã có quân, hãy chọn ô khác.");
            return false;
        }

        Symbol turn = model.currentTurn.get();
        Symbol next = other(turn);
        if (turn == Symbol.X) skipsX = 0; else skipsO = 0;   // đánh nước hợp lệ → bỏ lượt liên tiếp về 0
        model.applyMove(turn, row, col, next);
        model.mySymbol.set(next);

        List<int[]> line = WinChecker.findWinLine(model.board, row, col);
        if (!line.isEmpty()) {
            List<GameModel.Cell> cells = new ArrayList<>(line.size());
            for (int[] rc : line) cells.add(new GameModel.Cell(rc[0], rc[1]));
            model.finish(turn, EndReason.FIVE, cells);
        } else if (model.board.isFull()) {
            model.finish(null, EndReason.FULL, List.of());
        }
        return true;
    }

    /**
     * Hai người đồng ý hòa: kết thúc ván với kết quả hòa, lý do {@link EndReason#AGREED}. Không giới hạn số lần
     * đề nghị vì hai người ngồi cùng một máy.
     *
     * @return false nếu ván đã kết thúc (kết quả cũ giữ nguyên)
     */
    public boolean agreeDraw() {
        if (model.isOver()) return false;
        model.finish(null, EndReason.AGREED, List.of());
        return true;
    }

    /**
     * Bên đang tới lượt hết {@link #TURN_SECONDS} giây: bỏ lượt (bàn cờ giữ nguyên, lượt chuyển cho bên kia).
     * Bỏ lượt liên tiếp {@link #MAX_CONSECUTIVE_SKIPS} lần thì bên đó thua với lý do {@link EndReason#TIMEOUT}.
     *
     * @return false nếu ván đã kết thúc
     */
    public boolean skipTurn() {
        if (model.isOver()) return false;
        Symbol turn = model.currentTurn.get();
        int consecutive = turn == Symbol.X ? ++skipsX : ++skipsO;
        if (consecutive >= MAX_CONSECUTIVE_SKIPS) {
            model.finish(other(turn), EndReason.TIMEOUT, List.of());
            return true;
        }
        Symbol next = other(turn);
        model.applySkip(turn, next);
        model.mySymbol.set(next);
        model.errorMessage.set(skipMessage(turn.name(), consecutive));
        return true;
    }

    /** Còn đi lại được không: ván đang diễn ra, chưa đi lại và đã có ít nhất một nước. */
    public boolean canUndo() {
        return !model.isOver() && !undoUsed && model.getPlayedMoves() > 0;
    }

    /**
     * Đi lại ngay, không cần xin phép: thu hồi nước đánh gần nhất (cùng các lượt bỏ qua sau nó) và trả lượt cho bên
     * đã đánh nước đó. Hai người ngồi chung máy nên không phân biệt ai bấm; một lần mỗi ván.
     *
     * @return false nếu không đi lại được (ván đã kết thúc, đã đi lại, hoặc chưa có nước nào)
     */
    public boolean undo() {
        if (!canUndo()) return false;
        Symbol mover = model.lastMover();
        model.applyUndo(model.stepsSinceLastMove(), mover);
        model.mySymbol.set(mover);
        skipsX = skipsO = 0;
        undoUsed = true;
        return true;
    }

    /** Số lần bỏ lượt liên tiếp hiện tại của {@code s}. */
    public int consecutiveSkips(Symbol s) { return s == Symbol.X ? skipsX : skipsO; }

    /** Thông báo bỏ lượt dùng chung cho ván cùng một máy và ván online. */
    public static String skipMessage(String who, int consecutive) {
        String text = who + " hết giờ, bị bỏ lượt (" + consecutive + "/" + MAX_CONSECUTIVE_SKIPS + ").";
        return consecutive == MAX_CONSECUTIVE_SKIPS - 1 ? text + " Bỏ thêm một lần nữa sẽ thua!" : text;
    }

    private static Symbol other(Symbol s) {
        return s == Symbol.X ? Symbol.O : Symbol.X;
    }
}
