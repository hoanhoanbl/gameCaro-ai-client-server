package caro.client.model;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import caro.common.model.Board;
import caro.common.model.EndReason;
import caro.common.model.Symbol;

import java.util.ArrayList;
import java.util.List;

/**
 * Trạng thái ván cờ phía client. Chỉ phản ánh những gì server báo về ({@code GAME_START},
 * {@code MOVED}, {@code ERROR}, {@code GAME_OVER}); không tự kiểm tra luật hay kết luận thắng thua (R7).
 * View lắng nghe các property để tự vẽ lại (R3).
 * Khi chơi 2 người trên một máy, {@link LocalGame} kiểm tra luật rồi gọi đúng các hàm này thay cho server.
 */
public class GameModel {
    /** Một ô trên bàn. */
    public record Cell(int row, int col) { }

    /**
     * Một sự kiện trong ván để phục vụ tua lại sau trận: nước đánh thật, hoặc lượt bỏ qua do hết giờ
     * ({@link #skipped}: {@code row = col = -1}, {@code symbol} là bên bị bỏ lượt).
     */
    public record MoveRecord(Symbol symbol, int row, int col) {
        public static MoveRecord skipped(Symbol symbol) { return new MoveRecord(symbol, -1, -1); }

        public boolean isSkip() { return row < 0; }
    }

    /** Kết quả của mình so với người thắng server báo về. */
    public enum Result { WIN, LOSE, DRAW }

    /**
     * Ván đã kết thúc theo {@code GAME_OVER}. {@code winner} = null nếu hòa;
     * {@code winLine} là các ô của đường thắng (rỗng nếu không thắng bằng 5 quân).
     */
    public record Outcome(Symbol winner, EndReason reason, List<Cell> winLine) {
        public Outcome {
            if (reason == null) throw new IllegalArgumentException("reason không được null");
            if (winner == Symbol.EMPTY) throw new IllegalArgumentException("winner phải là X, O hoặc null (hòa)");
            winLine = winLine == null ? List.of() : List.copyOf(winLine);
        }

        public boolean isDraw() { return winner == null; }

        /** Thắng/Thua/Hòa nhìn từ phía người cầm {@code me}. */
        public Result resultFor(Symbol me) {
            if (isDraw()) return Result.DRAW;
            return winner == me ? Result.WIN : Result.LOSE;
        }
    }

    public final Board board = new Board();
    public final ObjectProperty<Symbol> currentTurn = new SimpleObjectProperty<>(Symbol.X);
    public final ObjectProperty<Symbol> mySymbol = new SimpleObjectProperty<>(Symbol.X);
    public final StringProperty opponentName = new SimpleStringProperty("");
    /** Nước vừa đi, null khi chưa có nước nào. */
    public final ObjectProperty<Cell> lastMove = new SimpleObjectProperty<>();
    /** Thông báo lỗi gần nhất từ server, rỗng nếu không có. */
    public final StringProperty errorMessage = new SimpleStringProperty("");
    /** Kết quả ván, null khi ván đang diễn ra. */
    public final ObjectProperty<Outcome> outcome = new SimpleObjectProperty<>();

    /** Tăng sau mỗi thay đổi trên {@link #board} để View biết cần vẽ lại (Board không phải property). */
    private final ReadOnlyIntegerWrapper boardVersion = new ReadOnlyIntegerWrapper(0);
    private final List<MoveRecord> moveHistory = new ArrayList<>();
    private final ReadOnlyIntegerWrapper replayStep = new ReadOnlyIntegerWrapper(0);
    private final ReadOnlyIntegerWrapper totalMoves = new ReadOnlyIntegerWrapper(0);   // số bước tua (nước đánh + lượt bỏ qua)
    private final ReadOnlyIntegerWrapper playedMoves = new ReadOnlyIntegerWrapper(0);  // chỉ nước đánh thật

    public ReadOnlyIntegerProperty boardVersionProperty() { return boardVersion.getReadOnlyProperty(); }
    public ReadOnlyIntegerProperty replayStepProperty() { return replayStep.getReadOnlyProperty(); }
    public ReadOnlyIntegerProperty totalMovesProperty() { return totalMoves.getReadOnlyProperty(); }
    /** Số nước đánh thật (không tính lượt bỏ qua do hết giờ). */
    public ReadOnlyIntegerProperty playedMovesProperty() { return playedMoves.getReadOnlyProperty(); }
    public int getPlayedMoves() { return playedMoves.get(); }
    public int getReplayStep() { return replayStep.get(); }
    public int getTotalMoves() { return totalMoves.get(); }
    public boolean isViewingFinalStep() { return replayStep.get() == moveHistory.size(); }

    /** Bắt đầu ván mới theo {@code GAME_START}: xóa bàn, đặt quân của mình và lượt đi đầu. */
    public void start(Symbol mine, String opponent, Symbol first) {
        clearBoard();
        moveHistory.clear();
        replayStep.set(0);
        totalMoves.set(0);
        playedMoves.set(0);
        mySymbol.set(mine);
        opponentName.set(opponent == null ? "" : opponent);
        currentTurn.set(first);
        lastMove.set(null);
        errorMessage.set("");
        outcome.set(null);
        boardVersion.set(boardVersion.get() + 1);
    }

    /**
     * Ghi nước đi server đã chấp nhận ({@code MOVED|symbol|row|col|next}).
     *
     * @throws IllegalArgumentException nếu ô nằm ngoài bàn hoặc symbol là null/EMPTY
     */
    public void applyMove(Symbol symbol, int row, int col, Symbol next) {
        if (symbol == null || symbol == Symbol.EMPTY) {
            throw new IllegalArgumentException("symbol phải là X hoặc O");
        }
        board.place(row, col, symbol);
        moveHistory.add(new MoveRecord(symbol, row, col));
        playedMoves.set(playedMoves.get() + 1);
        totalMoves.set(moveHistory.size());
        replayStep.set(moveHistory.size());
        lastMove.set(new Cell(row, col));
        currentTurn.set(next);
        errorMessage.set("");
        boardVersion.set(boardVersion.get() + 1);
    }

    /**
     * Ghi lượt bỏ qua do hết giờ ({@code TURN_SKIPPED|skipped|next|…}): bàn cờ không đổi, lượt chuyển sang {@code next}.
     * Là một bước riêng khi tua lại nhưng không tính vào số nước đánh.
     *
     * @throws IllegalArgumentException nếu symbol là null/EMPTY
     */
    public void applySkip(Symbol skipped, Symbol next) {
        if (skipped == null || skipped == Symbol.EMPTY) {
            throw new IllegalArgumentException("symbol phải là X hoặc O");
        }
        moveHistory.add(MoveRecord.skipped(skipped));
        totalMoves.set(moveHistory.size());
        replayStep.set(moveHistory.size());
        currentTurn.set(next);
        errorMessage.set("");
        boardVersion.set(boardVersion.get() + 1);
    }

    /**
     * Tua bàn cờ tới bước {@code step} (0 = bàn trống, {@code totalMoves} = hết trận).
     */
    public void showStep(int step) {
        int target = Math.max(0, Math.min(step, moveHistory.size()));
        clearBoard();
        MoveRecord last = null;
        for (int i = 0; i < target; i++) {
            MoveRecord m = moveHistory.get(i);
            if (m.isSkip()) continue;   // bỏ lượt không đổi bàn cờ
            board.place(m.row(), m.col(), m.symbol());
            last = m;
        }
        lastMove.set(last == null ? null : new Cell(last.row(), last.col()));
        replayStep.set(target);
        boardVersion.set(boardVersion.get() + 1);
    }

    /**
     * Gỡ {@code steps} mục cuối của lịch sử (nước đánh và lượt bỏ qua) theo {@code UNDONE|symbol|steps|next}: dựng
     * lại bàn từ phần còn lại, trả lượt cho {@code next}, xóa kết quả nếu ván đã kết thúc (thua máy rồi đi lại).
     *
     * @throws IllegalArgumentException nếu {@code steps} âm hoặc {@code next} là null/EMPTY
     */
    public void applyUndo(int steps, Symbol next) {
        if (steps < 0) throw new IllegalArgumentException("steps phải >= 0");
        if (next == null || next == Symbol.EMPTY) throw new IllegalArgumentException("next phải là X hoặc O");
        int keep = Math.max(0, moveHistory.size() - steps);
        while (moveHistory.size() > keep) moveHistory.remove(moveHistory.size() - 1);
        int played = 0;
        for (MoveRecord m : moveHistory) if (!m.isSkip()) played++;
        playedMoves.set(played);
        totalMoves.set(moveHistory.size());
        showStep(moveHistory.size());   // dựng lại bàn, nước cuối, bước tua, vẽ lại
        currentTurn.set(next);
        outcome.set(null);
        errorMessage.set("");
    }

    /** true nếu {@code s} đã đánh ít nhất một nước thật trong ván này (điều kiện để xin đi lại). */
    public boolean hasMoveBy(Symbol s) {
        for (MoveRecord m : moveHistory) if (!m.isSkip() && m.symbol() == s) return true;
        return false;
    }

    /**
     * Số mục cuối của lịch sử tính từ nước đánh thật gần nhất (gồm các lượt bỏ qua sau nó), 0 nếu chưa có nước nào.
     * Ván cùng một máy dùng để đi lại nước vừa đánh.
     */
    public int stepsSinceLastMove() {
        for (int i = moveHistory.size() - 1; i >= 0; i--) {
            if (!moveHistory.get(i).isSkip()) return moveHistory.size() - i;
        }
        return 0;
    }

    /** Bên đã đánh nước thật gần nhất, null nếu chưa có nước nào. */
    public Symbol lastMover() {
        for (int i = moveHistory.size() - 1; i >= 0; i--) {
            if (!moveHistory.get(i).isSkip()) return moveHistory.get(i).symbol();
        }
        return null;
    }

    private void clearBoard() {
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) board.place(r, c, Symbol.EMPTY);
        }
    }

    /**
     * Kết thúc ván theo {@code GAME_OVER|winner|reason|cells}: ghi kết quả và đường thắng, xóa lỗi.
     *
     * @throws IllegalArgumentException nếu {@code reason} null, winner là EMPTY hoặc ô đường thắng ngoài bàn
     */
    public void finish(Symbol winner, EndReason reason, List<Cell> winLine) {
        Outcome o = new Outcome(winner, reason, winLine);
        for (Cell c : o.winLine()) {
            if (!Board.isInside(c.row(), c.col())) {
                throw new IllegalArgumentException("Ô (" + c.row() + ", " + c.col() + ") nằm ngoài bàn");
            }
        }
        errorMessage.set("");
        outcome.set(o);
    }

    public boolean isOver() { return outcome.get() != null; }

    /** Chỉ còn ý nghĩa khi ván chưa kết thúc. */
    public boolean isMyTurn() { return !isOver() && currentTurn.get() == mySymbol.get(); }
}
