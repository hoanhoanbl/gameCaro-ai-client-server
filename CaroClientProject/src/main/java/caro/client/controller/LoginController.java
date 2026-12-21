package caro.client.controller;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import caro.client.app.SceneManager;
import caro.client.app.Screen;
import caro.client.model.ClientSession;
import caro.client.model.GameInfo;
import caro.client.model.User;
import caro.client.net.NetworkClient;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.common.protocol.Protocol;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public class LoginController {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{3,16}$");
    private static final String USERNAME_RULE = "Dùng 3–16 ký tự: chữ không dấu, số hoặc dấu gạch dưới (_).";
    private static final String PASSWORD_RULE = "Mật khẩu cần 6–32 ký tự và không chứa dấu |.";

    @FXML private ToggleButton loginTabBtn;
    @FXML private ToggleButton registerTabBtn;
    @FXML private HBox tabBar;
    @FXML private Label formTitle;
    @FXML private Label formSubtitle;
    @FXML private VBox formFields;
    @FXML private Label usernameHint;
    @FXML private Label passwordHint;

    @FXML private TextField usernameField;
    @FXML private VBox emailBox;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private TextField visiblePasswordField;
    @FXML private ToggleButton showPasswordBtn;
    @FXML private VBox confirmPasswordBox;
    @FXML private PasswordField confirmPasswordField;
    @FXML private TextField visibleConfirmPasswordField;
    @FXML private ToggleButton showConfirmPasswordBtn;

    @FXML private Label messageLabel;
    @FXML private Button actionBtn;
    @FXML private VBox guestBox;
    @FXML private ToggleGroup difficultyLevels;
    @FXML private Label difficultyDescription;
    @FXML private Button changeServerBtn;
    @FXML private Label endpointLabel;

    private final SimpleBooleanProperty busy = new SimpleBooleanProperty();
    private boolean isRegisterMode;

    /** Email: phần tên miền cấp cao từ 2 ký tự trở lên (chấp nhận .travel, .museum…). */
    static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.-]+@([\\w-]+\\.)+[\\w-]{2,}$");

    private final BusSubscriptions subscriptions = new BusSubscriptions();

    @FXML
    public void initialize() {
        difficultyLevels.selectedToggleProperty().addListener((obs, old, selected) -> updateDifficultyDescription());
        updateDifficultyDescription();
        setupPasswordToggle(passwordField, visiblePasswordField, showPasswordBtn, "mật khẩu");
        setupPasswordToggle(confirmPasswordField, visibleConfirmPasswordField, showConfirmPasswordBtn, "mật khẩu xác nhận");
        messageLabel.managedProperty().bind(messageLabel.visibleProperty());
        tabBar.disableProperty().bind(busy);
        formFields.disableProperty().bind(busy);
        actionBtn.disableProperty().bind(busy);
        guestBox.disableProperty().bind(busy);
        changeServerBtn.disableProperty().bind(busy);
        updateEndpoint();

        // Handler tự hủy khi rời màn hình: mở lại màn hình đăng nhập không làm WELCOME chạy hai lần.
        subscriptions.on(Command.WELCOME, this::onWelcome)
                .on(Command.REGISTERED, this::onRegistered)
                .on(Command.GAME_START, this::onGameStart)
                .on(Command.ERROR, this::onError)
                .bindTo(usernameField);

        setMode(false);
    }

    @FXML
    public void showLoginView() {
        loginTabBtn.setSelected(true);
        if (isRegisterMode) {
            setMode(false);
            usernameField.requestFocus();
        }
    }

    @FXML
    public void showRegisterView() {
        registerTabBtn.setSelected(true);
        if (!isRegisterMode) {
            setMode(true);
            usernameField.requestFocus();
        }
    }

    private void setMode(boolean register) {
        isRegisterMode = register;
        (register ? registerTabBtn : loginTabBtn).setSelected(true);
        formTitle.setText(register ? "Tạo tài khoản" : "Đăng nhập");
        formSubtitle.setText(register ? "Lưu kết quả và chơi cùng bạn bè." : "Vào sảnh để tham gia phòng đấu.");
        actionBtn.setText(register ? "Tạo tài khoản" : "Đăng nhập");
        for (Node node : new Node[] {usernameHint, passwordHint, confirmPasswordBox, emailBox}) {
            node.setVisible(register);
            node.setManaged(register);
        }
        guestBox.setVisible(!register);
        guestBox.setManaged(!register);
        clearPasswords();
        messageLabel.setVisible(false);
    }

    private void setupPasswordToggle(PasswordField masked, TextField plain, ToggleButton toggle, String label) {
        plain.textProperty().bindBidirectional(masked.textProperty());
        plain.visibleProperty().bind(toggle.selectedProperty());
        masked.visibleProperty().bind(toggle.selectedProperty().not());
        plain.managedProperty().bind(plain.visibleProperty());
        masked.managedProperty().bind(masked.visibleProperty());
        SVGPath eye = new SVGPath();
        eye.setContent("M1 10 C5 3 15 3 19 10 C15 17 5 17 1 10 Z M13 10 A3 3 0 1 1 7 10 A3 3 0 1 1 13 10");
        eye.getStyleClass().add("entry-eye");
        SVGPath slash = new SVGPath();
        slash.setContent("M2 2 L18 18");
        slash.getStyleClass().add("entry-eye");
        slash.visibleProperty().bind(toggle.selectedProperty());
        Pane icon = new Pane(eye, slash);
        icon.setMinSize(20, 20);
        icon.setPrefSize(20, 20);
        icon.setMaxSize(20, 20);
        icon.setMouseTransparent(true);
        toggle.setGraphic(icon);
        toggle.accessibleTextProperty().bind(Bindings.when(toggle.selectedProperty())
                .then("Ẩn " + label).otherwise("Hiện " + label));
        Tooltip tooltip = new Tooltip();
        tooltip.textProperty().bind(toggle.accessibleTextProperty());
        toggle.setTooltip(tooltip);
    }

    private int selectedBotLevel() {
        return difficultyLevels.getSelectedToggle() == null ? 1
                : Integer.parseInt(difficultyLevels.getSelectedToggle().getUserData().toString());
    }

    private void updateDifficultyDescription() {
        difficultyDescription.setText(switch (selectedBotLevel()) {
            case 2 -> "Thử sức với đối thủ tính toán kỹ hơn.";
            case 3 -> "Thử thách cao nhất. Máy có thể cần thêm thời gian để đi.";
            default -> "Phù hợp để làm quen bàn cờ và thử cách chơi.";
        });
    }

    private void clearPasswords() {
        showPasswordBtn.setSelected(false);
        showConfirmPasswordBtn.setSelected(false);
        passwordField.clear();
        confirmPasswordField.clear();
    }

    @FXML
    public void handleAction() {
        if (busy.get()) return;
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        TextField passwordInput = showPasswordBtn.isSelected() ? visiblePasswordField : passwordField;

        if (username.isEmpty()) {
            showInputError("Nhập tên đăng nhập.", usernameField);
            return;
        }
        if (username.contains("|") || (isRegisterMode && !USERNAME_PATTERN.matcher(username).matches())) {
            showInputError(isRegisterMode ? USERNAME_RULE : "Tên đăng nhập không chứa dấu |.", usernameField);
            return;
        }
        if (password.isEmpty()) {
            showInputError("Nhập mật khẩu.", passwordInput);
            return;
        }
        if (password.contains("|")) {
            showInputError("Mật khẩu không chứa dấu |.", passwordInput);
            return;
        }

        if (isRegisterMode) {
            if (password.length() < 6 || password.length() > 32) {
                showInputError(PASSWORD_RULE, passwordInput);
                return;
            }
            if (!password.equals(confirmPasswordField.getText())) {
                TextField confirmInput = showConfirmPasswordBtn.isSelected() ? visibleConfirmPasswordField : confirmPasswordField;
                showInputError("Hai mật khẩu chưa khớp. Nhập lại mật khẩu xác nhận.", confirmInput);
                return;
            }

            String email = emailField.getText().trim();
            if (!email.isEmpty() && (email.length() > 100 || !EMAIL_PATTERN.matcher(email).matches())) {
                showInputError("Nhập email hợp lệ (tối đa 100 ký tự) hoặc để trống.", emailField);
                return;
            }
            Message request = email.isEmpty()
                    ? new Message(Command.REGISTER.name(), username, password)
                    : new Message(Command.REGISTER.name(), username, password, email);
            sendRequest(request, "Đang tạo tài khoản…");
        } else {
            Message request = new Message(Command.LOGIN.name(), username, password);
            if (request.format().getBytes(StandardCharsets.UTF_8).length > Protocol.MAX_LINE_BYTES) {
                showInputError("Tên đăng nhập hoặc mật khẩu quá dài.", usernameField);
                return;
            }
            sendRequest(request, "Đang đăng nhập…");
        }
    }

    private void showInputError(String text, TextField field) {
        showNotice("error", text);
        field.requestFocus();
    }

    private void showNotice(String state, String text) {
        messageLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), state.equals("error"));
        messageLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("success"), state.equals("success"));
        messageLabel.setText(text);
        messageLabel.setVisible(true);
    }

    private void updateEndpoint() {
        NetworkClient network = NetworkClient.get();
        endpointLabel.setText(network.isConnected()
                ? "Máy chủ " + network.lastHost() + ":" + network.lastPort()
                : "Chưa kết nối");
    }

    private void sendRequest(Message request, String progress) {
        if (busy.get()) return;
        busy.set(true);
        NetworkClient network = NetworkClient.get();
        if (network.isConnected()) {
            showNotice("pending", progress);
            ClientSession.get().send(request);
            return;
        }
        showNotice("pending", "Đang kết nối lại với máy chủ…");
        Thread worker = new Thread(() -> {
            boolean connected = network.reconnect();
            Platform.runLater(() -> {
                updateEndpoint();
                if (connected && network.isConnected()) {
                    showNotice("pending", progress);
                    ClientSession.get().send(request);
                } else {
                    busy.set(false);
                    showNotice("error", "Chưa kết nối được. Kiểm tra máy chủ hoặc chọn Đổi máy chủ.");
                }
            });
        }, "CaroClient-Reconnect");
        worker.setDaemon(true);
        worker.start();
    }

    private void onWelcome(Message msg) {
        String username = msg.arg(0);
        String email = msg.argCount() > 1 ? msg.arg(1) : "";
        int wins = msg.argCount() > 2 ? parseIntSafe(msg.arg(2)) : 0;
        int losses = msg.argCount() > 3 ? parseIntSafe(msg.arg(3)) : 0;
        int draws = msg.argCount() > 4 ? parseIntSafe(msg.arg(4)) : 0;
        // Không giữ mật khẩu trong bộ nhớ sau khi đăng nhập.
        User user = new User(username, null, email);
        user.setStats(wins, losses, draws);
        ClientSession.get().setUser(user);
        clearPasswords();
        ClientSession.get().setGuest(false);

        SceneManager.get().show(Screen.LOBBY);
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException | NullPointerException e) {
            return 0;
        }
    }

    private void onRegistered(Message msg) {
        String registeredUser = msg.arg(0);
        busy.set(false);
        showLoginView();
        usernameField.setText(registeredUser);
        emailField.clear();
        showNotice("success", "Đã tạo tài khoản " + registeredUser + ". Nhập mật khẩu để đăng nhập.");
        passwordField.requestFocus();
    }

    private void onError(Message msg) {
        String code = msg.arg(0);
        String text = msg.argCount() > 1 ? msg.arg(1) : "";

        String displayMsg;
        switch (code) {
            case "USERNAME_INVALID" -> displayMsg = USERNAME_RULE;
            case "PASSWORD_INVALID" -> displayMsg = PASSWORD_RULE;
            case "USERNAME_TAKEN" -> displayMsg = "Tên đăng nhập đã tồn tại! Vui lòng chọn tên khác.";
            case "INVALID_CREDENTIALS" -> displayMsg = "Tên đăng nhập hoặc mật khẩu không chính xác!";
            case "ALREADY_LOGGED_IN" -> displayMsg = "Tài khoản này hiện đang đăng nhập ở một nơi khác!";
            case "DB_UNAVAILABLE" -> displayMsg = "Lỗi kết nối cơ sở dữ liệu MySQL trên server!";
            case "NOT_LOGGED_IN" -> displayMsg = "Bạn chưa đăng nhập!";
            case "INVALID_LEVEL" -> displayMsg = "Độ khó bot không hợp lệ (chọn từ 1 đến 3)!";
            case "ALREADY_IN_GAME" -> displayMsg = "Bạn đang ở trong một ván đấu khác!";
            default -> displayMsg = !text.isEmpty() ? text : code;
        }

        busy.set(false);
        showNotice("error", displayMsg);
    }

    @FXML
    public void handlePlayWithBot() {
        int level = selectedBotLevel();
        sendRequest(new Message(Command.PLAY_BOT.name(), String.valueOf(level)), "Đang tạo ván đấu với máy…");
    }

    private void onGameStart(Message msg) {
        // GAME_START|roomId|mySymbol|opponentName|firstSymbol
        if (msg.argCount() >= 4) {
            String roomId = msg.arg(0);
            String mySymbol = msg.arg(1);
            String opponent = msg.arg(2);
            String firstSymbol = msg.arg(3);

            ClientSession session = ClientSession.get();
            session.setUser(null);
            session.setPlayerName("Khách");
            session.setGuest(true);
            session.setCurrentGame(new GameInfo(roomId, mySymbol, opponent, firstSymbol, true));

            clearPasswords();
            subscriptions.disposeAll();
            SceneManager.get().show(Screen.GAME);
        }
    }

    @FXML
    public void backToConnect() {
        clearPasswords();
        NetworkClient.get().disconnect();
        SceneManager.get().show(Screen.CONNECT);
    }
}
