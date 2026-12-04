package caro.client.app;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URL;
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
    void surrenderButtonExistsAndIsEnabled() throws Exception {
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

        Node node = root.get().lookup("#surrenderButton");
        assertNotNull(node, "thiếu nút Đầu hàng");
        Button button = assertInstanceOf(Button.class, node);
        assertEquals("Đầu hàng", button.getText());
        assertFalse(button.isDisabled(), "ván mới bắt đầu thì nút phải dùng được");
        assertNotNull(button.getOnAction(), "nút chưa nối handler");
    }
}
