package caro.client.model;

import caro.common.model.EndReason;
import caro.common.model.Symbol;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class GameModelTest {
    @Test
    void startsWithX() {
        assertEquals(Symbol.X, new GameModel().currentTurn.get());
    }

    @Test
    void startSetsSymbolsAndOpponent() {
        GameModel m = new GameModel();
        m.start(Symbol.O, "Bình", Symbol.X);
        assertEquals(Symbol.O, m.mySymbol.get());
        assertEquals("Bình", m.opponentName.get());
        assertEquals(Symbol.X, m.currentTurn.get());
        assertFalse(m.isMyTurn());
    }

    @Test
    void applyMovePlacesPieceAndSwitchesTurn() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        int before = m.boardVersionProperty().get();

        m.applyMove(Symbol.X, 7, 7, Symbol.O);

        assertEquals(Symbol.X, m.board.get(7, 7));
        assertEquals(Symbol.O, m.currentTurn.get());
        assertEquals(new GameModel.Cell(7, 7), m.lastMove.get());
        assertEquals(before + 1, m.boardVersionProperty().get());
        assertFalse(m.isMyTurn());
    }

    @Test
    void applyMoveClearsError() {
        GameModel m = new GameModel();
        m.errorMessage.set("Chưa tới lượt");
        m.applyMove(Symbol.X, 0, 0, Symbol.O);
        assertEquals("", m.errorMessage.get());
    }

    @Test
    void startClearsPreviousGame() {
        GameModel m = new GameModel();
        m.applyMove(Symbol.X, 3, 4, Symbol.O);
        m.errorMessage.set("lỗi");

        m.start(Symbol.X, "BOT", Symbol.X);

        assertEquals(Symbol.EMPTY, m.board.get(3, 4));
        assertNull(m.lastMove.get());
        assertEquals("", m.errorMessage.get());
        assertTrue(m.isMyTurn());
    }

    @Test
    void applyMoveRejectsOutOfBoardOrEmptySymbol() {
        GameModel m = new GameModel();
        assertThrows(IllegalArgumentException.class, () -> m.applyMove(Symbol.X, 15, 0, Symbol.O));
        assertThrows(IllegalArgumentException.class, () -> m.applyMove(Symbol.EMPTY, 0, 0, Symbol.O));
        assertNull(m.lastMove.get());
    }

    @Test
    void finishSetsOutcomeAndEndsTurns() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        m.errorMessage.set("lỗi cũ");
        List<GameModel.Cell> line = List.of(new GameModel.Cell(7, 3), new GameModel.Cell(7, 4),
                new GameModel.Cell(7, 5), new GameModel.Cell(7, 6), new GameModel.Cell(7, 7));

        m.finish(Symbol.X, EndReason.FIVE, line);

        assertTrue(m.isOver());
        assertFalse(m.isMyTurn());
        assertEquals(line, m.outcome.get().winLine());
        assertEquals(GameModel.Result.WIN, m.outcome.get().resultFor(Symbol.X));
        assertEquals(GameModel.Result.LOSE, m.outcome.get().resultFor(Symbol.O));
        assertEquals("", m.errorMessage.get());
    }

    @Test
    void drawOutcome() {
        GameModel m = new GameModel();
        m.finish(null, EndReason.FULL, List.of());
        assertTrue(m.outcome.get().isDraw());
        assertEquals(GameModel.Result.DRAW, m.outcome.get().resultFor(Symbol.O));
    }

    @Test
    void startClearsOutcome() {
        GameModel m = new GameModel();
        m.finish(Symbol.O, EndReason.SURRENDER, null);
        m.start(Symbol.O, "Bình", Symbol.X);
        assertFalse(m.isOver());
        assertNull(m.outcome.get());
    }

    @Test
    void finishRejectsBadInput() {
        GameModel m = new GameModel();
        assertThrows(IllegalArgumentException.class, () -> m.finish(Symbol.X, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> m.finish(Symbol.EMPTY, EndReason.FIVE, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> m.finish(Symbol.X, EndReason.FIVE, List.of(new GameModel.Cell(15, 0))));
        assertFalse(m.isOver());
    }

    @Test
    void startAfterGameOverResetsForRematchWithSwappedSide() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.finish(Symbol.X, EndReason.SURRENDER, List.of());
        assertTrue(m.isOver());

        m.start(Symbol.O, "Bình", Symbol.X);   // GAME_START thứ hai: đổi bên

        assertFalse(m.isOver());
        assertNull(m.outcome.get());
        assertNull(m.lastMove.get());
        assertEquals(Symbol.EMPTY, m.board.get(7, 7));
        assertEquals(Symbol.O, m.mySymbol.get());
        assertEquals(Symbol.X, m.currentTurn.get());
        assertFalse(m.isMyTurn());
        assertEquals(0, m.getTotalMoves());
        assertEquals(0, m.getReplayStep());
    }

    @Test
    void replayStepsRebuildBoardAndClampBounds() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applyMove(Symbol.O, 7, 8, Symbol.X);
        m.applyMove(Symbol.X, 8, 7, Symbol.O);
        m.finish(Symbol.X, EndReason.SURRENDER, List.of());

        assertEquals(3, m.getTotalMoves());
        assertEquals(3, m.getReplayStep());
        assertTrue(m.isViewingFinalStep());

        m.showStep(1);
        assertEquals(1, m.getReplayStep());
        assertFalse(m.isViewingFinalStep());
        assertEquals(Symbol.X, m.board.get(7, 7));
        assertEquals(Symbol.EMPTY, m.board.get(7, 8));
        assertEquals(new GameModel.Cell(7, 7), m.lastMove.get());

        m.showStep(-5);   // clamp về 0
        assertEquals(0, m.getReplayStep());
        assertEquals(Symbol.EMPTY, m.board.get(7, 7));
        assertNull(m.lastMove.get());

        m.showStep(99);   // clamp về 3
        assertEquals(3, m.getReplayStep());
        assertTrue(m.isViewingFinalStep());
        assertEquals(Symbol.X, m.board.get(8, 7));
        assertEquals(new GameModel.Cell(8, 7), m.lastMove.get());
    }

    @Test
    void skipChangesTurnNotBoardAndIsAReplayStep() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "B", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applySkip(Symbol.O, Symbol.X);
        m.applyMove(Symbol.X, 7, 8, Symbol.O);

        assertEquals(Symbol.O, m.currentTurn.get());
        assertEquals(3, m.getTotalMoves());     // 2 nước + 1 lượt bỏ qua = 3 bước tua
        assertEquals(2, m.getPlayedMoves());    // chỉ nước đánh thật
        m.showStep(2);                          // sau lượt bỏ qua: bàn cờ như bước 1
        assertEquals(Symbol.X, m.board.get(7, 7));
        assertEquals(Symbol.EMPTY, m.board.get(7, 8));
        assertEquals(7, m.lastMove.get().row());
        m.showStep(3);
        assertEquals(Symbol.X, m.board.get(7, 8));
    }

    @Test
    void skipRejectsEmptySymbolAndStartResetsPlayedMoves() {
        GameModel m = new GameModel();
        assertThrows(IllegalArgumentException.class, () -> m.applySkip(Symbol.EMPTY, Symbol.X));
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.start(Symbol.X, "", Symbol.X);
        assertEquals(0, m.getPlayedMoves());
    }

    @Test
    void undoRemovesLastStepsAndRebuildsBoard() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applyMove(Symbol.O, 7, 8, Symbol.X);
        m.applyMove(Symbol.X, 8, 8, Symbol.O);
        m.applyMove(Symbol.O, 8, 9, Symbol.X);

        m.applyUndo(2, Symbol.X);

        assertEquals(2, m.getTotalMoves());
        assertEquals(2, m.getPlayedMoves());
        assertEquals(2, m.getReplayStep());
        assertEquals(Symbol.X, m.board.get(7, 7));
        assertEquals(Symbol.O, m.board.get(7, 8));
        assertEquals(Symbol.EMPTY, m.board.get(8, 8));
        assertEquals(Symbol.EMPTY, m.board.get(8, 9));
        assertEquals(new GameModel.Cell(7, 8), m.lastMove.get());
        assertEquals(Symbol.X, m.currentTurn.get());
        assertNull(m.outcome.get());
    }

    @Test
    void undoCountsSkipsAsStepsButNotAsPlayedMoves() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applySkip(Symbol.O, Symbol.X);
        assertEquals(2, m.stepsSinceLastMove());
        assertEquals(Symbol.X, m.lastMover());

        m.applyUndo(2, Symbol.X);
        assertEquals(0, m.getTotalMoves());
        assertEquals(0, m.getPlayedMoves());
        assertEquals(Symbol.EMPTY, m.board.get(7, 7));
        assertNull(m.lastMove.get());
        assertEquals(0, m.stepsSinceLastMove());
        assertNull(m.lastMover());
    }

    @Test
    void undoReopensFinishedGame() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "BOT", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applyMove(Symbol.O, 7, 8, Symbol.X);
        m.finish(Symbol.O, EndReason.FIVE, List.of(new GameModel.Cell(7, 8)));
        assertTrue(m.isOver());

        m.applyUndo(2, Symbol.X);
        assertFalse(m.isOver());
        assertTrue(m.isMyTurn());
    }

    @Test
    void undoMoreThanHistoryClearsEverythingAndRejectsBadArguments() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.applyUndo(5, Symbol.X);
        assertEquals(0, m.getTotalMoves());
        assertThrows(IllegalArgumentException.class, () -> m.applyUndo(-1, Symbol.X));
        assertThrows(IllegalArgumentException.class, () -> m.applyUndo(1, Symbol.EMPTY));
        assertThrows(IllegalArgumentException.class, () -> m.applyUndo(1, null));
    }

    @Test
    void hasMoveByIgnoresSkips() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "", Symbol.X);
        m.applySkip(Symbol.X, Symbol.O);
        assertFalse(m.hasMoveBy(Symbol.X));
        m.applyMove(Symbol.O, 7, 7, Symbol.X);
        assertTrue(m.hasMoveBy(Symbol.O));
        assertFalse(m.hasMoveBy(Symbol.X));
    }
}
