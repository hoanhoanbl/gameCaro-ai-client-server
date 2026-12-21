package caro.client.model;

import caro.common.model.Board;
import caro.common.model.EndReason;
import caro.common.model.Symbol;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LocalGameTest {
    private final GameModel model = new GameModel();
    private final LocalGame game = new LocalGame(model);

    /** Đánh lần lượt các ô {r, c}, mỗi nước phải được chấp nhận. */
    private void play(int[]... moves) {
        for (int[] m : moves) assertTrue(game.tryMove(m[0], m[1]), "nước (" + m[0] + "," + m[1] + ") bị từ chối");
    }

    @Test
    void xStartsAndTurnsAlternate() {
        assertEquals(Symbol.X, model.currentTurn.get());
        play(new int[] {7, 7}, new int[] {7, 8});
        assertEquals(Symbol.X, model.board.get(7, 7));
        assertEquals(Symbol.O, model.board.get(7, 8));
        assertEquals(Symbol.X, model.currentTurn.get());
        assertEquals(2, model.getTotalMoves());
        assertEquals(new GameModel.Cell(7, 8), model.lastMove.get());
    }

    @Test
    void mySymbolFollowsSideToMove() {
        assertEquals(Symbol.X, model.mySymbol.get());
        assertTrue(model.isMyTurn());
        play(new int[] {0, 0});
        assertEquals(Symbol.O, model.mySymbol.get());
        assertTrue(model.isMyTurn());
    }

    @Test
    void occupiedCellRejectedThenErrorClearedByValidMove() {
        play(new int[] {7, 7});
        assertFalse(game.tryMove(7, 7));
        assertEquals(Symbol.X, model.board.get(7, 7));
        assertEquals(Symbol.O, model.currentTurn.get());
        assertEquals(1, model.getTotalMoves());
        assertFalse(model.errorMessage.get().isEmpty());

        play(new int[] {7, 8});
        assertEquals("", model.errorMessage.get());
    }

    @Test
    void outsideCellRejected() {
        assertFalse(game.tryMove(-1, 0));
        assertFalse(game.tryMove(0, Board.SIZE));
        assertEquals(0, model.getTotalMoves());
        assertEquals(Symbol.X, model.currentTurn.get());
    }

    @Test
    void horizontalFiveWins() {
        // X: hàng 7 cột 3..7; O: hàng 0.
        for (int i = 0; i < 4; i++) play(new int[] {7, 3 + i}, new int[] {0, i});
        play(new int[] {7, 7});

        GameModel.Outcome o = model.outcome.get();
        assertEquals(Symbol.X, o.winner());
        assertEquals(EndReason.FIVE, o.reason());
        assertEquals(List.of(new GameModel.Cell(7, 3), new GameModel.Cell(7, 4), new GameModel.Cell(7, 5),
                new GameModel.Cell(7, 6), new GameModel.Cell(7, 7)), o.winLine());
        assertFalse(model.isMyTurn());
    }

    @Test
    void verticalFiveWinsForO() {
        play(new int[] {0, 0});   // X đi trước, O thắng theo cột 5
        for (int i = 0; i < 4; i++) play(new int[] {2 + i, 5}, new int[] {0, 2 + i});
        play(new int[] {6, 5});
        assertEquals(Symbol.O, model.outcome.get().winner());
        assertEquals(5, model.outcome.get().winLine().size());
    }

    @Test
    void diagonalFiveWins() {
        for (int i = 0; i < 4; i++) play(new int[] {i, i}, new int[] {14, i});
        play(new int[] {4, 4});
        assertEquals(Symbol.X, model.outcome.get().winner());
        assertEquals(new GameModel.Cell(0, 0), model.outcome.get().winLine().get(0));
    }

    @Test
    void antiDiagonalFiveWins() {
        for (int i = 0; i < 4; i++) play(new int[] {i, 10 - i}, new int[] {14, i});
        play(new int[] {4, 6});
        assertEquals(Symbol.X, model.outcome.get().winner());
        assertEquals(5, model.outcome.get().winLine().size());
    }

    @Test
    void sixInARowLineHasAllSixCells() {
        // X: 7,0 7,1 7,2 _ 7,4 7,5 rồi lấp 7,3 → 6 quân.
        int[] xs = {0, 1, 2, 4, 5};
        for (int i = 0; i < xs.length; i++) play(new int[] {7, xs[i]}, new int[] {0, i * 2});
        play(new int[] {7, 3});
        assertEquals(Symbol.X, model.outcome.get().winner());
        assertEquals(6, model.outcome.get().winLine().size());
    }

    @Test
    void fullBoardWithoutFiveIsDraw() {
        // Mẫu (c/2 + r) chẵn → X: mọi hướng tối đa 2 quân liên tiếp; 113 X và 112 O.
        List<int[]> xs = new ArrayList<>();
        List<int[]> os = new ArrayList<>();
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                ((c / 2 + r) % 2 == 0 ? xs : os).add(new int[] {r, c});
            }
        }
        assertEquals(xs.size(), os.size() + 1);
        for (int i = 0; i < os.size(); i++) play(xs.get(i), os.get(i));
        assertNull(model.outcome.get());
        play(xs.get(xs.size() - 1));

        GameModel.Outcome o = model.outcome.get();
        assertTrue(o.isDraw());
        assertEquals(EndReason.FULL, o.reason());
        assertTrue(o.winLine().isEmpty());
    }

    @Test
    void noMoveAfterGameOver() {
        for (int i = 0; i < 4; i++) play(new int[] {7, i}, new int[] {0, i});
        play(new int[] {7, 4});
        assertTrue(model.isOver());

        assertFalse(game.tryMove(10, 10));
        assertEquals(Symbol.EMPTY, model.board.get(10, 10));
        assertEquals(9, model.getTotalMoves());
    }

    @Test
    void swapFirstPlayerStartsWithO() {
        play(new int[] {7, 7});
        game.swapFirstPlayer();
        assertEquals(Symbol.O, game.firstPlayer());
        assertEquals(Symbol.O, model.currentTurn.get());
        assertEquals(Symbol.O, model.mySymbol.get());
        assertEquals(0, model.getTotalMoves());
        assertEquals(Symbol.EMPTY, model.board.get(7, 7));

        play(new int[] {7, 7});
        assertEquals(Symbol.O, model.board.get(7, 7));

        game.swapFirstPlayer();
        assertEquals(Symbol.X, model.currentTurn.get());
    }

    @Test
    void newGameKeepsFirstPlayerAndClearsOutcome() {
        game.swapFirstPlayer();
        for (int i = 0; i < 4; i++) play(new int[] {7, i}, new int[] {0, i});
        play(new int[] {7, 4});
        assertTrue(model.isOver());

        game.newGame();
        assertNull(model.outcome.get());
        assertEquals(Symbol.O, model.currentTurn.get());
        assertEquals(0, model.getTotalMoves());
    }

    @Test
    void inProgressOnlyWithMovesAndNotOver() {
        assertFalse(game.isInProgress());
        play(new int[] {7, 7});
        assertTrue(game.isInProgress());
        for (int i = 0; i < 4; i++) play(new int[] {0, i}, new int[] {10, 2 * i});
        play(new int[] {0, 4});
        assertTrue(model.isOver());
        assertFalse(game.isInProgress());
    }

    @Test
    void agreeDrawEndsGameAsAgreedDraw() {
        play(new int[] {7, 7}, new int[] {7, 8});
        assertTrue(game.agreeDraw());
        assertTrue(model.isOver());
        assertNull(model.outcome.get().winner());
        assertTrue(model.outcome.get().isDraw());
        assertEquals(EndReason.AGREED, model.outcome.get().reason());
        assertFalse(game.tryMove(0, 0), "ván đã hòa thì không đánh tiếp được");
    }

    @Test
    void agreeDrawWorksBeforeAnyMove() {
        assertTrue(game.agreeDraw());
        assertEquals(EndReason.AGREED, model.outcome.get().reason());
    }

    @Test
    void agreeDrawAfterGameOverKeepsTheResult() {
        for (int i = 0; i < 4; i++) play(new int[] {0, i}, new int[] {10, 2 * i});
        play(new int[] {0, 4});
        assertEquals(Symbol.X, model.outcome.get().winner());

        assertFalse(game.agreeDraw());
        assertEquals(Symbol.X, model.outcome.get().winner());
        assertEquals(EndReason.FIVE, model.outcome.get().reason());
    }

    @Test
    void newGameAfterAgreedDrawStartsFresh() {
        play(new int[] {7, 7});
        game.agreeDraw();
        game.newGame();
        assertFalse(model.isOver());
        assertEquals(0, model.getTotalMoves());
        assertTrue(game.tryMove(7, 7));
    }

    @Test
    void skipTurnPassesTurnWithoutMove() {
        assertTrue(game.skipTurn());
        assertEquals(Symbol.O, model.currentTurn.get());
        assertEquals(0, model.getPlayedMoves());
        assertEquals(1, model.getTotalMoves());
        assertEquals(1, game.consecutiveSkips(Symbol.X));
    }

    @Test
    void threeConsecutiveSkipsLoseByTimeout() {
        game.skipTurn();   // X (1)
        game.skipTurn();   // O (1)
        game.skipTurn();   // X (2)
        game.skipTurn();   // O (2)
        assertFalse(model.isOver());
        game.skipTurn();   // X (3) → thua
        assertTrue(model.isOver());
        assertEquals(Symbol.O, model.outcome.get().winner());
        assertEquals(EndReason.TIMEOUT, model.outcome.get().reason());
        assertFalse(game.skipTurn());
    }

    @Test
    void moveResetsOnlyOwnSkipCounter() {
        game.skipTurn();   // X (1)
        game.skipTurn();   // O (1)
        game.skipTurn();   // X (2)
        play(new int[] {7, 7});   // O đánh: bộ đếm O về 0; X vẫn 2
        assertEquals(0, game.consecutiveSkips(Symbol.O));
        assertEquals(2, game.consecutiveSkips(Symbol.X));
        play(new int[] {7, 8});   // X đánh: về 0
        assertEquals(0, game.consecutiveSkips(Symbol.X));
    }

    @Test
    void newGameResetsSkipCounters() {
        game.skipTurn();
        game.newGame();
        assertEquals(0, game.consecutiveSkips(Symbol.X));
    }

    @Test
    void skipMessageWarnsBeforeLastSkip() {
        assertFalse(LocalGame.skipMessage("X", 1).contains("thua"));
        assertTrue(LocalGame.skipMessage("X", 2).contains("thua"));
    }

    @Test
    void undoTakesBackLastMoveOnceAndGivesTurnBack() {
        play(new int[] {7, 7}, new int[] {7, 8});
        assertTrue(game.canUndo());

        assertTrue(game.undo());
        assertEquals(Symbol.EMPTY, model.board.get(7, 8));
        assertEquals(Symbol.X, model.board.get(7, 7));
        assertEquals(Symbol.O, model.currentTurn.get());
        assertEquals(Symbol.O, model.mySymbol.get());
        assertEquals(1, model.getPlayedMoves());

        assertFalse(game.canUndo());
        assertFalse(game.undo());                       // mỗi ván một lần
        assertEquals(1, model.getPlayedMoves());
        play(new int[] {7, 8});                         // đánh lại ô cũ được
    }

    @Test
    void undoNeedsAMoveAndNotAfterGameEnds() {
        assertFalse(game.canUndo());
        assertFalse(game.undo());

        play(new int[] {7, 3}, new int[] {0, 0}, new int[] {7, 4}, new int[] {0, 2},
                new int[] {7, 5}, new int[] {0, 4}, new int[] {7, 6}, new int[] {0, 6}, new int[] {7, 7});
        assertTrue(model.isOver());
        assertFalse(game.undo());
        assertEquals(Symbol.X, model.outcome.get().winner());
    }

    @Test
    void undoAlsoRemovesSkipsAfterTheLastMoveAndResetsSkipCounters() {
        play(new int[] {7, 7});
        game.skipTurn();                                // O bỏ lượt
        assertEquals(1, game.consecutiveSkips(Symbol.O));

        assertTrue(game.undo());
        assertEquals(0, model.getTotalMoves());
        assertEquals(Symbol.X, model.currentTurn.get());
        assertEquals(0, game.consecutiveSkips(Symbol.O));
    }

    @Test
    void newGameRestoresUndo() {
        play(new int[] {7, 7});
        assertTrue(game.undo());
        game.newGame();
        play(new int[] {7, 7});
        assertTrue(game.canUndo());
    }
}
