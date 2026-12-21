package caro.server.model.room;

import caro.common.model.GameResult;
import caro.server.model.dao.MatchRecorder;
import caro.server.model.dao.NoOpMatchRecorder;
import caro.server.model.game.GameEndListener;
import caro.server.model.game.GameSession;
import caro.server.model.game.GameSessionFactory;
import caro.server.model.player.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Quản lý danh sách phòng chơi (FE-07, FE-08, FE-06).
 * Cài {@link GameEndListener} để cập nhật trạng thái phòng khi ván kết thúc.
 */
public class RoomManager implements GameEndListener {
    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final AtomicInteger idCounter = new AtomicInteger();
    private final MatchRecorder recorder;

    public RoomManager() {
        this(new NoOpMatchRecorder());
    }

    public RoomManager(MatchRecorder recorder) {
        this.recorder = recorder != null ? recorder : new NoOpMatchRecorder();
    }

    public Room createRoom(Player creator) {
        return createRoom(creator, false);
    }

    public Room createRoom(Player creator, boolean privateRoom) {
        String id = "R" + idCounter.incrementAndGet();
        Room room = new Room(id, creator, privateRoom);
        rooms.put(id, room);
        return room;
    }

    /**
     * Tạo phòng ẩn cho ván đấu với Bot (FE-18 / 3.P.0).
     * Phòng có {@code vsBot = true} nên không xuất hiện trong {@link #encodeRoomList()}.
     * Nếu người chơi là khách ({@code human.isGuest()}) thì dùng {@link NoOpMatchRecorder} để không ghi CSDL.
     */
    public Room createBotRoom(Player human, Player bot, int level) {
        String id = "BOT_" + idCounter.incrementAndGet();
        Room room = new Room(id, human, bot, true, level);
        MatchRecorder effectiveRecorder = (human.isGuest() || bot.isGuest()) ? new NoOpMatchRecorder() : recorder;
        GameSession session = GameSessionFactory.create(id, human, bot, this, effectiveRecorder);
        room.setSession(session);
        rooms.put(id, room);
        session.start();
        return room;
    }

    /**
     * Bắt đầu ván đấu giữa 2 người chơi qua GameSessionFactory (FE-08).
     * Gán session vào phòng, cập nhật trạng thái phòng sang PLAYING, và kích hoạt session.start()
     * để gửi GAME_START cho cả hai người chơi.
     */
    public GameSession startGame(Room room, Player playerO) {
        synchronized (room) {
            if (room.isFull() || !room.isWaiting()) {
                throw new IllegalStateException("Phòng " + room.getId() + " đã đầy hoặc không ở trạng thái chờ");
            }
            room.setPlayerO(playerO);
            room.setStatus(Room.Status.PLAYING);
            GameSession session = GameSessionFactory.create(room.getId(), room.getPlayerX(), playerO, this, recorder);
            room.setSession(session);
            session.start();
            return session;
        }
    }

    /**
     * Xử lý khi người chơi mất kết nối (FE-06).
     * 1. Tìm phòng của người chơi.
     * 2. Nếu phòng có ván đấu đang diễn ra: gọi {@code session.handleDisconnect(p)} để xử lý đối thủ thắng (LEFT).
     * 3. Xóa phòng khỏi danh sách quản lý.
     *
     * @param p người chơi bị mất kết nối
     * @return phòng đã được dọn dẹp, hoặc null nếu người chơi không ở trong phòng nào
     */
    public Room onDisconnect(Player p) {
        Room specRoom = findSpectatingRoomOf(p);
        if (specRoom != null) {
            specRoom.removeSpectator(p);
            GameSession specSession = specRoom.getSession();
            if (specSession != null) {
                specSession.removeSpectator(p);
            }
            return null;
        }

        Room r = findRoomOf(p);
        if (r == null) {
            GameSession session = findSessionOf(p);
            if (session != null) {
                session.handleDisconnect(p);
            }
            return null;
        }

        GameSession session = r.getSession();
        if (session != null) {
            session.handleDisconnect(p);   // ván đã kết thúc: chỉ chốt kết quả đang chờ ghi
        }
        removeRoom(r.getId());
        return r;
    }

    public Room findRoomById(String id) {
        if (id == null) return null;
        return rooms.get(id);
    }

    public Room findRoomOf(Player p) {
        if (p == null) return null;
        for (Room r : rooms.values()) {
            if (r.hasPlayer(p)) return r;
        }
        return null;
    }

    public Room findSpectatingRoomOf(Player p) {
        if (p == null) return null;
        for (Room r : rooms.values()) {
            if (r.hasSpectator(p)) return r;
        }
        return null;
    }

    public GameSession findSessionOf(Player p) {
        Room r = findRoomOf(p);
        return r != null ? r.getSession() : null;
    }

    public void removeRoom(String id) {
        if (id != null) rooms.remove(id);
    }

    public Collection<Room> allRooms() {
        return rooms.values();
    }

    /**
     * Danh sách phòng ở sảnh (chỉ hiện phòng công khai, không hiện phòng bot ẩn hoặc phòng riêng tư mời bạn).
     * Định dạng theo mục 10.3: id:chủ_phòng:trạng_thái;… (rỗng nếu không có phòng nào).
     */
    public String encodeRoomList() {
        List<String> list = new ArrayList<>();
        for (Room r : rooms.values()) {
            if (!r.isVsBot() && !r.isPrivate()) {
                list.add(r.encode());
            }
        }
        return String.join(";", list);
    }

    /** Chốt mọi kết quả còn chờ ghi lịch sử (server tắt có kiểm soát). */
    public void commitPendingResults() {
        for (Room r : rooms.values()) {
            GameSession s = r.getSession();
            if (s != null) s.commitDeferred();
        }
    }

    @Override
    public void onGameEnded(GameSession session, GameResult result) {
        if (session == null) return;
        for (Room r : rooms.values()) {
            if (r.getSession() == session) {
                r.setStatus(Room.Status.FINISHED);
                break;
            }
        }
    }
}
