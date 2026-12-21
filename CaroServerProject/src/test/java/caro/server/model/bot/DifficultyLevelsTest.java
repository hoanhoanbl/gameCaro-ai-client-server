package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Ba mức khó (FE-19): ánh xạ độ sâu, mức 1 ngẫu nhiên trong top 3, mức 2–3 xác định. */
class DifficultyLevelsTest {
    private final AIEngine engine = new AIEngine();

    /** Random trả về chỉ số cố định (chặn nextInt) để test chọn đúng phần tử. */
    private static Random pick(int index) {
        return new Random() {
            @Override public int nextInt(int bound) { return Math.min(index, bound - 1); }
        };
    }

    /** Thế giữa ván không có nước thắng/chặn ngay: nhiều ô ứng viên điểm khác nhau. */
    private static Board quietBoard() {
        Board b = new Board();
        b.place(7, 7, Symbol.X);
        b.place(7, 8, Symbol.O);
        b.place(8, 8, Symbol.X);
        b.place(6, 6, Symbol.O);
        b.place(8, 7, Symbol.X);
        return b;
    }

    /** Điểm độ sâu 1 của việc {@code me} đánh vào ô. */
    private static long depthOneScore(Board board, int[] m, Symbol me) {
        Board b = board.copy();
        b.place(m[0], m[1], me);
        if (!WinChecker.findWinLine(b, m[0], m[1]).isEmpty()) return AIEngine.WIN_SCORE + 1;
        return Evaluator.evaluate(b, me, Evaluator.opponent(me));
    }

    @Test
    void depthForLevels() {
        assertEquals(1, AIEngine.depthFor(1));
        assertEquals(2, AIEngine.depthFor(2));
        assertEquals(4, AIEngine.depthFor(3));
    }

    @Test
    void invalidLevelIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> AIEngine.depthFor(0));
        assertThrows(IllegalArgumentException.class, () -> AIEngine.depthFor(4));
        assertThrows(IllegalArgumentException.class, () -> engine.moveForLevel(quietBoard(), Symbol.O, 0, new Random()));
        assertThrows(IllegalArgumentException.class, () -> engine.moveForLevel(quietBoard(), Symbol.O, 4, new Random()));
    }

    @Test
    void levelOneChoosesAmongTopThree() {
        Board b = quietBoard();
        List<int[]> picks = new ArrayList<>();
        for (int i = 0; i < 3; i++) picks.add(engine.moveForLevel(b, Symbol.O, 1, pick(i)));

        long s0 = depthOneScore(b, picks.get(0), Symbol.O);
        long s1 = depthOneScore(b, picks.get(1), Symbol.O);
        long s2 = depthOneScore(b, picks.get(2), Symbol.O);
        assertTrue(s0 >= s1 && s1 >= s2, "điểm không tăng: " + s0 + " " + s1 + " " + s2);
        for (int i = 0; i < 3; i++)
            for (int j = i + 1; j < 3; j++)
                assertFalse(picks.get(i)[0] == picks.get(j)[0] && picks.get(i)[1] == picks.get(j)[1], "ba nước phải khác nhau");

        for (int[] m : MoveGenerator.candidates(b)) {
            boolean inTop = picks.stream().anyMatch(p -> p[0] == m[0] && p[1] == m[1]);
            if (!inTop) assertTrue(depthOneScore(b, m, Symbol.O) <= s2, "ô " + m[0] + "," + m[1] + " ngoài top 3 nhưng điểm cao hơn");
        }
    }

    @Test
    void levelOneFirstChoiceIsDepthOneBest() {
        Board b = quietBoard();
        int[] first = engine.moveForLevel(b, Symbol.O, 1, pick(0));
        long best = Long.MIN_VALUE;
        for (int[] m : MoveGenerator.candidates(b)) best = Math.max(best, depthOneScore(b, m, Symbol.O));
        assertEquals(best, depthOneScore(b, first, Symbol.O));
    }

    @Test
    void levelOneAlwaysTakesImmediateWin() {
        Board b = new Board();
        b.place(7, 3, Symbol.X);
        AIEngineTest.row(b, 7, 4, 4, Symbol.O);   // O thắng ở (7,8)
        for (int i = 0; i < 3; i++) assertArrayEquals(new int[] { 7, 8 }, engine.moveForLevel(b, Symbol.O, 1, pick(i)));
    }

    @Test
    void levelOneAlwaysBlocksImmediateLoss() {
        Board b = new Board();
        b.place(7, 3, Symbol.O);
        AIEngineTest.row(b, 7, 4, 4, Symbol.X);   // X thắng ở (7,8)
        b.place(9, 9, Symbol.O);
        for (int i = 0; i < 3; i++) assertArrayEquals(new int[] { 7, 8 }, engine.moveForLevel(b, Symbol.O, 1, pick(i)));
    }

    @Test
    void levelOneWithRealRandomPlaysLegalMoves() {
        Random rnd = new Random(42);
        Board b = quietBoard();
        for (int i = 0; i < 50; i++) {
            int[] m = engine.moveForLevel(b, Symbol.O, 1, rnd);
            assertTrue(b.isEmpty(m[0], m[1]));
        }
    }

    @Test
    void levelTwoEqualsBestMoveAtDepthTwo() {
        Board b = quietBoard();
        assertArrayEquals(engine.bestMove(b.copy(), Symbol.O, 2), engine.moveForLevel(b, Symbol.O, 2, pick(2)));
    }

    @Test
    void levelThreeEqualsBestMoveAtDepthFour() {
        Board b = quietBoard();
        assertArrayEquals(engine.bestMove(b.copy(), Symbol.O, 4), engine.moveForLevel(b, Symbol.O, 3, pick(2)));
    }

    @Test
    void boardIsUnchanged() {
        for (int level = 1; level <= 3; level++) {
            Board b = quietBoard();
            Board before = b.copy();
            engine.moveForLevel(b, Symbol.O, level, new Random(1));
            for (int r = 0; r < Board.SIZE; r++)
                for (int c = 0; c < Board.SIZE; c++) assertEquals(before.get(r, c), b.get(r, c), "mức " + level);
        }
    }

    @Test
    void emptyBoardPlaysCenterAtEveryLevel() {
        for (int level = 1; level <= 3; level++)
            assertArrayEquals(new int[] { 7, 7 }, engine.moveForLevel(new Board(), Symbol.X, level, new Random(1)), "mức " + level);
    }
}
