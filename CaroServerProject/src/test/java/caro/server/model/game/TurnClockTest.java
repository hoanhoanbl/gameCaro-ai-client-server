package caro.server.model.game;

import caro.common.model.GameResult;
import caro.server.model.dao.MatchRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Đồng hồ mỗi lượt: hết giờ bỏ lượt, thua khi bỏ lượt liên tiếp 3 lần, dừng khi ván kết thúc. */
class TurnClockTest {
    /** Đồng hồ giả: thời gian chỉ trôi khi gọi {@link #advance}. */
    static class ManualClock implements TurnClock {
        private long now;
        private final List<long[]> due = new ArrayList<>();       // {mốc, id}
        private final List<Runnable> tasks = new ArrayList<>();
        private final List<Boolean> cancelled = new ArrayList<>();

        @Override public long nowMillis() { return now; }

        @Override public Runnable schedule(Runnable task, long delayMillis) {
            int id = tasks.size();
            tasks.add(task);
            cancelled.add(false);
            due.add(new long[]{now + delayMillis, id});
            return () -> cancelled.set(id, true);
        }

        void advance(long ms) {
            long target = now + ms;
            while (true) {
                long[] next = null;
                for (long[] d : due) {
                    if (!cancelled.get((int) d[1]) && d[0] <= target && (next == null || d[0] < next[0])) next = d;
                }
                if (next == null) break;
                now = next[0];
                cancelled.set((int) next[1], true);   // chỉ chạy một lần
                tasks.get((int) next[1]).run();
            }
            now = target;
        }
    }

    private ManualClock clock;
    private FakePlayer an;
    private FakePlayer binh;
    private FakePlayer khan;
    private GameSession session;
    private final List<String> recorded = new ArrayList<>();

    @BeforeEach
    void setUp() {
        clock = new ManualClock();
        an = new FakePlayer("An");
        binh = new FakePlayer("Bình");
        khan = new FakePlayer("Khán");
        MatchRecorder rec = new MatchRecorder() {
            @Override public void record(String x, String o, boolean vsBot, int level, GameResult r, int moves,
                                         Instant s, Instant e) { recorded.add(r.reason() + ":" + r.winner() + ":" + moves); }
        };
        session = new GameSession("R1", an, binh, null, rec, clock, 30);
        session.start();
    }

    @Test
    void startSendsFullTimerToBoth() {
        assertEquals(List.of("GAME_START|R1|X|Bình|X", "TURN_TIMER|X|30"), an.lines());
        assertEquals("TURN_TIMER|X|30", binh.lastLine());
    }

    @Test
    void validMoveRestartsClockForNextPlayer() {
        clock.advance(20_000);
        an.clear();
        session.handleMove(an, 7, 7);
        assertEquals(List.of("MOVED|X|7|7|O", "TURN_TIMER|O|30"), an.lines());
        clock.advance(29_000);
        assertEquals(0, count(an, "TURN_SKIPPED"));
    }

    @Test
    void invalidMoveDoesNotResetClock() {
        session.handleMove(an, 7, 7);
        clock.advance(10_000);
        session.handleMove(binh, 7, 7);   // ô đã có quân
        clock.advance(20_000);            // tổng 30 giây từ lúc O bắt đầu lượt
        assertEquals(1, count(binh, "TURN_SKIPPED"));
    }

    @Test
    void timeoutSkipsTurnKeepsBoardAndGivesFreshThirtySeconds() {
        an.clear();
        binh.clear();
        clock.advance(30_000);
        assertEquals(List.of("TURN_SKIPPED|X|O|1", "TURN_TIMER|O|30"), an.lines());
        assertEquals(List.of("TURN_SKIPPED|X|O|1", "TURN_TIMER|O|30"), binh.lines());
        assertEquals(caro.common.model.Symbol.O, session.currentTurn());
        assertEquals(0, session.moveCount());
        assertFalse(session.isFinished());
    }

    @Test
    void timeoutCancelsPendingDrawOffer() {
        session.handleDrawOffer(an);
        an.clear();
        binh.clear();
        clock.advance(30_000);
        assertTrue(an.lines().contains("DRAW_CANCELLED"));
        assertTrue(binh.lines().contains("DRAW_CANCELLED"));
    }

    @Test
    void threeConsecutiveSkipsLoseByTimeout() {
        clock.advance(30_000);   // X bỏ lần 1
        clock.advance(30_000);   // O bỏ lần 1
        clock.advance(30_000);   // X lần 2
        clock.advance(30_000);   // O lần 2
        assertFalse(session.isFinished());
        an.clear();
        binh.clear();
        clock.advance(30_000);   // X lần 3 → thua
        assertTrue(session.isFinished());
        assertEquals(List.of("GAME_OVER|O|TIMEOUT|"), an.lines());
        assertEquals(List.of("GAME_OVER|O|TIMEOUT|"), binh.lines());
        assertEquals(List.of("TIMEOUT:O:0"), recorded);
    }

    @Test
    void moveResetsOnlyOwnSkipCounter() {
        clock.advance(30_000);   // X bỏ (1)
        clock.advance(30_000);   // O bỏ (1)
        clock.advance(30_000);   // X bỏ (2)
        session.handleMove(binh, 7, 7);   // O đánh: bộ đếm của O về 0
        session.handleMove(an, 7, 8);     // X đánh: bộ đếm của X về 0
        binh.clear();
        clock.advance(30_000);   // O bỏ → lần 1
        clock.advance(30_000);   // X bỏ → lần 1
        assertEquals(List.of("TURN_SKIPPED|O|X|1", "TURN_TIMER|X|30", "TURN_SKIPPED|X|O|1", "TURN_TIMER|O|30"),
                binh.lines());
        assertEquals(2, session.moveCount());   // lượt bỏ không tính là nước đi
    }

    @Test
    void clockStopsWhenGameEnds() {
        session.handleSurrender(an);
        an.clear();
        binh.clear();
        clock.advance(120_000);
        assertTrue(an.lines().isEmpty());
        assertTrue(binh.lines().isEmpty());
    }

    @Test
    void clockStopsOnDisconnect() {
        session.handleDisconnect(an);
        binh.clear();
        clock.advance(120_000);
        assertTrue(binh.lines().isEmpty());
    }

    @Test
    void moveAfterTimeoutIsRejectedAsNotYourTurn() {
        clock.advance(30_000);
        an.clear();
        session.handleMove(an, 7, 7);
        assertEquals("ERROR", an.last().command());
        assertEquals("NOT_YOUR_TURN", an.last().arg(0));
    }

    @Test
    void spectatorSeesSkipInHistoryAndRemainingSeconds() {
        clock.advance(30_000);   // X bỏ lượt
        clock.advance(12_500);   // O đã dùng 12,5 giây
        session.addSpectator(khan);
        assertEquals("SPECTATE_START|R1|An|Bình|O|SKIP,X", khan.lines().get(0));
        assertEquals("TURN_TIMER|O|18", khan.lines().get(1));
    }

    @Test
    void spectatorReceivesLiveSkipAndTimer() {
        session.addSpectator(khan);
        khan.clear();
        clock.advance(30_000);
        assertEquals(List.of("TURN_SKIPPED|X|O|1", "TURN_TIMER|O|30"), khan.lines());
    }

    @Test
    void rematchResetsClockAndSkipCounters() {
        clock.advance(30_000);
        clock.advance(30_000);
        session.handleSurrender(an);
        session.handleRematch(an);
        session.handleRematch(binh);
        an.clear();
        binh.clear();
        clock.advance(30_000);   // Bình (giờ cầm X) bỏ lần 1, không phải lần 2
        assertEquals("TURN_SKIPPED|X|O|1", binh.lines().get(0));
    }

    @Test
    void sessionWithoutClockNeverSendsTimer() {
        FakePlayer a = new FakePlayer("A");
        FakePlayer b = new FakePlayer("B");
        GameSession s = new GameSession("R2", a, b, null, null);
        s.start();
        assertEquals(List.of("GAME_START|R2|X|B|X"), a.lines());
    }

    private static long count(FakePlayer p, String command) {
        return p.lines().stream().filter(l -> l.startsWith(command + "|")).count();
    }
}
