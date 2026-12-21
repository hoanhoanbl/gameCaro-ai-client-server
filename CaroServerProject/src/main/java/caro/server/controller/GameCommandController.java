package caro.server.controller;

import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.server.messages.ErrorMessages;
import caro.server.messages.GameMessages;
import caro.server.messages.LobbyMessages;
import caro.server.model.bot.BotPlayer;
import caro.server.model.game.GameSession;
import caro.server.model.player.Player;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Lệnh trong ván cờ (FE-10). Controller chỉ đọc tham số, tìm ván của người gửi rồi giao cho
 * {@link GameSession}; mọi luật (lượt, ô, biên, thắng/hòa) nằm trong {@code GameSession} (R7).
 *
 * <p>Hiện xử lý {@code MOVE} (2.H.1), {@code SURRENDER} (phía server của 3.H.4), {@code PLAY_BOT} (3.H.2),
 * {@code REMATCH} và {@code BACK_TO_LOBBY} (3.H.6), {@code CHAT} (2.H.5).
 */
public class GameCommandController implements CommandController {
    private static final Set<Command> COMMANDS =
            EnumSet.of(Command.MOVE, Command.SURRENDER, Command.PLAY_BOT, Command.REMATCH, Command.BACK_TO_LOBBY,
                    Command.CHAT, Command.DRAW_OFFER, Command.DRAW_ACCEPT, Command.DRAW_DECLINE,
                    Command.UNDO_REQUEST, Command.UNDO_ACCEPT, Command.UNDO_DECLINE);
    private static final int MIN_LEVEL = 1;
    private static final int MAX_LEVEL = 3;

    private final RoomManager rooms;
    private final PlayerRegistry registry;

    /** Dùng bộ cấp tên khách riêng (chưa nối với registry của dispatcher). */
    public GameCommandController(RoomManager rooms) {
        this(rooms, new PlayerRegistry());
    }

    /** @param registry nơi cấp tên {@code Khách-<số>} cho người chơi với máy mà chưa đăng nhập */
    public GameCommandController(RoomManager rooms, PlayerRegistry registry) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    @Override
    public Set<Command> commands() { return COMMANDS; }

    @Override
    public void handle(RemotePlayer from, Message msg) {
        switch (Command.valueOf(msg.command())) {
            case MOVE -> move(from, msg);
            case SURRENDER -> surrender(from, msg);
            case PLAY_BOT -> playBot(from, msg);
            case REMATCH -> rematch(from, msg);
            case BACK_TO_LOBBY -> backToLobby(from, msg);
            case CHAT -> chat(from, msg);
            case DRAW_OFFER, DRAW_ACCEPT, DRAW_DECLINE -> draw(from, msg);
            case UNDO_REQUEST, UNDO_ACCEPT, UNDO_DECLINE -> undo(from, msg);
            default -> from.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chưa được hỗ trợ: " + msg.command()));
        }
    }

    /** {@code MOVE|row|col}. */
    private void move(RemotePlayer from, Message msg) {
        if (msg.argCount() != 2) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "MOVE|row|col"));
            return;
        }
        int row, col;
        try {
            row = Integer.parseInt(msg.arg(0).trim());
            col = Integer.parseInt(msg.arg(1).trim());
        } catch (NumberFormatException e) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "row và col phải là số nguyên"));
            return;
        }
        GameSession session = sessionOf(from);
        if (session != null) session.handleMove(from, row, col);   // OUT_OF_BOARD, NOT_YOUR_TURN… do GameSession báo
    }

    /**
     * {@code DRAW_OFFER}, {@code DRAW_ACCEPT}, {@code DRAW_DECLINE} (không tham số): cầu hòa giữa hai người chơi.
     * Luật (một đề nghị chờ, giới hạn lần, không với máy) nằm trong {@link GameSession}.
     */
    private void draw(RemotePlayer from, Message msg) {
        if (msg.argCount() != 0) {
            from.send(ErrorMessages.error("BAD_MESSAGE", msg.command() + " không có tham số"));
            return;
        }
        GameSession session = sessionOf(from);
        if (session == null) return;
        switch (Command.valueOf(msg.command())) {
            case DRAW_OFFER -> session.handleDrawOffer(from);
            case DRAW_ACCEPT -> session.handleDrawAccept(from);
            default -> session.handleDrawDecline(from);
        }
    }

    /**
     * {@code UNDO_REQUEST}, {@code UNDO_ACCEPT}, {@code UNDO_DECLINE} (không tham số): đi lại. Luật nằm trong
     * {@link GameSession}; đi lại sau khi thua máy mở lại ván nên phòng phải về {@code PLAYING}.
     */
    private void undo(RemotePlayer from, Message msg) {
        if (msg.argCount() != 0) {
            from.send(ErrorMessages.error("BAD_MESSAGE", msg.command() + " không có tham số"));
            return;
        }
        Room room = rooms.findRoomOf(from);
        GameSession session = room != null ? room.getSession() : null;
        if (session == null) {
            from.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào"));
            return;
        }
        boolean wasFinished = session.isFinished();
        switch (Command.valueOf(msg.command())) {
            case UNDO_REQUEST -> session.handleUndoRequest(from);
            case UNDO_ACCEPT -> session.handleUndoAccept(from);
            default -> session.handleUndoDecline(from);
        }
        if (wasFinished && !session.isFinished()) room.setStatus(Room.Status.PLAYING);
    }

    /** {@code SURRENDER}. */
    private void surrender(RemotePlayer from, Message msg) {
        if (msg.argCount() != 0) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "SURRENDER không có tham số"));
            return;
        }
        GameSession session = sessionOf(from);
        if (session != null) session.handleSurrender(from);
    }

    /** {@code PLAY_BOT|level}: người đăng nhập (ở sảnh) hoặc khách bắt đầu ván với máy, người gửi cầm X. */
    private void playBot(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "PLAY_BOT|level"));
            return;
        }
        int level;
        try {
            level = Integer.parseInt(msg.arg(0).trim());
        } catch (NumberFormatException e) {
            level = 0;
        }
        if (level < MIN_LEVEL || level > MAX_LEVEL) {
            from.send(ErrorMessages.error("INVALID_LEVEL", "Mức độ phải từ " + MIN_LEVEL + " đến " + MAX_LEVEL));
            return;
        }
        if (rooms.findRoomOf(from) != null || rooms.findSessionOf(from) != null) {
            from.send(ErrorMessages.error("ALREADY_IN_GAME", "Bạn đang ở trong một phòng hoặc ván"));
            return;
        }

        boolean newGuest = from.getName() == null;
        if (newGuest) from.enterAsGuest(registry.nextGuestName());
        try {
            BotPlayer bot = new BotPlayer(level);
            Room room = rooms.createBotRoom(from, bot, level);
            bot.attach(room.getSession());
        } catch (RuntimeException e) {
            if (newGuest) from.logout();
            System.out.println("[SERVER] Không tạo được ván với máy: " + e);
            from.send(ErrorMessages.error("SERVER_ERROR", "Không tạo được ván với máy"));
        }
    }

    /**
     * {@code REMATCH}: chơi lại cùng phòng, đổi bên (xem {@link GameSession#handleRematch}). Không còn phòng
     * (đối thủ đã rời hoặc rớt mạng) → {@code OPPONENT_GONE}.
     */
    private void rematch(RemotePlayer from, Message msg) {
        if (msg.argCount() != 0) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "REMATCH không có tham số"));
            return;
        }
        Room room = rooms.findRoomOf(from);
        GameSession session = room != null ? room.getSession() : null;
        if (session == null) {
            from.send(ErrorMessages.error("OPPONENT_GONE", "Đối thủ đã rời phòng"));
            return;
        }
        boolean wasFinished = session.isFinished();
        session.handleRematch(from);
        if (wasFinished && !session.isFinished()) room.setStatus(Room.Status.PLAYING);   // ván mới đã bắt đầu
    }

    /**
     * {@code BACK_TO_LOBBY}: rời phòng sau khi ván kết thúc. Phòng bị xóa; đối thủ còn trong phòng người–người nhận
     * {@code OPPONENT_LEFT_ROOM}. Khách nhận {@code BACK_TO_LOGIN} và trở lại chưa đăng nhập; người đã đăng nhập
     * nhận {@code ROOM_LIST} (kể cả khi đối thủ đã rời trước nên phòng không còn).
     */
    private void backToLobby(RemotePlayer from, Message msg) {
        if (msg.argCount() != 0) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "BACK_TO_LOBBY không có tham số"));
            return;
        }
        Room room = rooms.findRoomOf(from);
        if (room == null) {
            if (from.isLoggedIn()) from.send(LobbyMessages.roomList(rooms.encodeRoomList()));
            else from.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào"));
            return;
        }
        GameSession session = room.getSession();
        if (session == null) {
            from.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào"));
            return;
        }
        if (!session.isFinished()) {
            from.send(ErrorMessages.error("IN_GAME", "Ván chưa kết thúc"));
            return;
        }
        session.commitDeferred();   // thua máy còn quyền đi lại: rời ván là lúc chốt kết quả
        rooms.removeRoom(room.getId());
        if (!room.isVsBot()) {
            Player other = from.equals(room.getPlayerX()) ? room.getPlayerO() : room.getPlayerX();
            if (other != null) other.send(GameMessages.opponentLeftRoom());
            for (Player sp : room.getSpectators()) {
                sp.send(GameMessages.opponentLeftRoom());
            }
        }
        room.clearSpectators();
        if (from.isGuest()) {
            from.logout();
            from.send(GameMessages.backToLogin());
        } else {
            from.send(LobbyMessages.roomList(rooms.encodeRoomList()));
        }
    }

    /**
     * {@code CHAT|text}: gửi {@code CHAT_MSG|from|text} cho mọi người trong phòng, kể cả người gửi. Không ở phòng nào
     * hoặc phòng đấu máy → {@code NOT_IN_ROOM}; tin rỗng → {@code BAD_MESSAGE}. Client lạ không thay {@code |}
     * thì các tham số được ghép lại bằng {@code /} để tin vẫn đến và giao thức không bị lệch.
     */
    private void chat(RemotePlayer from, Message msg) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < msg.argCount(); i++) {
            if (i > 0) joined.append('/');
            joined.append(msg.arg(i));
        }
        String text = joined.toString().trim();
        if (text.isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "CHAT|text, tin không được rỗng"));
            return;
        }
        Room room = rooms.findRoomOf(from);
        if (room == null || room.isVsBot()) {
            from.send(ErrorMessages.error("NOT_IN_ROOM", "Bạn không ở trong phòng có người chơi khác"));
            return;
        }
        Message out = GameMessages.chatMsg(from.getName(), text);
        for (Player p : new Player[] { room.getPlayerX(), room.getPlayerO() }) {
            if (p != null && !p.isBot()) p.send(out);
        }
        for (Player sp : room.getSpectators()) {
            sp.send(out);
        }
    }

    /** Ván của người gửi, hoặc null (đã gửi {@code ERROR|NO_GAME}). */
    private GameSession sessionOf(RemotePlayer p) {
        GameSession s = rooms.findSessionOf(p);
        if (s == null) p.send(ErrorMessages.error("NO_GAME", "Bạn không ở trong ván nào đang diễn ra"));
        return s;
    }
}
