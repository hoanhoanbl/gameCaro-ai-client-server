package caro.server;

import caro.server.controller.FriendCommandController;
import caro.server.controller.GameCommandController;
import caro.server.controller.HistoryCommandController;
import caro.server.controller.LobbyCommandController;
import caro.server.model.auth.AuthService;
import caro.server.model.dao.Database;
import caro.server.model.dao.FriendDao;
import caro.server.model.dao.HistoryDao;
import caro.server.model.dao.MatchDao;
import caro.server.model.dao.MySqlMatchRecorder;
import caro.server.model.dao.PlayerDao;
import caro.server.model.player.PlayerRegistry;
import caro.server.model.room.RoomManager;
import caro.server.net.ClientHandler;
import caro.server.net.CommandDispatcher;
import caro.server.net.DiscoveryResponder;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class CaroServer {
    public static void main(String[] args) throws IOException {
        ServerConfig config = ServerConfig.fromArgs(args);

        Database db = new Database();
        System.out.println(db.isAvailable()
                ? "[DB] Kết nối MySQL (XAMPP) thành công."
                : "[DB] Không có MySQL: đăng nhập/đăng ký sẽ bị từ chối.");

        PlayerDao playerDao = new PlayerDao(db);
        AuthService auth = new AuthService(playerDao);
        MatchDao matchDao = new MatchDao(db);
        matchDao.ensureTable();
        FriendDao friendDao = new FriendDao(db);
        friendDao.ensureTable();
        HistoryDao historyDao = new HistoryDao(db);
        historyDao.ensureTable();
        RoomManager rooms = new RoomManager(new MySqlMatchRecorder(db));
        Runtime.getRuntime().addShutdownHook(new Thread(rooms::commitPendingResults, "CaroServer-commit-results"));
        PlayerRegistry registry = new PlayerRegistry();
        CommandDispatcher dispatcher = new CommandDispatcher(auth, rooms, registry, matchDao);
        dispatcher.register(new GameCommandController(rooms));
        dispatcher.register(new LobbyCommandController(rooms, registry));
        FriendCommandController friendController = new FriendCommandController(playerDao, friendDao, registry, rooms);
        dispatcher.register(friendController);
        dispatcher.setOnPresenceChanged(friendController::notifyFriendsStatusChanged);
        dispatcher.register(new HistoryCommandController(playerDao, historyDao, matchDao));

        Thread udpThread = new Thread(new DiscoveryResponder(config.port), "CaroServer-UDP-Discovery");
        udpThread.setDaemon(true);
        udpThread.start();

        try (ServerSocket server = new ServerSocket(config.port)) {
            System.out.println("[SERVER] Đang lắng nghe cổng " + config.port + "...");
            while (true) {
                Socket socket = server.accept();
                System.out.println("[SERVER] Kết nối mới: " + socket.getRemoteSocketAddress());
                new Thread(new ClientHandler(socket, dispatcher), "client-" + socket.getPort()).start();
            }
        }
    }
}
