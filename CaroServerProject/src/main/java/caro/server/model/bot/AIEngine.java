package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Tìm nước đi cho bot bằng Minimax có cắt tỉa Alpha-Beta (FE-16, FE-17).
 * <p>
 * Trước khi tìm kiếm: có nước thắng ngay thì đánh; đối thủ có nước thắng ngay thì chặn. Khi tìm kiếm, ô ứng viên
 * được {@link MoveOrderer} sắp từ hứa hẹn nhất để cắt sớm; kết quả vẫn bằng Minimax thuần cùng độ sâu.
 * Nút lá chấm bằng {@link Evaluator#evaluate}; nước vừa tạo 5 quân là nút kết thúc, chấm
 * ±{@link #WIN_SCORE} cộng độ sâu còn lại để ưu tiên thắng sớm, thua muộn.
 * Bàn được đặt/gỡ quân tại chỗ khi duyệt nên sau khi gọi bàn trở lại như cũ.
 * <p>
 * Ba mức khó (FE-19, docs/05): mức 1 = độ sâu 1 + chọn ngẫu nhiên trong 3 nước tốt nhất; mức 2 = độ sâu 2;
 * mức 3 = độ sâu 4 (đo: ≤ 1,4 s mỗi nước trên thế cờ giữa ván). Xem {@link #moveForLevel}.
 */
public class AIEngine {
    /** Lớn hơn mọi điểm {@link Evaluator} có thể trả về. */
    public static final long WIN_SCORE = 1_000_000_000L;

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 3;
    /** Mức 1 chọn ngẫu nhiên trong chừng này nước tốt nhất. */
    static final int EASY_CHOICES = 3;

    /**
     * Độ sâu tìm kiếm theo mức: 1 → 1, 2 → 2, 3 → 4.
     *
     * @throws IllegalArgumentException nếu mức ngoài 1–3
     */
    public static int depthFor(int level) {
        return switch (level) {
            case 1 -> 1;
            case 2 -> 2;
            case 3 -> 4;
            default -> throw new IllegalArgumentException("Mức phải từ " + MIN_LEVEL + " đến " + MAX_LEVEL + ": " + level);
        };
    }

    /**
     * Nước đi theo mức khó. Mức 1 chọn ngẫu nhiên (bằng {@code rnd}) trong {@link #EASY_CHOICES} nước điểm cao
     * nhất ở độ sâu 1, trừ khi có nước thắng ngay hoặc phải chặn nước thắng của đối thủ; mức 2 và 3 là
     * {@link #bestMove} với độ sâu của mức. Bàn không đổi sau khi gọi.
     */
    public int[] moveForLevel(Board board, Symbol me, int level, Random rnd) {
        int depth = depthFor(level);
        if (level != 1) return bestMove(board, me, depth);

        Symbol opp = Evaluator.opponent(me);
        List<int[]> moves = MoveGenerator.candidates(board);
        if (moves.isEmpty()) throw new IllegalStateException("Bàn đã đầy, không còn nước đi");
        int[] forced = winningMove(board, moves, me);
        if (forced == null) forced = winningMove(board, moves, opp);
        if (forced != null) return forced;

        List<int[]> ordered = MoveOrderer.order(board, moves, me);
        long[] scores = new long[ordered.size()];
        Integer[] index = new Integer[ordered.size()];
        for (int i = 0; i < scores.length; i++) {
            int[] m = ordered.get(i);
            board.place(m[0], m[1], me);
            scores[i] = Evaluator.evaluate(board, me, opp);
            board.place(m[0], m[1], Symbol.EMPTY);
            index[i] = i;
        }
        java.util.Arrays.sort(index, Comparator.comparingLong((Integer i) -> scores[i]).reversed());   // ổn định
        int n = Math.min(EASY_CHOICES, index.length);
        return ordered.get(index[rnd.nextInt(n)]);
    }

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
