package caro.client.controller;

import caro.client.app.SceneManager;
import caro.client.app.Screen;
import caro.client.model.ClientSession;
import caro.client.model.FriendInfo;
import caro.client.model.GameInfo;
import caro.client.model.HistoryItem;
import caro.client.model.LobbyModel;
import caro.client.model.RoomInfo;
import caro.client.model.User;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;

import java.util.Optional;

/**
 * Controller màn hình Sảnh (FE-07, FE-21, Kết bạn qua Email & Mời bạn).
 */
public class LobbyController {

    @FXML private Label welcomeLabel;
    @FXML private TableView<RoomInfo> roomsTable;
    @FXML private TableColumn<RoomInfo, String> roomIdCol;
    @FXML private TableColumn<RoomInfo, String> ownerCol;
    @FXML private TableColumn<RoomInfo, String> statusCol;
    @FXML private ComboBox<String> difficultyComboBox;
    @FXML private Label messageLabel;
    @FXML private Label winsLabel;
    @FXML private Label lossesLabel;
    @FXML private Label drawsLabel;
    @FXML private Label totalMatchesLabel;

    @FXML private TextField emailFriendField;
    @FXML private VBox pendingRequestsBox;
    @FXML private ListView<FriendInfo> requestsListView;
    @FXML private ListView<FriendInfo> friendsListView;

    @FXML private TableView<HistoryItem> historyTable;
    @FXML private TableColumn<HistoryItem, String> histOpponentCol;
    @FXML private TableColumn<HistoryItem, String> histSymbolCol;
    @FXML private TableColumn<HistoryItem, String> histResultCol;
    @FXML private TableColumn<HistoryItem, String> histReasonCol;
    @FXML private TableColumn<HistoryItem, String> histMovesCol;
    @FXML private TableColumn<HistoryItem, String> histTimeCol;

    private final LobbyModel lobbyModel = new LobbyModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();
    private String pendingInviteFriend;

    @FXML
    public void initialize() {
        ClientSession session = ClientSession.get();
        User user = session.getUser();
        if (user != null) {
            String emailStr = (user.getEmail() != null && !user.getEmail().isBlank()) ? " (" + user.getEmail() + ")" : "";
            welcomeLabel.setText("Xin chào: " + user.getName() + emailStr + (session.isGuest() ? " [Khách]" : ""));
            winsLabel.setText(String.valueOf(user.getWins()));
            lossesLabel.setText(String.valueOf(user.getLosses()));
            drawsLabel.setText(String.valueOf(user.getDraws()));
            totalMatchesLabel.setText(user.getTotalMatches() + " trận");
        } else if (session.playerName() != null) {
            welcomeLabel.setText("Xin chào: " + session.playerName() + (session.isGuest() ? " [Khách]" : ""));
        }

        // Cấu hình bảng danh sách phòng
        roomIdCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getId()));
        ownerCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getOwner()));
        statusCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getStatusDisplay()));
        roomsTable.setItems(lobbyModel.getRooms());

        // Nhấp đúp chuột vào phòng để vào nhanh
        roomsTable.setRowFactory(tv -> {
            TableRow<RoomInfo> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    handleJoinRoom();
                }
            });
            return row;
        });

        // Cấu hình danh sách bạn bè & lời mời kết bạn
        friendsListView.setItems(lobbyModel.getFriends());
        friendsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendInfo item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayText());
            }
        });

        requestsListView.setItems(lobbyModel.getPendingRequests());
        requestsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendInfo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String email = (item.email() != null && !item.email().isBlank()) ? " (" + item.email() + ")" : "";
                    setText("🔔 " + item.username() + email);
                }
            }
        });

        // Cấu hình bảng lịch sử đấu
        histOpponentCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getOpponentDisplay()));
        histSymbolCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().mySymbol()));
        histResultCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResultDisplay()));
        histReasonCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getReasonDisplay()));
        histMovesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().moveCount())));
        histTimeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().playedAt()));
        historyTable.setItems(lobbyModel.getHistory());

        // Cấu hình danh sách độ khó bot
        difficultyComboBox.setItems(FXCollections.observableArrayList(
                "1 - Dễ (Heuristic)",
                "2 - Trung bình (Minimax)",
                "3 - Khó (Alpha-Beta)"
        ));
        difficultyComboBox.getSelectionModel().select(0);

        // Đăng ký nhận thông điệp từ MessageBus gắn với vòng đời màn hình
        subscriptions
                .on(Command.ROOM_LIST, this::onRoomList)
                .on(Command.ROOM_CREATED, this::onRoomCreated)
                .on(Command.GAME_START, this::onGameStart)
                .on(Command.LOGGED_OUT, this::onLoggedOut)
                .on(Command.FRIEND_LIST, this::onFriendList)
                .on(Command.FRIEND_REQUEST, this::onFriendRequest)
                .on(Command.FRIEND_ADDED, this::onFriendAdded)
                .on(Command.ROOM_INVITE, this::onRoomInvite)
                .on(Command.HISTORY_LIST, this::onHistoryList)
                .on(Command.HISTORY_DELETED, this::onHistoryDeleted)
                .on(Command.ERROR, this::onError)
                .bindTo(roomsTable);

        // Tự động yêu cầu danh sách phòng, bạn bè và lịch sử đấu khi vào sảnh
        handleRefresh();
        handleRefreshFriends();
        handleRefreshHistory();
    }

    @FXML
    public void handlePlayWithFriendMode() {
        messageLabel.setText("");
        ClientSession.get().send(new Message(Command.CREATE_ROOM.name(), "PRIVATE"));
    }

    @FXML
    public void handleCreateRoom() {
        messageLabel.setText("");
        ClientSession.get().send(new Message("CREATE_ROOM"));
    }

    @FXML
    public void handleJoinRoom() {
        messageLabel.setStyle("-fx-text-fill: #e53e3e;");
        RoomInfo selected = roomsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setText("Vui lòng chọn một phòng trong danh sách!");
            return;
        }
        if (!selected.isWaiting()) {
            messageLabel.setText("Phòng " + selected.getId() + " hiện đã đầy hoặc đang thi đấu!");
            return;
        }
        messageLabel.setText("");
        ClientSession.get().send(new Message("JOIN_ROOM", selected.getId()));
    }

    @FXML
    public void handleRefresh() {
        ClientSession.get().send(new Message("LIST_ROOMS"));
    }

    @FXML
    public void handlePlayWithBot(MouseEvent event) {
        if (isInsideNode(event.getTarget(), difficultyComboBox)) {
            return;
        }
        int level = difficultyComboBox.getSelectionModel().getSelectedIndex() + 1;
        messageLabel.setStyle("-fx-text-fill: #3182ce;");
        messageLabel.setText("Đang khởi tạo ván đấu với máy (Độ khó: " + level + ")...");
        ClientSession.get().send(new Message("PLAY_BOT", String.valueOf(level)));
    }

    private static boolean isInsideNode(Object target, Node container) {
        if (!(target instanceof Node n)) return false;
        while (n != null) {
            if (n == container) return true;
            n = n.getParent();
        }
        return false;
    }

    @FXML
    public void handleAddFriend() {
        String email = emailFriendField.getText().trim();
        if (email.isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #e53e3e;");
            messageLabel.setText("Vui lòng nhập email của người chơi cần kết bạn!");
            emailFriendField.requestFocus();
            return;
        }
        messageLabel.setStyle("-fx-text-fill: #3182ce;");
        messageLabel.setText("Đang gửi lời mời kết bạn tới " + email + "...");
        ClientSession.get().send(new Message(Command.ADD_FRIEND.name(), email));
        emailFriendField.clear();
    }

    @FXML
    public void handleAcceptFriend() {
        FriendInfo selected = requestsListView.getSelectionModel().getSelectedItem();
        if (selected == null && !lobbyModel.getPendingRequests().isEmpty()) {
            selected = lobbyModel.getPendingRequests().get(0);
        }
        if (selected == null) {
            messageLabel.setStyle("-fx-text-fill: #e53e3e;");
            messageLabel.setText("Vui lòng chọn một lời mời kết bạn!");
            return;
        }
        ClientSession.get().send(new Message(Command.ACCEPT_FRIEND.name(), selected.username()));
    }

    @FXML
    public void handleRefreshFriends() {
        if (!ClientSession.get().isGuest()) {
            ClientSession.get().send(new Message(Command.LIST_FRIENDS.name()));
        }
    }

    @FXML
    public void handleInviteFriendFromLobby() {
        FriendInfo selected = friendsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setStyle("-fx-text-fill: #e53e3e;");
            messageLabel.setText("Vui lòng chọn một người bạn trong danh sách để mời!");
            return;
        }
        if (!selected.online()) {
            messageLabel.setStyle("-fx-text-fill: #e53e3e;");
            messageLabel.setText("Bạn '" + selected.username() + "' hiện đang ngoại tuyến!");
            return;
        }
        pendingInviteFriend = selected.username();
        messageLabel.setStyle("-fx-text-fill: #3182ce;");
        messageLabel.setText("Đang tạo phòng riêng và mời " + selected.username() + "...");
        ClientSession.get().send(new Message(Command.CREATE_ROOM.name(), "PRIVATE"));
    }

    @FXML
    public void handleLogout() {
        ClientSession.get().send(new Message("LOGOUT"));
        ClientSession.get().setUser(null);
        ClientSession.get().setPlayerName(null);
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.LOGIN);
    }

    private void onRoomList(Message msg) {
        String encoded = msg.argCount() > 0 ? msg.arg(0) : "";
        lobbyModel.updateFromEncoded(encoded);
    }

    private void onRoomCreated(Message msg) {
        String roomId = msg.arg(0);
        ClientSession.get().setCurrentRoomId(roomId);
        if (pendingInviteFriend != null) {
            String friendName = pendingInviteFriend;
            pendingInviteFriend = null;
            ClientSession.get().send(new Message(Command.INVITE_FRIEND.name(), friendName, roomId));
        }
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.WAITING);
    }

    private void onGameStart(Message msg) {
        // GAME_START|roomId|mySymbol|opponentName|firstSymbol
        if (msg.argCount() >= 4) {
            String roomId = msg.arg(0);
            String mySymbol = msg.arg(1);
            String opponent = msg.arg(2);
            String firstSymbol = msg.arg(3);
            boolean vsBot = "BOT".equalsIgnoreCase(opponent);
            ClientSession.get().setCurrentGame(new GameInfo(roomId, mySymbol, opponent, firstSymbol, vsBot));
            subscriptions.disposeAll();
            SceneManager.get().show(Screen.GAME);
        }
    }

    private void onLoggedOut(Message msg) {
        ClientSession.get().setUser(null);
        ClientSession.get().setPlayerName(null);
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.LOGIN);
    }

    private void onFriendList(Message msg) {
        String friendsEnc = msg.argCount() > 0 ? msg.arg(0) : "";
        String reqsEnc = msg.argCount() > 1 ? msg.arg(1) : "";
        lobbyModel.updateFriendsFromEncoded(friendsEnc, reqsEnc);
        ClientSession.get().setFriends(lobbyModel.getFriends());

        boolean hasRequests = !lobbyModel.getPendingRequests().isEmpty();
        pendingRequestsBox.setVisible(hasRequests);
        pendingRequestsBox.setManaged(hasRequests);
    }

    private void onFriendRequest(Message msg) {
        String fromName = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #38a169;");
        messageLabel.setText("🔔 Bạn nhận được lời mời kết bạn mới từ '" + fromName + "'!");
        handleRefreshFriends();
    }

    private void onFriendAdded(Message msg) {
        String friendName = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #38a169;");
        messageLabel.setText("✓ Đã kết bạn thành công với '" + friendName + "'!");
    }

    private void onRoomInvite(Message msg) {
        if (msg.argCount() < 2) return;
        String roomId = msg.arg(0);
        String fromUser = msg.arg(1);

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        if (roomsTable.getScene() != null) {
            alert.initOwner(roomsTable.getScene().getWindow());
        }
        alert.setTitle("Lời mời chơi Cờ Caro");
        alert.setHeaderText("Bạn nhận được lời mời vào phòng " + roomId);
        alert.setContentText("Người bạn '" + fromUser + "' đang chờ bạn trong phòng " + roomId + ". Tham gia ngay?");

        ButtonType joinBtn = new ButtonType("Tham gia", ButtonBar.ButtonData.OK_DONE);
        ButtonType declineBtn = new ButtonType("Từ chối", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(joinBtn, declineBtn);

        Optional<ButtonType> choice = alert.showAndWait();
        if (choice.isPresent() && choice.get() == joinBtn) {
            ClientSession.get().send(new Message(Command.JOIN_ROOM.name(), roomId));
        }
    }

    @FXML
    public void handleRefreshHistory() {
        if (!ClientSession.get().isGuest()) {
            ClientSession.get().send(new Message(Command.LIST_HISTORY.name()));
        }
    }

    @FXML
    public void handleDeleteSelectedHistory() {
        HistoryItem selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setStyle("-fx-text-fill: #e53e3e;");
            messageLabel.setText("Vui lòng chọn một trận trong bảng lịch sử để xóa!");
            return;
        }
        ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), String.valueOf(selected.id())));
    }

    @FXML
    public void handleDeleteAllHistory() {
        if (lobbyModel.getHistory().isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #718096;");
            messageLabel.setText("Lịch sử đấu đang trống!");
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        if (historyTable.getScene() != null) {
            confirm.initOwner(historyTable.getScene().getWindow());
        }
        confirm.setTitle("Xác nhận xóa lịch sử");
        confirm.setHeaderText("Xóa toàn bộ lịch sử đấu?");
        confirm.setContentText("Hành động này sẽ xóa sạch toàn bộ lịch sử đấu cá nhân của bạn.");
        Optional<ButtonType> res = confirm.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), "ALL"));
        }
    }

    private void onHistoryList(Message msg) {
        String encoded = msg.argCount() > 0 ? msg.arg(0) : "";
        lobbyModel.updateHistoryFromEncoded(encoded);
    }

    private void onHistoryDeleted(Message msg) {
        String target = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #38a169;");
        messageLabel.setText("ALL".equalsIgnoreCase(target)
                ? "✓ Đã xóa toàn bộ lịch sử đấu cá nhân!"
                : "✓ Đã xóa trận đấu khỏi lịch sử!");
    }

    private void onError(Message msg) {
        String code = msg.arg(0);
        String text = msg.argCount() > 1 ? msg.arg(1) : "";
        String display = switch (code) {
            case "ALREADY_IN_ROOM" -> "Bạn hiện đang ở trong một phòng khác!";
            case "ROOM_NOT_FOUND" -> "Phòng không tồn tại hoặc đã bị hủy!";
            case "ROOM_FULL" -> "Phòng đã đủ 2 người chơi!";
            case "NOT_LOGGED_IN" -> "Phiên đăng nhập đã hết hạn!";
            case "FRIEND_NOT_FOUND" -> "Không tìm thấy người chơi với email này!";
            case "CANNOT_ADD_SELF" -> "Không thể tự kết bạn với chính mình!";
            case "ALREADY_FRIENDS" -> "Hai bạn đã là bạn bè rồi!";
            case "ALREADY_PENDING" -> "Bạn đã gửi lời mời trước đó rồi!";
            case "FRIEND_OFFLINE" -> "Bạn bè hiện không trực tuyến!";
            case "FRIEND_BUSY" -> "Bạn bè đang ở trong một phòng hoặc ván khác!";
            default -> !text.isBlank() ? text : code;
        };
        messageLabel.setStyle("-fx-text-fill: #e53e3e;");
        messageLabel.setText(display);
    }
}
