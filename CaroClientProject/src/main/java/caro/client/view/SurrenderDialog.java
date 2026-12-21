package caro.client.view;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * Hộp thoại xác nhận đầu hàng (FE-12). Chỉ hiển thị và báo đồng ý hay không qua callback; không gửi mạng (R2).
 * Không chặn (không dùng showAndWait) để {@code MessageBus} không bị giữ lại và controller có thể đóng hộp thoại
 * khi ván kết thúc giữa chừng.
 */
public final class SurrenderDialog {
    public static final String TITLE = "Đầu hàng?";
    public static final String MESSAGE = "Bạn sẽ thua ván này. Bạn chắc chắn muốn đầu hàng?";
    public static final String CONFIRM_TEXT = "Đầu hàng";
    public static final String CANCEL_TEXT = "Hủy";

    private SurrenderDialog() { }

    /**
     * @param owner    cửa sổ cha, có thể null
     * @param onResult nhận {@code true} nếu người chơi đồng ý, {@code false} nếu hủy, đóng cửa sổ hoặc
     *                 hộp thoại bị đóng bằng {@code close()}; gọi đúng một lần khi hộp thoại ẩn
     * @return hộp thoại đang mở, để controller đóng khi ván kết thúc
     */
    public static Dialog<Boolean> show(Window owner, Consumer<Boolean> onResult) {
        ButtonType confirm = new ButtonType(CONFIRM_TEXT, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(CANCEL_TEXT, ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<Boolean> dialog = new Dialog<>();
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle(TITLE);
        dialog.setHeaderText(TITLE);
        dialog.setContentText(MESSAGE);
        dialog.getDialogPane().getButtonTypes().setAll(confirm, cancel);
        PaperDialog.style(dialog, PaperDialog.Tone.DANGER);
        dialog.setResultConverter(bt -> bt == confirm);
        dialog.setOnHidden(e -> onResult.accept(Boolean.TRUE.equals(dialog.getResult())));
        dialog.show();
        return dialog;
    }
}
