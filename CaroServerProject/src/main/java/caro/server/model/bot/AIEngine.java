package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;

import java.util.List;

/**
 * Tìm nước đi cho bot bằng Minimax có cắt tỉa Alpha-Beta (FE-16, FE-17).
 * <p>
 * Trước khi tìm kiếm: có nước thắng ngay thì đánh; đối thủ có nước thắng ngay thì chặn. Khi tìm kiếm, ô ứng viên
 * được {@link MoveOrderer} sắp từ hứa hẹn nhất để cắt sớm; kết quả vẫn bằng Minimax thuần cùng độ sâu.
 * Nút lá chấm bằng {@link Evaluator#evaluate}; nước vừa tạo 5 quân là nút kết thúc, chấm
 * ±{@link #WIN_SCORE} cộng độ sâu còn lại để ưu tiên thắng sớm, thua muộn.
 * Bàn được đặt/gỡ quân tại chỗ khi duyệt nên sau khi gọi bàn trở lại như cũ.
 */
public class AIEngine {
    /** Lớn hơn mọi điểm {@link Evaluator} có thể trả về. */
    public static final long WIN_SCORE = 1_000_000_000L;

    /**
     * @param board bàn hiện tại (không bị thay đổi sau khi gọi)
     * @param me    quân của bot
     * @param depth số nửa nước nhìn trước, ≥ 1 (1 = chỉ xét nước của bot)
     * @return ô {@code {row, col}} tốt nhất; ô giữa nếu bàn trống
     * @throws IllegalArgumentException nếu {@code depth < 1} hoặc {@code me} là EMPTY
     * @throws IllegalStateException    nếu bàn đã đầy
     */
    public int[] bestMove(Board board, Symbol me, int depth) {
        if (depth < 1) throw new IllegalArgumentException("depth phải ≥ 1: " + depth);
        Symbol opp = Evaluator.opponent(me);

        List<int[]> moves = MoveGenerator.candidates(board);
        if (moves.isEmpty()) throw new IllegalStateException("Bàn đã đầy, không còn nước đi");

        int[] forced = winningMove(board, moves, me);
        if (forced == null) forced = winningMove(board, moves, opp);   // chặn nước thắng của đối thủ
        if (forced != null) return forced;

        int[] best = null;
        long alpha = Long.MIN_VALUE;
        for (int[] m : MoveOrderer.order(board, moves, me)) {
            board.place(m[0], m[1], me);
            long score;
            if (!WinChecker.findWinLine(board, m[0], m[1]).isEmpty()) {
                score = WIN_SCORE + depth;
            } else {
                score = alphaBeta(board, depth - 1, alpha, Long.MAX_VALUE, false, me, opp);
            }
            board.place(m[0], m[1], Symbol.EMPTY);

            if (best == null || score > alpha) {
                alpha = score;
                best = m;
            }
        }
        return best;
    }

    /** Ô trong {@code moves} mà {@code s} đánh vào là có 5 quân, hoặc null. Bàn không đổi sau khi gọi. */
    private static int[] winningMove(Board board, List<int[]> moves, Symbol s) {
        for (int[] m : moves) {
            board.place(m[0], m[1], s);
            boolean wins = !WinChecker.findWinLine(board, m[0], m[1]).isEmpty();
            board.place(m[0], m[1], Symbol.EMPTY);
            if (wins) return m;
        }
        return null;
    }

    /**
     * @param maximizing true nếu tới lượt bot ({@code me}), false nếu tới lượt đối thủ
     * @param alpha      điểm tốt nhất bot đã chắc chắn có ở nhánh trên
     * @param beta       điểm tốt nhất đối thủ đã chắc chắn có ở nhánh trên
     * @return điểm thế cờ nhìn từ phía {@code me}
     */
    private long alphaBeta(Board board, int depth, long alpha, long beta, boolean maximizing, Symbol me, Symbol opp) {
        if (depth == 0) return Evaluator.evaluate(board, me, maximizing ? me : opp);

        List<int[]> moves = MoveGenerator.candidates(board);
        if (moves.isEmpty()) return 0; // bàn đầy: hòa

        Symbol toMove = maximizing ? me : opp;
        long best = maximizing ? Long.MIN_VALUE : Long.MAX_VALUE;
        for (int[] m : MoveOrderer.order(board, moves, toMove)) {
            board.place(m[0], m[1], toMove);
            long score;
            if (!WinChecker.findWinLine(board, m[0], m[1]).isEmpty()) {
                score = maximizing ? WIN_SCORE + depth : -(WIN_SCORE + depth);
            } else {
                score = alphaBeta(board, depth - 1, alpha, beta, !maximizing, me, opp);
            }
            board.place(m[0], m[1], Symbol.EMPTY);

            if (maximizing) {
                best = Math.max(best, score);
                alpha = Math.max(alpha, best);
            } else {
                best = Math.min(best, score);
                beta = Math.min(beta, best);
            }
            if (alpha >= beta) break;   // nhánh này không thể cải thiện kết quả ở nút cha
        }
        return best;
    }
}
