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

/** Đi lại: thu hồi, một lần mỗi ván, xin phép ở ván LAN, đi lại ngay khi đấu máy, hoãn ghi lịch sử khi thua máy. */
class UndoTest {
    private final List<String> recorded = new ArrayList<>();
    private final MatchRecorder rec = new MatchRecorder() {
        @Override public synchronized void record(String x, String o, boolean vsBot, int level, GameResult r,
                                                  int moves, Instant s, Instant e) {
            recorded.add(x + "-" + o + ":" + r.winner() + ":" + r.reason() + ":" + moves);
        }
    };

    private TurnClockTest.ManualClock clock;
    private FakePlayer an;       // X
    private FakePlayer binh;     // O (người) hoặc bot ở các test đấu máy
    private GameSession session;

    @BeforeEach
    void setUp() {
        clock = new TurnClockTest.ManualClock();
        recorded.clear();
    }

    private void pvp() {
        an = new FakePlayer("An");
        binh = new FakePlayer("Bình");
        session = new GameSession("R1", an, binh, null, rec, clock, 30);
        session.start();
        an.clear();
        binh.clear();
    }

    private void vsBot() {
        an = new FakePlayer("An");
        binh = new FakePlayer("BOT", true, false);
        session = new GameSession("B1", an, binh, null, rec, clock, 30);
        session.start();
        an.clear();
        binh.clear();
    }

    /** X ở hàng 0 (không thành 5), O ở hàng 7 cột 3..7 → O thắng ở nước thứ 10. */
    private void botWinsByFive() {
        int[] xCols = {0, 2, 4, 6};
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 0, xCols[i]);
            session.handleMove(binh, 7, 3 + i);
        }
        session.handleMove(an, 0, 8);
        session.handleMove(binh, 7, 7);
    }

    private static int stones(Board b) {
        int n = 0;
        for (int r = 0; r < Board.SIZE; r++) for (int c = 0; c < Board.SIZE; c++) if (!b.isEmpty(r, c)) n++;
        return n;
    }

    // ---- thu hồi ----

    @Test
    void undoesBothMovesWhenOpponentHasReplied() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleMove(binh, 7, 8);
        an.clear();
        binh.clear();

        session.handleUndoRequest(an);
        assertEquals(List.of(), an.lines());
        assertEquals(List.of("UNDO_REQUESTED|An"), binh.lines());

        session.handleUndoAccept(binh);
        assertEquals("UNDONE|X|2|X", an.lines().get(0));
        assertEquals("TURN_TIMER|X|30", an.lastLine());
        assertTrue(binh.lines().contains("UNDONE|X|2|X"));
        assertEquals(0, stones(session.boardSnapshot()));
        assertEquals(0, session.moveCount());
        assertEquals(Symbol.X, session.currentTurn());
        assertTrue(session.isUndoUsed());
        assertEquals(1, session.version());
    }

    @Test
    void undoesOnlyOwnMoveWhenOpponentHasNotReplied() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        session.handleUndoAccept(binh);

        assertTrue(an.lines().contains("UNDONE|X|1|X"));
        assertEquals(0, session.moveCount());
        assertEquals(Symbol.X, session.currentTurn());
    }

    @Test
    void undoesFromRequesterLastMoveEvenWhenOlderMovesExist() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleMove(binh, 7, 8);
        session.handleMove(an, 8, 8);
        session.handleMove(binh, 8, 9);

        session.handleUndoRequest(binh);   // O xin: về trước nước (8,9) của O
        session.handleUndoAccept(an);

        assertTrue(binh.lines().contains("UNDONE|O|1|O"));
        assertEquals(3, session.moveCount());
        assertEquals(Symbol.O, session.currentTurn());
        assertTrue(session.boardSnapshot().isEmpty(8, 9));
        assertFalse(session.boardSnapshot().isEmpty(8, 8));
    }

    @Test
    void skippedTurnInsideRangeIsUndoneToo() {
        pvp();
        session.handleMove(an, 7, 7);
        clock.advance(30_000);                      // O hết giờ → bỏ lượt, tới lượt X
        assertEquals(Symbol.X, session.currentTurn());
        an.clear();

        session.handleUndoRequest(an);
        session.handleUndoAccept(binh);

        assertTrue(an.lines().contains("UNDONE|X|2|X"));
        assertEquals(0, session.moveCount());
        assertEquals(0, stones(session.boardSnapshot()));
    }

    @Test
    void undoResetsClockAndSkipCounters() {
        pvp();
        session.handleMove(an, 7, 7);
        clock.advance(30_000);   // O bỏ 1
        clock.advance(30_000);   // X bỏ 1
        clock.advance(30_000);   // O bỏ 2
        session.handleUndoRequest(an);
        session.handleUndoAccept(binh);

        clock.advance(30_000);   // X bỏ lượt lần 1 (không phải lần 3 nếu bộ đếm đã về 0)
        assertFalse(session.isFinished());
        clock.advance(30_000);   // O bỏ lượt lần 1
        clock.advance(30_000);   // X lần 2
        assertFalse(session.isFinished());
    }

    @Test
    void nothingToUndoWhenRequesterHasNoMove() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(binh);
        assertEquals("ERROR|UNDO_NOTHING|Bạn chưa đánh nước nào để đi lại", binh.lastLine());
        assertEquals(List.of(), an.lines().stream().filter(l -> l.startsWith("UNDO")).toList());
    }

    // ---- xin phép ở ván LAN ----

    @Test
    void declineKeepsGameAndRight() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        session.handleUndoDecline(binh);
        assertEquals("UNDO_DECLINED|Bình", an.lastLine());
        assertEquals(1, session.moveCount());
        assertFalse(session.isUndoUsed());

        session.handleUndoRequest(an);   // vẫn còn quyền
        session.handleUndoAccept(binh);
        assertEquals(0, session.moveCount());
    }

    @Test
    void usedOnlyOncePerGameForBothSides() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        session.handleUndoAccept(binh);
        session.handleMove(an, 7, 7);
        session.handleMove(binh, 7, 8);

        session.handleUndoRequest(binh);
        assertEquals("ERROR|UNDO_USED|Ván này đã đi lại một lần rồi", binh.lastLine());
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_USED|Ván này đã đi lại một lần rồi", an.lastLine());
    }

    @Test
    void cannotAnswerOwnOrMissingRequest() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoAccept(binh);
        assertEquals("ERROR|NO_UNDO_REQUEST|Đối thủ chưa xin đi lại", binh.lastLine());
        session.handleUndoDecline(binh);
        assertEquals("ERROR|NO_UNDO_REQUEST|Đối thủ chưa xin đi lại", binh.lastLine());

        session.handleUndoRequest(an);
        session.handleUndoAccept(an);   // tự đồng ý
        assertEquals("ERROR|NO_UNDO_REQUEST|Đối thủ chưa xin đi lại", an.lastLine());
        assertEquals(1, session.moveCount());
    }

    @Test
    void newMoveCancelsPendingRequest() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        an.clear();
        binh.clear();

        session.handleMove(binh, 7, 8);
        assertTrue(an.lines().contains("UNDO_CANCELLED"));
        assertTrue(binh.lines().contains("UNDO_CANCELLED"));

        session.handleUndoAccept(binh);
        assertEquals("ERROR|NO_UNDO_REQUEST|Đối thủ chưa xin đi lại", binh.lastLine());
        assertEquals(2, session.moveCount());
        assertFalse(session.isUndoUsed());
    }

    @Test
    void skippedTurnCancelsPendingRequest() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        an.clear();
        clock.advance(30_000);   // O hết giờ
        assertTrue(an.lines().contains("UNDO_CANCELLED"));
        assertTrue(binh.lines().contains("UNDO_CANCELLED"));
    }

    @Test
    void clockKeepsRunningWhileWaitingForAnswer() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        clock.advance(30_000);
        assertEquals(Symbol.X, session.currentTurn());   // O bị bỏ lượt dù yêu cầu đang chờ
    }

    @Test
    void oneRequestAtATimeSharedWithDraw() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        session.handleDrawOffer(binh);
        assertEquals("ERROR|DRAW_PENDING|Đang có một yêu cầu chờ trả lời", binh.lastLine());
        session.handleUndoRequest(binh);
        assertEquals("ERROR|UNDO_PENDING|Đang có một yêu cầu chờ trả lời", binh.lastLine());
        assertTrue(binh.lines().stream().noneMatch(l -> l.startsWith("DRAW_OFFERED")));

        session.handleUndoDecline(binh);
        session.handleDrawOffer(an);   // xong yêu cầu đi lại thì cầu hòa được
        assertEquals("DRAW_OFFERED|An", binh.lastLine());
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_PENDING|Đang có một yêu cầu chờ trả lời", an.lastLine());
    }

    @Test
    void notAllowedAfterGameEndedBetweenPeople() {
        pvp();
        session.handleMove(an, 7, 7);
        session.handleSurrender(binh);
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_NOT_ALLOWED|Không thể đi lại sau khi ván kết thúc", an.lastLine());
        assertTrue(session.isFinished());
    }

    @Test
    void outsiderGetsNoGame() {
        pvp();
        FakePlayer khan = new FakePlayer("Khán");
        session.handleUndoRequest(khan);
        assertEquals("ERROR|NO_GAME|Bạn không ở trong ván nào", khan.lastLine());
    }

    @Test
    void spectatorSeesUndoAndLaterJoinersSeeRemainingMoves() {
        pvp();
        FakePlayer khan = new FakePlayer("Khán");
        session.addSpectator(khan);
        session.handleMove(an, 7, 7);
        session.handleMove(binh, 7, 8);
        session.handleUndoRequest(an);
        session.handleUndoAccept(binh);
        assertTrue(khan.lines().contains("UNDONE|X|2|X"));

        FakePlayer late = new FakePlayer("Muộn");
        session.addSpectator(late);
        assertEquals("SPECTATE_START|R1|An|Bình|X|", late.lines().get(0));
    }

    // ---- đấu máy ----

    @Test
    void vsBotUndoIsImmediate() {
        vsBot();
        session.handleMove(an, 7, 7);
        session.handleMove(binh, 7, 8);
        an.clear();

        session.handleUndoRequest(an);
        assertEquals("UNDONE|X|2|X", an.lines().get(0));
        assertEquals(0, session.moveCount());
        assertEquals(Symbol.X, session.currentTurn());
    }

    @Test
    void guestVsBotCanUndoToo() {
        an = FakePlayer.guest("Khách-1");
        binh = new FakePlayer("BOT", true, false);
        session = new GameSession("B1", an, binh, null, rec, clock, 30);
        session.start();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        assertEquals(0, session.moveCount());
    }

    @Test
    void staleBotMoveIsIgnoredAfterUndo() {
        vsBot();
        session.handleMove(an, 7, 7);
        int v = session.version();            // bot bắt đầu tính ở phiên bản này
        session.handleUndoRequest(an);        // người đi lại → phiên bản tăng, tới lượt người
        session.handleMove(an, 3, 3);         // người đánh nước khác, giờ tới lượt bot
        session.handleMove(binh, 7, 8, v);    // nước cũ bot tính xong

        assertEquals(1, session.moveCount());
        assertTrue(session.boardSnapshot().isEmpty(7, 8));
        assertEquals(Symbol.O, session.currentTurn());

        session.handleMove(binh, 7, 8, session.version());   // nước tính theo phiên bản mới thì được
        assertEquals(2, session.moveCount());
    }

    @Test
    void vsBotUndoNotAllowedAfterPersonWins() {
        vsBot();
        // X thắng ở hàng 7, O đánh hàng 0 cách quãng
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 7, 3 + i);
            session.handleMove(binh, 0, i * 2);
        }
        session.handleMove(an, 7, 7);
        assertTrue(session.isFinished());
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_NOT_ALLOWED|Không thể đi lại sau khi ván kết thúc", an.lastLine());
    }

    @Test
    void vsBotUndoNotAllowedAfterSurrender() {
        vsBot();
        session.handleMove(an, 7, 7);
        session.handleSurrender(an);
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_NOT_ALLOWED|Không thể đi lại sau khi ván kết thúc", an.lastLine());
        assertEquals(List.of("An-BOT:O:SURRENDER:1"), recorded);   // đầu hàng ghi ngay
    }

    // ---- thua máy bằng 5 quân ----

    @Test
    void undoAfterLosingToBotByFiveReopensGameAndDropsResult() {
        vsBot();
        botWinsByFive();
        assertTrue(session.isFinished());
        assertEquals(List.of(), recorded);       // chưa ghi: còn quyền đi lại
        an.clear();

        session.handleUndoRequest(an);
        assertFalse(session.isFinished());
        assertEquals("UNDONE|X|2|X", an.lines().get(0));
        assertEquals("TURN_TIMER|X|30", an.lastLine());
        assertEquals(Symbol.X, session.currentTurn());
        assertEquals(8, session.moveCount());
        assertTrue(session.boardSnapshot().isEmpty(7, 7));
        assertTrue(session.boardSnapshot().isEmpty(0, 8));

        session.commitDeferred();
        assertEquals(List.of(), recorded);       // kết quả cũ đã bị hủy
    }

    @Test
    void undoAfterLossThenWinRecordsOnlyFinalResult() {
        vsBot();
        botWinsByFive();
        session.handleUndoRequest(an);
        // X đánh 5 quân dọc ở cột 0 (hàng 10..14), O đánh rải ở hàng 3
        for (int i = 0; i < 4; i++) {
            session.handleMove(an, 10 + i, 0);
            session.handleMove(binh, 3, 1 + 2 * i);
        }
        session.handleMove(an, 14, 0);
        assertTrue(session.isFinished());
        assertEquals(1, recorded.size());
        assertTrue(recorded.get(0).startsWith("An-BOT:X:FIVE:"), recorded.get(0));

        session.commitDeferred();
        assertEquals(1, recorded.size());   // không ghi lại
    }

    @Test
    void lossToBotIsCommittedOnceWhenPlayerLeaves() {
        vsBot();
        botWinsByFive();
        assertEquals(List.of(), recorded);

        session.commitDeferred();
        session.commitDeferred();
        assertEquals(List.of("An-BOT:O:FIVE:10"), recorded);
    }

    @Test
    void lossToBotIsCommittedWhenPlayerDisconnectsAfterGameOver() {
        vsBot();
        botWinsByFive();
        session.handleDisconnect(an);
        session.handleDisconnect(an);
        assertEquals(List.of("An-BOT:O:FIVE:10"), recorded);
    }

    @Test
    void lossToBotIsCommittedBeforeRematchSwapsSides() {
        vsBot();
        botWinsByFive();
        session.handleRematch(an);
        assertEquals(List.of("An-BOT:O:FIVE:10"), recorded);   // tên theo bên của ván cũ
        assertFalse(session.isFinished());
        assertFalse(session.isUndoUsed());                     // ván mới có quyền đi lại mới
    }

    @Test
    void lossToBotIsRecordedImmediatelyWhenRightAlreadyUsed() {
        vsBot();
        session.handleMove(an, 0, 14);
        session.handleUndoRequest(an);                          // dùng quyền
        assertTrue(session.isUndoUsed());
        botWinsByFive();
        assertEquals(List.of("An-BOT:O:FIVE:10"), recorded);
        session.handleUndoRequest(an);
        assertEquals("ERROR|UNDO_USED|Ván này đã đi lại một lần rồi", an.lastLine());
    }

    @Test
    void guestLossIsNeverRecordedButCanBeUndone() {
        an = FakePlayer.guest("Khách-1");
        binh = new FakePlayer("BOT", true, false);
        session = new GameSession("B1", an, binh, null, rec, clock, 30);
        session.start();
        botWinsByFive();
        session.commitDeferred();
        assertEquals(List.of(), recorded);
        session.handleUndoRequest(an);
        assertFalse(session.isFinished());
    }

    @Test
    void newGameRestoresUndoRight() {
        vsBot();
        session.handleMove(an, 7, 7);
        session.handleUndoRequest(an);
        assertTrue(session.isUndoUsed());
        session.handleSurrender(an);
        session.handleRematch(an);
        assertFalse(session.isUndoUsed());
    }
}
