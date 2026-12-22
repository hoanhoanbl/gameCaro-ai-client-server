package caro.client.controller;

import caro.client.app.LocalGameWindow;
import caro.client.app.SceneManager;
import caro.client.app.Screen;
import caro.client.model.ClientSession;
import caro.client.model.FriendInfo;
import caro.client.model.GameInfo;
import caro.client.model.HistoryItem;
import caro.client.model.LobbyModel;
import caro.client.model.RoomInfo;
import caro.client.model.User;
import caro.client.view.InviteDialog;
import caro.client.view.PaperDialog;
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
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Controller màn hình Sảnh (FE-07, FE-21, Kết bạn qua Email, Mời bạn & Lịch sử đấu).
 */
public class LobbyController {

    /** Loại thông báo nổi: quyết định màu viền trái của toast. */
    private enum Tone { INFO, OK, ERROR }

    @FXML private Label welcomeLabel;
    @FXML private Label userStatsLabel;
    @FXML private Label avatarLabel;

    @FXML private TableView<RoomInfo> roomsTable;
    @FXML private TableColumn<RoomInfo, String> roomIdCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> ownerCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> statusCol;
    @FXML private TableColumn<RoomInfo, RoomInfo> actionCol;
    @FXML private Label roomsEmptyTitle;
    @FXML private Label roomsEmptyHint;
    @FXML private Label roomCountLabel;
    @FXML private CheckBox onlyOpenCheck;

    @FXML private ComboBox<String> difficultyComboBox;
    @FXML private Label messageLabel;

    @FXML private VBox statsContent;
    @FXML private VBox statsEmptyBox;
    @FXML private HBox statsBar;
    @FXML private Region winBar;
    @FXML private Region lossBar;
    @FXML private Region drawBar;
    @FXML private Label winRateLabel;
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
    @FXML private Label pendingTitleLabel;
    @FXML private VBox requestsList;
    @FXML private ListView<FriendInfo> friendsListView;
    @FXML private Label onlineCountLabel;

    @FXML private TableView<HistoryItem> historyTable;
    @FXML private TableColumn<HistoryItem, Boolean> histSelectCol;
    @FXML private TableColumn<HistoryItem, String> histOpponentCol;
    @FXML private TableColumn<HistoryItem, String> histSymbolCol;
    @FXML private TableColumn<HistoryItem, String> histResultCol;
    @FXML private TableColumn<HistoryItem, String> histReasonCol;
    @FXML private TableColumn<HistoryItem, String> histMovesCol;
    @FXML private TableColumn<HistoryItem, String> histTimeCol;
    @FXML private Button deleteSelectedBtn;
    @FXML private Button deleteAllBtn;

    private final LobbyModel lobbyModel = new LobbyModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();
    private final Set<Integer> checkedHistoryIds = new HashSet<>();
    private final List<String> pendingInviteFriends = new ArrayList<>();
    private final PauseTransition toastTimer = new PauseTransition(Duration.seconds(3.5));

    private FilteredList<RoomInfo> filteredRooms;

    @FXML
    public void initialize() {
        setupToast();
        setupHeaderAndStats();
        setupRoomsTable();
        setupFriends();
        setupHistoryTable();

        difficultyComboBox.setItems(FXCollections.observableArrayList(
                "Mức 1 · Dễ",
                "Mức 2 · Trung bình",
                "Mức 3 · Khó"
        ));
        difficultyComboBox.getSelectionModel().select(0);

        showRoomsTab();

        subscriptions
                .on(Command.ROOM_LIST, this::onRoomList)
                .on(Command.ROOM_CREATED, this::onRoomCreated)
                .on(Command.GAME_START, this::onGameStart)
                .on(Command.SPECTATE_START, this::onSpectateStart)
                .on(Command.LOGGED_OUT, this::onLoggedOut)
                .on(Command.FRIEND_LIST, this::onFriendList)
                .on(Command.FRIEND_REQUEST, this::onFriendRequest)
                .on(Command.FRIEND_ADDED, this::onFriendAdded)
                .on(Command.ROOM_INVITE, this::onRoomInvite)
                .on(Command.HISTORY_LIST, this::onHistoryList)
                .on(Command.HISTORY_DELETED, this::onHistoryDeleted)
                .on(Command.STATS_UPDATED, this::onStatsUpdated)
                .on(Command.ERROR, this::onError)
                .bindTo(roomsTable);

        handleRefresh();
        handleRefreshFriends();
        handleRefreshHistory();
        handleRefreshStats();
    }

    // ------------------------------------------------------------------ Header & thống kê

    private void setupHeaderAndStats() {
        ClientSession session = ClientSession.get();
        User user = session.getUser();
        String guestTag = session.isGuest() ? " [Khách]" : "";
        String shownName = user != null ? user.getName() : session.playerName();
        welcomeLabel.setText((shownName != null ? shownName : "Người chơi") + guestTag);
        avatarLabel.setText(initialOf(shownName));

        if (user != null && user.getEmail() != null && !user.getEmail().isBlank()) {
            Tooltip.install(avatarLabel, new Tooltip(user.getEmail()));
        }

        if (user == null) {
            userStatsLabel.setText(session.isGuest() ? "Chơi với tư cách khách" : "Chưa có trận nào");
            applyStats(0, 0, 0);
        } else {
            applyStats(user.getWins(), user.getLosses(), user.getDraws());
        }
    }

    /** Cập nhật thẻ thống kê + dòng phụ ở khối người dùng; ẩn thanh tỉ lệ khi chưa có trận nào. */
    private void applyStats(int wins, int losses, int draws) {
        int total = wins + losses + draws;
        int winRate = total > 0 ? (int) Math.round(wins * 100.0 / total) : 0;

        winsLabel.setText(String.valueOf(wins));
        lossesLabel.setText(String.valueOf(losses));
        drawsLabel.setText(String.valueOf(draws));
        winRateLabel.setText(winRate + "%");
        totalMatchesLabel.setText(total + " trận");
        if (ClientSession.get().getUser() != null) {
            userStatsLabel.setText(total > 0 ? total + " trận · thắng " + winRate + "%" : "Chưa có trận nào");
        }

        boolean hasMatches = total > 0;
        setShown(statsContent, hasMatches);
        setShown(statsEmptyBox, !hasMatches);
        if (hasMatches) bindStatsBar(wins, losses, draws, total);
    }

    /** Thanh tỉ lệ thắng / thua / hòa: độ rộng mỗi đoạn tính theo bề rộng thanh. */
    private void bindStatsBar(int wins, int losses, int draws, int total) {
        winBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(wins / (double) total));
        lossBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(losses / (double) total));
        drawBar.prefWidthProperty().bind(statsBar.widthProperty().multiply(draws / (double) total));
    }

    // ------------------------------------------------------------------ Phòng đấu

    private void setupRoomsTable() {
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
                HBox box = new HBox(10, smallAvatar(room.getOwner(), room.isWaiting()), new Label(room.getOwner()));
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
                } else if ("PLAYING".equalsIgnoreCase(room.getStatus())) {
                    Button watch = new Button("Xem");
                    watch.getStyleClass().add("btn-spectate-sm");
                    watch.setOnAction(e -> spectateRoom(room));
                    setGraphic(watch);
                } else {
                    Label full = new Label("Đã xong");
                    full.getStyleClass().add("room-lock-text");
                    setGraphic(full);
                }
                setAlignment(Pos.CENTER_RIGHT);
            }
        });

        // Phòng còn chỗ xếp trước, sau đó theo mã phòng
        filteredRooms = new FilteredList<>(lobbyModel.getRooms(), r -> true);
        SortedList<RoomInfo> sortedRooms = new SortedList<>(filteredRooms,
                Comparator.comparing((RoomInfo r) -> !r.isWaiting())
                        .thenComparingInt((RoomInfo r) -> r.getId().length())
                        .thenComparing(RoomInfo::getId));
        roomsTable.setItems(sortedRooms);

        onlyOpenCheck.selectedProperty().addListener((obs, o, n) -> applyRoomFilter());
        lobbyModel.getRooms().addListener((ListChangeListener<RoomInfo>) c -> applyRoomFilter());
        applyRoomFilter();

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
            // Phòng đã kết thúc: không cho chọn, không cho nhấp đúp
            row.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
                if (!row.isEmpty() && row.getItem() != null
                        && !row.getItem().isWaiting()
                        && !"PLAYING".equalsIgnoreCase(row.getItem().getStatus())) {
                    event.consume();
                }
            });
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty() && row.getItem() != null) {
                    if (row.getItem().isWaiting()) {
                        joinRoom(row.getItem());
                    } else if ("PLAYING".equalsIgnoreCase(row.getItem().getStatus())) {
                        spectateRoom(row.getItem());
                    }
                }
            });
            return row;
        });
    }

    private void applyRoomFilter() {
        if (filteredRooms == null) return;
        boolean onlyOpen = onlyOpenCheck.isSelected();
        filteredRooms.setPredicate(onlyOpen ? RoomInfo::isWaiting : r -> true);

        int total = lobbyModel.getRooms().size();
        roomCountLabel.setText(String.valueOf(total));
        boolean filteredOut = onlyOpen && total > 0;
        roomsEmptyTitle.setText(filteredOut ? "Không có phòng còn chỗ" : "Chưa có phòng đấu nào");
        roomsEmptyHint.setText(filteredOut
                ? "Bỏ tích \"Chỉ hiện phòng còn chỗ\" để xem các phòng đang đấu"
                : "Tạo phòng công khai để người khác trong mạng LAN cùng vào chơi");
    }

    private void joinRoom(RoomInfo room) {
        if (!room.isWaiting()) {
            toast(Tone.ERROR, "Phòng " + room.getId() + " hiện đã đầy hoặc đang thi đấu!");
            return;
        }
        clearToast();
        ClientSession.get().send(new Message("JOIN_ROOM", room.getId()));
    }

    private void spectateRoom(RoomInfo room) {
        if (!"PLAYING".equalsIgnoreCase(room.getStatus())) {
            toast(Tone.ERROR, "Chỉ có thể vào xem các phòng công khai đang thi đấu!");
            return;
        }
        clearToast();
        ClientSession.get().send(new Message(Command.SPECTATE_ROOM.name(), room.getId()));
    }

    // ------------------------------------------------------------------ Tab

    @FXML
    public void showRoomsTab() {
        setTabActive(true);
    }

    @FXML
    public void showHistoryTab() {
        setTabActive(false);
    }

    private void setTabActive(boolean roomsActive) {
        setShown(roomsTabPane, roomsActive);
        setShown(historyTabPane, !roomsActive);
        roomsTabBtn.getStyleClass().removeAll("tab-active", "tab-inactive");
        historyTabBtn.getStyleClass().removeAll("tab-active", "tab-inactive");
        roomsTabBtn.getStyleClass().add(roomsActive ? "tab-active" : "tab-inactive");
        historyTabBtn.getStyleClass().add(roomsActive ? "tab-inactive" : "tab-active");
    }

    // ------------------------------------------------------------------ Bạn bè

    private void setupFriends() {
        // Bạn đang online lên đầu danh sách
        friendsListView.setItems(new SortedList<>(lobbyModel.getFriends(),
                Comparator.comparing((FriendInfo f) -> !f.online())));
        friendsListView.setFocusTraversable(false);
        friendsListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(FriendInfo item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().remove("friend-offline");
                setText(null);
                if (empty || item == null) {
                    setGraphic(null);
                    return;
                }
                if (!item.online()) getStyleClass().add("friend-offline");

                Node trailing;
                if (item.online()) {
                    Button invite = new Button("Mời");
                    invite.getStyleClass().add("btn-outline-sm");
                    invite.setTooltip(new Tooltip("Tạo phòng riêng và mời " + item.username()));
                    invite.setOnAction(e -> inviteFriend(item));
                    trailing = invite;
                } else {
                    Label off = new Label("Offline");
                    off.getStyleClass().add("friend-status-off");
                    off.setGraphic(new Circle(3.5, Color.web("#8A8672")));
                    trailing = off;
                }
                setGraphic(personRow(item, trailing));
            }
        });

        lobbyModel.getPendingRequests().addListener((ListChangeListener<FriendInfo>) c -> renderPendingRequests());
        renderPendingRequests();
    }

    /** Một dòng người: avatar + tên/email + phần tử bên phải (nút hoặc trạng thái). */
    private HBox personRow(FriendInfo person, Node trailing) {
        Label nameLbl = new Label(person.username());
        nameLbl.getStyleClass().add("friend-name");
        Label emailLbl = new Label(person.email() != null ? person.email() : "");
        emailLbl.getStyleClass().add("friend-email");
        VBox infoBox = new VBox(1, nameLbl, emailLbl);
        infoBox.setMinWidth(0);
        HBox.setHgrow(infoBox, Priority.ALWAYS);

        HBox row = new HBox(10, smallAvatar(person.username(), person.online()), infoBox, trailing);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void renderPendingRequests() {
        List<FriendInfo> requests = lobbyModel.getPendingRequests();
        List<Node> rows = new ArrayList<>();
        for (FriendInfo req : requests) {
            Button accept = new Button("Đồng ý");
            accept.getStyleClass().add("btn-primary-sm");
            accept.setOnAction(e -> {
                accept.setDisable(true);
                ClientSession.get().send(new Message(Command.ACCEPT_FRIEND.name(), req.username()));
            });
            // Lời mời luôn hiện avatar màu xanh (không phụ thuộc trạng thái online)
            rows.add(personRow(new FriendInfo(req.username(), req.email(), true), accept));
        }
        requestsList.getChildren().setAll(rows);
        pendingTitleLabel.setText("LỜI MỜI KẾT BẠN (" + requests.size() + ")");
        setShown(pendingRequestsBox, !requests.isEmpty());
    }

    private void inviteFriend(FriendInfo friend) {
        if (!friend.online()) {
            toast(Tone.ERROR, "Bạn " + friend.username() + " hiện không trực tuyến!");
            return;
        }
        pendingInviteFriends.clear();
        pendingInviteFriends.add(friend.username());
        toast(Tone.INFO, "Đang tạo phòng riêng và mời " + friend.username() + "...");
        ClientSession.get().send(new Message(Command.CREATE_ROOM.name(), "PRIVATE"));
    }

    @FXML
    public void handleAddFriend() {
        String email = emailFriendField.getText().trim();
        if (email.isEmpty()) {
            toast(Tone.ERROR, "Vui lòng nhập email của người chơi cần kết bạn!");
            emailFriendField.requestFocus();
            return;
        }
        toast(Tone.INFO, "Đang gửi lời mời kết bạn tới " + email + "...");
        ClientSession.get().send(new Message(Command.ADD_FRIEND.name(), email));
        emailFriendField.clear();
    }

    @FXML
    public void handleRefreshFriends() {
        if (!ClientSession.get().isGuest()) {
            ClientSession.get().send(new Message(Command.LIST_FRIENDS.name()));
        }
    }

    // ------------------------------------------------------------------ Chế độ chơi

    @FXML
    public void handlePlayWithFriendMode() {
        clearToast();
        ClientSession.get().send(new Message(Command.CREATE_ROOM.name(), "PRIVATE"));
    }

    @FXML
    public void handleCreateRoom() {
        clearToast();
        ClientSession.get().send(new Message("CREATE_ROOM"));
    }

    @FXML
    public void handleRefresh() {
        ClientSession.get().send(new Message("LIST_ROOMS"));
    }

    @FXML
    public void handlePlayWithBot() {
        int idx = difficultyComboBox.getSelectionModel().getSelectedIndex();
        int level = idx >= 0 ? idx + 1 : 1;
        toast(Tone.INFO, "Đang khởi tạo ván đấu với máy (Mức " + level + ")...");
        ClientSession.get().send(new Message("PLAY_BOT", String.valueOf(level)));
    }

    /** Ván hai người trên máy này: mở cửa sổ riêng, không gửi gì lên server. */
    @FXML
    public void handlePlayLocal() {
        clearToast();
        LocalGameWindow.open(difficultyComboBox.getScene() == null ? null : difficultyComboBox.getScene().getWindow());
    }

    @FXML
    public void handleLogout() {
        ClientSession.get().send(new Message("LOGOUT"));
        ClientSession.get().setUser(null);
        ClientSession.get().setPlayerName(null);
        subscriptions.disposeAll();
        SceneManager.get().show(Screen.LOGIN);
    }

    // ------------------------------------------------------------------ Lịch sử đấu

    private void setupHistoryTable() {
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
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
                    updateDeleteButtons();
                });
                setGraphic(cb);
                setAlignment(Pos.CENTER);
            }
        });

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
                getStyleClass().remove("hist-opponent");
                if (!empty) getStyleClass().add("hist-opponent");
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
                getStyleClass().removeAll("result-win", "result-loss", "result-draw");
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                setText(item);
                getStyleClass().add(switch (item) {
                    case "Thắng" -> "result-win";
                    case "Thua" -> "result-loss";
                    default -> "result-draw";
                });
            }
        });

        histReasonCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getReasonDisplay()));
        histMovesCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().moveCount())));
        histTimeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().playedAt()));
        historyTable.setItems(lobbyModel.getHistory());
        lobbyModel.getHistory().addListener((ListChangeListener<HistoryItem>) c -> updateDeleteButtons());
        updateDeleteButtons();
    }

    /** "Xóa trận đã chọn" chỉ bật khi có trận được tích; "Xóa tất cả" chỉ bật khi lịch sử không trống. */
    private void updateDeleteButtons() {
        int n = checkedHistoryIds.size();
        deleteSelectedBtn.setDisable(n == 0);
        deleteSelectedBtn.setText(n == 0 ? "Xóa trận đã chọn" : "Xóa " + n + " trận đã chọn");
        deleteAllBtn.setDisable(lobbyModel.getHistory().isEmpty());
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
            toast(Tone.ERROR, "Vui lòng tích chọn ít nhất một trận trong bảng lịch sử để xóa!");
            return;
        }
        for (Integer id : toDelete) {
            ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), String.valueOf(id)));
            checkedHistoryIds.remove(id);
        }
        updateDeleteButtons();
    }

    @FXML
    public void handleDeleteAllHistory() {
        if (lobbyModel.getHistory().isEmpty()) {
            toast(Tone.INFO, "Lịch sử đấu đang trống!");
            return;
        }
        Window owner = historyTable.getScene() == null ? null : historyTable.getScene().getWindow();
        if (PaperDialog.confirm(owner, PaperDialog.Tone.DANGER, "Xác nhận xóa lịch sử", "Xóa toàn bộ lịch sử đấu?",
                "Hành động này sẽ xóa sạch toàn bộ lịch sử đấu cá nhân của bạn.", "Xóa hết", "Hủy")) {
            checkedHistoryIds.clear();
            updateDeleteButtons();
            ClientSession.get().send(new Message(Command.DELETE_HISTORY.name(), "ALL"));
        }
    }

    // ------------------------------------------------------------------ Toast

    /** Thông báo nổi: chỉ hiện khi có chữ, tự ẩn sau vài giây. */
    private void setupToast() {
        toastTimer.setOnFinished(e -> clearToast());
        messageLabel.textProperty().addListener((obs, oldText, newText) -> {
            boolean show = newText != null && !newText.isBlank();
            setShown(messageLabel, show);
            if (show) toastTimer.playFromStart();
            else toastTimer.stop();
        });
    }

    private void toast(Tone tone, String text) {
        messageLabel.getStyleClass().removeAll("toast-error", "toast-ok", "toast-info");
        messageLabel.getStyleClass().add(switch (tone) {
            case ERROR -> "toast-error";
            case OK -> "toast-ok";
            case INFO -> "toast-info";
        });
        messageLabel.setText("");   // đặt lại để cùng một nội dung vẫn kích hoạt hiển thị
        messageLabel.setText(text);
    }

    private void clearToast() {
        messageLabel.setText("");
    }

    // ------------------------------------------------------------------ Tiện ích

    private static String initialOf(String name) {
        return (name == null || name.isBlank()) ? "?" : name.substring(0, 1).toUpperCase();
    }

    private static Label smallAvatar(String name, boolean active) {
        Label avatar = new Label(initialOf(name));
        avatar.getStyleClass().add("avatar-badge-sm");
        if (!active) avatar.getStyleClass().add("offline");
        return avatar;
    }

    private static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    // ------------------------------------------------------------------ Thông điệp từ server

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

    private void onSpectateStart(Message msg) {
        if (msg.argCount() >= 4) {
            String roomId = msg.arg(0);
            String playerX = msg.arg(1);
            String playerO = msg.arg(2);
            String turnSymbol = msg.arg(3);
            String encodedMoves = msg.argCount() >= 5 ? msg.arg(4) : "";
            ClientSession.get().setCurrentGame(GameInfo.spectating(roomId, playerX, playerO, turnSymbol, encodedMoves));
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

        int total = lobbyModel.getFriends().size();
        long online = lobbyModel.getFriends().stream().filter(FriendInfo::online).count();
        onlineCountLabel.setText(total == 0 ? "0 bạn" : online + "/" + total + " online");
        onlineCountLabel.getStyleClass().remove("online-badge-none");
        if (online == 0) onlineCountLabel.getStyleClass().add("online-badge-none");
        renderPendingRequests();
    }

    private void onFriendRequest(Message msg) {
        String fromName = msg.argCount() > 0 ? msg.arg(0) : "";
        toast(Tone.OK, "Bạn nhận được lời mời kết bạn mới từ '" + fromName + "'!");
        handleRefreshFriends();
    }

    private void onFriendAdded(Message msg) {
        String friendName = msg.argCount() > 0 ? msg.arg(0) : "";
        toast(Tone.OK, "Đã kết bạn thành công với '" + friendName + "'!");
    }

    private void onRoomInvite(Message msg) {
        if (msg.argCount() < 2) return;
        String roomId = msg.arg(0);
        String fromUser = msg.arg(1);

        javafx.stage.Window owner = roomsTable.getScene() != null ? roomsTable.getScene().getWindow() : null;
        InviteDialog.show(owner, roomId, fromUser, accepted -> {
            if (accepted) {
                ClientSession.get().send(new Message(Command.JOIN_ROOM.name(), roomId));
            }
        });
    }

    private void onHistoryList(Message msg) {
        String encoded = msg.argCount() > 0 ? msg.arg(0) : "";
        lobbyModel.updateHistoryFromEncoded(encoded);
        Set<Integer> validIds = new HashSet<>();
        for (HistoryItem h : lobbyModel.getHistory()) validIds.add(h.id());
        checkedHistoryIds.retainAll(validIds);
        updateDeleteButtons();
    }

    private void handleRefreshStats() {
        if (!ClientSession.get().isGuest()) {
            ClientSession.get().send(new Message(Command.GET_STATS.name()));
        }
    }

    private void onStatsUpdated(Message msg) {
        if (msg.argCount() < 3) return;
        try {
            int wins = Integer.parseInt(msg.arg(0).trim());
            int losses = Integer.parseInt(msg.arg(1).trim());
            int draws = Integer.parseInt(msg.arg(2).trim());
            User user = ClientSession.get().getUser();
            if (user != null) {
                user.setStats(wins, losses, draws);
            }
            applyStats(wins, losses, draws);
        } catch (NumberFormatException ignored) { }
    }

    private void onHistoryDeleted(Message msg) {
        String target = msg.argCount() > 0 ? msg.arg(0) : "";
        toast(Tone.OK, "ALL".equalsIgnoreCase(target)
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
            case "ROOM_NOT_PLAYING" -> "Phòng này hiện chưa bắt đầu hoặc đã kết thúc!";
            case "ROOM_PRIVATE" -> "Đây là phòng riêng tư, không hỗ trợ thao tác này!";
            case "NOT_LOGGED_IN" -> "Phiên đăng nhập đã hết hạn!";
            case "FRIEND_NOT_FOUND" -> "Không tìm thấy người chơi với email này!";
            case "CANNOT_ADD_SELF" -> "Không thể tự kết bạn với chính mình!";
            case "ALREADY_FRIENDS" -> "Hai bạn đã là bạn bè rồi!";
            case "ALREADY_PENDING" -> "Bạn đã gửi lời mời trước đó rồi!";
            case "FRIEND_OFFLINE" -> "Bạn bè hiện không trực tuyến!";
            case "FRIEND_BUSY" -> "Bạn bè đang ở trong một phòng hoặc ván khác!";
            default -> !text.isBlank() ? text : code;
        };
        // Lời mời kết bạn bị lỗi → bật lại các nút "Đồng ý"
        renderPendingRequests();
        toast(Tone.ERROR, display);
    }
}
