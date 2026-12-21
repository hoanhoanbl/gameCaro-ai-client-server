package caro.client.controller;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.Duration;
import caro.client.model.GameModel;
import caro.client.model.LocalGame;
import caro.client.model.TurnCountdown;
import caro.client.view.BoardCanvas;
import caro.client.view.ResultDialog;
import caro.common.model.Symbol;

import java.util.Optional;

/**
 * Màn hình ván hai người trên cùng một máy: click ô → {@link LocalGame#tryMove}; không gửi gì lên server.
 * Hết ván thì mở {@link ResultDialog#showLocal} và cho tua lại như ván online.
 */
public class LocalGameController {
    @FXML private BoardCanvas boardCanvas;
    @FXML private Label infoLabel;
    @FXML private Label turnLabel;
    @FXML private Label errorLabel;
    @FXML private Label timerLabel;
    @FXML private Label moveCountLabel;
    @FXML private HBox playerXRow;
    @FXML private Label playerXTurnBadge;
    @FXML private HBox playerORow;
    @FXML private Label playerOTurnBadge;
    @FXML private VBox replayBox;
    @FXML private Label replayStepLabel;
    @FXML private Button autoPlayBtn;
    @FXML private Button drawButton;
    @FXML private Button undoButton;

    private final GameModel model = new GameModel();
    private final LocalGame game = new LocalGame(model);
    private boolean dialogOpen;
    private Timeline replayTimeline;
    private final TurnCountdown countdown = new TurnCountdown();
    private Timeline clockTimeline;

    @FXML
    public void initialize() {
        boardCanvas.setModel(model);
        boardCanvas.setOnCellClicked(game::tryMove);

        turnLabel.textProperty().bind(Bindings.createStringBinding(this::turnText, model.currentTurn, model.outcome));
        moveCountLabel.textProperty().bind(Bindings.createStringBinding(
                () -> "Nước thứ " + model.getPlayedMoves() + " · Xếp đủ 5 quân liên tiếp để thắng",
                model.playedMovesProperty()));
        errorLabel.textProperty().bind(model.errorMessage);
        drawButton.disableProperty().bind(model.outcome.isNotNull());   // hết ván thì không cầu hòa nữa
        model.outcome.addListener((obs, o, n) -> refreshUndoButton());
        model.playedMovesProperty().addListener((obs, o, n) -> refreshUndoButton());

        replayBox.visibleProperty().bind(model.outcome.isNotNull());
        replayBox.managedProperty().bind(model.outcome.isNotNull());
        replayStepLabel.textProperty().bind(Bindings.createStringBinding(
                () -> "Bước: " + model.getReplayStep() + " / " + model.getTotalMoves(),
                model.replayStepProperty(), model.totalMovesProperty()));

        model.currentTurn.addListener((obs, o, n) -> updatePlayerRows());
        model.outcome.addListener((obs, o, n) -> {
            updatePlayerRows();
            if (n != null) {
                countdown.stop();
                showResultDialog();
            }
        });
        // Mỗi nước đi hoặc lượt bỏ qua làm số bước tăng → lượt mới có đủ 30 giây.
        model.totalMovesProperty().addListener((obs, o, n) -> restartClock());
        setupClock();
        updatePlayerRows();
        updateInfo();
        refreshUndoButton();
    }

    /** Nút Đi lại chỉ bật khi ván đang diễn ra, đã có nước và chưa đi lại lần nào. */
    private void refreshUndoButton() {
        if (undoButton != null) undoButton.setDisable(!game.canUndo());
    }

    /** Nút Đi lại: thu hồi nước vừa đánh ngay, không cần xin phép (một lần mỗi ván). */
    @FXML
    private void undo() {
        stopAutoPlay();
        if (game.undo()) {
            model.errorMessage.set("Đã đi lại nước vừa đánh.");   // đổi số bước → restartClock()
        }
        refreshUndoButton();
    }

    /** Nhãn đếm ngược; mỗi giây trừ một giây, về 0 thì {@link LocalGame#skipTurn()}. */
    private void setupClock() {
        timerLabel.textProperty().bind(Bindings.createStringBinding(
                countdown::text, countdown.secondsLeftProperty(), countdown.runningProperty()));
        timerLabel.visibleProperty().bind(countdown.runningProperty());
        timerLabel.managedProperty().bind(countdown.runningProperty());
        countdown.secondsLeftProperty().addListener((obs, o, n) -> {
            timerLabel.getStyleClass().remove("timer-label-urgent");
            if (countdown.isRunning() && n.intValue() <= 5) timerLabel.getStyleClass().add("timer-label-urgent");
        });
        clockTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> onClockTick()));
        clockTimeline.setCycleCount(Timeline.INDEFINITE);
        clockTimeline.play();
        restartClock();
    }

    private void onClockTick() {
        if (!countdown.isRunning()) return;
        countdown.tick();
        if (countdown.getSecondsLeft() == 0) game.skipTurn();   // đổi số bước → restartClock() hoặc outcome → dừng
    }

    /** Lượt mới: 30 giây; ván đã kết thúc thì dừng. */
    private void restartClock() {
        if (model.isOver()) countdown.stop();
        else countdown.start(LocalGame.TURN_SECONDS);
    }

    private String turnText() {
        GameModel.Outcome o = model.outcome.get();
        if (o != null) return "Kết thúc: " + ResultDialog.localTitle(o.winner());
        return "Đến lượt " + model.currentTurn.get();
    }

    private void updateInfo() {
        infoLabel.setText("Cờ Caro · 2 người trên một máy · " + game.firstPlayer() + " đi trước");
    }

    private void updatePlayerRows() {
        boolean xActive = !model.isOver() && model.currentTurn.get() == Symbol.X;
        boolean oActive = !model.isOver() && model.currentTurn.get() == Symbol.O;
        playerXRow.getStyleClass().remove("player-row-active");
        playerORow.getStyleClass().remove("player-row-active");
        if (xActive) playerXRow.getStyleClass().add("player-row-active");
        if (oActive) playerORow.getStyleClass().add("player-row-active");
        playerXTurnBadge.setVisible(xActive);
        playerOTurnBadge.setVisible(oActive);
    }

    private void showResultDialog() {
        GameModel.Outcome o = model.outcome.get();
        if (o == null || dialogOpen) return;
        dialogOpen = true;
        ResultDialog.showLocal(window(), o.winner(), o.reason(), choice -> {
            dialogOpen = false;
            if (choice == ResultDialog.LocalChoice.NEW_GAME) startNewGame();
        });
    }

    @FXML
    private void newGame() {
        if (confirmDiscard()) startNewGame();
    }

    /** Nút Cầu hòa: hỏi người còn lại, đồng ý thì kết thúc ván hòa; từ chối thì ván tiếp tục. */
    @FXML
    private void offerDraw() {
        if (model.isOver()) return;
        ButtonType accept = new ButtonType("Đồng ý hòa", ButtonBar.ButtonData.OK_DONE);
        ButtonType decline = new ButtonType("Từ chối", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Một bên đề nghị hòa. Bên còn lại có đồng ý kết thúc ván với kết quả hòa không?", accept, decline);
        Window owner = window();
        if (owner != null) {
            alert.initOwner(owner);
            alert.initModality(Modality.WINDOW_MODAL);   // không chặn cửa sổ chính
        }
        alert.setTitle("Đề nghị hòa");
        alert.setHeaderText("Cầu hòa");
        Optional<ButtonType> res = alert.showAndWait();
        if (res.isPresent() && res.get() == accept) {
            stopAutoPlay();
            game.agreeDraw();   // outcome → dừng đồng hồ
        }
    }

    @FXML
    private void swapFirstPlayer() {
        if (!confirmDiscard()) return;
        stopAutoPlay();
        game.swapFirstPlayer();
        restartClock();
        updateInfo();
        refreshUndoButton();
    }

    @FXML
    private void close() {
        if (!confirmDiscard()) return;
        dispose();
        Window w = window();
        if (w != null) w.hide();
    }

    /** Gọi khi người dùng bấm nút X của cửa sổ: false nếu họ muốn ở lại ván đang dở. */
    public boolean confirmClose() {
        return confirmDiscard();
    }

    /** Dừng tua tự động khi cửa sổ đóng. */
    public void dispose() {
        stopAutoPlay();
        if (clockTimeline != null) {
            clockTimeline.stop();
            clockTimeline = null;
        }
        countdown.stop();
    }

    private void startNewGame() {
        stopAutoPlay();
        game.newGame();
        restartClock();
        refreshUndoButton();
    }

    /** Hỏi trước khi bỏ ván đang dở (đã có nước và chưa kết thúc); ván trống hoặc đã xong thì không hỏi. */
    private boolean confirmDiscard() {
        if (!game.isInProgress()) return true;
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Ván đang chơi dở sẽ bị bỏ. Bạn có chắc không?", ButtonType.OK, ButtonType.CANCEL);
        Window owner = window();
        if (owner != null) {
            alert.initOwner(owner);
            alert.initModality(Modality.WINDOW_MODAL);   // không chặn cửa sổ chính
        }
        alert.setTitle("Bỏ ván đang chơi");
        alert.setHeaderText("Bỏ ván đang chơi?");
        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == ButtonType.OK;
    }

    private Window window() {
        return boardCanvas.getScene() == null ? null : boardCanvas.getScene().getWindow();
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
        if (model.getReplayStep() >= model.getTotalMoves()) model.showStep(0);
        autoPlayBtn.setText("⏸ Dừng");
        replayTimeline = new Timeline(new KeyFrame(Duration.millis(600), e -> {
            int next = model.getReplayStep() + 1;
            model.showStep(next);
            if (next >= model.getTotalMoves()) stopAutoPlay();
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
}
