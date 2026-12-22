package caro.client.controller;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import caro.client.app.Screen;
import caro.client.app.SceneManager;
import caro.client.model.ClientSession;
import caro.client.model.GameInfo;
import caro.client.model.GameModel;
import caro.client.model.LocalGame;
import caro.client.model.TurnCountdown;
import caro.client.view.BoardCanvas;
import caro.client.view.DrawOfferDialog;
import caro.client.view.ResultDialog;
import caro.client.view.SurrenderDialog;
import caro.client.view.UndoRequestDialog;
import caro.common.model.EndReason;
import caro.common.model.Symbol;
import caro.common.protocol.Command;
import caro.common.protocol.Message;

import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình ván cờ: click ô → gửi {@code MOVE}; nhận {@code MOVED}, {@code ERROR}, {@code GAME_OVER}
 * → cập nhật {@link GameModel}. {@link BoardCanvas} và các nhãn tự cập nhật qua binding (R3);
 * hết ván thì mở {@link ResultDialog}.
 */
public class GameController {
    @FXML private BoardCanvas boardCanvas;
    @FXML private Label infoLabel;
    @FXML private Label turnLabel;
    @FXML private Label errorLabel;
    @FXML private Label timerLabel;
    @FXML private Node chat;
    @FXML private Region botSpacer;
    @FXML private Button surrenderButton;
    @FXML private Button drawButton;
    @FXML private Button undoButton;
    @FXML private VBox replayBox;
    @FXML private Label replayStepLabel;
    @FXML private Button autoPlayBtn;
    @FXML private HBox playerXRow;
    @FXML private Label playerXNameLabel;
    @FXML private Label playerXTurnBadge;
    @FXML private HBox playerORow;
    @FXML private Label playerONameLabel;
    @FXML private Label playerOTurnBadge;
    @FXML private Label moveCountLabel;

    private final GameModel model = new GameModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();
    private boolean spectator;         // chế độ khán giả (chỉ xem)
    private String specPlayerX = "";
    private String specPlayerO = "";
    private boolean dialogOpen;        // hộp thoại kết quả đang mở
    private boolean opponentGone;      // đối thủ đã rời phòng: không còn Chơi lại
    private Dialog<Boolean> confirmDialog;   // hộp thoại xác nhận đầu hàng đang mở, null nếu không có
    private Dialog<Boolean> drawDialog;      // hộp thoại đối thủ đề nghị hòa đang mở, null nếu không có
    private final BooleanProperty drawPending = new SimpleBooleanProperty();   // mình đã đề nghị hòa, đang chờ trả lời
    private Dialog<Boolean> undoDialog;      // hộp thoại đối thủ xin đi lại đang mở, null nếu không có
    private Dialog<ResultDialog.Choice> resultDialogRef;   // hộp thoại kết quả đang mở, null nếu không có
    private boolean undoPending;       // mình đã xin đi lại, đang chờ đối thủ trả lời
    private boolean undoUsed;          // ván này đã đi lại (một lần mỗi ván)
    private boolean vsBot;
    private Timeline replayTimeline;
    private final TurnCountdown countdown = new TurnCountdown();   // đếm ngược lượt hiện tại, đồng bộ theo TURN_TIMER
    private Timeline clockTimeline;                                 // mỗi giây trừ một giây trên countdown

    @FXML
    public void initialize() {
        GameInfo info = ClientSession.get().currentGame();
        spectator = info != null && info.spectator();
        if (spectator) {
            specPlayerX = info.playerXName();
            specPlayerO = info.playerOName();
            Symbol turnNow = parseSymbol(info.firstSymbol(), Symbol.X);
            model.start(Symbol.X, "", turnNow);
            applyEncodedMoves(info.encodedMoves());
            model.currentTurn.set(turnNow);
        } else if (info != null) {
            model.start(parseSymbol(info.mySymbol(), Symbol.X), info.opponentName(),
                    parseSymbol(info.firstSymbol(), Symbol.X));
        } else {
            model.start(Symbol.X, "", Symbol.X);   // mở thẳng màn hình khi chưa có GAME_START
        }

        vsBot = info != null && info.vsBot();
        if (chat != null && vsBot) {   // đấu với máy thì không có ai để chat
            chat.setVisible(false);
            chat.setManaged(false);
        }
        if (botSpacer != null) {
            botSpacer.setVisible(vsBot);
            botSpacer.setManaged(vsBot);
        }

        boardCanvas.setModel(model);
        if (!spectator) {
            boardCanvas.setOnCellClicked(this::sendMove);
        }

        infoLabel.setText(spectator
                ? "Cờ Caro · Đang xem (Khán giả)"
                : (vsBot ? "Cờ Caro · Ván đấu với robot" : "Cờ Caro · Ván đấu online"));
        turnLabel.textProperty().bind(Bindings.createStringBinding(
                this::turnText, model.currentTurn, model.mySymbol, model.outcome));
        if (moveCountLabel != null) {
            moveCountLabel.textProperty().bind(Bindings.createStringBinding(
                    () -> "Nước thứ " + model.getPlayedMoves() + " · Xếp đủ 5 quân liên tiếp để thắng",
                    model.playedMovesProperty()));
        }
        errorLabel.textProperty().bind(model.errorMessage);
        setupClock();
        if (drawButton != null) {
            if (spectator || vsBot) {   // khán giả chỉ xem; không cầu hòa với máy
                drawButton.setVisible(false);
                drawButton.setManaged(false);
            } else {
                drawButton.disableProperty().bind(model.outcome.isNotNull().or(drawPending));
                showOnlyWhilePlaying(drawButton);
            }
        }
        if (undoButton != null) {
            if (spectator) {   // khán giả chỉ xem
                undoButton.setVisible(false);
                undoButton.setManaged(false);
            } else if (!vsBot) {   // đấu máy thì vẫn có thể đi lại sau khi thua
                showOnlyWhilePlaying(undoButton);
            }
            model.outcome.addListener((obs, o, n) -> refreshUndoButton());
            model.playedMovesProperty().addListener((obs, o, n) -> refreshUndoButton());
            refreshUndoButton();
        }
        if (spectator) {
            surrenderButton.setVisible(false);
            surrenderButton.setManaged(false);
        } else {
            surrenderButton.disableProperty().bind(model.outcome.isNotNull());   // hết ván thì không đầu hàng được
            showOnlyWhilePlaying(surrenderButton);
        }

        updatePlayerRows();
        model.mySymbol.addListener((obs, o, n) -> updatePlayerRows());
        model.opponentName.addListener((obs, o, n) -> updatePlayerRows());
        model.currentTurn.addListener((obs, o, n) -> updatePlayerRows());
        model.outcome.addListener((obs, o, n) -> updatePlayerRows());

        if (replayBox != null) {
            replayBox.visibleProperty().bind(model.outcome.isNotNull());
            replayBox.managedProperty().bind(model.outcome.isNotNull());
        }
        if (replayStepLabel != null) {
            replayStepLabel.textProperty().bind(Bindings.createStringBinding(
                    () -> "Bước: " + model.getReplayStep() + " / " + model.getTotalMoves(),
                    model.replayStepProperty(), model.totalMovesProperty()));
        }

        // Tự hủy đăng ký khi màn hình bị thay, kể cả khi controller khác chuyển màn hình.
        subscriptions.on(Command.MOVED, this::handleMoved)
                .on(Command.ERROR, this::handleError)
                .on(Command.GAME_OVER, this::handleGameOver)
                .on(Command.GAME_START, this::handleGameStart)
                .on(Command.TURN_TIMER, this::handleTurnTimer)
                .on(Command.TURN_SKIPPED, this::handleTurnSkipped)
                .on(Command.SPECTATE_START, this::handleSpectateStart)
                .on(Command.REMATCH_REQUESTED, this::handleRematchRequested)
                .on(Command.DRAW_OFFERED, this::handleDrawOffered)
                .on(Command.DRAW_DECLINED, this::handleDrawDeclined)
                .on(Command.DRAW_CANCELLED, this::handleDrawCancelled)
                .on(Command.UNDO_REQUESTED, this::handleUndoRequested)
                .on(Command.UNDO_DECLINED, this::handleUndoDeclined)
                .on(Command.UNDO_CANCELLED, this::handleUndoCancelled)
                .on(Command.UNDONE, this::handleUndone)
                .on(Command.OPPONENT_LEFT_ROOM, this::handleOpponentLeft)
                .on(Command.BACK_TO_LOGIN, msg -> leaveTo(screenAfter(Command.BACK_TO_LOGIN, model.isOver())))
                .on(Command.ROOM_LIST, msg -> leaveTo(screenAfter(Command.ROOM_LIST, model.isOver())))
                .bindTo(boardCanvas);
    }

    /** Hết ván thì ẩn nút không còn dùng được, nhường chỗ cho khung tua lại; ván mới bắt đầu thì hiện lại. */
    private void showOnlyWhilePlaying(Button button) {
        button.visibleProperty().bind(model.outcome.isNull());
        button.managedProperty().bind(model.outcome.isNull());
    }

    /** Nhãn đếm ngược bám theo {@link #countdown}; mỗi giây trừ một giây, dừng khi màn hình bị thay. */
    private void setupClock() {
        if (timerLabel != null) {
            timerLabel.textProperty().bind(Bindings.createStringBinding(
                    countdown::text, countdown.secondsLeftProperty(), countdown.runningProperty()));
            timerLabel.visibleProperty().bind(countdown.runningProperty());
            timerLabel.managedProperty().bind(countdown.runningProperty());
            countdown.secondsLeftProperty().addListener((obs, o, n) -> {
                boolean urgent = countdown.isRunning() && n.intValue() <= 5;
                timerLabel.getStyleClass().remove("timer-label-urgent");
                if (urgent) timerLabel.getStyleClass().add("timer-label-urgent");
            });
        }
        clockTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (boardCanvas.getScene() == null) stopClock();   // màn hình đã bị thay
            else countdown.tick();
        }));
        clockTimeline.setCycleCount(Timeline.INDEFINITE);
        clockTimeline.play();
    }

    private void stopClock() {
        countdown.stop();
        if (clockTimeline != null) {
            clockTimeline.stop();
            clockTimeline = null;
        }
    }

    /** {@code TURN_TIMER|symbol|secondsLeft}: đồng bộ đếm ngược theo server. */
    private void handleTurnTimer(Message msg) {
        if (model.isOver()) return;
        try {
            if (msg.argCount() != 2) throw new IllegalArgumentException("cần 2 tham số");
            Symbol.valueOf(msg.arg(0));
            countdown.start(Integer.parseInt(msg.arg(1)));
        } catch (IllegalArgumentException e) {   // gồm NumberFormatException
            System.err.println("[GameController] TURN_TIMER sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
        }
    }

    /** {@code TURN_SKIPPED|skipped|next|consecutive}: bên {@code skipped} hết giờ nên bị bỏ lượt. */
    private void handleTurnSkipped(Message msg) {
        if (model.isOver()) return;
        try {
            if (msg.argCount() != 3) throw new IllegalArgumentException("cần 3 tham số");
            Symbol skipped = Symbol.valueOf(msg.arg(0));
            Symbol next = Symbol.valueOf(msg.arg(1));
            int consecutive = Integer.parseInt(msg.arg(2));
            model.applySkip(skipped, next);
            drawPending.set(false);   // bỏ lượt hủy mọi đề nghị hòa đang chờ
            undoPending = false;      // và mọi yêu cầu đi lại đang chờ
            refreshUndoButton();
            String who = spectator ? skipped.name() : (skipped == model.mySymbol.get() ? "Bạn" : "Đối thủ");
            model.errorMessage.set(LocalGame.skipMessage(who, consecutive));
        } catch (IllegalArgumentException e) {
            System.err.println("[GameController] TURN_SKIPPED sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
        }
    }

    private void updatePlayerRows() {
        if (playerXRow == null || playerORow == null) return;
        if (spectator) {
            playerXNameLabel.setText(specPlayerX.isBlank() ? "Người chơi X" : specPlayerX);
            playerONameLabel.setText(specPlayerO.isBlank() ? "Người chơi O" : specPlayerO);
        } else {
            Symbol me = model.mySymbol.get();
            String opp = model.opponentName.get();
            String oppDisplay = (opp == null || opp.isBlank()) ? "Đối thủ" : ("BOT".equalsIgnoreCase(opp) ? "BOT" : opp + " · đối thủ");

            playerXNameLabel.setText(me == Symbol.X ? "Bạn" : oppDisplay);
            playerONameLabel.setText(me == Symbol.O ? "Bạn" : oppDisplay);
        }

        boolean xActive = !model.isOver() && model.currentTurn.get() == Symbol.X;
        boolean oActive = !model.isOver() && model.currentTurn.get() == Symbol.O;

        playerXRow.getStyleClass().remove("player-row-active");
        playerORow.getStyleClass().remove("player-row-active");
        if (xActive) playerXRow.getStyleClass().add("player-row-active");
        if (oActive) playerORow.getStyleClass().add("player-row-active");

        if (playerXTurnBadge != null) playerXTurnBadge.setVisible(xActive);
        if (playerOTurnBadge != null) playerOTurnBadge.setVisible(oActive);
    }

    private String turnText() {
        GameModel.Outcome o = model.outcome.get();
        if (spectator) {
            if (o != null) {
                if (o.isDraw()) return "Kết thúc: Hòa!";
                String winnerName = o.winner() == Symbol.X ? specPlayerX : specPlayerO;
                return "Kết thúc: " + (winnerName.isBlank() ? o.winner() : winnerName) + " (" + o.winner() + ") thắng!";
            }
            Symbol t = model.currentTurn.get();
            String who = t == Symbol.X ? specPlayerX : specPlayerO;
            return "Lượt " + (who.isBlank() ? t.name() : who) + " (" + t + ")";
        }
        if (o != null) return "Kết thúc: " + ResultDialog.title(o.resultFor(model.mySymbol.get()));
        return model.isMyTurn() ? "Đến lượt bạn (" + model.currentTurn.get() + ")"
                : "Lượt đối thủ (" + model.currentTurn.get() + ")";
    }

    /** Nút Đầu hàng: hỏi xác nhận, đồng ý mới gửi {@code SURRENDER}. */
    @FXML
    private void surrender() {
        if (!canSurrender(model, confirmDialog != null)) return;
        confirmDialog = SurrenderDialog.show(
                boardCanvas.getScene() == null ? null : boardCanvas.getScene().getWindow(), this::onSurrenderAnswer);
    }

    private void onSurrenderAnswer(boolean confirmed) {
        confirmDialog = null;
        // Ván có thể đã kết thúc trong lúc hộp thoại mở (đối thủ đầu hàng/thoát): không gửi lệnh thừa.
        if (confirmed && !model.isOver()) ClientSession.get().send(new Message(Command.SURRENDER.name()));
    }

    /** Chỉ đầu hàng được khi ván đang diễn ra và chưa có hộp thoại xác nhận nào đang mở. */
    static boolean canSurrender(GameModel model, boolean confirmOpen) {
        return !model.isOver() && !confirmOpen;
    }

    /** Nút Cầu hòa: gửi {@code DRAW_OFFER}, khóa nút cho tới khi đối thủ trả lời hoặc đề nghị bị hủy. */
    @FXML
    private void offerDraw() {
        if (spectator || model.isOver() || drawPending.get()) return;
        drawPending.set(true);
        model.errorMessage.set("Đã gửi đề nghị hòa, đang chờ đối thủ…");
        ClientSession.get().send(new Message(Command.DRAW_OFFER.name()));
    }

    /** {@code DRAW_OFFERED|fromName}: đối thủ đề nghị hòa; hỏi mình đồng ý hay từ chối. */
    private void handleDrawOffered(Message msg) {
        if (spectator || model.isOver()) return;
        closeDrawDialog();
        String from = msg.argCount() > 0 ? msg.arg(0) : "";
        drawDialog = DrawOfferDialog.show(
                boardCanvas.getScene() == null ? null : boardCanvas.getScene().getWindow(), from, this::onDrawAnswer);
    }

    private void onDrawAnswer(boolean accepted) {
        if (drawDialog == null) return;   // đã đóng bằng code (đề nghị bị hủy, ván kết thúc): không gửi lệnh thừa
        drawDialog = null;
        if (model.isOver()) return;
        ClientSession.get().send(new Message((accepted ? Command.DRAW_ACCEPT : Command.DRAW_DECLINE).name()));
    }

    /** Đóng hộp thoại đề nghị hòa bằng code mà không gửi gì lên server. */
    private void closeDrawDialog() {
        Dialog<Boolean> d = drawDialog;
        drawDialog = null;
        if (d != null) d.close();
    }

    /** {@code DRAW_DECLINED|byName}: đối thủ từ chối; ván tiếp tục. */
    private void handleDrawDeclined(Message msg) {
        drawPending.set(false);
        String by = msg.argCount() > 0 && !msg.arg(0).isBlank() ? msg.arg(0) : "Đối thủ";
        model.errorMessage.set(by + " từ chối hòa.");
    }

    /** {@code DRAW_CANCELLED}: có nước đi mới nên đề nghị đang chờ bị hủy. */
    private void handleDrawCancelled(Message msg) {
        drawPending.set(false);
        closeDrawDialog();
        model.errorMessage.set("Đề nghị hòa đã bị hủy do có nước đi mới.");
    }

    /**
     * Nút Đi lại bật khi: ván đang diễn ra và mình đã đánh ít nhất một nước, hoặc ván vừa kết thúc do robot thắng
     * bằng 5 quân; và chưa dùng quyền đi lại, chưa có yêu cầu của mình đang chờ.
     */
    static boolean canUndo(GameModel model, boolean vsBot, boolean undoUsed, boolean pending) {
        if (undoUsed || pending) return false;
        GameModel.Outcome o = model.outcome.get();
        if (o == null) return model.hasMoveBy(model.mySymbol.get());
        return vsBot && o.reason() == EndReason.FIVE && o.winner() != null && o.winner() != model.mySymbol.get();
    }

    private void refreshUndoButton() {
        if (undoButton != null && !spectator) undoButton.setDisable(!canUndo(model, vsBot, undoUsed, undoPending));
    }

    /** Nút Đi lại: gửi {@code UNDO_REQUEST}; đấu máy thì đi lại ngay, ván LAN chờ đối thủ đồng ý. */
    @FXML
    private void undo() {
        if (spectator || !canUndo(model, vsBot, undoUsed, undoPending)) return;
        if (!vsBot && !model.isOver()) {
            undoPending = true;
            model.errorMessage.set("Đã gửi yêu cầu đi lại, đang chờ đối thủ…");
            refreshUndoButton();
        }
        ClientSession.get().send(new Message(Command.UNDO_REQUEST.name()));
    }

    /** {@code UNDO_REQUESTED|fromName}: đối thủ xin đi lại; hỏi mình đồng ý hay từ chối. */
    private void handleUndoRequested(Message msg) {
        if (spectator || model.isOver()) return;
        closeUndoDialog();
        String from = msg.argCount() > 0 ? msg.arg(0) : "";
        undoDialog = UndoRequestDialog.show(
                boardCanvas.getScene() == null ? null : boardCanvas.getScene().getWindow(), from, this::onUndoAnswer);
    }

    private void onUndoAnswer(boolean accepted) {
        if (undoDialog == null) return;   // đã đóng bằng code (bị hủy, ván kết thúc): không gửi lệnh thừa
        undoDialog = null;
        if (model.isOver()) return;
        ClientSession.get().send(new Message((accepted ? Command.UNDO_ACCEPT : Command.UNDO_DECLINE).name()));
    }

    /** Đóng hộp thoại xin đi lại bằng code mà không gửi gì lên server. */
    private void closeUndoDialog() {
        Dialog<Boolean> d = undoDialog;
        undoDialog = null;
        if (d != null) d.close();
    }

    /** {@code UNDO_DECLINED|byName}: đối thủ từ chối; ván tiếp tục, mình vẫn còn quyền đi lại. */
    private void handleUndoDeclined(Message msg) {
        undoPending = false;
        refreshUndoButton();
        String by = msg.argCount() > 0 && !msg.arg(0).isBlank() ? msg.arg(0) : "Đối thủ";
        model.errorMessage.set(by + " không cho đi lại.");
    }

    /** {@code UNDO_CANCELLED}: có nước đi mới hoặc lượt bỏ qua nên yêu cầu đang chờ bị hủy. */
    private void handleUndoCancelled(Message msg) {
        undoPending = false;
        closeUndoDialog();
        refreshUndoButton();
        model.errorMessage.set("Yêu cầu đi lại đã bị hủy do có nước đi mới.");
    }

    /** {@code UNDONE|symbol|steps|next}: ván được thu hồi; gỡ đúng {@code steps} mục, xóa kết quả (nếu có). */
    private void handleUndone(Message msg) {
        try {
            if (msg.argCount() != 3) throw new IllegalArgumentException("cần 3 tham số");
            Symbol who = Symbol.valueOf(msg.arg(0));
            int steps = Integer.parseInt(msg.arg(1));
            Symbol next = Symbol.valueOf(msg.arg(2));
            stopAutoPlay();
            Dialog<ResultDialog.Choice> result = resultDialogRef;
            resultDialogRef = null;
            if (result != null) result.close();   // ván mở lại: bỏ hộp thoại "Bạn thua"
            model.applyUndo(steps, next);
            undoPending = false;
            undoUsed = true;
            drawPending.set(false);
            closeUndoDialog();
            closeDrawDialog();
            if (confirmDialog != null) confirmDialog.close();
            countdown.stop();   // TURN_TIMER của lượt mới tới ngay sau UNDONE
            String name = spectator ? who.name() : (who == model.mySymbol.get() ? "Bạn" : "Đối thủ");
            model.errorMessage.set(name + " đã đi lại.");
            refreshUndoButton();
        } catch (IllegalArgumentException e) {   // gồm NumberFormatException
            System.err.println("[GameController] UNDONE sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
        }
    }

    private void sendMove(int row, int col) {
        if (spectator || model.isOver()) return;   // khán giả chỉ xem; hết ván thì chặn sớm
        ClientSession.get().send(new Message(Command.MOVE.name(), String.valueOf(row), String.valueOf(col)));
    }

    /** {@code MOVED|symbol|row|col|nextSymbol}. */
    private void handleMoved(Message msg) {
        try {
            if (msg.argCount() != 4) throw new IllegalArgumentException("cần 4 tham số");
            Symbol symbol = Symbol.valueOf(msg.arg(0));
            int row = Integer.parseInt(msg.arg(1));
            int col = Integer.parseInt(msg.arg(2));
            Symbol next = Symbol.valueOf(msg.arg(3));
            model.applyMove(symbol, row, col, next);
            drawPending.set(false);   // nước đi mới hủy mọi đề nghị hòa đang chờ
            undoPending = false;      // và mọi yêu cầu đi lại đang chờ
            refreshUndoButton();
        } catch (IllegalArgumentException e) {   // gồm NumberFormatException
            System.err.println("[GameController] MOVED sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
        }
    }

    /** {@code ERROR|code|message}: hiện thông báo, bàn cờ giữ nguyên. */
    private void handleError(Message msg) {
        String code = msg.argCount() > 0 ? msg.arg(0) : "";
        String text = msg.argCount() > 1 && !msg.arg(1).isBlank() ? msg.arg(1) : code;
        model.errorMessage.set(text.isEmpty() ? "Lỗi không xác định" : text);
        if (code.startsWith("DRAW_") || "NO_DRAW_OFFER".equals(code)) drawPending.set(false);   // đề nghị bị từ chối ở server
        if (code.startsWith("UNDO_") || "NO_UNDO_REQUEST".equals(code)) {   // yêu cầu đi lại bị từ chối ở server
            undoPending = false;
            if ("UNDO_USED".equals(code)) undoUsed = true;
            refreshUndoButton();
        }
        if ("OPPONENT_GONE".equals(code)) opponentLeft();
    }

    /** {@code GAME_START|roomId|mySymbol|opponentName|firstSymbol} lần hai: chơi lại, đổi bên. */
    private void handleGameStart(Message msg) {
        GameInfo info;
        try {
            info = parseGameStart(msg);
        } catch (IllegalArgumentException e) {
            System.err.println("[GameController] GAME_START sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
            return;
        }
        ClientSession.get().setCurrentGame(info);
        opponentGone = false;
        drawPending.set(false);
        undoPending = false;
        undoUsed = false;
        vsBot = info.vsBot();
        closeDrawDialog();
        closeUndoDialog();
        stopAutoPlay();
        countdown.stop();   // TURN_TIMER của ván mới tới ngay sau GAME_START
        model.start(parseSymbol(info.mySymbol(), Symbol.X), info.opponentName(), parseSymbol(info.firstSymbol(), Symbol.X));
        refreshUndoButton();
    }

    private void handleSpectateStart(Message msg) {
        if (msg.argCount() < 4) return;
        String roomId = msg.arg(0);
        String px = msg.arg(1);
        String po = msg.arg(2);
        String turn = msg.arg(3);
        String encodedMoves = msg.argCount() >= 5 ? msg.arg(4) : "";
        GameInfo info = GameInfo.spectating(roomId, px, po, turn, encodedMoves);
        ClientSession.get().setCurrentGame(info);
        spectator = true;
        specPlayerX = px;
        specPlayerO = po;
        stopAutoPlay();
        countdown.stop();
        Symbol turnNow = parseSymbol(turn, Symbol.X);
        model.start(Symbol.X, "", turnNow);
        applyEncodedMoves(encodedMoves);
        model.currentTurn.set(turnNow);
        updatePlayerRows();
    }

    private void applyEncodedMoves(String encodedMoves) {
        if (encodedMoves == null || encodedMoves.isBlank()) return;
        for (String part : encodedMoves.split(";")) {
            String[] p = part.split(",");
            if (p.length == 2 && "SKIP".equals(p[0].trim())) {   // lượt bỏ qua do hết giờ
                try {
                    Symbol skipped = Symbol.valueOf(p[1].trim());
                    model.applySkip(skipped, skipped == Symbol.X ? Symbol.O : Symbol.X);
                } catch (IllegalArgumentException ignored) { }
                continue;
            }
            if (p.length != 3) continue;
            try {
                Symbol sym = Symbol.valueOf(p[0].trim());
                int r = Integer.parseInt(p[1].trim());
                int c = Integer.parseInt(p[2].trim());
                Symbol next = sym == Symbol.X ? Symbol.O : Symbol.X;
                model.applyMove(sym, r, c, next);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    /** {@code REMATCH_REQUESTED|fromName}: đối thủ muốn chơi lại; mở lại hộp thoại để mình đồng ý. */
    private void handleRematchRequested(Message msg) {
        String from = msg.argCount() > 0 && !msg.arg(0).isBlank() ? msg.arg(0) : "Đối thủ";
        model.errorMessage.set(from + " muốn chơi lại. Bấm \"Chơi lại\" để đồng ý.");
        if (model.isOver()) showResultDialog();
    }

    /** {@code OPPONENT_LEFT_ROOM}: đối thủ đã về sảnh. */
    private void handleOpponentLeft(Message msg) {
        if (spectator) {
            model.errorMessage.set("Phòng đấu đã đóng.");
            return;
        }
        model.errorMessage.set("Đối thủ đã rời phòng.");
        opponentLeft();
    }

    private void opponentLeft() {
        opponentGone = true;
        if (model.isOver() && !dialogOpen) showResultDialog();
    }

    /** Mở hộp thoại kết quả (không mở chồng hai hộp). */
    private void showResultDialog() {
        GameModel.Outcome o = model.outcome.get();
        if (o == null || dialogOpen) return;
        dialogOpen = true;
        boolean canUndoNow = canUndo(model, vsBot, undoUsed, undoPending);
        resultDialogRef = ResultDialog.show(boardCanvas.getScene() == null ? null : boardCanvas.getScene().getWindow(),
                o.resultFor(model.mySymbol.get()), o.reason(), ClientSession.get().isGuest(), !opponentGone,
                canUndoNow, choice -> {
                    dialogOpen = false;
                    resultDialogRef = null;
                    onResultChoice(choice);
                });
    }

    /** {@code GAME_START|roomId|mySymbol|opponentName|firstSymbol} → {@link GameInfo}. */
    static GameInfo parseGameStart(Message msg) {
        if (msg.argCount() != 4) throw new IllegalArgumentException("cần 4 tham số");
        String opponent = msg.arg(2);
        return new GameInfo(msg.arg(0), msg.arg(1), opponent, msg.arg(3), "BOT".equalsIgnoreCase(opponent));
    }

    /** {@code GAME_OVER|winner|reason|cells}: winner = X/O/DRAW, cells = {@code r,c;r,c;…} (có thể rỗng). */
    private void handleGameOver(Message msg) {
        if (model.isOver()) return;   // đã nhận rồi, tránh mở hộp thoại hai lần
        try {
            if (msg.argCount() < 2) throw new IllegalArgumentException("cần ít nhất 2 tham số");
            String w = msg.arg(0);
            Symbol winner = "DRAW".equals(w) ? null : Symbol.valueOf(w);
            EndReason reason = EndReason.valueOf(msg.arg(1));
            List<GameModel.Cell> cells = parseCells(msg.argCount() > 2 ? msg.arg(2) : "");
            model.finish(winner, reason, cells);
            if (confirmDialog != null) confirmDialog.close();   // ván đã xong, không hỏi đầu hàng nữa
            drawPending.set(false);
            countdown.stop();
            closeDrawDialog();                                   // ván đã xong, không hỏi hòa nữa
            closeUndoDialog();                                   // và không hỏi đi lại nữa
            undoPending = false;
        } catch (IllegalArgumentException e) {   // gồm NumberFormatException
            System.err.println("[GameController] GAME_OVER sai định dạng: " + msg.format() + " (" + e.getMessage() + ")");
            return;
        }

        if (!spectator) {
            showResultDialog();
        } else {
            model.errorMessage.set("Ván đấu đã kết thúc. Bạn có thể tua lại các nước đi bên dưới.");
        }
    }

    /**
     * Chơi lại → gửi {@code REMATCH}; rời đi → gửi {@code BACK_TO_LOBBY} (server trả {@code ROOM_LIST}
     * hoặc {@code BACK_TO_LOGIN} rồi màn hình tương ứng tự chuyển); Xem bàn cờ → giữ nguyên.
     */
    private void onResultChoice(ResultDialog.Choice choice) {
        switch (choice) {
            case REMATCH -> {
                model.errorMessage.set("Đã gửi yêu cầu chơi lại, đang chờ đối thủ…");
                ClientSession.get().send(new Message(Command.REMATCH.name()));
            }
            case LEAVE -> ClientSession.get().send(new Message(Command.BACK_TO_LOBBY.name()));
            case UNDO -> undo();
            case CLOSE -> { }
        }
    }

    /**
     * Màn hình cần chuyển tới khi server trả lời {@code BACK_TO_LOBBY}: {@code BACK_TO_LOGIN} (khách) → đăng nhập;
     * {@code ROOM_LIST} → sảnh nhưng chỉ khi ván đã kết thúc (giữa ván là danh sách phòng thông thường, bỏ qua).
     *
     * @return màn hình cần mở, hoặc null nếu không đổi màn hình
     */
    static Screen screenAfter(Command cmd, boolean gameOver) {
        return switch (cmd) {
            case BACK_TO_LOGIN -> Screen.LOGIN;
            case ROOM_LIST -> gameOver ? Screen.LOBBY : null;
            default -> null;
        };
    }

    private void leaveTo(Screen screen) {
        if (screen == null) return;
        stopClock();
        subscriptions.disposeAll();
        SceneManager.get().show(screen);
        // Sảnh không tự hỏi danh sách phòng khi mở; ROOM_LIST vừa nhận đã được dùng ở màn hình này.
        if (screen == Screen.LOBBY) ClientSession.get().send(new Message(Command.LIST_ROOMS.name()));
    }

    /** {@code "7,3;7,4"} → [(7,3), (7,4)]; chuỗi rỗng → danh sách rỗng. */
    static List<GameModel.Cell> parseCells(String s) {
        List<GameModel.Cell> cells = new ArrayList<>();
        if (s == null || s.isBlank()) return cells;
        for (String part : s.split(";")) {
            String[] rc = part.split(",");
            if (rc.length != 2) throw new IllegalArgumentException("ô sai định dạng: " + part);
            cells.add(new GameModel.Cell(Integer.parseInt(rc[0].trim()), Integer.parseInt(rc[1].trim())));
        }
        return cells;
    }

    private static Symbol parseSymbol(String s, Symbol fallback) {
        try {
            Symbol sym = Symbol.valueOf(s);
            return sym == Symbol.EMPTY ? fallback : sym;
        } catch (IllegalArgumentException | NullPointerException e) {
            return fallback;
        }
    }

    @FXML
    private void replayFirst() {
        stopAutoPlay();
        model.showStep(0);
    }

    @FXML
    private void replayPrev() {
        stopAutoPlay();
        model.showStep(model.getReplayStep() - 1);
    }

    @FXML
    private void replayNext() {
        stopAutoPlay();
        model.showStep(model.getReplayStep() + 1);
    }

    @FXML
    private void replayLast() {
        stopAutoPlay();
        model.showStep(model.getTotalMoves());
    }

    @FXML
    private void toggleAutoPlay() {
        if (replayTimeline != null) {
            stopAutoPlay();
            return;
        }
        if (model.getTotalMoves() == 0) return;
        if (model.getReplayStep() >= model.getTotalMoves()) {
            model.showStep(0);
        }
        if (autoPlayBtn != null) autoPlayBtn.setText("⏸ Dừng");
        replayTimeline = new Timeline(new KeyFrame(Duration.millis(600), e -> {
            int next = model.getReplayStep() + 1;
            model.showStep(next);
            if (next >= model.getTotalMoves()) {
                stopAutoPlay();
            }
        }));
        replayTimeline.setCycleCount(Timeline.INDEFINITE);
        replayTimeline.play();
    }

    private void stopAutoPlay() {
        if (replayTimeline != null) {
            replayTimeline.stop();
            replayTimeline = null;
        }
        if (autoPlayBtn != null) autoPlayBtn.setText("▶ Tự phát");
    }

    @FXML
    private void back() {
        stopAutoPlay();
        stopClock();
        if (confirmDialog != null) confirmDialog.close();
        closeDrawDialog();
        closeUndoDialog();
        if (spectator) {
            ClientSession.get().send(new Message(Command.LEAVE_SPECTATE.name()));
            ClientSession.get().setCurrentGame(null);
            subscriptions.disposeAll();
            SceneManager.get().show(Screen.LOBBY);
            return;
        }
        if (!model.isOver()) {
            ClientSession.get().send(new Message(Command.SURRENDER.name()));
        }
        ClientSession.get().send(new Message(Command.BACK_TO_LOBBY.name()));
        ClientSession.get().setCurrentRoomId(null);
        subscriptions.disposeAll();
        SceneManager.get().show(ClientSession.get().isGuest() ? Screen.LOGIN : Screen.LOBBY);
    }
}
