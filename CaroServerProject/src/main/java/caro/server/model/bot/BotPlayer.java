package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.protocol.Message;
import caro.server.model.game.GameSession;
import caro.server.model.player.Player;

import java.util.List;
import java.util.Random;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Người chơi là máy (3.H.2). Khi tới lượt, nhờ {@link BotExecutor} tính nước bằng {@link AIEngine}
 * rồi đánh qua {@link GameSession#handleMove}, giống người chơi thường.
 *
 * <p>{@link #send} được gọi từ trong khóa của {@code GameSession} nên chỉ đặt lịch, không tính toán
 * và không gọi ngược vào session tại chỗ.
 */
public class BotPlayer implements Player {
    public static final String NAME = "BOT";

    /** Tìm nước đi cho {@code me} ở mức khó {@code level} trên {@code board} (phải trả bàn lại như cũ). */
    @FunctionalInterface
    public interface MoveFinder {
        int[] find(Board board, Symbol me, int level);
    }

    private final int level;
    private final Executor executor;
    private final MoveFinder finder;
    private final AtomicBoolean thinking = new AtomicBoolean();
    private volatile GameSession session;

    public BotPlayer(int level) {
        this(level, BotExecutor.POOL, levelFinder(new AIEngine(), new Random()));
    }

    BotPlayer(int level, Executor executor, MoveFinder finder) {
        this.level = level;
        this.executor = executor;
        this.finder = finder;
    }

    public int getLevel() { return level; }

    /** Bộ chọn nước mặc định: {@link AIEngine#moveForLevel} (mức 1 ngẫu nhiên bằng {@code rnd}). */
    static MoveFinder levelFinder(AIEngine engine, Random rnd) {
        return (board, me, level) -> engine.moveForLevel(board, me, level, rnd);
    }

    /** Gắn ván của bot (gọi ngay sau khi tạo phòng). Nếu đã tới lượt bot thì đánh luôn. */
    public void attach(GameSession session) {
        this.session = session;
        schedule();
    }

    @Override public String getName() { return NAME; }
    @Override public boolean isBot() { return true; }
    @Override public boolean isGuest() { return false; }

    @Override
    public void send(Message msg) {
        String cmd = msg.command();
        if ("MOVED".equals(cmd) || "GAME_START".equals(cmd) || "TURN_SKIPPED".equals(cmd)) schedule();
    }

    /** Đặt lịch một lần tính nước nếu chưa có lần nào đang chạy. */
    private void schedule() {
        GameSession s = session;
        if (s == null || !thinking.compareAndSet(false, true)) return;
        try {
            executor.execute(() -> run(s));
        } catch (RuntimeException e) {
            thinking.set(false);
            System.out.println("[BOT] Không đặt được lịch tính nước: " + e.getMessage());
        }
    }

    private void run(GameSession s) {
        int before = s.moveCount();
        int versionBefore = s.version();
        try {
            play(s);
        } catch (RuntimeException e) {
            System.out.println("[BOT] Lỗi khi đánh: " + e);
        } finally {
            thinking.set(false);
            // Người có thể đã đánh xong trong lúc cờ "đang tính" còn bật → thông điệp MOVED bị bỏ qua.
            if ((s.moveCount() != before || s.version() != versionBefore) && isMyTurn(s)) schedule();
        }
    }

    private void play(GameSession s) {
        if (!isMyTurn(s)) return;
        Symbol me = s.symbolOf(this);
        int version = s.version();   // đọc trước khi chụp bàn cờ: đi lại sau đó làm nước tính xong bị bỏ
        int[] move;
        try {
            move = finder.find(s.boardSnapshot(), me, level);
        } catch (RuntimeException e) {
            System.out.println("[BOT] AIEngine lỗi, đánh ô ứng viên đầu tiên: " + e);
            List<int[]> candidates = MoveGenerator.candidates(s.boardSnapshot());
            move = candidates.isEmpty() ? null : candidates.get(0);
        }
        if (move != null) s.handleMove(this, move[0], move[1], version);
    }

    private boolean isMyTurn(GameSession s) {
        Symbol me = s.symbolOf(this);
        return me != null && !s.isFinished() && s.currentTurn() == me;
    }
}
