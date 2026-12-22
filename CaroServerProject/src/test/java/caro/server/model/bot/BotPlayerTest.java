package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.protocol.Message;
import caro.server.model.game.GameSession;
import caro.server.model.player.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotPlayerTest {
    static class Human implements Player {
        final String name;
        final List<String> lines = new ArrayList<>();
        Human(String name) { this.name = name; }
        @Override public String getName() { return name; }
        @Override public boolean isBot() { return false; }
        @Override public boolean isGuest() { return false; }
        @Override public synchronized void send(Message msg) { lines.add(msg.format()); }
        synchronized boolean got(String line) { return lines.contains(line); }
    }

    /** Executor chạy tay: tác vụ chỉ chạy khi test gọi {@link #runAll}. */
    private final Deque<Runnable> queue = new ArrayDeque<>();

    private void runAll() {
        while (!queue.isEmpty()) queue.poll().run();
    }

    private Human human;
    private final List<Integer> levels = new ArrayList<>();
    private final List<Symbol> symbols = new ArrayList<>();

    @BeforeEach
    void setUp() {
        human = new Human("an");
        levels.clear();
        symbols.clear();
    }

    private BotPlayer.MoveFinder fixed(int row, int col) {
        return (board, me, level) -> {
            levels.add(level);
            symbols.add(me);
            return new int[] { row, col };
        };
    }

    /** Ván người = X, bot = O, đã start và attach. */
    private GameSession startVsBot(BotPlayer bot) {
        GameSession session = new GameSession("B1", human, bot, null, null);
        session.start();
        bot.attach(session);
        return session;
    }

    @Test
    void identity() {
        BotPlayer bot = new BotPlayer(2);
        assertEquals("BOT", bot.getName());
        assertTrue(bot.isBot());
        assertEquals(false, bot.isGuest());
        assertEquals(2, bot.getLevel());
    }

    @Test
    void finderReceivesBotLevel() {
        BotPlayer bot = new BotPlayer(3, queue::add, fixed(6, 8));
        GameSession session = startVsBot(bot);
        session.handleMove(human, 7, 7);
        runAll();
        assertEquals(List.of(3), levels);
    }

    @Test
    void botDoesNotMoveBeforeItsTurn() {
        BotPlayer bot = new BotPlayer(1, queue::add, fixed(3, 3));
        GameSession session = startVsBot(bot);
        runAll();
        assertEquals(0, session.moveCount());
        assertTrue(levels.isEmpty());
    }

    @Test
    void botRepliesAfterHumanMove() {
        BotPlayer bot = new BotPlayer(2, queue::add, fixed(6, 8));
        GameSession session = startVsBot(bot);

        session.handleMove(human, 7, 7);
        runAll();

        assertEquals(2, session.moveCount());
        assertEquals(Symbol.O, session.boardSnapshot().get(6, 8));
        assertTrue(human.got("MOVED|O|6|8|X"));
        assertEquals(List.of(2), levels);
        assertEquals(List.of(Symbol.O), symbols);
        assertEquals(Symbol.X, session.currentTurn());
    }

    @Test
    void botMovesFirstWhenItHoldsX() {
        BotPlayer bot = new BotPlayer(1, queue::add, fixed(7, 7));
        GameSession session = new GameSession("B1", bot, human, null, null);
        session.start();
        bot.attach(session);

        runAll();

        assertEquals(1, session.moveCount());
        assertEquals(Symbol.X, session.boardSnapshot().get(7, 7));
        assertEquals(List.of(Symbol.X), symbols);
    }

    @Test
    void botDoesNotMoveAfterGameEnded() {
        BotPlayer bot = new BotPlayer(1, queue::add, fixed(6, 8));
        GameSession session = startVsBot(bot);

        session.handleMove(human, 7, 7);
        session.handleSurrender(human);   // ván kết thúc trước khi bot kịp tính
        runAll();

        assertTrue(session.isFinished());
        assertEquals(1, session.moveCount());
        assertTrue(levels.isEmpty());
    }

    @Test
    void duplicateNotificationsScheduleOnce() {
        BotPlayer bot = new BotPlayer(1, queue::add, fixed(6, 8));
        GameSession session = startVsBot(bot);
        runAll();                                        // xả lần đặt lịch của attach (chưa tới lượt bot)
        session.handleMove(human, 7, 7);                 // MOVED → đặt lịch một lần
        bot.send(new Message("MOVED", "X", "7", "7", "O"));
        bot.send(new Message("GAME_START", "B1", "O", "an", "X"));
        assertEquals(1, queue.size());
        runAll();
        assertEquals(1, levels.size());
    }

    @Test
    void ignoresOtherMessages() {
        BotPlayer bot = new BotPlayer(1, queue::add, fixed(6, 8));
        startVsBot(bot);
        runAll();
        bot.send(new Message("ERROR", "NOT_YOUR_TURN", "x"));
        bot.send(new Message("GAME_OVER", "X", "FIVE", ""));
        assertTrue(queue.isEmpty());
    }

    @Test
    void engineFailureFallsBackToFirstCandidate() {
        BotPlayer bot = new BotPlayer(1, queue::add, (b, me, d) -> { throw new IllegalStateException("boom"); });
        GameSession session = startVsBot(bot);

        session.handleMove(human, 7, 7);
        runAll();

        // Ô ứng viên đầu tiên theo hàng rồi cột quanh quân (7,7) là (5,5).
        assertEquals(2, session.moveCount());
        assertEquals(Symbol.O, session.boardSnapshot().get(5, 5));
    }

    @Test
    void botPlaysARealMoveWithEngine() {
        BotPlayer bot = new BotPlayer(1, queue::add, new AIEngine()::bestMove);
        GameSession session = startVsBot(bot);

        session.handleMove(human, 7, 7);
        runAll();

        Board b = session.boardSnapshot();
        int os = 0;
        for (int r = 0; r < Board.SIZE; r++)
            for (int c = 0; c < Board.SIZE; c++)
                if (b.get(r, c) == Symbol.O) os++;
        assertEquals(1, os);
        assertEquals(Symbol.X, session.currentTurn());
    }

    @Test
    void moveComputedBeforeUndoIsDropped() {
        GameSession[] holder = new GameSession[1];
        // Trong lúc bot "tính", người chơi đi lại: nước tính xong thuộc phiên bản cũ.
        BotPlayer bot = new BotPlayer(2, queue::add, (board, me, level) -> {
            holder[0].handleUndoRequest(human);
            return new int[] { 6, 8 };
        });
        GameSession session = startVsBot(bot);
        holder[0] = session;

        session.handleMove(human, 7, 7);
        runAll();

        assertEquals(0, session.moveCount());
        assertTrue(session.boardSnapshot().isEmpty(6, 8));
        assertEquals(Symbol.X, session.currentTurn());
        assertEquals(1, session.version());
    }

    @Test
    void botRepliesAgainAfterUndoAndNewMove() {
        BotPlayer bot = new BotPlayer(2, queue::add, fixed(6, 8));
        GameSession session = startVsBot(bot);
        session.handleMove(human, 7, 7);
        runAll();
        session.handleUndoRequest(human);      // gỡ cả hai nước
        session.handleMove(human, 7, 7);       // đánh lại đúng nước cũ: moveCount về lại 1
        runAll();

        assertEquals(2, session.moveCount());
        assertEquals(Symbol.O, session.boardSnapshot().get(6, 8));
    }
}
