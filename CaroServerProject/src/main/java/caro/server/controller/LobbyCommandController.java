package caro.server.controller;

import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.server.messages.ErrorMessages;
import caro.server.messages.LobbyMessages;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.player.RemotePlayer;
import caro.server.model.room.Room;
import caro.server.model.room.RoomManager;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Controller xử lý các lệnh sảnh/phòng ở GĐ2 (FE-07, FE-08, FE-06).
 * Xử lý: {@code LIST_ROOMS}, {@code CREATE_ROOM}, {@code JOIN_ROOM}, {@code LEAVE_ROOM}, {@code PING}, {@code QUIT}.
 */
public class LobbyCommandController implements CommandController {
    private static final Set<Command> COMMANDS = EnumSet.of(
            Command.LIST_ROOMS,
            Command.CREATE_ROOM,
            Command.JOIN_ROOM,
            Command.LEAVE_ROOM,
            Command.SPECTATE_ROOM,
            Command.LEAVE_SPECTATE,
            Command.PING,
            Command.QUIT
    );

    private final RoomManager rooms;
    private final PlayerRegistry registry;

    public LobbyCommandController(RoomManager rooms, PlayerRegistry registry) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    @Override
    public Set<Command> commands() {
        return COMMANDS;
    }

    @Override
    public void handle(RemotePlayer from, Message msg) {
        switch (Command.valueOf(msg.command())) {
            case LIST_ROOMS -> listRooms(from);
            case CREATE_ROOM -> createRoom(from, msg);
            case JOIN_ROOM -> joinRoom(from, msg);
            case LEAVE_ROOM -> leaveRoom(from);
            case SPECTATE_ROOM -> spectateRoom(from, msg);
            case LEAVE_SPECTATE -> leaveSpectate(from);
            case PING -> from.send(LobbyMessages.pong());
            case QUIT -> { /* Đã được CommandDispatcher xử lý trả về false để ngắt socket */ }
            default -> from.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chưa được hỗ trợ: " + msg.command()));
        }
    }

    private void listRooms(RemotePlayer from) {
        from.send(LobbyMessages.roomList(rooms.encodeRoomList()));
    }

    private void createRoom(RemotePlayer from, Message msg) {
        if (rooms.findRoomOf(from) != null || rooms.findSpectatingRoomOf(from) != null) {
            from.send(ErrorMessages.error("ALREADY_IN_ROOM", "Bạn đang ở trong phòng"));
            return;
        }
        boolean isPrivate = msg.argCount() >= 1 && "PRIVATE".equalsIgnoreCase(msg.arg(0).trim());
        Room room = rooms.createRoom(from, isPrivate);
        from.send(LobbyMessages.roomCreated(room.getId()));

        // Chỉ phát danh sách phòng nếu là phòng công khai
        if (!isPrivate) {
            broadcastRoomList();
        }
    }

    private void joinRoom(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1 || msg.arg(0).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "JOIN_ROOM|roomId"));
            return;
        }
        if (rooms.findRoomOf(from) != null || rooms.findSpectatingRoomOf(from) != null) {
            from.send(ErrorMessages.error("ALREADY_IN_ROOM", "Bạn đang ở trong phòng"));
            return;
        }
        String roomId = msg.arg(0).trim();
        Room room = rooms.findRoomById(roomId);
        if (room == null || room.isVsBot()) {
            from.send(ErrorMessages.error("ROOM_NOT_FOUND", "Không tìm thấy phòng " + roomId));
            return;
        }
        synchronized (room) {
            if (room.isPrivate() && !room.isInvited(from.getName())) {
                from.send(ErrorMessages.error("ROOM_PRIVATE", "Đây là phòng riêng tư, bạn chưa được mời vào phòng này"));
                return;
            }
            if (room.isFull() || !room.isWaiting()) {
                from.send(ErrorMessages.error("ROOM_FULL", "Phòng đã đầy hoặc đang trong ván"));
                return;
            }
            // Tạo GameSession qua factory và gửi GAME_START cho cả 2 người chơi
            rooms.startGame(room, from);
        }
        if (!room.isPrivate()) {
            broadcastRoomList();
        }
    }

    private void leaveRoom(RemotePlayer from) {
        Room room = rooms.findRoomOf(from);
        if (room == null) {
            from.send(ErrorMessages.error("NOT_IN_ROOM", "Bạn không ở trong phòng nào"));
            return;
        }
        if (!room.isWaiting()) {
            from.send(ErrorMessages.error("IN_GAME", "Phòng đang trong ván đấu"));
            return;
        }
        rooms.removeRoom(room.getId());
        from.send(LobbyMessages.roomLeft());
        if (!room.isPrivate()) {
            broadcastRoomList();
        }
    }

    private void spectateRoom(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1 || msg.arg(0).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "SPECTATE_ROOM|roomId"));
            return;
        }
        if (rooms.findRoomOf(from) != null || rooms.findSpectatingRoomOf(from) != null) {
            from.send(ErrorMessages.error("ALREADY_IN_ROOM", "Bạn đang ở trong phòng"));
            return;
        }
        String roomId = msg.arg(0).trim();
        Room room = rooms.findRoomById(roomId);
        if (room == null || room.isVsBot()) {
            from.send(ErrorMessages.error("ROOM_NOT_FOUND", "Không tìm thấy phòng " + roomId));
            return;
        }
        if (room.isPrivate()) {
            from.send(ErrorMessages.error("ROOM_PRIVATE", "Phòng riêng tư không hỗ trợ khán giả"));
            return;
        }
        synchronized (room) {
            if (room.getStatus() != Room.Status.PLAYING || room.getSession() == null || room.getSession().isFinished()) {
                from.send(ErrorMessages.error("ROOM_NOT_PLAYING", "Phòng này hiện chưa bắt đầu hoặc đã kết thúc"));
                return;
            }
            room.addSpectator(from);
            room.getSession().addSpectator(from);
        }
    }

    private void leaveSpectate(RemotePlayer from) {
        Room room = rooms.findSpectatingRoomOf(from);
        if (room != null) {
            room.removeSpectator(from);
            if (room.getSession() != null) {
                room.getSession().removeSpectator(from);
            }
        }
        from.send(LobbyMessages.roomList(rooms.encodeRoomList()));
    }

    public void broadcastRoomList() {
        String encoded = rooms.encodeRoomList();
        for (RemotePlayer p : registry.online()) {
            if (rooms.findRoomOf(p) == null && rooms.findSpectatingRoomOf(p) == null) {
                p.send(LobbyMessages.roomList(encoded));
            }
        }
    }
}
