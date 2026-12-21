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
import caro.client.view.SymbolIcon;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import javafx.animation.PauseTransition;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Controller màn hình Sảnh (FE-07, FE-21, Kết bạn qua Email, Mời bạn & Lịch sử đấu).
 */
public class LobbyController {

    @FXML private Label welcomeLabel;
    @FXML private Label welcomeEmailLabel;
    @FXML private TableView<RoomInfo> roomsTable;
    @FXML private TableColumn<RoomInfo, String> roomIdCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> ownerCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> statusCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> actionCol;
    @FXML private Button joinRoomBtn;
    @FXML private Label selectedRoomHint;
    @FXML private Label roomsEmptyTitle;
    @FXML private ToggleButton filterAllBtn;
    @FXML private ToggleButton filterOpenBtn;
    @FXML private ToggleButton filterFullBtn;
    @FXML private Label avatarLabel;
    @FXML private HBox statsBar;
    @FXML private Region winBar;
    @FXML private Region lossBar;
    @FXML private Region drawBar;
    @FXML private ComboBox<String> difficultyComboBox;
    @FXML private Label messageLabel;
    @FXML private Label winsLabel;
    @FXML private Label lossesLabel;
    @FXML private Label drawsLabel;
    @FXML private Label totalMatchesLabel;

    @FXML private Button roomsTabBtn;
    @FXML private Button historyTabBtn;
    @FXML private VBox roomsTabPane;
    @FXML private VBox historyTabPane;

    @FXML private TextField emailFriendField;
    @FXML private VBox pendingRequestsBox;
    @FXML private ListView<FriendInfo> requestsListView;
    @FXML private ListView<FriendInfo> friendsListView;
    @FXML private Label onlineCountLabel;
    @FXML private Button inviteSelectedBtn;

    @FXML private TableView<HistoryItem> historyTable;
    @FXML private TableColumn<HistoryItem, Boolean> histSelectCol;
    @FXML private TableColumn<HistoryItem, String> histOpponentCol;
    @FXML private TableColumn<HistoryItem, String> histSymbolCol;
    @FXML private TableColumn<HistoryItem, String> histResultCol;
    @FXML private TableColumn<HistoryItem, String> histReasonCol;
    @FXML private TableColumn<HistoryItem, String> histMovesCol;
    @FXML private TableColumn<HistoryItem, String> histTimeCol;

    private final LobbyModel lobbyModel = new LobbyModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();
    private final Set<String> checkedFriends = new HashSet<>();
    private final Set<Integer> checkedHistoryIds = new HashSet<>();
    private final List<String> pendingInviteFriends = new ArrayList<>();
    private final PauseTransition toastTimer = new PauseTransition(Duration.seconds(3.5));
    private FilteredList<RoomInfo> filteredRooms;

    @FXML
    public void initialize() {
        ClientSession session = ClientSession.get();
        User user = session.getUser();
        if (user != null) {
            welcomeLabel.setText(user.getName() + (session.isGuest() ? " [Khách]" : ""));
            String email = user.getEmail();
            if (welcomeEmailLabel != null) {
                welcomeEmailLabel.setText((email != null && !email.isBlank()) ? "· " + email : "");
            }
            winsLabel.setText(String.valueOf(user.getWins()));
            lossesLabel.setText(String.valueOf(user.getLosses()));
            drawsLabel.setText(String.valueOf(user.getDraws()));
            int total = user.getTotalMatches();
            int winRate = total > 0 ? (int) Math.round(user.getWins() * 100.0 / total) : 0;
            totalMatchesLabel.setText(total + " trận · thắng " + winRate + "%");
            bindStatsBar(user.getWins(), user.getLosses(), user.getDraws());
        } else if (session.playerName() != null) {
            welcomeLabel.setText(session.playerName() + (session.isGuest() ? " [Khách]" : ""));
        }
        String shownName = user != null ? user.getName() : session.playerName();
        if (avatarLabel != null) avatarLabel.setText(initialOf(shownName));
        setupToast();

        // Cấu hình bảng danh sách phòng: lọc theo trạng thái, phòng còn chỗ xếp trước
        roomsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        roomIdCol.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getId()));
        ownerCol.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue()));
        statusCol.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue()));
        actionCol.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue()));
        for (TableColumn<RoomInfo, ?> col : roomsTable.getColumns()) col.setSortable(false);

        roomIdCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                Label id = new Label(item);
                id.getStyleClass().add("room-id-text");
                setGraphic(id);
            }
        });
        ownerCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(RoomInfo room, boolean empty) {
                super.updateItem(room, empty);
                setText(null);
                if (empty || room == null) {
                    setGraphic(null);
                    return;
                }
                Label avatar = new Label(initialOf(room.getOwner()));
                avatar.getStyleClass().add("avatar-badge-sm");
                if (!room.isWaiting()) avatar.getStyleClass().add("offline");
                HBox box = new HBox(10, avatar, new Label(room.getOwner()));
                box.setAlignment(Pos.CENTER_LEFT);
                setGraphic(box);
            }
        });
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(RoomInfo room, boolean empty) {
                super.updateItem(room, empty);
                setText(null);
                if (empty || room == null) {
                    setGraphic(null);
                    return;
                }
                boolean open = room.isWaiting();
                Label pill = new Label(room.getStatusDisplay() + " · " + (open ? "1/2" : "2/2"));
                pill.getStyleClass().addAll("status-pill", open ? "status-pill-open" : "status-pill-full");
                if (open) pill.setGraphic(new Circle(3.5, Color.web("#1F7A3E")));
                setGraphic(pill);
            }
        });
        actionCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(RoomInfo room, boolean empty) {
                super.updateItem(room, empty);
                setText(null);
                if (empty || room == null) {
                    setGraphic(null);
                    return;
                }
                if (room.isWaiting()) {
                    Button join = new Button("Vào");
                    join.getStyleClass().add("btn-join-sm");
                    join.setOnAction(e -> joinRoom(room));
                    setGraphic(join);
                } else {
                    Label full = new Label("Đã đầy");
                    full.getStyleClass().add("room-lock-text");
                    setGraphic(full);
                }
                setAlignment(Pos.CENTER_RIGHT);
            }
        });

        filteredRooms = new FilteredList<>(lobbyModel.getRooms(), r -> true);
        SortedList<RoomInfo> sortedRooms = new SortedList<>(filteredRooms,
                Comparator.comparing((RoomInfo r) -> !r.isWaiting())
                        .thenComparingInt((RoomInfo r) -> r.getId().length())
                        .thenComparing(RoomInfo::getId));
        roomsTable.setItems(sortedRooms);

        ToggleGroup filterGroup = new ToggleGroup();
        filterAllBtn.setToggleGroup(filterGroup);
        filterOpenBtn.setToggleGroup(filterGroup);
        filterFullBtn.setToggleGroup(filterGroup);
        // Luôn có đúng 1 bộ lọc được chọn
        filterGroup.selectedToggleProperty().addListener((obs, oldT, newT) -> {
            if (newT == null && oldT != null) oldT.setSelected(true);
            else applyRoomFilter();
        });
        lobbyModel.getRooms().addListener((ListChangeListener<RoomInfo>) c -> updateFilterCounts());
        updateFilterCounts();

        if (joinRoomBtn != null) {
            joinRoomBtn.disableProperty().bind(roomsTable.getSelectionModel().selectedItemProperty().isNull());
            joinRoomBtn.getStyleClass().remove("btn-outline");
            joinRoomBtn.getStyleClass().add("btn-primary");
        }
        roomsTable.getSelectionModel().selectedItemProperty().addListener((obs, o, n) ->
                selectedRoomHint.setText(n == null ? "Chưa chọn phòng nào" : "Đã chọn phòng " + n.getId()));

        roomsTable.setRowFactory(tv -> {
            TableRow<RoomInfo> row = new TableRow<>() {
                @Override
                protected void updateItem(RoomInfo item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().removeAll("room-open", "room-full");
                    if (!empty && item != null) {
                        getStyleClass().add(item.isWaiting() ? "room-open" : "room-full");
                    }
                }
            };
            // Phòng đã đầy / đang đấu: không cho chọn, không cho nhấp đúp
            row.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (!row.isEmpty() && row.getItem() != null && !row.getItem().isWaiting()) {
                    event.consume();
                }
            });
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty() && row.getItem() != null
                        && row.getItem().isWaiting()) {
                    joinRoom(row.getItem());
                }
            });
            return row;
        });

        // Cấu hình danh sách bạn bè với checkbox & chấm Online xanh lá
        friendsListView.setItems(lobbyModel.getFriends());
        friendsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendInfo item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("row-selected", "friend-offline");
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                boolean checked = checkedFriends.contains(item.username());
                if (checked) getStyleClass().add("row-selected");
                if (!item.online()) getStyleClass().add("friend-offline");

                CheckBox cb = new CheckBox();
                cb.setSelected(checked);
                cb.setDisable(!item.online());
                cb.setOnAction(e -> {
                    if (cb.isSelected()) {
                        checkedFriends.clear();
                        checkedFriends.add(item.username());
                    } else {
                        checkedFriends.remove(item.username());
                    }
                    updateInviteButtonState();
                    friendsListView.refresh();
                });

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

                Label avatar = new Label(initialOf(item.username()));
                avatar.getStyleClass().add("avatar-badge-sm");
                if (!item.online()) avatar.getStyleClass().add("offline");

                HBox row = new HBox(10, cb, avatar, infoBox, statusBox);
                row.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(row);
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
                    setText(item.username() + email);
                }
            }
        });

        // Cấu hình bảng lịch sử đấu (vẽ quân X/O thật, chữ kết quả đậm, checkbox)
        if (histSelectCol != null) {
            histSelectCol.setCellValueFactory(d -> new SimpleBooleanProperty(checkedHistoryIds.contains(d.getValue().id())));
            histSelectCol.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(Boolean item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                        setGraphic(null);
                        return;
                    }
                    HistoryItem rowItem = getTableRow().getItem();
                    CheckBox cb = new CheckBox();
                    cb.setSelected(checkedHistoryIds.contains(rowItem.id()));
                    cb.setOnAction(e -> {
                        if (cb.isSelected()) checkedHistoryIds.add(rowItem.id());
                        else checkedHistoryIds.remove(rowItem.id());
                        historyTable.refresh();
                    });
                    setGraphic(cb);
                    setAlignment(Pos.CENTER);
                }
            });
        }

        historyTable.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(HistoryItem item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("row-selected");
                if (!empty && item != null && checkedHistoryIds.contains(item.id())) {
                    getStyleClass().add("row-selected");
                }
            }
        });

        histOpponentCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getOpponentDisplay()));
        histOpponentCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setStyle("-fx-font-weight: 700; -fx-text-fill: #1E2A47;");
            }
        });

        histSymbolCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().mySymbol()));
        histSymbolCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(null);
                setGraphic(empty || item == null ? null : SymbolIcon.create(item, 20, 2.5));
                setAlignment(Pos.CENTER_LEFT);
            }
        });

        histResultCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResultDisplay()));
        histResultCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    String color = switch (item) {
                        case "Thắng" -> "#1F7A3E";
                        case "Thua" -> "#C8283C";
                        default -> "#5B6377";
                    };
                    setStyle("-fx-font-weight: 800; -fx-text-fill: " + color + ";");
                }
            }
        });

        histReasonCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getReasonDisplay()));
        histMovesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().moveCount())));
        histTimeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().playedAt()));
        historyTable.setItems(lobbyModel.getHistory());

        // Cấu hình danh sách độ khó bot
        difficultyComboBox.setItems(FXCollections.observableArrayList(
                "Mức 1 · Dễ",
                "Mức 2 · Trung bình",
                "Mức 3 · Khó"
        ));
        difficultyComboBox.getSelectionModel().select(0);

        updateInviteButtonState();
        showRoomsTab();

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

        handleRefresh();
        handleRefreshFriends();
        handleRefreshHistory();
    }

    @FXML
    public void showRoomsTab() {
        setTabActive(true);
    }

    @FXML
    public void showHistoryTab() {
        setTabActive(false);
    }

    private void setTabActive(boolean roomsActive) {
        if (roomsTabPane != null) {
            roomsTabPane.setVisible(roomsActive);
            roomsTabPane.setManaged(roomsActive);
        }
        if (historyTabPane != null) {
            historyTabPane.setVisible(!roomsActive);
            historyTabPane.setManaged(!roomsActive);
        }
        if (roomsTabBtn != null && historyTabBtn != null) {
            roomsTabBtn.getStyleClass().removeAll("tab-active", "tab-inactive");
            historyTabBtn.getStyleClass().removeAll("tab-active", "tab-inactive");
            roomsTabBtn.getStyleClass().add(roomsActive ? "tab-active" : "tab-inactive");
            historyTabBtn.getStyleClass().add(roomsActive ? "tab-inactive" : "tab-active");
        }
    }

    private void updateInviteButtonState() {
        if (inviteSelectedBtn == null) return;
        if (checkedFriends.isEmpty()) {
            inviteSelectedBtn.setText("Tạo phòng & mời bạn đã chọn");
            inviteSelectedBtn.setDisable(true);
        } else {
            String target = checkedFriends.iterator().next();
            inviteSelectedBtn.setText("Tạo phòng & mời " + target);
            inviteSelectedBtn.setDisable(false);
        }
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
        messageLabel.setStyle("-fx-text-fill: #C8283C;");
        RoomInfo selected = roomsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setText("Vui lòng chọn một phòng trong danh sách!");
            return;
        }
        if (!selected.isWaiting()) {
            messageLabel.setText("Phòng " + selected.getId() + " hiện đã đầy hoặc đang thi đấu!");
            return;
        }
        joinRoom(selected);
    }

    private void joinRoom(RoomInfo room) {
        if (!room.isWaiting()) {
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
            messageLabel.setText("Phòng " + room.getId() + " hiện đã đầy hoặc đang thi đấu!");
            return;
        }
        messageLabel.setText("");
        ClientSession.get().send(new Message("JOIN_ROOM", room.getId()));
    }

    private void applyRoomFilter() {
        if (filteredRooms == null) return;
        if (filterOpenBtn.isSelected()) filteredRooms.setPredicate(RoomInfo::isWaiting);
        else if (filterFullBtn.isSelected()) filteredRooms.setPredicate(r -> !r.isWaiting());
        else filteredRooms.setPredicate(r -> true);
        roomsEmptyTitle.setText(filterAllBtn.isSelected() ? "Chưa có phòng đấu nào" : "Không có phòng phù hợp");
    }

    private void updateFilterCounts() {
        long open = lobbyModel.getRooms().stream().filter(RoomInfo::isWaiting).count();
        int total = lobbyModel.getRooms().size();
        filterAllBtn.setText("Tất cả (" + total + ")");
        filterOpenBtn.setText("Còn chỗ (" + open + ")");
        filterFullBtn.setText("Đang đấu (" + (total - open) + ")");
    }

    private static String initialOf(String name) {
        return (name == null || name.isBlank()) ? "?" : name.substring(0, 1).toUpperCase();
    }

    /** Thanh tỉ lệ thắng / thua / hòa: độ rộng mỗi đoạn tính theo bề rộng thanh. */
    private void bindStatsBar(int wins, int losses, int draws) {
        if (statsBar == null) return;
        int total = wins + losses + draws;
        if (total <= 0) return;
        winBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(wins / (double) total));
        lossBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(losses / (double) total));
        drawBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(draws / (double) total));
    }

    /** Thông báo nổi: chỉ hiện khi có chữ, màu viền theo loại, tự ẩn sau vài giây. */
    private void setupToast() {
        toastTimer.setOnFinished(e -> messageLabel.setText(""));
        messageLabel.textProperty().addListener((obs, oldText, newText) -> {
            boolean show = newText != null && !newText.isBlank();
            messageLabel.setVisible(show);
            messageLabel.setManaged(show);
            if (!show) {
                toastTimer.stop();
                return;
            }
            String style = messageLabel.getStyle() == null ? "" : messageLabel.getStyle().toUpperCase();
            messageLabel.getStyleClass().removeAll("toast-error", "toast-ok", "toast-info");
            messageLabel.getStyleClass().add(style.contains("#C8283C") ? "toast-error"
                    : style.contains("#1F7A3E") ? "toast-ok" : "toast-info");
            toastTimer.playFromStart();
        });
    }

    @FXML
    public void handleRefresh() {
        ClientSession.get().send(new Message("LIST_ROOMS"));
    }

    @FXML
    public void handlePlayWithBot() {
        int idx = difficultyComboBox.getSelectionModel().getSelectedIndex();
        int level = idx >= 0 ? idx + 1 : 1;
        messageLabel.setStyle("-fx-text-fill: #1E4FD8;");
        messageLabel.setText("Đang khởi tạo ván đấu với máy (Mức " + level + ")...");
        ClientSession.get().send(new Message("PLAY_BOT", String.valueOf(level)));
    }

    @FXML
    public void handleAddFriend() {
        String email = emailFriendField.getText().trim();
        if (email.isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
            messageLabel.setText("Vui lòng nhập email của người chơi cần kết bạn!");
            emailFriendField.requestFocus();
            return;
        }
        messageLabel.setStyle("-fx-text-fill: #1E4FD8;");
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
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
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
        if (checkedFriends.isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
            messageLabel.setText("Vui lòng tích chọn ít nhất một người bạn đang online!");
            return;
        }
        List<String> onlineTargets = new ArrayList<>();
        for (FriendInfo f : lobbyModel.getFriends()) {
            if (checkedFriends.contains(f.username()) && f.online()) {
                onlineTargets.add(f.username());
            }
        }
        if (onlineTargets.isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
            messageLabel.setText("Bạn đã chọn hiện không trực tuyến!");
            return;
        }
        pendingInviteFriends.clear();
        pendingInviteFriends.addAll(onlineTargets);
        messageLabel.setStyle("-fx-text-fill: #1E4FD8;");
        messageLabel.setText("Đang tạo phòng riêng và gửi lời mời...");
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
        if (!pendingInviteFriends.isEmpty()) {
            for (String friendName : pendingInviteFriends) {
                ClientSession.get().send(new Message(Command.INVITE_FRIEND.name(), friendName, roomId));
            }
            pendingInviteFriends.clear();
        }
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.WAITING);
    }

    private void onGameStart(Message msg) {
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

        long onlineCount = lobbyModel.getFriends().stream().filter(FriendInfo::online).count();
        if (onlineCountLabel != null) {
            onlineCountLabel.setText(onlineCount + " đang online");
        }

        // Giữ lại checkbox chỉ cho các bạn còn trong danh sách
        Set<String> validNames = new HashSet<>();
        for (FriendInfo f : lobbyModel.getFriends()) validNames.add(f.username());
        checkedFriends.retainAll(validNames);
        updateInviteButtonState();

        boolean hasRequests = !lobbyModel.getPendingRequests().isEmpty();
        pendingRequestsBox.setVisible(hasRequests);
        pendingRequestsBox.setManaged(hasRequests);
    }

    private void onFriendRequest(Message msg) {
        String fromName = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #1F7A3E;");
        messageLabel.setText("Bạn nhận được lời mời kết bạn mới từ '" + fromName + "'!");
        handleRefreshFriends();
    }

    private void onFriendAdded(Message msg) {
        String friendName = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #1F7A3E;");
        messageLabel.setText("Đã kết bạn thành công với '" + friendName + "'!");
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
        List<Integer> toDelete = new ArrayList<>(checkedHistoryIds);
        if (toDelete.isEmpty()) {
            HistoryItem selected = historyTable.getSelectionModel().getSelectedItem();
            if (selected != null) toDelete.add(selected.id());
        }
        if (toDelete.isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #C8283C;");
            messageLabel.setText("Vui lòng tích chọn ít nhất một trận trong bảng lịch sử để xóa!");
            return;
        }
        for (Integer id : toDelete) {
            ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), String.valueOf(id)));
            checkedHistoryIds.remove(id);
        }
    }

    @FXML
    public void handleDeleteAllHistory() {
        if (lobbyModel.getHistory().isEmpty()) {
            messageLabel.setStyle("-fx-text-fill: #5B6377;");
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
            checkedHistoryIds.clear();
            ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), "ALL"));
        }
    }

    private void onHistoryList(Message msg) {
        String encoded = msg.argCount() > 0 ? msg.arg(0) : "";
        lobbyModel.updateHistoryFromEncoded(encoded);
        Set<Integer> validIds = new HashSet<>();
        for (HistoryItem h : lobbyModel.getHistory()) validIds.add(h.id());
        checkedHistoryIds.retainAll(validIds);
    }

    private void onHistoryDeleted(Message msg) {
        String target = msg.argCount() > 0 ? msg.arg(0) : "";
        messageLabel.setStyle("-fx-text-fill: #1F7A3E;");
        messageLabel.setText("ALL".equalsIgnoreCase(target)
                ? "Đã xóa toàn bộ lịch sử đấu cá nhân!"
                : "Đã xóa trận đấu khỏi lịch sử!");
    }

    private void onError(Message msg) {
        String code = msg.arg(0);
        String text = msg.argCount() > 1 ? msg.arg(1) : "";
        String display = switch (code) {
            case "ALREADY_IN_ROOM" -> "Bạn hiện đang ở trong một phòng khác!";
            case "ROOM_NOT_FOUND" -> "Phòng không tồn tại hoặc đã bị hủy!";
            case "ROOM_FULL" -> "Phòng đã đủ 2 người chơi!";
            case "ROOM_PRIVATE" -> "Đây là phòng riêng tư, bạn chưa được mời vào phòng này!";
            case "NOT_LOGGED_IN" -> "Phiên đăng nhập đã hết hạn!";
            case "FRIEND_NOT_FOUND" -> "Không tìm thấy người chơi với email này!";
            case "CANNOT_ADD_SELF" -> "Không thể tự kết bạn với chính mình!";
            case "ALREADY_FRIENDS" -> "Hai bạn đã là bạn bè rồi!";
            case "ALREADY_PENDING" -> "Bạn đã gửi lời mời trước đó rồi!";
            case "FRIEND_OFFLINE" -> "Bạn bè hiện không trực tuyến!";
            case "FRIEND_BUSY" -> "Bạn bè đang ở trong một phòng hoặc ván khác!";
            default -> !text.isBlank() ? text : code;
        };
        messageLabel.setStyle("-fx-text-fill: #C8283C;");
        messageLabel.setText(display);
    }
}
