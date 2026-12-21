package caro.client.view;

import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Modality;
import javafx.stage.Window;
import caro.client.model.GameModel.Result;
import caro.common.model.EndReason;
import caro.common.model.Symbol;

import java.util.function.Consumer;

/**
 * Hộp thoại kết quả ván: Thắng/Thua/Hòa + lý do, nút Chơi lại / Về sảnh (khách: Về màn hình chính)
 * / Xem bàn cờ. Chỉ hiển thị và báo nút được chọn qua callback; không gửi mạng (R2).
 */
public final class ResultDialog {
    /** Nút người chơi bấm. {@link #CLOSE} cũng dùng khi đóng hộp thoại bằng nút X của cửa sổ. */
    public enum Choice { REMATCH, LEAVE, UNDO, CLOSE }

    private ResultDialog() { }

    /**
     * Mở hộp thoại không chặn (không dùng showAndWait) để bàn cờ kịp vẽ đường thắng phía sau
     * và MessageBus không bị giữ lại giữa chừng.
     *
     * @param owner    cửa sổ cha, có thể null
     * @param guest    true nếu là khách: nút rời đi ghi "Về màn hình chính"
     * @param onChoice nhận nút được chọn đúng một lần
     */
    public static void show(Window owner, Result result, EndReason reason, boolean guest, Consumer<Choice> onChoice) {
        show(owner, result, reason, guest, true, false, onChoice);
    }

    /**
     * Như {@link #show(Window, Result, EndReason, boolean, Consumer)}; {@code rematchEnabled = false} vô hiệu
     * nút "Chơi lại" (đối thủ đã rời phòng).
     */
    public static Dialog<Choice> show(Window owner, Result result, EndReason reason, boolean guest,
                                      boolean rematchEnabled, Consumer<Choice> onChoice) {
        return show(owner, result, reason, guest, rematchEnabled, false, onChoice);
    }

    /**
     * Như trên; {@code undoEnabled = true} thêm nút "Đi lại" (thua máy bằng 5 quân khi còn quyền đi lại).
     *
     * @return hộp thoại đang mở, để controller đóng khi nhận {@code UNDONE}
     */
    public static Dialog<Choice> show(Window owner, Result result, EndReason reason, boolean guest,
                                      boolean rematchEnabled, boolean undoEnabled, Consumer<Choice> onChoice) {
        ButtonType undo = new ButtonType("Đi lại", ButtonBar.ButtonData.LEFT);
        ButtonType rematch = new ButtonType("Chơi lại", ButtonBar.ButtonData.YES);
        ButtonType leave = new ButtonType(guest ? "Về màn hình chính" : "Về sảnh", ButtonBar.ButtonData.NO);
        ButtonType close = new ButtonType("Xem bàn cờ", ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<Choice> dialog = new Dialog<>();
        if (owner != null) dialog.initOwner(owner);
        dialog.setTitle("Kết thúc ván");
        dialog.setHeaderText(title(result));
        dialog.setContentText(reasonText(result, reason));
        if (undoEnabled) dialog.getDialogPane().getButtonTypes().setAll(undo, rematch, leave, close);
        else dialog.getDialogPane().getButtonTypes().setAll(rematch, leave, close);
        if (!rematchEnabled) dialog.getDialogPane().lookupButton(rematch).setDisable(true);
        PaperDialog.style(dialog, toneOf(result), undoEnabled ? 600 : 520);
        dialog.setResultConverter(bt -> bt == undo ? Choice.UNDO : bt == rematch ? Choice.REMATCH
                : bt == leave ? Choice.LEAVE : Choice.CLOSE);
        dialog.setOnHidden(e -> onChoice.accept(dialog.getResult() == null ? Choice.CLOSE : dialog.getResult()));
        dialog.show();
        return dialog;
    }

    /** Nút bấm trong hộp thoại kết quả của ván hai người trên một máy. */
    public enum LocalChoice { NEW_GAME, CLOSE }

    /**
     * Hộp thoại kết quả ván hai người trên một máy: "X thắng!" / "O thắng!" / "Hòa", nút Ván mới / Xem bàn cờ.
     * Không chặn, giống {@link #show(Window, Result, EndReason, boolean, Consumer)}.
     *
     * @param winner   X hoặc O, null nếu hòa
     * @param onChoice nhận nút được chọn đúng một lần ({@link LocalChoice#CLOSE} khi đóng bằng nút X)
     */
    public static void showLocal(Window owner, Symbol winner, EndReason reason, Consumer<LocalChoice> onChoice) {
        ButtonType newGame = new ButtonType("Ván mới", ButtonBar.ButtonData.YES);
        ButtonType close = new ButtonType("Xem bàn cờ", ButtonBar.ButtonData.CANCEL_CLOSE);

        Dialog<LocalChoice> dialog = new Dialog<>();
        if (owner != null) {
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);   // chỉ chặn cửa sổ ván 2 người, không chặn cửa sổ chính
        }
        dialog.setTitle("Kết thúc ván");
        dialog.setHeaderText(localTitle(winner));
        dialog.setContentText(localReasonText(winner, reason));
        dialog.getDialogPane().getButtonTypes().setAll(newGame, close);
        PaperDialog.style(dialog, winner == null || winner == Symbol.EMPTY ? PaperDialog.Tone.DRAW : PaperDialog.Tone.SUCCESS);
        dialog.setResultConverter(bt -> bt == newGame ? LocalChoice.NEW_GAME : LocalChoice.CLOSE);
        dialog.setOnHidden(e -> onChoice.accept(dialog.getResult() == null ? LocalChoice.CLOSE : dialog.getResult()));
        dialog.show();
    }

    /** Tiêu đề ván hai người trên một máy: null (hòa) → "Hòa". */
    public static String localTitle(Symbol winner) {
        return winner == null || winner == Symbol.EMPTY ? "Hòa" : winner + " thắng!";
    }

    /** Lý do kết thúc ván hai người trên một máy. */
    public static String localReasonText(Symbol winner, EndReason reason) {
        return switch (reason) {
            case FIVE -> winner + " có 5 quân liên tiếp.";
            case FULL -> "Bàn cờ đã kín, không ai có 5 quân.";
            case SURRENDER -> winner + " thắng do đối phương đầu hàng.";
            case LEFT -> winner + " thắng do đối phương rời ván.";
            case AGREED -> "Hai bên đã đồng ý hòa.";
            case TIMEOUT -> winner + " thắng do đối phương bỏ lượt 3 lần liên tiếp vì hết giờ.";
        };
    }

    private static PaperDialog.Tone toneOf(Result result) {
        return switch (result) {
            case WIN -> PaperDialog.Tone.SUCCESS;
            case LOSE -> PaperDialog.Tone.LOSE;
            case DRAW -> PaperDialog.Tone.DRAW;
        };
    }

    /** Dòng tiêu đề lớn của hộp thoại. */
    public static String title(Result result) {
        return switch (result) {
            case WIN -> "Bạn thắng!";
            case LOSE -> "Bạn thua";
            case DRAW -> "Hòa";
        };
    }

    /** Lý do kết thúc, viết theo góc nhìn của mình. */
    public static String reasonText(Result result, EndReason reason) {
        boolean win = result == Result.WIN;
        return switch (reason) {
            case FIVE -> win ? "Bạn có 5 quân liên tiếp." : "Đối thủ có 5 quân liên tiếp.";
            case SURRENDER -> win ? "Đối thủ đã đầu hàng." : "Bạn đã đầu hàng.";
            case LEFT -> win ? "Đối thủ đã thoát khỏi ván." : "Bạn đã rời ván.";
            case FULL -> "Bàn cờ đã kín, không ai có 5 quân.";
            case AGREED -> "Hai bên đã đồng ý hòa.";
            case TIMEOUT -> win ? "Đối thủ bỏ lượt 3 lần liên tiếp vì hết giờ." : "Bạn bỏ lượt 3 lần liên tiếp vì hết giờ.";
        };
    }
}
