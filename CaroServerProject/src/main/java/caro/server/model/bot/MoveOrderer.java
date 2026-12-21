package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;

import java.util.ArrayList;
import java.util.List;

/**
 * Sắp xếp ô ứng viên từ hứa hẹn nhất tới kém nhất để Alpha-Beta cắt sớm (FE-17).
 * <p>
 * Điểm một ô = 2 × điểm chuỗi mà bên đi sẽ tạo được nếu đánh vào đó (tấn công, thắng ưu tiên hơn chặn) cộng điểm chuỗi mà đối thủ
 * sẽ tạo được nếu họ đánh vào đó (phòng thủ), cộng theo 4 hướng và chấm bằng
 * {@link Evaluator#patternScore}. Chỉ xét chuỗi liền quanh ô, rẻ hơn nhiều so với quét cả bàn.
 * Ô cùng điểm giữ nguyên thứ tự ban đầu (hàng rồi cột) nên kết quả tìm kiếm ổn định.
 */
final class MoveOrderer {
    private static final int[][] DIRECTIONS = { {0, 1}, {1, 0}, {1, 1}, {1, -1} };

    private MoveOrderer() { }

    /** @return bản sao của {@code moves} đã sắp giảm dần theo điểm; {@code board} không đổi. */
    static List<int[]> order(Board board, List<int[]> moves, Symbol toMove) {
        Symbol other = Evaluator.opponent(toMove);
        long[] scores = new long[moves.size()];
        Integer[] index = new Integer[moves.size()];
        for (int i = 0; i < scores.length; i++) {
            int[] m = moves.get(i);
            scores[i] = 2 * cellScore(board, m[0], m[1], toMove) + cellScore(board, m[0], m[1], other);
            index[i] = i;
        }
        java.util.Arrays.sort(index, (a, b) -> Long.compare(scores[b], scores[a]));   // sort ổn định
        List<int[]> sorted = new ArrayList<>(moves.size());
        for (int i : index) sorted.add(moves.get(i));
        return sorted;
    }

    /** Tổng điểm 4 hướng nếu {@code s} đánh vào ô trống (row, col). */
    static long cellScore(Board board, int row, int col, Symbol s) {
        long total = 0;
        for (int[] d : DIRECTIONS) {
            int len = 1;
            int openEnds = 0;
            for (int sign = -1; sign <= 1; sign += 2) {
                int r = row + sign * d[0], c = col + sign * d[1];
                while (Board.isInside(r, c) && board.get(r, c) == s) {
                    len++;
                    r += sign * d[0];
                    c += sign * d[1];
                }
                if (Board.isInside(r, c) && board.get(r, c) == Symbol.EMPTY) openEnds++;
            }
            total += Evaluator.patternScore(len, openEnds);
        }
        return total;
    }
}
