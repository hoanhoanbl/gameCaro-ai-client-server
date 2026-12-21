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
    private final GameModel model;
    private Symbol firstPlayer = Symbol.X;

    public LocalGame(GameModel model) {
        this.model = model;
        newGame();
    }

    public GameModel model() { return model; }

    public Symbol firstPlayer() { return firstPlayer; }

    /** Bàn trống, người đi trước hiện tại cầm lượt. */
    public void newGame() {
        model.start(firstPlayer, "", firstPlayer);
    }

    /** Đổi người đi trước giữa X và O rồi bắt đầu ván mới. */
    public void swapFirstPlayer() {
        firstPlayer = other(firstPlayer);
        newGame();
    }

    /** Ván đang dở: chưa kết thúc và đã có ít nhất một nước. */
    public boolean isInProgress() {
        return !model.isOver() && model.getTotalMoves() > 0;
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

    private static Symbol other(Symbol s) {
        return s == Symbol.X ? Symbol.O : Symbol.X;
    }
}
