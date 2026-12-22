package caro.client.view;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Window;

import java.util.function.Consumer;

/**
 * Hộp thoại hỏi có cho đối thủ đi lại không. Chỉ hiển thị và báo đồng ý hay không qua callback; không gửi mạng (R2).
 * Không chặn (không dùng showAndWait) để {@code MessageBus} không bị giữ lại và controller có thể đóng hộp thoại khi
 * yêu cầu bị hủy hoặc ván kết thúc.
 */
public final class UndoRequestDialog {
    public static final String TITLE = "Xin đi lại";
    public static final String ACCEPT_TEXT = "Cho đi lại";
    public static final String DECLINE_TEXT = "Từ chối";

    private UndoRequestDialog() { }

    /** Nội dung hỏi; {@code fromName} trống thì gọi chung là "Đối thủ". */
    public static String message(String fromName) {
        String who = fromName == null || fromName.isBlank() ? "Đối thủ" : fromName;
        return who + " xin đi lại (thu hồi nước vừa đánh). Bạn có đồng ý không?";
    }

    /**
     * @param owner    cửa sổ cha, có thể null
     * @param fromName tên người xin đi lại
     * @param onResult nhận {@code true} nếu đồng ý, {@code false} nếu từ chối hoặc đóng hộp thoại; gọi đúng một lần
     *                 khi hộp thoại ẩn (kể cả khi controller đóng bằng {@code close()})
     * @return hộp thoại đang mở, để controller đóng khi yêu cầu bị hủy hoặc ván kết thúc
     */
    public static Dialog<Boolean> show(Window owner, String fromName, Consumer<Boolean> onResult) {
        ButtonType accept = new ButtonType(ACCEPT_TEXT, ButtonBar.ButtonData.OK_DONE);
        ButtonType decline = new ButtonType(DECLINE_TEXT, ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<Boolean> dialog = new Dialog<>();
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle(TITLE);
        dialog.setHeaderText(TITLE);
        dialog.setContentText(message(fromName));
        dialog.getDialogPane().getButtonTypes().setAll(accept, decline);
        PaperDialog.style(dialog, PaperDialog.Tone.QUESTION);
        dialog.setResultConverter(bt -> bt == accept);
        dialog.setOnHidden(e -> onResult.accept(Boolean.TRUE.equals(dialog.getResult())));
        dialog.show();
        return dialog;
    }
}
