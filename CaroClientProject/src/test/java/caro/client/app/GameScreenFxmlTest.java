package caro.client.app;

import caro.client.model.ClientSession;
import caro.client.model.GameInfo;
import caro.client.model.GameModel;
import caro.client.view.BoardCanvas;
import caro.common.model.EndReason;
import caro.common.model.Symbol;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Màn hình ván có nút Đầu hàng nối đúng handler và không bị vô hiệu khi ván đang chạy. */
class GameScreenFxmlTest {
    private static boolean fxAvailable;

    @BeforeAll
    static void startFx() throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        try {
            Platform.startup(ready::countDown);
        } catch (IllegalStateException alreadyStarted) {
            ready.countDown();
        } catch (UnsupportedOperationException | Error noDisplay) {
            return;
        }
        fxAvailable = ready.await(5, TimeUnit.SECONDS);
    }

    @Test
    void chatBoxIsEmbeddedWithInputAndSendButton() throws Exception {
        Node root = loadGame();
        Node input = root.lookup("#chatInput");
        assertNotNull(input, "thiếu ô nhập chat");
        assertInstanceOf(TextField.class, input);
        assertNotNull(((TextField) input).getOnAction(), "ô nhập chưa nối Enter → gửi");
        Button send = assertInstanceOf(Button.class, root.lookup("#chatSend"));
        assertEquals("Gửi", send.getText());
        assertNotNull(send.getOnAction(), "nút Gửi chưa nối handler");
        assertNotNull(root.lookup("#chatList"), "thiếu danh sách tin");
    }

    @Test
    void surrenderButtonExistsAndIsEnabled() throws Exception {
        Node root = loadGame();

        Node node = root.lookup("#surrenderButton");
        assertNotNull(node, "thiếu nút Đầu hàng");
        Button button = assertInstanceOf(Button.class, node);
        assertEquals("Đầu hàng", button.getText());
        assertFalse(button.isDisabled(), "ván mới bắt đầu thì nút phải dùng được");
        assertNotNull(button.getOnAction(), "nút chưa nối handler");
    }

    /** Hết ván, khung tua lại hiện thêm: nút cuối cột phải vẫn nằm trọn trong thẻ ở cửa sổ mặc định. */
    @Test
    void backButtonStaysInsidePanelAfterOnlineGameEnds() throws Exception {
        ClientSession session = ClientSession.get();
        GameInfo previous = session.currentGame();
        session.setCurrentGame(new GameInfo("R1", "X", "An", "X", false));
        try {
            Parent root = (Parent) loadGame();
            AtomicReference<Throwable> err = new AtomicReference<>();
            CountDownLatch done = new CountDownLatch(1);
            Platform.runLater(() -> {
                try {
                    BoardCanvas canvas = (BoardCanvas) root.lookup("#boardCanvas");
                    var field = BoardCanvas.class.getDeclaredField("model");
                    field.setAccessible(true);
                    GameModel model = (GameModel) field.get(canvas);
                    model.finish(Symbol.O, EndReason.SURRENDER, List.of());
                    // câu dài nhất hiện sau ván, chiếm hai dòng
                    model.errorMessage.set("Ván đấu đã kết thúc. Bạn có thể tua lại các nước đi bên dưới.");

                    new Scene(root, 1180, 800);
                    root.resize(1180, 800);
                    root.applyCss();
                    root.layout();

                    Region panel = (Region) root.lookup(".side-panel");
                    Node back = root.lookupAll(".button").stream()
                            .filter(n -> n instanceof Button b && "Về màn hình đầu".equals(b.getText()))
                            .findFirst().orElseThrow();
                    double bottom = back.localToScene(back.getLayoutBounds()).getMaxY();
                    double panelBottom = panel.localToScene(panel.getLayoutBounds()).getMaxY();
                    assertTrue(panelBottom <= 800 - 24 + 0.5, "thẻ bên phải lấn lề dưới của cửa sổ: " + panelBottom);
                    double limit = panelBottom - panel.getInsets().getBottom();
                    assertTrue(bottom <= limit + 0.5, "nút tràn đáy: " + bottom + " > " + limit);

                    // Chơi lại: các nút trong ván hiện trở lại
                    assertFalse(root.lookup("#surrenderButton").isVisible());
                    model.start(Symbol.X, "An", Symbol.X);
                    for (String id : List.of("#surrenderButton", "#undoButton", "#drawButton")) {
                        assertTrue(root.lookup(id).isVisible() && root.lookup(id).isManaged(), id);
                    }
                } catch (Throwable t) { err.set(t); } finally { done.countDown(); }
            });
            assertTrue(done.await(5, TimeUnit.SECONDS));
            if (err.get() != null) fail(err.get());
        } finally {
            session.setCurrentGame(previous);
        }
    }

    private static Node loadGame() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        URL url = GameScreenFxmlTest.class.getResource("/caro/client/view/game.fxml");
        assertNotNull(url);
        AtomicReference<Node> root = new AtomicReference<>();
        AtomicReference<Throwable> err = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { root.set(FXMLLoader.load(url)); } catch (Throwable t) { err.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        if (err.get() != null) fail("Không nạp được game.fxml: " + err.get(), err.get());
        return root.get();
    }
}
