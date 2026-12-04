package caro.client.app;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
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
