package caro.client.controller;

import caro.client.app.Screen;
import caro.client.model.GameModel.Cell;
import caro.client.model.GameInfo;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
