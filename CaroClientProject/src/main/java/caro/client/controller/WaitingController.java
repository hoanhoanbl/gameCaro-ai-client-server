package caro.client.controller;

import caro.client.app.SceneManager;
import caro.client.app.Screen;
import caro.client.model.ClientSession;
import caro.client.model.FriendInfo;
import caro.client.model.GameInfo;
import caro.client.model.LobbyModel;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

/**
 * Controller màn hình Phòng chờ (FE-08 + Mời bạn vào phòng).
 * Hiển thị mã phòng, thông tin chủ phòng, danh sách bạn bè để mời vào phòng.
 * Nhận {@code GAME_START} → lưu {@link GameInfo} và chuyển sang màn hình GAME.
 * Nhận {@code ROOM_LEFT} → xóa thông tin phòng và quay về màn hình LOBBY.
 */
public class WaitingController {

    @FXML private Label roomIdLabel;
    @FXML private Label hostLabel;
    @FXML private Label messageLabel;
    @FXML private Button leaveBtn;
    @FXML private ListView<FriendInfo> friendsListView;

    private final LobbyModel model = new LobbyModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();

    @FXML
    public void initialize() {
        ClientSession session = ClientSession.get();
        String roomId = session.getCurrentRoomId();
        roomIdLabel.setText(roomId != null ? roomId : "---");

        String hostName = session.playerName() != null ? session.playerName() : "Bạn";
        hostLabel.setText("Chủ phòng: " + hostName);

        model.getFriends().setAll(session.getFriends());
        friendsListView.setItems(model.getFriends());
        friendsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendInfo item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label nameLbl = new Label(item.username());
                nameLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 13.5px; -fx-text-fill: #1E2A47;");
                Label emailLbl = new Label(item.email() != null ? item.email() : "");
                emailLbl.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #5B6377;");
                VBox infoBox = new VBox(1, nameLbl, emailLbl);
                HBox.setHgrow(infoBox, Priority.ALWAYS);

                Circle dot = new Circle(3.5, item.online() ? Color.web("#1F7A3E") : Color.web("#5B6377"));
                Label statusLbl = new Label(item.online() ? "Online" : "Offline");
                statusLbl.setStyle(item.online()
                        ? "-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #1F7A3E;"
                        : "-fx-font-size: 12px; -fx-text-fill: #5B6377;");
                HBox statusBox = new HBox(5, dot, statusLbl);
                statusBox.setAlignment(Pos.CENTER_RIGHT);

                HBox row = new HBox(10, infoBox, statusBox);
                row.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(row);
            }
        });

        // Đăng ký nhận thông điệp mạng gắn liền với vòng đời giao diện
        subscriptions
                .on(Command.GAME_START, this::onGameStart)
                .on(Command.ROOM_LEFT, this::onRoomLeft)
                .on(Command.FRIEND_LIST, this::onFriendList)
                .on(Command.ERROR, this::onError)
                .bindTo(leaveBtn);

        handleRefreshFriends();
    }

    @FXML
    public void handleRefreshFriends() {
        if (!ClientSession.get().isGuest()) {
            ClientSession.get().send(new Message(Command.LIST_FRIENDS.name()));
        }
    }

    @FXML
    public void handleInviteFriend() {
        String roomId = ClientSession.get().getCurrentRoomId();
        FriendInfo selected = friendsListView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Vui lòng chọn một người bạn để mời!", true);
            return;
        }
        if (!selected.online()) {
            showMessage("Bạn '" + selected.username() + "' hiện đang ngoại tuyến!", true);
            return;
        }
        if (roomId == null) return;

        showMessage("Đã gửi lời mời vào phòng " + roomId + " tới " + selected.username() + "!", false);
        ClientSession.get().send(new Message(Command.INVITE_FRIEND.name(), selected.username(), roomId));
    }

    @FXML
    public void handleLeaveRoom() {
        messageLabel.setText("");
        ClientSession.get().send(new Message(Command.LEAVE_ROOM.name()));
    }

    private void onFriendList(Message msg) {
        String friendsEnc = msg.argCount() > 0 ? msg.arg(0) : "";
        String reqsEnc = msg.argCount() > 1 ? msg.arg(1) : "";
        model.updateFriendsFromEncoded(friendsEnc, reqsEnc);
        ClientSession.get().setFriends(model.getFriends());
    }

    private void onGameStart(Message msg) {
        // Định dạng theo mục 10.3: GAME_START|roomId|mySymbol|opponentName|firstSymbol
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

    private void onRoomLeft(Message msg) {
        ClientSession.get().setCurrentRoomId(null);
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.LOBBY);
    }

    private void onError(Message msg) {
        String code = msg.arg(0);
        String text = msg.argCount() > 1 ? msg.arg(1) : "";
        String display = switch (code) {
            case "NOT_IN_ROOM" -> "Bạn không ở trong phòng nào!";
            case "IN_GAME" -> "Ván đấu đang diễn ra!";
            case "FRIEND_OFFLINE" -> "Bạn bè hiện không trực tuyến!";
            case "FRIEND_BUSY" -> "Bạn bè đang ở trong phòng/ván khác!";
            default -> !text.isBlank() ? text : code;
        };
        showMessage(display, true);
    }

    /** Dòng thông báo dưới danh sách bạn: đỏ khi lỗi, xanh khi thành công (màu lấy từ base.css). */
    private void showMessage(String text, boolean error) {
        messageLabel.getStyleClass().removeAll("msg-error", "msg-success");
        messageLabel.getStyleClass().add(error ? "msg-error" : "msg-success");
        messageLabel.setText(text);
    }
}
