package caro.client.view;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Kiểu popup chung: stylesheet, tone, kiểu nút và việc không đổi tiêu đề/nội dung của hộp thoại. */
class PaperDialogTest {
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
    void stylesheetsExist() {
        assertNotNull(PaperDialog.class.getResource("/caro/client/view/css/base.css"));
        assertNotNull(PaperDialog.class.getResource("/caro/client/view/css/dialog.css"));
    }

    @Test
    void styleAddsThemeToneAndButtonClasses() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        ButtonType ok = new ButtonType("Đầu hàng", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<Boolean> d = onFx(() -> {
            Dialog<Boolean> dialog = new Dialog<>();
            dialog.setTitle("Tiêu đề cửa sổ");
            dialog.setHeaderText("Đầu hàng?");
            dialog.setContentText("Nội dung");
            dialog.getDialogPane().getButtonTypes().setAll(ok, cancel);
            PaperDialog.style(dialog, PaperDialog.Tone.DANGER);
            return dialog;
        });
        DialogPane pane = d.getDialogPane();
        assertTrue(pane.getStyleClass().containsAll(java.util.List.of("paper-dialog", "tone-danger")));
        assertEquals(2, pane.getStylesheets().size());
        assertNotNull(pane.getHeader(), "phần đầu tuỳ biến thay cho headerText mặc định");
        assertNotNull(pane.getContent(), "nội dung dựng bằng nhãn tự xuống dòng");
        assertEquals("Đầu hàng?", d.getHeaderText(), "không đổi headerText của hộp thoại");
        assertEquals("Nội dung", d.getContentText(), "không đổi contentText của hộp thoại");

        Button okBtn = (Button) pane.lookupButton(ok);
        Button cancelBtn = (Button) pane.lookupButton(cancel);
        assertTrue(okBtn.getStyleClass().contains("btn-danger"), "xác nhận hành động có hại: nút đỏ đặc");
        assertTrue(cancelBtn.getStyleClass().contains("btn-outline"));
    }

    @Test
    void nonDestructiveToneUsesPrimaryButton() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        ButtonType yes = new ButtonType("Chơi lại", ButtonBar.ButtonData.YES);
        Dialog<Boolean> d = onFx(() -> {
            Dialog<Boolean> dialog = new Dialog<>();
            dialog.setHeaderText("Bạn thắng!");
            dialog.getDialogPane().getButtonTypes().setAll(yes);
            PaperDialog.style(dialog, PaperDialog.Tone.SUCCESS);
            return dialog;
        });
        Button btn = (Button) d.getDialogPane().lookupButton(yes);
        assertTrue(btn.getStyleClass().contains("btn-primary"));
        assertFalse(btn.getStyleClass().contains("btn-danger"));
    }

    @Test
    void restyleReplacesPreviousTone() throws Exception {
        assumeTrue(fxAvailable, "không có JavaFX");
        Dialog<Boolean> d = onFx(() -> {
            Dialog<Boolean> dialog = new Dialog<>();
            dialog.setHeaderText("x");
            dialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK);
            PaperDialog.style(dialog, PaperDialog.Tone.DANGER);
            PaperDialog.style(dialog, PaperDialog.Tone.SUCCESS);
            return dialog;
        });
        var classes = d.getDialogPane().getStyleClass();
        assertTrue(classes.contains("tone-success"));
        assertFalse(classes.contains("tone-danger"));
        assertEquals(1, classes.stream().filter("paper-dialog"::equals).count());
    }

    private static <T> T onFx(java.util.concurrent.Callable<T> task) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                result.set(task.call());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(10, TimeUnit.SECONDS), "FX thread không phản hồi");
        if (error.get() != null) throw new RuntimeException(error.get());
        return result.get();
    }
}
