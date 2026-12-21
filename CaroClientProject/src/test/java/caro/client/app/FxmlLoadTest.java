package caro.client.app;

import caro.client.net.NetworkClient;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TextField;
import javafx.scene.control.RadioButton;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Mọi màn hình nạp được FXML + controller (fx:id, onAction, stylesheet đúng đường dẫn). */
class FxmlLoadTest {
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
    void everyScreenLoads() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        for (Screen s : Screen.values()) load(s.name().toLowerCase() + ".fxml");
        load("chat.fxml");
        load("local-game.fxml");
    }

    @Test
    void loginSendsExistingShortUsernameAndPreservesPasswordSpaces() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        NetworkClient network = NetworkClient.get();
        try (ServerSocket server = new ServerSocket(0)) {
            assertTrue(network.connect("127.0.0.1", server.getLocalPort()));
            try (var socket = server.accept();
                 var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                socket.setSoTimeout(2_000);
                onFxThread(() -> {
                    Parent root = loginScreen();
                    ((TextField) root.lookup("#usernameField")).setText(" an ");
                    ((TextField) root.lookup("#passwordField")).setText("pass ");
                    ((ButtonBase) root.lookup("#actionBtn")).fire();
                });
                assertEquals("LOGIN|an|pass ", input.readLine());
            }
        } finally {
            network.disconnect();
        }
    }

    @Test
    void showsAndHidesPasswordWithoutChangingIt() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        onFxThread(() -> {
            Parent root = loginScreen();
            TextField masked = (TextField) root.lookup("#passwordField");
            masked.setText("matkhau");
            ButtonBase toggle = (ButtonBase) root.lookup("#showPasswordBtn");
            assertNotNull(toggle, "Thiếu nút hiện mật khẩu");
            toggle.fire();
            TextField visible = (TextField) root.lookup("#visiblePasswordField");
            assertTrue(visible.isVisible());
            assertEquals("matkhau", visible.getText());
            visible.appendText(" ");
            toggle.fire();
            assertFalse(visible.isVisible());
            assertEquals("matkhau ", masked.getText());
            ((ButtonBase) root.lookup("#registerTabBtn")).fire();
            assertTrue(masked.getText().isEmpty());
        });
    }

    @Test
    void guestDifficultyChoicesSendTheSelectedLevel() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        NetworkClient network = NetworkClient.get();
        try (ServerSocket server = new ServerSocket(0)) {
            assertTrue(network.connect("127.0.0.1", server.getLocalPort()));
            try (var socket = server.accept();
                 var input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                socket.setSoTimeout(2_000);
                String[] choices = {"easyDifficulty", "mediumDifficulty", "hardDifficulty"};
                for (int i = 0; i < choices.length; i++) {
                    String choice = choices[i];
                    onFxThread(() -> {
                        Parent root = loginScreen();
                        RadioButton option = (RadioButton) root.lookup("#" + choice);
                        assertNotNull(option, "Thiếu lựa chọn độ khó " + choice);
                        option.fire();
                        ((ButtonBase) root.lookup("#playBotBtn")).fire();
                    });
                    assertEquals("PLAY_BOT|" + (i + 1), input.readLine());
                }
            }
        } finally {
            network.disconnect();
        }
    }

    private static Parent loginScreen() throws Exception {
        Parent root = FXMLLoader.load(FxmlLoadTest.class.getResource("/caro/client/view/login.fxml"));
        new Scene(root, 1180, 800);
        root.applyCss();
        return root;
    }

    private static void load(String file) throws Exception {
        URL url = FxmlLoadTest.class.getResource("/caro/client/view/" + file);
        assertNotNull(url, file);
        onFxThread(() -> FXMLLoader.load(url));
    }

    private static void onFxThread(FxAction action) throws Exception {
        AtomicReference<Throwable> err = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { action.run(); } catch (Throwable t) { err.set(t); } finally { done.countDown(); }
        });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        if (err.get() != null) fail(err.get());
    }

    private interface FxAction { void run() throws Exception; }
}
