package caro.client.controller;

import caro.client.app.Screen;
import caro.client.model.GameModel.Cell;
import caro.client.model.GameInfo;
import caro.client.model.GameModel;
import caro.common.model.EndReason;
import caro.common.model.Symbol;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class GameControllerTest {
    @Test
    void parseCellsReadsWinLine() {
        assertEquals(List.of(new Cell(7, 3), new Cell(8, 4), new Cell(9, 5)),
                GameController.parseCells("7,3;8,4;9,5"));
    }

    @Test
    void parseCellsEmpty() {
        assertTrue(GameController.parseCells("").isEmpty());
        assertTrue(GameController.parseCells(null).isEmpty());
    }

    @Test
    void parseCellsRejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> GameController.parseCells("7;8"));
        assertThrows(IllegalArgumentException.class, () -> GameController.parseCells("a,b"));
    }

    @Test
    void backToLoginAlwaysGoesToLogin() {
        assertEquals(Screen.LOGIN, GameController.screenAfter(Command.BACK_TO_LOGIN, true));
        assertEquals(Screen.LOGIN, GameController.screenAfter(Command.BACK_TO_LOGIN, false));
    }

    @Test
    void roomListGoesToLobbyOnlyAfterGameOver() {
        assertEquals(Screen.LOBBY, GameController.screenAfter(Command.ROOM_LIST, true));
        assertNull(GameController.screenAfter(Command.ROOM_LIST, false));
    }

    @Test
    void otherCommandsDoNotChangeScreen() {
        assertNull(GameController.screenAfter(Command.MOVED, true));
    }

    @Test
    void parseGameStartReadsSidesAndBotFlag() {
        assertEquals(new GameInfo("R1", "O", "An", "X", false),
                GameController.parseGameStart(Message.parse("GAME_START|R1|O|An|X")));
        assertEquals(new GameInfo("BOT_3", "X", "BOT", "X", true),
                GameController.parseGameStart(Message.parse("GAME_START|BOT_3|X|BOT|X")));
    }

    @Test
    void parseGameStartRejectsWrongArgumentCount() {
        assertThrows(IllegalArgumentException.class, () -> GameController.parseGameStart(Message.parse("GAME_START|R1|O")));
    }

    @Test
    void canSurrenderOnlyWhileGameRunningAndNoConfirmOpen() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        assertTrue(GameController.canSurrender(m, false));
        assertFalse(GameController.canSurrender(m, true));

        m.finish(Symbol.O, EndReason.FIVE, List.of());
        assertFalse(GameController.canSurrender(m, false));

        m.start(Symbol.O, "Bình", Symbol.X);   // ván mới sau chơi lại
        assertTrue(GameController.canSurrender(m, false));
    }

    @Test
    void canUndoWhileRunningOnlyAfterOwnMove() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "Bình", Symbol.X);
        assertFalse(GameController.canUndo(m, false, false, false));   // chưa đánh nước nào
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        assertTrue(GameController.canUndo(m, false, false, false));
        assertFalse(GameController.canUndo(m, false, true, false));    // đã dùng quyền
        assertFalse(GameController.canUndo(m, false, false, true));    // đang chờ đối thủ trả lời
    }

    @Test
    void canUndoAfterGameOnlyWhenRobotWonByFive() {
        GameModel m = new GameModel();
        m.start(Symbol.X, "BOT", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.finish(Symbol.O, EndReason.FIVE, List.of());
        assertTrue(GameController.canUndo(m, true, false, false));
        assertFalse(GameController.canUndo(m, false, false, false));   // ván LAN: không đi lại sau khi kết thúc
        assertFalse(GameController.canUndo(m, true, true, false));

        m.start(Symbol.X, "BOT", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.finish(Symbol.O, EndReason.SURRENDER, List.of());            // đầu hàng
        assertFalse(GameController.canUndo(m, true, false, false));
        m.start(Symbol.X, "BOT", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.finish(Symbol.X, EndReason.FIVE, List.of());                 // mình thắng
        assertFalse(GameController.canUndo(m, true, false, false));
        m.start(Symbol.X, "BOT", Symbol.X);
        m.applyMove(Symbol.X, 7, 7, Symbol.O);
        m.finish(null, EndReason.FULL, List.of());                     // hòa
        assertFalse(GameController.canUndo(m, true, false, false));
    }
}
