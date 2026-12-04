package caro.server.model.game;

import caro.common.model.Board;
import caro.common.model.GameResult;
import caro.common.model.Symbol;
import caro.server.model.dao.MatchRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** REMATCH (FE-14): cả hai đồng ý mới chơi lại, đổi bên, reset ván. */
class GameSessionRematchTest {
    private FakePlayer an;
    private FakePlayer binh;
    private GameSession session;
    private final List<String> recorded = new ArrayList<>();

    @BeforeEach
    void setUp() {
        an = new FakePlayer("An");
        binh = new FakePlayer("Bình");
        MatchRecorder rec = new MatchRecorder() {
            @Override public void record(String x, String o, boolean vsBot, int level, GameResult r, int moves,
                                         Instant s, Instant e) { recorded.add(x + "-" + o + ":" + moves); }
        };
        session = new GameSession("R1", an, binh, null, rec);
        session.start();
        session.handleMove(an, 7, 7);
        session.handleSurrender(binh);          // An (X) thắng
        an.clear();
        binh.clear();
    }

    @Test
    void firstRequestOnlyNotifiesOpponent() {
        session.handleRematch(an);
        assertEquals(List.of("REMATCH_REQUESTED|An"), binh.lines());
        assertTrue(an.lines().isEmpty());
        assertTrue(session.isFinished());
    }

    @Test
    void repeatedRequestIsIgnored() {
        session.handleRematch(an);
        session.handleRematch(an);
        assertEquals(1, binh.lines().size());
    }

    @Test
    void bothAgreeStartsNewGameWithSwappedSides() {
        session.handleRematch(an);
        binh.clear();
        session.handleRematch(binh);

        assertEquals(List.of("GAME_START|R1|X|An|X"), binh.lines());   // Bình giờ cầm X
        assertEquals(List.of("GAME_START|R1|O|Bình|X"), an.lines());    // An giờ cầm O
        assertFalse(session.isFinished());
        assertEquals(Symbol.X, session.currentTurn());
        assertEquals(0, session.moveCount());
        assertSame(binh, session.getPlayerX());
        assertSame(an, session.getPlayerO());
        assertEquals(Symbol.EMPTY, session.boardSnapshot().get(7, 7));
        assertNull(session.result());
    }

    @Test
    void newGameIsPlayableWithNewSides() {
        session.handleRematch(an);
        session.handleRematch(binh);
        an.clear();
        binh.clear();

        session.handleMove(an, 7, 7);                      // An giờ cầm O, chưa tới lượt
        assertTrue(an.lastLine().startsWith("ERROR|NOT_YOUR_TURN|"));
        session.handleMove(binh, 7, 7);
        assertEquals("MOVED|X|7|7|O", an.lastLine());
        assertEquals("MOVED|X|7|7|O", binh.lastLine());
    }

    @Test
    void secondGameIsRecordedSeparately() {
        session.handleRematch(an);
        session.handleRematch(binh);
        session.handleSurrender(binh);                     // Bình (X) đầu hàng → An (O) thắng
        assertEquals(List.of("An-Bình:1", "Bình-An:0"), recorded);
    }

    @Test
    void requestsDoNotCarryOverToNextGame() {
        session.handleRematch(an);
        session.handleRematch(binh);
        session.handleSurrender(an);                       // ván hai kết thúc
        an.clear();
        binh.clear();
        session.handleRematch(binh);                       // chỉ một bên bấm: chưa bắt đầu
        assertTrue(session.isFinished());
        assertEquals(List.of("REMATCH_REQUESTED|Bình"), an.lines());
    }

    @Test
    void rematchBeforeGameEndsIsRejected() {
        session.handleRematch(an);
        session.handleRematch(binh);                       // ván hai đang diễn ra
        an.clear();
        session.handleRematch(an);
        assertTrue(an.lastLine().startsWith("ERROR|IN_GAME|"));
        assertFalse(session.isFinished());
    }

    @Test
    void strangerGetsNoGame() {
        FakePlayer la = new FakePlayer("Lạ");
        session.handleRematch(la);
        assertTrue(la.lastLine().startsWith("ERROR|NO_GAME|"));
    }

    @Test
    void botAgreesImmediately() {
        FakePlayer human = new FakePlayer("An");
        FakePlayer bot = new FakePlayer("BOT", true, false);
        GameSession s = new GameSession("B1", human, bot, null, null);
        s.start();
        s.handleSurrender(human);
        human.clear();
        bot.clear();

        s.handleRematch(human);

        assertEquals(List.of("GAME_START|B1|O|BOT|X"), human.lines());
        assertEquals(List.of("GAME_START|B1|X|An|X"), bot.lines());
        assertSame(bot, s.getPlayerX());
        assertFalse(s.isFinished());
    }

    @Test
    void boardIsFreshObject() {
        Board before = session.boardSnapshot();
        session.handleRematch(an);
        session.handleRematch(binh);
        assertEquals(Symbol.X, before.get(7, 7));          // bản chụp cũ không bị xóa theo
        assertEquals(Symbol.EMPTY, session.boardSnapshot().get(7, 7));
    }
}
