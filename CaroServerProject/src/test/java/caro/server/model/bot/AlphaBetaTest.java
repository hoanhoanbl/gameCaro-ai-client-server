package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Alpha-Beta + sắp xếp nước phải cho kết quả tốt bằng Minimax thuần (FE-17), và thắng/chặn ngay không cần tìm. */
class AlphaBetaTest {
    private final AIEngine engine = new AIEngine();

    // ---- Minimax thuần làm chuẩn đối chiếu (bản FE-16 cũ) ----

    private static long refMinimax(Board board, int depth, boolean maximizing, Symbol me, Symbol opp) {
        if (depth == 0) return Evaluator.evaluate(board, me, maximizing ? me : opp);
        List<int[]> moves = MoveGenerator.candidates(board);
        if (moves.isEmpty()) return 0;
        Symbol toMove = maximizing ? me : opp;
        long best = maximizing ? Long.MIN_VALUE : Long.MAX_VALUE;
        for (int[] m : moves) {
            board.place(m[0], m[1], toMove);
            long score;
            if (!WinChecker.findWinLine(board, m[0], m[1]).isEmpty()) {
                score = maximizing ? AIEngine.WIN_SCORE + depth : -(AIEngine.WIN_SCORE + depth);
            } else {
                score = refMinimax(board, depth - 1, !maximizing, me, opp);
            }
            board.place(m[0], m[1], Symbol.EMPTY);
            best = maximizing ? Math.max(best, score) : Math.min(best, score);
        }
        return best;
    }

    /** Điểm Minimax thuần của việc {@code me} đánh vào {@code move}. */
    private static long refScoreOf(Board board, int[] move, Symbol me, int depth) {
        Symbol opp = Evaluator.opponent(me);
        Board b = board.copy();
        b.place(move[0], move[1], me);
        if (!WinChecker.findWinLine(b, move[0], move[1]).isEmpty()) return AIEngine.WIN_SCORE + depth;
        return refMinimax(b, depth - 1, false, me, opp);
    }

    private static long refBest(Board board, Symbol me, int depth) {
        long best = Long.MIN_VALUE;
        for (int[] m : MoveGenerator.candidates(board)) best = Math.max(best, refScoreOf(board, m, me, depth));
        return best;
    }

    /** Thế cờ ngẫu nhiên (cố định theo seed), chưa ai có 5 quân, X đi trước nên X nhiều hơn O tối đa một quân. */
    private static Board randomBoard(long seed, int stones, int span) {
        Random rnd = new Random(seed);
        Board b = new Board();
        int origin = (Board.SIZE - span) / 2;
        Symbol s = Symbol.X;
        int placed = 0;
        while (placed < stones) {
            int r = origin + rnd.nextInt(span), c = origin + rnd.nextInt(span);
            if (!b.isEmpty(r, c)) continue;
            b.place(r, c, s);
            if (!WinChecker.findWinLine(b, r, c).isEmpty()) {   // vô tình tạo 5 quân: bỏ nước này
                b.place(r, c, Symbol.EMPTY);
                continue;
            }
            s = Evaluator.opponent(s);
            placed++;
        }
        return b;
    }

    @Test
    void sameValueAsPlainMinimaxAtDepthOneAndTwo() {
        for (int depth = 1; depth <= 2; depth++) {
            for (long seed = 1; seed <= 12; seed++) {
                Board b = randomBoard(seed, 8 + (int) seed % 7, 6);
                Symbol me = Symbol.O;
                int[] m = engine.bestMove(b.copy(), me, depth);
                assertEquals(refBest(b, me, depth), refScoreOf(b, m, me, depth),
                        "seed=" + seed + " depth=" + depth + " nước " + m[0] + "," + m[1]);
            }
        }
    }

    @Test
    void sameValueAsPlainMinimaxAtDepthThree() {
        for (long seed = 101; seed <= 103; seed++) {
            Board b = randomBoard(seed, 6, 5);
            int[] m = engine.bestMove(b.copy(), Symbol.O, 3);
            assertEquals(refBest(b, Symbol.O, 3), refScoreOf(b, m, Symbol.O, 3), "seed=" + seed);
        }
    }

    @Test
    void depthThreeFinishesOnMidgameBoard() {
        Board b = randomBoard(7, 14, 7);
        int[] m = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> engine.bestMove(b.copy(), Symbol.O, 3));
        assertTrue(b.isEmpty(m[0], m[1]));
    }

    @Test
    void winsImmediatelyEvenAtDepthOne() {
        Board b = new Board();
        AIEngineTest.row(b, 7, 4, 4, Symbol.O);
        b.place(7, 3, Symbol.X);                 // O chỉ còn thắng ở (7,8)
        assertArrayEquals(new int[] { 7, 8 }, engine.bestMove(b, Symbol.O, 1));
    }

    @Test
    void blocksImmediateLossAtAnyDepth() {
        for (int depth = 1; depth <= 3; depth++) {
            Board b = new Board();
            b.place(7, 3, Symbol.O);
            AIEngineTest.row(b, 7, 4, 4, Symbol.X);   // X thắng ở (7,8)
            b.place(9, 9, Symbol.O);
            assertArrayEquals(new int[] { 7, 8 }, engine.bestMove(b, Symbol.O, depth), "depth=" + depth);
        }
    }

    @Test
    void winningBeatsBlockingEvenWhenBlockIsListedFirst() {
        Board b = new Board();
        b.place(3, 0, Symbol.O);
        AIEngineTest.row(b, 3, 1, 4, Symbol.X);   // X thắng ở (3,5)
        b.place(10, 3, Symbol.X);
        AIEngineTest.row(b, 10, 4, 4, Symbol.O);  // O thắng ở (10,8)
        assertArrayEquals(new int[] { 10, 8 }, engine.bestMove(b, Symbol.O, 1));
    }

    @Test
    void searchLeavesBoardUntouched() {
        Board b = randomBoard(5, 12, 6);
        Board before = b.copy();
        engine.bestMove(b, Symbol.O, 3);
        for (int r = 0; r < Board.SIZE; r++)
            for (int c = 0; c < Board.SIZE; c++) assertEquals(before.get(r, c), b.get(r, c));
    }

    // ---- MoveOrderer ----

    @Test
    void orderPutsWinningCellFirstThenBlockingCell() {
        Board b = new Board();
        b.place(5, 0, Symbol.O);
        AIEngineTest.row(b, 5, 1, 4, Symbol.X);     // X thắng ở (5,5)
        b.place(10, 3, Symbol.X);
        AIEngineTest.row(b, 10, 4, 4, Symbol.O);    // O thắng ở (10,8)

        List<int[]> ordered = MoveOrderer.order(b, MoveGenerator.candidates(b), Symbol.O);

        assertArrayEquals(new int[] { 10, 8 }, ordered.get(0));
        assertArrayEquals(new int[] { 5, 5 }, ordered.get(1));
    }

    @Test
    void orderKeepsEveryMoveAndDoesNotTouchBoard() {
        Board b = randomBoard(9, 10, 6);
        Board before = b.copy();
        List<int[]> moves = MoveGenerator.candidates(b);
        List<int[]> ordered = MoveOrderer.order(b, moves, Symbol.X);
        assertEquals(moves.size(), ordered.size());
        for (int[] m : moves) assertTrue(ordered.stream().anyMatch(o -> o[0] == m[0] && o[1] == m[1]));
        for (int r = 0; r < Board.SIZE; r++)
            for (int c = 0; c < Board.SIZE; c++) assertEquals(before.get(r, c), b.get(r, c));
    }

    @Test
    void orderIsStableForEqualScores() {
        Board b = new Board();
        b.place(7, 7, Symbol.X);
        List<int[]> moves = MoveGenerator.candidates(b);
        List<int[]> ordered = MoveOrderer.order(b, moves, Symbol.O);
        // Ô xa quân (điểm 0) giữ nguyên thứ tự hàng rồi cột ban đầu.
        int[] prev = null;
        for (int[] m : ordered) {
            if (MoveOrderer.cellScore(b, m[0], m[1], Symbol.O) + MoveOrderer.cellScore(b, m[0], m[1], Symbol.X) != 0) continue;
            if (prev != null) assertTrue(prev[0] < m[0] || (prev[0] == m[0] && prev[1] < m[1]));
            prev = m;
        }
        assertNotNull(prev);
    }

    @Test
    void cellScoreCountsOpenAndClosedRuns() {
        Board b = new Board();
        b.place(7, 5, Symbol.X);
        b.place(7, 6, Symbol.X);
        // X đánh (7,7): ba liền ở hàng 7, hai đầu mở; các hướng khác chỉ một quân nên 0 điểm.
        assertEquals(Evaluator.patternScore(3, 2), MoveOrderer.cellScore(b, 7, 7, Symbol.X));
        b.place(7, 4, Symbol.O);                 // chặn một đầu
        assertEquals(Evaluator.patternScore(3, 1), MoveOrderer.cellScore(b, 7, 7, Symbol.X));
        assertEquals(0, MoveOrderer.cellScore(new Board(), 7, 7, Symbol.X));
    }
}
