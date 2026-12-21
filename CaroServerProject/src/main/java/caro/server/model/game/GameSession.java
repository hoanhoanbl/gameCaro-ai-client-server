package caro.server.model.game;

import caro.common.model.Board;
import caro.common.model.EndReason;
import caro.common.model.GameResult;
import caro.common.model.Symbol;
import caro.common.model.WinChecker;
import caro.common.protocol.Message;
import caro.server.messages.ErrorMessages;
import caro.server.messages.GameMessages;
import caro.server.model.bot.BotPlayer;
import caro.server.model.dao.MatchRecorder;
import caro.server.model.player.Player;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Trọng tài một ván cờ (FE-09). Là nơi duy nhất quyết định nước đi hợp lệ và thắng/thua/hòa (R7).
 *
 * <p>Thread-safe: {@code handleMove} có thể được gọi đồng thời từ luồng {@code ClientHandler} của hai người
 * và từ {@code BotExecutor}. Trạng thái ván được khóa bằng {@code this}; {@link GameEndListener} và
 * {@link MatchRecorder} được gọi <b>ngoài</b> khóa để tránh deadlock với {@code RoomManager}.
 */
public class GameSession {
    /** X luôn đi trước. */
    public static final Symbol FIRST = Symbol.X;

    private final String roomId;
    private volatile Player playerX;       // đổi chỗ khi chơi lại (đổi bên)
    private volatile Player playerO;
    private final GameEndListener listener;
    private final MatchRecorder recorder;

    private Board board = new Board();
    private Symbol turn = FIRST;
    private int moveCount;
    private boolean started;
    private GameResult result;          // != null khi ván đã kết thúc
    private Instant startedAt;
    private boolean rematchX, rematchO;   // ai đã bấm Chơi lại sau ván vừa rồi
    private final List<String> moveHistory = new ArrayList<>();
    private final Set<Player> spectators = ConcurrentHashMap.newKeySet();

    /** Mỗi bên được đề nghị hòa tối đa chừng này lần mỗi ván. */
    public static final int MAX_DRAW_OFFERS = 3;
    private Symbol drawOfferedBy;             // != null khi có đề nghị hòa đang chờ trả lời
    private int drawOffersX, drawOffersO;     // số lần mỗi bên đã đề nghị trong ván này

    /** Thời gian mỗi lượt (giây). */
    public static final int TURN_SECONDS = 30;
    /** Bỏ lượt liên tiếp chừng này lần thì thua ({@link EndReason#TIMEOUT}). */
    public static final int MAX_CONSECUTIVE_SKIPS = 3;
    private final TurnClock clock;            // null = không tính giờ
    private final int turnSeconds;
    private int turnSeq;                      // tăng mỗi lần bắt đầu/hủy lượt để bỏ qua tác vụ hết giờ cũ
    private Runnable cancelTimer;             // hủy tác vụ hết giờ đang chờ, null nếu không có
    private long turnDeadline;                // mốc hết giờ của lượt hiện tại (theo clock.nowMillis())
    private int skipsX, skipsO;               // số lần bỏ lượt liên tiếp của mỗi bên

    /** Ván không tính giờ (dùng cho test và nơi tạo session thủ công). */
    public GameSession(String roomId, Player x, Player o, GameEndListener listener, MatchRecorder recorder) {
        this(roomId, x, o, listener, recorder, null, TURN_SECONDS);
    }

    public GameSession(String roomId, Player x, Player o, GameEndListener listener, MatchRecorder recorder,
                       TurnClock clock, int turnSeconds) {
        if (turnSeconds <= 0) throw new IllegalArgumentException("turnSeconds phải > 0");
        this.clock = clock;
        this.turnSeconds = turnSeconds;
        this.roomId = Objects.requireNonNull(roomId, "roomId");
        this.playerX = Objects.requireNonNull(x, "x");
        this.playerO = Objects.requireNonNull(o, "o");
        this.listener = listener;
        this.recorder = recorder;
    }

    /** Gửi {@code GAME_START} cho cả hai, bắt đầu tính giờ. Gọi lần hai không có tác dụng. */
    public void start() {
        synchronized (this) {
            if (started) return;
            started = true;
            startedAt = Instant.now();
            // Gửi trong khóa để nước đi/hết giờ không vượt mặt GAME_START và TURN_TIMER đầu tiên.
            playerX.send(GameMessages.gameStart(roomId, Symbol.X, playerO.getName(), FIRST));
            playerO.send(GameMessages.gameStart(roomId, Symbol.O, playerX.getName(), FIRST));
            startTurnClock();
        }
    }

    /** Bắt đầu đồng hồ cho bên đang tới lượt và báo {@code TURN_TIMER} (gọi trong khóa). */
    private void startTurnClock() {
        if (clock == null) return;
        if (cancelTimer != null) cancelTimer.run();
        int seq = ++turnSeq;
        long ms = turnSeconds * 1000L;
        turnDeadline = clock.nowMillis() + ms;
        cancelTimer = clock.schedule(() -> onTurnTimeout(seq), ms);
        broadcast(GameMessages.turnTimer(turn, turnSeconds));
    }

    /** Hủy đồng hồ đang chạy; tác vụ đã lên lịch (nếu lỡ chạy) sẽ bị {@code turnSeq} loại (gọi trong khóa). */
    private void stopTurnClock() {
        turnSeq++;
        if (cancelTimer != null) {
            cancelTimer.run();
            cancelTimer = null;
        }
    }

    /**
     * Hết giờ lượt {@code seq}: bỏ lượt (giữ nguyên bàn cờ), hoặc thua {@link EndReason#TIMEOUT} nếu đã bỏ lượt
     * liên tiếp {@link #MAX_CONSECUTIVE_SKIPS} lần. Bỏ qua nếu lượt đó đã qua hoặc ván đã kết thúc.
     */
    private void onTurnTimeout(int seq) {
        GameResult ended = null;
        synchronized (this) {
            if (seq != turnSeq || !started || result != null) return;
            Symbol skipped = turn;
            int consecutive = skipped == Symbol.X ? ++skipsX : ++skipsO;
            if (consecutive >= MAX_CONSECUTIVE_SKIPS) {
                ended = finish(GameResult.win(opposite(skipped), EndReason.TIMEOUT), true);
            } else {
                moveHistory.add("SKIP," + skipped.name());
                turn = opposite(skipped);
                broadcast(GameMessages.turnSkipped(skipped, turn, consecutive));
                cancelDrawOffer();
                startTurnClock();
            }
        }
        if (ended != null) afterGameEnded(ended);
    }

    /**
     * Xử lý {@code MOVE|row|col}. Nước sai → chỉ người gửi nhận {@code ERROR}, bàn cờ không đổi.
     * Nước đúng → cả hai nhận {@code MOVED}; nếu ván kết thúc thì cả hai nhận thêm {@code GAME_OVER}.
     */
    public void handleMove(Player p, int row, int col) {
        GameResult ended;
        synchronized (this) {
            Symbol s = symbolOf(p);
            if (s == null || !started || result != null) {
                p.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào đang diễn ra"));
                return;
            }
            if (s != turn) {
                p.send(ErrorMessages.error("NOT_YOUR_TURN", "Chưa đến lượt bạn"));
                return;
            }
            if (!Board.isInside(row, col)) {
                p.send(ErrorMessages.error("OUT_OF_BOARD", "Ô nằm ngoài bàn cờ"));
                return;
            }
            if (!board.isEmpty(row, col)) {
                p.send(ErrorMessages.error("CELL_OCCUPIED", "Ô đã có quân"));
                return;
            }

            board.place(row, col, s);
            moveCount++;
            moveHistory.add(s.name() + "," + row + "," + col);
            if (s == Symbol.X) skipsX = 0; else skipsO = 0;
            turn = opposite(s);
            broadcast(GameMessages.moved(s, row, col, turn));
            cancelDrawOffer();

            List<int[]> winLine = WinChecker.findWinLine(board, row, col);
            if (!winLine.isEmpty()) {
                ended = finish(GameResult.five(s, winLine), true);
            } else if (moveCount == Board.SIZE * Board.SIZE) {   // mỗi nước chiếm đúng 1 ô trống → đủ 225 nước là kín bàn
                ended = finish(GameResult.draw(), true);
            } else {
                startTurnClock();
                return;
            }
        }
        afterGameEnded(ended);
    }

    /**
     * {@code DRAW_OFFER}: đề nghị hòa. Chỉ hợp lệ khi ván người–người đang diễn ra, chưa có đề nghị nào chờ và
     * người gửi chưa dùng hết {@link #MAX_DRAW_OFFERS} lần. Đối thủ nhận {@code DRAW_OFFERED}.
     */
    public void handleDrawOffer(Player p) {
        synchronized (this) {
            Symbol s = activeSymbol(p);
            if (s == null) return;
            Player other = playerOf(opposite(s));
            if (p.isBot() || other.isBot()) {
                p.send(ErrorMessages.error("DRAW_NOT_ALLOWED", "Không thể cầu hòa với máy"));
                return;
            }
            if (drawOfferedBy != null) {
                p.send(ErrorMessages.error("DRAW_PENDING", "Đang có một đề nghị hòa chờ trả lời"));
                return;
            }
            if ((s == Symbol.X ? drawOffersX : drawOffersO) >= MAX_DRAW_OFFERS) {
                p.send(ErrorMessages.error("DRAW_LIMIT", "Bạn đã hết lượt cầu hòa trong ván này"));
                return;
            }
            if (s == Symbol.X) drawOffersX++; else drawOffersO++;
            drawOfferedBy = s;
            other.send(GameMessages.drawOffered(p.getName()));
        }
    }

    /** {@code DRAW_ACCEPT}: đồng ý đề nghị của đối thủ → ván hòa với lý do {@code AGREED}, cả hai nhận {@code GAME_OVER}. */
    public void handleDrawAccept(Player p) {
        GameResult ended;
        synchronized (this) {
            if (!hasOfferToAnswer(p)) return;
            ended = finish(GameResult.agreedDraw(), true);   // finish() xóa đề nghị chờ
        }
        afterGameEnded(ended);
    }

    /** {@code DRAW_DECLINE}: từ chối đề nghị của đối thủ; người đề nghị nhận {@code DRAW_DECLINED}, ván tiếp tục. */
    public void handleDrawDecline(Player p) {
        synchronized (this) {
            if (!hasOfferToAnswer(p)) return;
            Player offerer = playerOf(drawOfferedBy);
            drawOfferedBy = null;
            offerer.send(GameMessages.drawDeclined(p.getName()));
        }
    }

    /** Ký hiệu của {@code p} nếu ván đang diễn ra; ngược lại báo {@code NO_GAME} và trả null (gọi trong khóa). */
    private Symbol activeSymbol(Player p) {
        Symbol s = symbolOf(p);
        if (s == null || !started || result != null) {
            p.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào đang diễn ra"));
            return null;
        }
        return s;
    }

    /** true nếu có đề nghị hòa của đối thủ để {@code p} trả lời; ngược lại đã báo lỗi cho {@code p} (gọi trong khóa). */
    private boolean hasOfferToAnswer(Player p) {
        Symbol s = activeSymbol(p);
        if (s == null) return false;
        if (drawOfferedBy == null || drawOfferedBy == s) {
            p.send(ErrorMessages.error("NO_DRAW_OFFER", "Đối thủ chưa đề nghị hòa"));
            return false;
        }
        return true;
    }

    /** Hủy đề nghị hòa đang chờ (nếu có) và báo cả hai người chơi (gọi trong khóa). */
    private void cancelDrawOffer() {
        if (drawOfferedBy == null) return;
        drawOfferedBy = null;
        Message cancelled = GameMessages.drawCancelled();
        playerX.send(cancelled);
        playerO.send(cancelled);
    }

    /** {@code SURRENDER}: người còn lại thắng, cả hai nhận {@code GAME_OVER}. */
    public void handleSurrender(Player p) {
        GameResult ended;
        synchronized (this) {
            Symbol s = symbolOf(p);
            if (s == null || !started || result != null) {
                p.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào đang diễn ra"));
                return;
            }
            ended = finish(GameResult.win(opposite(s), EndReason.SURRENDER), true);
        }
        afterGameEnded(ended);
    }

    /**
     * Người chơi mất kết nối (P gọi). Nếu ván đang diễn ra: người còn lại thắng với lý do {@code LEFT};
     * chỉ người còn lại nhận {@code GAME_OVER} vì socket của người rời đã đóng. Ván đã kết thúc thì bỏ qua.
     */
    public void handleDisconnect(Player p) {
        GameResult ended;
        synchronized (this) {
            Symbol s = symbolOf(p);
            if (s == null || !started || result != null) return;
            ended = finish(GameResult.win(opposite(s), EndReason.LEFT), false);
            Message overMsg = GameMessages.gameOver(ended);
            playerOf(opposite(s)).send(overMsg);
            for (Player sp : spectators) {
                sp.send(overMsg);
            }
        }
        afterGameEnded(ended);
    }

    /**
     * {@code REMATCH} (FE-14). Chỉ hợp lệ khi ván đã kết thúc ({@code ERROR|IN_GAME} nếu chưa). Người đầu tiên bấm
     * khiến đối thủ nhận {@code REMATCH_REQUESTED}; khi cả hai đã bấm (hoặc đối thủ là bot) ván mới bắt đầu
     * ngay trong cùng phiên: đổi bên X/O, bàn trống, cả hai nhận {@code GAME_START}. Bấm lặp lại bị bỏ qua.
     */
    public void handleRematch(Player p) {
        synchronized (this) {
            Symbol s = symbolOf(p);
            if (s == null || !started) {
                p.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào"));
                return;
            }
            if (result == null) {
                p.send(ErrorMessages.error("IN_GAME", "Ván chưa kết thúc"));
                return;
            }
            if (s == Symbol.X ? rematchX : rematchO) return;
            if (s == Symbol.X) rematchX = true; else rematchO = true;

            Player other = playerOf(opposite(s));
            if (other.isBot() || (rematchX && rematchO)) {
                restart();
            } else {
                other.send(GameMessages.rematchRequested(p.getName()));
            }
        }
    }

    /** Ván mới cùng phòng, đổi bên (gọi trong khóa). GAME_START gửi trong khóa để bot đi trước không vượt mặt nó. */
    private void restart() {
        Player oldX = playerX;
        playerX = playerO;
        playerO = oldX;
        board = new Board();
        moveHistory.clear();
        turn = FIRST;
        moveCount = 0;
        result = null;
        rematchX = rematchO = false;
        drawOfferedBy = null;
        drawOffersX = drawOffersO = 0;
        skipsX = skipsO = 0;
        startedAt = Instant.now();
        playerX.send(GameMessages.gameStart(roomId, Symbol.X, playerO.getName(), FIRST));
        playerO.send(GameMessages.gameStart(roomId, Symbol.O, playerX.getName(), FIRST));
        if (!spectators.isEmpty()) {
            Message specMsg = GameMessages.spectateStart(roomId, playerX.getName(), playerO.getName(), FIRST.name(), "");
            for (Player sp : spectators) {
                sp.send(specMsg);
            }
        }
        startTurnClock();
    }

    public synchronized boolean isFinished() { return result != null; }

    // ---- truy vấn (cho controller, bot, test) ----

    public String getRoomId() { return roomId; }
    public Player getPlayerX() { return playerX; }
    public Player getPlayerO() { return playerO; }
    public synchronized Symbol currentTurn() { return turn; }
    public synchronized int moveCount() { return moveCount; }
    public synchronized GameResult result() { return result; }

    /** Bản sao bàn cờ; sửa bản sao không ảnh hưởng ván (bot dùng để tính nước). */
    public synchronized Board boardSnapshot() { return board.copy(); }

    /** Ký hiệu của người chơi trong ván, hoặc null nếu không thuộc ván này. */
    public Symbol symbolOf(Player p) {
        if (p == playerX) return Symbol.X;
        if (p == playerO) return Symbol.O;
        return null;
    }

    // ---- nội bộ ----

    private Player playerOf(Symbol s) { return s == Symbol.X ? playerX : playerO; }

    private static Symbol opposite(Symbol s) { return s == Symbol.X ? Symbol.O : Symbol.X; }

    public synchronized void addSpectator(Player sp) {
        if (sp == null) return;
        spectators.add(sp);
        String encodedMoves = String.join(";", moveHistory);
        sp.send(GameMessages.spectateStart(roomId, playerX.getName(), playerO.getName(), turn.name(), encodedMoves));
        if (result != null) {
            sp.send(GameMessages.gameOver(result));
        } else if (started && clock != null) {
            long left = Math.max(0, turnDeadline - clock.nowMillis());
            sp.send(GameMessages.turnTimer(turn, (int) ((left + 999) / 1000)));
        }
    }

    public void removeSpectator(Player sp) {
        if (sp != null) spectators.remove(sp);
    }

    private void broadcast(Message msg) {
        playerX.send(msg);
        playerO.send(msg);
        for (Player sp : spectators) {
            sp.send(msg);
        }
    }

    /** Chốt kết quả (gọi trong khóa). {@code notifyBoth}: gửi GAME_OVER cho cả hai. */
    private GameResult finish(GameResult r, boolean notifyBoth) {
        result = r;
        drawOfferedBy = null;
        stopTurnClock();
        if (notifyBoth) broadcast(GameMessages.gameOver(r));
        return r;
    }

    /** Ghi CSDL và báo listener, ngoài khóa. Lỗi ở đây chỉ log, không ảnh hưởng ván đã kết thúc. */
    private void afterGameEnded(GameResult r) {
        Instant endedAt = Instant.now();
        boolean hasGuest = playerX.isGuest() || playerO.isGuest();
        if (recorder != null && !hasGuest) {
            try {
                Player bot = playerX.isBot() ? playerX : playerO.isBot() ? playerO : null;
                int botLevel = bot instanceof BotPlayer b ? b.getLevel() : 0;
                int moves;
                synchronized (this) { moves = moveCount; }
                recorder.record(playerX.getName(), playerO.getName(), bot != null, botLevel,
                        r, moves, startedAt, endedAt);
            } catch (RuntimeException e) {
                System.out.println("[SERVER] Lỗi ghi kết quả ván " + roomId + ": " + e.getMessage());
            }
        }
        if (listener != null) {
            try {
                listener.onGameEnded(this, r);
            } catch (RuntimeException e) {
                System.out.println("[SERVER] Lỗi GameEndListener ván " + roomId + ": " + e.getMessage());
            }
        }
    }
}
