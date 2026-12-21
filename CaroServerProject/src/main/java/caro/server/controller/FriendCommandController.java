package caro.server.controller;

import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.server.messages.ErrorMessages;
import caro.server.messages.FriendMessages;
import caro.server.model.dao.FriendDao;
import caro.server.model.dao.FriendDao.RequestResult;
import caro.server.model.dao.PlayerDao;
import caro.server.model.dao.PlayerDao.PlayerRecord;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Controller xử lý các lệnh kết bạn theo email và mời bạn vào phòng:
 * {@code ADD_FRIEND}, {@code ACCEPT_FRIEND}, {@code LIST_FRIENDS}, {@code INVITE_FRIEND}.
 */
public class FriendCommandController implements CommandController {
    private static final Set<Command> COMMANDS = EnumSet.of(
            Command.ADD_FRIEND,
            Command.ACCEPT_FRIEND,
            Command.LIST_FRIENDS,
            Command.INVITE_FRIEND
    );

    private final PlayerDao playerDao;
    private final FriendDao friendDao;
    private final PlayerRegistry registry;
    private final RoomManager rooms;

    public FriendCommandController(PlayerDao playerDao, FriendDao friendDao,
                                   PlayerRegistry registry, RoomManager rooms) {
        this.playerDao = Objects.requireNonNull(playerDao, "playerDao");
        this.friendDao = Objects.requireNonNull(friendDao, "friendDao");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.rooms = Objects.requireNonNull(rooms, "rooms");
    }

    @Override
    public Set<Command> commands() {
        return COMMANDS;
    }

    @Override
    public void handle(RemotePlayer from, Message msg) {
        switch (Command.valueOf(msg.command())) {
            case ADD_FRIEND -> addFriend(from, msg);
            case ACCEPT_FRIEND -> acceptFriend(from, msg);
            case LIST_FRIENDS -> listFriends(from);
            case INVITE_FRIEND -> inviteFriend(from, msg);
            default -> from.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chưa được hỗ trợ: " + msg.command()));
        }
    }

    private void addFriend(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1 || msg.arg(0).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "ADD_FRIEND|email"));
            return;
        }
        String email = msg.arg(0).trim();
        try {
            Optional<PlayerRecord> fromOpt = playerDao.findByUsername(from.getName());
            Optional<PlayerRecord> targetOpt = playerDao.findByEmail(email);
            if (fromOpt.isEmpty()) {
                from.send(ErrorMessages.error("NOT_LOGGED_IN", "Không tìm thấy tài khoản của bạn"));
                return;
            }
            if (targetOpt.isEmpty()) {
                from.send(ErrorMessages.error("FRIEND_NOT_FOUND", "Không tìm thấy người chơi nào có email: " + email));
                return;
            }
            PlayerRecord me = fromOpt.get();
            PlayerRecord target = targetOpt.get();
            if (me.id() == target.id()) {
                from.send(ErrorMessages.error("CANNOT_ADD_SELF", "Không thể tự kết bạn với chính mình"));
                return;
            }

            RequestResult res = friendDao.sendRequest(me.id(), target.id());
            switch (res) {
                case ALREADY_FRIENDS -> from.send(ErrorMessages.error("ALREADY_FRIENDS", "Hai bạn đã là bạn bè!"));
                case ALREADY_PENDING -> from.send(ErrorMessages.error("ALREADY_PENDING", "Bạn đã gửi lời mời trước đó rồi!"));
                case AUTO_ACCEPTED -> {
                    from.send(FriendMessages.friendAdded(target.username()));
                    sendFriendListQuietly(from, me.id());
                    registry.find(target.username()).ifPresent(tp -> {
                        tp.send(FriendMessages.friendAdded(me.username()));
                        sendFriendListQuietly(tp, target.id());
                    });
                }
                case SENT -> {
                    sendFriendListQuietly(from, me.id());
                    registry.find(target.username()).ifPresent(tp -> {
                        tp.send(FriendMessages.friendRequest(me.username(), me.email()));
                        sendFriendListQuietly(tp, target.id());
                    });
                }
            }
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi ADD_FRIEND: " + e.getMessage());
            from.send(ErrorMessages.error("DB_UNAVAILABLE", "Không thể kết nối CSDL để kết bạn"));
        }
    }

    private void acceptFriend(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1 || msg.arg(0).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "ACCEPT_FRIEND|username"));
            return;
        }
        String senderName = msg.arg(0).trim();
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(from.getName());
            Optional<PlayerRecord> senderOpt = playerDao.findByUsername(senderName);
            if (meOpt.isEmpty() || senderOpt.isEmpty()) {
                from.send(ErrorMessages.error("FRIEND_NOT_FOUND", "Không tìm thấy người chơi: " + senderName));
                return;
            }
            PlayerRecord me = meOpt.get();
            PlayerRecord sender = senderOpt.get();
            boolean accepted = friendDao.acceptRequest(me.id(), sender.id());
            if (!accepted) {
                from.send(ErrorMessages.error("REQUEST_NOT_FOUND", "Không có lời mời kết bạn nào từ " + senderName));
                return;
            }
            from.send(FriendMessages.friendAdded(sender.username()));
            sendFriendListQuietly(from, me.id());

            registry.find(sender.username()).ifPresent(sp -> {
                sp.send(FriendMessages.friendAdded(me.username()));
                sendFriendListQuietly(sp, sender.id());
            });
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi ACCEPT_FRIEND: " + e.getMessage());
            from.send(ErrorMessages.error("DB_UNAVAILABLE", "Lỗi CSDL khi chấp nhận kết bạn"));
        }
    }

    private void listFriends(RemotePlayer from) {
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(from.getName());
            if (meOpt.isEmpty()) {
                from.send(FriendMessages.friendList("", ""));
                return;
            }
            sendFriendList(from, meOpt.get().id());
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi LIST_FRIENDS: " + e.getMessage());
            from.send(FriendMessages.friendList("", ""));
        }
    }

    private void inviteFriend(RemotePlayer from, Message msg) {
        if (msg.argCount() != 2 || msg.arg(0).trim().isEmpty() || msg.arg(1).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "INVITE_FRIEND|friendUsername|roomId"));
            return;
        }
        String friendName = msg.arg(0).trim();
        String roomId = msg.arg(1).trim();

        Room room = rooms.findRoomById(roomId);
        if (room == null || !room.hasPlayer(from) || !room.isWaiting()) {
            from.send(ErrorMessages.error("ROOM_NOT_FOUND", "Phòng " + roomId + " không tồn tại hoặc không ở trạng thái chờ"));
            return;
        }

        Optional<RemotePlayer> targetOpt = registry.find(friendName);
        if (targetOpt.isEmpty()) {
            from.send(ErrorMessages.error("FRIEND_OFFLINE", friendName + " hiện đang ngoại tuyến"));
            return;
        }
        RemotePlayer target = targetOpt.get();
        if (rooms.findRoomOf(target) != null) {
            from.send(ErrorMessages.error("FRIEND_BUSY", friendName + " đang ở trong một phòng hoặc ván khác"));
            return;
        }

        room.invite(target.getName());
        target.send(FriendMessages.roomInvite(room.getId(), from.getName()));
    }

    private void sendFriendListQuietly(RemotePlayer player, int userId) {
        try {
            sendFriendList(player, userId);
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi gửi danh sách bạn bè: " + e.getMessage());
        }
    }

    /**
     * Đẩy lại {@code FRIEND_LIST} cho tất cả bạn bè đang online của {@code username}
     * khi người này vừa đăng nhập, đăng xuất hoặc mất kết nối (đồng bộ [Online]/[Offline] tức thì).
     */
    public void notifyFriendsStatusChanged(String username) {
        if (username == null || username.isBlank()) return;
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(username);
            if (meOpt.isEmpty()) return;
            List<PlayerRecord> friends = friendDao.listFriends(meOpt.get().id());
            for (PlayerRecord f : friends) {
                registry.find(f.username()).ifPresent(fp -> sendFriendListQuietly(fp, f.id()));
            }
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi đồng bộ trạng thái bạn bè cho " + username + ": " + e.getMessage());
        }
    }

    private void sendFriendList(RemotePlayer player, int userId) throws SQLException {
        List<PlayerRecord> friends = friendDao.listFriends(userId);
        List<PlayerRecord> requests = friendDao.listPendingRequests(userId);

        List<String> friendTokens = new ArrayList<>();
        for (PlayerRecord f : friends) {
            String status = registry.find(f.username()).isPresent() ? "ONLINE" : "OFFLINE";
            String email = f.email() != null ? f.email().replace(':', '_').replace(';', '_') : "";
            friendTokens.add(f.username() + ":" + email + ":" + status);
        }

        List<String> reqTokens = new ArrayList<>();
        for (PlayerRecord r : requests) {
            String email = r.email() != null ? r.email().replace(':', '_').replace(';', '_') : "";
            reqTokens.add(r.username() + ":" + email);
        }

        player.send(FriendMessages.friendList(String.join(";", friendTokens), String.join(";", reqTokens)));
    }
}
