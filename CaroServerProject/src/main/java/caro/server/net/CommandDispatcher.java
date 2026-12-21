package caro.server.net;

import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.server.controller.CommandController;
import caro.server.messages.AuthMessages;
import caro.server.messages.ErrorMessages;
import caro.server.messages.LobbyMessages;
import caro.server.model.auth.AuthService;
import caro.server.model.auth.AuthService.AuthException;
import caro.server.model.dao.MatchDao;
import caro.server.model.dao.MatchDao.PlayerStats;
import caro.server.model.dao.PlayerDao.PlayerRecord;
import caro.server.model.game.GameSession;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;

import java.sql.SQLException;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Nhận lệnh từ client, kiểm tra quyền theo trạng thái người gửi, gọi service/controller tương ứng. */
public class CommandDispatcher {
    private final AuthService auth;
    private final RoomManager rooms;
    private final PlayerRegistry registry;
    private final MatchDao matchDao;
    private final Map<Command, CommandController> controllers = new EnumMap<>(Command.class);
    private volatile Consumer<String> onPresenceChanged;

    public CommandDispatcher(AuthService auth, RoomManager rooms, PlayerRegistry registry) {
        this(auth, rooms, registry, null);
    }

    public CommandDispatcher(AuthService auth, RoomManager rooms, PlayerRegistry registry, MatchDao matchDao) {
        this.auth = auth;
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.matchDao = matchDao;
    }

    /** Đăng ký callback khi có người chơi đăng nhập / đăng xuất / mất kết nối (để đồng bộ bạn bè online/offline). */
    public void setOnPresenceChanged(Consumer<String> onPresenceChanged) {
        this.onPresenceChanged = onPresenceChanged;
    }

    private void notifyPresence(String username) {
        Consumer<String> cb = this.onPresenceChanged;
        if (cb != null && username != null) {
            cb.accept(username);
        }
    }

    /** @return false nếu server nên đóng kết nối (lệnh QUIT). */
    public boolean dispatch(RemotePlayer p, Message msg) {
        Command cmd;
        try {
            cmd = Command.valueOf(msg.command());
        } catch (IllegalArgumentException e) {
            p.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh không xác định"));
            return true;
        }
        if (!Permissions.isClientCommand(cmd)) {
            p.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chỉ server được gửi: " + cmd));
            return true;
        }
        if (!Permissions.allowed(stateOf(p), cmd)) {
            p.send(ErrorMessages.error("NOT_LOGGED_IN", "Bạn chưa đăng nhập"));
            return true;
        }

        switch (cmd) {
            case PING -> p.send(LobbyMessages.pong());
            case QUIT -> { return false; }
            case REGISTER -> register(p, msg);
            case LOGIN -> login(p, msg);
            case LOGOUT -> logout(p);
            default -> {
                CommandController c = controllers.get(cmd);
                if (c != null) c.handle(p, msg);
                else p.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chưa được hỗ trợ: " + cmd));
            }
        }
        return true;
    }

    /** Trạng thái người gửi xét theo bảng quyền. */
    Permissions.State stateOf(RemotePlayer p) {
        if (p.isLoggedIn()) return Permissions.State.LOGGED_IN;
        if (p.isGuest() && rooms.findSessionOf(p) != null) return Permissions.State.GUEST_IN_BOT_GAME;
        return Permissions.State.ANONYMOUS;
    }

    /** Đăng ký một controller cho các lệnh của nó. Mỗi lệnh chỉ thuộc một controller. */
    public void register(CommandController c) {
        for (Command cmd : c.commands()) {
            CommandController old = controllers.putIfAbsent(cmd, c);
            if (old != null) {
                throw new IllegalStateException("Lệnh " + cmd + " đã được " + old.getClass().getSimpleName() + " xử lý");
            }
        }
    }

    private void register(RemotePlayer p, Message msg) {
        if (p.isLoggedIn()) { p.send(ErrorMessages.error("ALREADY_LOGGED_IN", "Bạn đã đăng nhập")); return; }
        if (msg.argCount() < 2 || msg.argCount() > 3) {
            p.send(ErrorMessages.error("BAD_MESSAGE", "REGISTER|username|password[|email]"));
            return;
        }
        try {
            String email = msg.argCount() == 3 ? msg.arg(2) : null;
            auth.register(msg.arg(0), msg.arg(1), email);
            p.send(AuthMessages.registered(msg.arg(0)));
            System.out.println("[AUTH] Đăng ký: " + msg.arg(0));
        } catch (AuthException e) {
            p.send(ErrorMessages.error(e.code(), "Đăng ký thất bại"));
        }
    }

    private void login(RemotePlayer p, Message msg) {
        if (p.isLoggedIn()) { p.send(ErrorMessages.error("ALREADY_LOGGED_IN", "Bạn đã đăng nhập")); return; }
        if (msg.argCount() != 2) { p.send(ErrorMessages.error("BAD_MESSAGE", "LOGIN|username|password")); return; }
        try {
            PlayerRecord record = auth.authenticate(msg.arg(0), msg.arg(1));
            p.login(record.username());
            registry.add(p);
            PlayerStats stats = new PlayerStats(0, 0, 0);
            if (matchDao != null) {
                try {
                    stats = matchDao.getStats(record.id());
                } catch (SQLException e) {
                    System.out.println("[DB] Không đọc được thống kê cho " + record.username() + ": " + e.getMessage());
                }
            }
            p.send(AuthMessages.welcome(record.username(), record.email(), stats.wins(), stats.losses(), stats.draws()));
            p.send(LobbyMessages.roomList(rooms.encodeRoomList()));
            System.out.println("[AUTH] Đăng nhập: " + record.username());
            notifyPresence(record.username());
        } catch (AuthException e) {
            p.send(ErrorMessages.error(e.code(), "Đăng nhập thất bại"));
        }
    }

    private void logout(RemotePlayer p) {
        if (rooms.findRoomOf(p) != null || rooms.findSessionOf(p) != null) {
            p.send(ErrorMessages.error("IN_GAME", "Hãy rời phòng/ván trước khi đăng xuất"));
            return;
        }
        String username = p.getName();
        auth.logout(username);
        registry.remove(p);
        System.out.println("[AUTH] Đăng xuất: " + username);
        p.logout();
        p.send(AuthMessages.loggedOut());
        notifyPresence(username);
    }

    /**
     * Gọi khi socket đóng: dọn phòng/kết thúc ván (đối thủ thắng {@code LEFT}), dọn registry,
     * dọn trạng thái đăng nhập trong AuthService để tài khoản được đăng nhập lại ngay (FE-06, T-02e, T-10, T-11).
     */
    public void onDisconnect(RemotePlayer p) {
        Room r = rooms.onDisconnect(p);
        if (r != null) {
            String encoded = rooms.encodeRoomList();
            for (RemotePlayer online : registry.online()) {
                if (online != p && rooms.findRoomOf(online) == null) {
                    online.send(LobbyMessages.roomList(encoded));
                }
            }
        }

        registry.remove(p);
        if (p.isLoggedIn()) {
            String username = p.getName();
            auth.logout(username);
            System.out.println("[AUTH] Mất kết nối, dọn tài khoản: " + username);
            notifyPresence(username);
        }
    }
}
