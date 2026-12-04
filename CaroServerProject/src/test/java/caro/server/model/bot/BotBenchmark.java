package caro.server.model.bot;

import caro.common.model.Board;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;
import caro.common.protocol.Message;
import caro.server.model.game.GameSession;
import caro.server.model.player.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Đo hiệu năng bot (4.H.1, FE-25). Không phải test JUnit: chạy bằng {@code main}, in bảng Markdown.
 *
 * <pre>
 * mvn -q test-compile
 * java -cp "target/classes;target/test-classes" caro.server.model.bot.BotBenchmark
 * </pre>
 *
 * Thế cờ sinh từ seed cố định nên chạy lại cho cùng thế cờ (thời gian vẫn dao động theo máy).
 * Ba phần: (1) thời gian {@code bestMove} theo độ sâu và giai đoạn ván, (2) Alpha-Beta so với Minimax thuần,
 * (3) độ trễ nước đi đầu-cuối theo mức khó qua {@link GameSession}, {@link BotPlayer} và {@link BotExecutor}.
 */
public final class BotBenchmark {
    private static final int[] PHASE_STONES = { 10, 20, 30 };
    private static final String[] PHASE_NAMES = { "Đầu ván (10 quân)", "Giữa ván (20 quân)", "Cuối ván (30 quân)" };
    private static final int POSITIONS_PER_PHASE = 8;
    private static final int PLAIN_POSITIONS_PER_PHASE = 3;
    private static final int LATENCY_GAMES_PER_LEVEL = 4;
    private static final int LATENCY_MAX_HUMAN_MOVES = 25;

    private BotBenchmark() { }

    public static void main(String[] args) throws Exception {
        System.out.println("## Môi trường");
        System.out.println();
        System.out.println("- Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name")
                + " " + System.getProperty("os.arch") + ", " + Runtime.getRuntime().availableProcessors() + " luồng CPU");
        System.out.println("- Mỗi giai đoạn " + POSITIONS_PER_PHASE + " thế cờ tự chơi (mức 1, seed cố định); đã khởi động JIT trước khi đo");
        System.out.println();

        warmUp();
        List<List<Position>> positions = new ArrayList<>();
        for (int i = 0; i < PHASE_STONES.length; i++) positions.add(positionsFor(PHASE_STONES[i], POSITIONS_PER_PHASE, 1000L * (i + 1)));

        depthTable(positions);
        plainComparison(positions);
        latencyTable();
    }

    // ---------- thế cờ ----------

    private record Position(Board board, Symbol toMove) { }

    /** Tự chơi mức 1 đến đủ {@code stones} quân mà chưa ai thắng; thử seed khác nếu ván kết thúc sớm. */
    private static List<Position> positionsFor(int stones, int count, long seedBase) {
        AIEngine engine = new AIEngine();
        List<Position> result = new ArrayList<>();
        for (long seed = seedBase; result.size() < count; seed++) {
            Random rnd = new Random(seed);
            Board b = new Board();
            Symbol turn = Symbol.X;
            boolean ok = true;
            for (int placed = 0; placed < stones; placed++) {
                int[] m = engine.moveForLevel(b, turn, 1, rnd);
                b.place(m[0], m[1], turn);
                if (!WinChecker.findWinLine(b, m[0], m[1]).isEmpty()) { ok = false; break; }
                turn = turn == Symbol.X ? Symbol.O : Symbol.X;
            }
            if (ok) result.add(new Position(b, turn));
        }
        return result;
    }

    private static void warmUp() {
        AIEngine engine = new AIEngine();
        for (Position p : positionsFor(15, 3, 77)) {
            for (int d = 1; d <= 3; d++) engine.bestMove(p.board().copy(), p.toMove(), d);
        }
    }

    // ---------- (1) thời gian theo độ sâu ----------

    private static void depthTable(List<List<Position>> positions) {
        System.out.println("## 1. Thời gian tính nước `AIEngine.bestMove` theo độ sâu (ms)");
        System.out.println();
        System.out.println("| Giai đoạn | Độ sâu | Số mẫu | Trung bình | Trung vị | p95 | Lớn nhất |");
        System.out.println("|---|---|---|---|---|---|---|");
        AIEngine engine = new AIEngine();
        for (int i = 0; i < positions.size(); i++) {
            for (int depth = 1; depth <= 4; depth++) {
                List<Double> ms = new ArrayList<>();
                for (Position p : positions.get(i)) {
                    long t = System.nanoTime();
                    engine.bestMove(p.board().copy(), p.toMove(), depth);
                    ms.add((System.nanoTime() - t) / 1e6);
                }
                System.out.println("| " + PHASE_NAMES[i] + " | " + depth + " | " + row(ms));
            }
        }
        System.out.println();
    }

    // ---------- (2) Alpha-Beta so với Minimax thuần ----------

    private static void plainComparison(List<List<Position>> positions) {
        System.out.println("## 2. Alpha-Beta so với Minimax thuần (trung bình, ms)");
        System.out.println();
        System.out.println("| Giai đoạn | Độ sâu | Số mẫu | Minimax thuần | Alpha-Beta | Tăng tốc |");
        System.out.println("|---|---|---|---|---|---|");
        AIEngine engine = new AIEngine();
        for (int i = 0; i < positions.size(); i++) {
            List<Position> sample = positions.get(i).subList(0, PLAIN_POSITIONS_PER_PHASE);
            for (int depth = 2; depth <= 3; depth++) {
                List<Double> plain = new ArrayList<>();
                List<Double> ab = new ArrayList<>();
                for (Position p : sample) {
                    long t = System.nanoTime();
                    plainBestMove(p.board().copy(), p.toMove(), depth);
                    plain.add((System.nanoTime() - t) / 1e6);
                    t = System.nanoTime();
                    engine.bestMove(p.board().copy(), p.toMove(), depth);
                    ab.add((System.nanoTime() - t) / 1e6);
                }
                double mp = mean(plain), ma = mean(ab);
                System.out.printf("| %s | %d | %d | %.1f | %.1f | %.1f× |%n", PHASE_NAMES[i], depth, sample.size(), mp, ma, mp / ma);
            }
        }
        System.out.println();
    }

    /** Minimax thuần (bản FE-16), chỉ để so sánh. */
    private static int[] plainBestMove(Board board, Symbol me, int depth) {
        Symbol opp = Evaluator.opponent(me);
        int[] best = null;
        long bestScore = Long.MIN_VALUE;
        for (int[] m : MoveGenerator.candidates(board)) {
            board.place(m[0], m[1], me);
            long score = !WinChecker.findWinLine(board, m[0], m[1]).isEmpty()
                    ? AIEngine.WIN_SCORE + depth
                    : plainMinimax(board, depth - 1, false, me, opp);
            board.place(m[0], m[1], Symbol.EMPTY);
            if (score > bestScore) { bestScore = score; best = m; }
        }
        return best;
    }

    private static long plainMinimax(Board board, int depth, boolean maximizing, Symbol me, Symbol opp) {
        if (depth == 0) return Evaluator.evaluate(board, me, maximizing ? me : opp);
        List<int[]> moves = MoveGenerator.candidates(board);
        if (moves.isEmpty()) return 0;
        Symbol toMove = maximizing ? me : opp;
        long best = maximizing ? Long.MIN_VALUE : Long.MAX_VALUE;
        for (int[] m : moves) {
            board.place(m[0], m[1], toMove);
            long score = !WinChecker.findWinLine(board, m[0], m[1]).isEmpty()
                    ? (maximizing ? AIEngine.WIN_SCORE + depth : -(AIEngine.WIN_SCORE + depth))
                    : plainMinimax(board, depth - 1, !maximizing, me, opp);
            board.place(m[0], m[1], Symbol.EMPTY);
            best = maximizing ? Math.max(best, score) : Math.min(best, score);
        }
        return best;
    }

    // ---------- (3) độ trễ đầu-cuối theo mức ----------

    /** Người chơi giả: ghi thời điểm nhận nước đi của bot (quân O). */
    private static final class Human implements Player {
        private volatile CountDownLatch waiting = new CountDownLatch(1);
        private volatile long botReplyNanos;
        private volatile boolean botMoved;      // nhận được nước của bot kể từ lần đặt lại

        @Override public String getName() { return "Người"; }
        @Override public boolean isBot() { return false; }
        @Override public boolean isGuest() { return false; }

        @Override public void send(Message msg) {
            if ("MOVED".equals(msg.command()) && "O".equals(msg.arg(0))) {
                botReplyNanos = System.nanoTime();
                botMoved = true;
                waiting.countDown();
            } else if ("GAME_OVER".equals(msg.command())) {
                waiting.countDown();
            }
        }
    }

    private static void latencyTable() throws InterruptedException {
        System.out.println("## 3. Độ trễ nước đi đầu-cuối của bot theo mức (ms)");
        System.out.println();
        System.out.println("Từ lúc người đánh (`GameSession.handleMove`) tới lúc người nhận `MOVED` của bot, "
                + "qua `GameSession` + `BotPlayer` + `BotExecutor`. Người chơi X đánh bằng mức 1 ngẫu nhiên.");
        System.out.println();
        System.out.println("| Mức | Độ sâu | Số nước | Trung bình | Trung vị | p95 | Lớn nhất |");
        System.out.println("|---|---|---|---|---|---|---|");
        AIEngine human = new AIEngine();
        for (int level = 1; level <= 3; level++) {
            List<Double> ms = new ArrayList<>();
            for (int g = 0; g < LATENCY_GAMES_PER_LEVEL; g++) {
                Random rnd = new Random(500L * level + g);
                Human p = new Human();
                BotPlayer bot = new BotPlayer(level);
                GameSession session = new GameSession("BENCH", p, bot, null, null);
                session.start();
                bot.attach(session);
                // isFinished() có khóa nên chỉ trả về sau khi nước thắng của bot (nếu có) đã xử lý xong.
                for (int i = 0; i < LATENCY_MAX_HUMAN_MOVES && !session.isFinished(); i++) {
                    int[] m = human.moveForLevel(session.boardSnapshot(), Symbol.X, 1, rnd);
                    p.waiting = new CountDownLatch(1);
                    p.botMoved = false;
                    long sent = System.nanoTime();
                    session.handleMove(p, m[0], m[1]);
                    if (!p.waiting.await(120, TimeUnit.SECONDS)) throw new IllegalStateException("bot không trả lời trong 120 s");
                    if (p.botMoved) ms.add((p.botReplyNanos - sent) / 1e6);
                }
                if (!session.isFinished()) session.handleSurrender(p);
            }
            System.out.println("| " + level + " | " + AIEngine.depthFor(level) + " | " + row(ms));
        }
        System.out.println();
    }

    // ---------- thống kê ----------

    private static String row(List<Double> ms) {
        List<Double> sorted = new ArrayList<>(ms);
        Collections.sort(sorted);
        return String.format("%d | %.1f | %.1f | %.1f | %.1f |", sorted.size(), mean(sorted), percentile(sorted, 50),
                percentile(sorted, 95), sorted.get(sorted.size() - 1));
    }

    private static double mean(List<Double> v) {
        double s = 0;
        for (double x : v) s += x;
        return s / v.size();
    }

    /** Phân vị theo cách gần nhất trên danh sách đã sắp. */
    private static double percentile(List<Double> sorted, double p) {
        int idx = (int) Math.ceil(p / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, idx)));
    }
}
