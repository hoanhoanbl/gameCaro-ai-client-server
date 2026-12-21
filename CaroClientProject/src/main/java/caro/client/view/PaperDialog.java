package caro.client.view;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.Objects;
import java.util.Optional;

/**
 * Giao diện chung cho mọi popup theo phong cách "Vở Ô Ly" (thẻ giấy, viền mực, huy hiệu màu theo ngữ cảnh,
 * nút cùng kiểu với các màn hình). Dùng {@link #style} cho {@link Dialog} dựng tay, hoặc {@link #confirm} /
 * {@link #notice} cho các hộp thoại xác nhận và thông báo đơn giản.
 *
 * <p>Không đổi hành vi: chỉ thêm stylesheet, style class và phần đầu của {@link DialogPane}; kết quả,
 * nút bấm, tính chặn/không chặn của hộp thoại vẫn do nơi gọi quyết định.
 */
public final class PaperDialog {

    /** Ngữ cảnh của popup: quyết định màu và ký hiệu của huy hiệu, và kiểu nút xác nhận. */
    public enum Tone {
        QUESTION("?", "tone-question"),
        INFO("i", "tone-info"),
        WARNING("!", "tone-warning"),
        DANGER("!", "tone-danger"),
        SUCCESS("★", "tone-success"),
        LOSE("✕", "tone-danger"),
        DRAW("=", "tone-draw");

        final String glyph;
        final String styleClass;

        Tone(String glyph, String styleClass) {
            this.glyph = glyph;
            this.styleClass = styleClass;
        }

        /** Nút xác nhận tô đặc màu đỏ (hành động có hại hoặc không hoàn tác được). */
        boolean destructive() {
            return this == DANGER;
        }
    }

    private static final String BASE_CSS = "/caro/client/view/css/base.css";
    private static final String DIALOG_CSS = "/caro/client/view/css/dialog.css";
    /** Chiều rộng tối thiểu của tấm thẻ (chưa kể lề đổ bóng 2 × 22). */
    private static final double DEFAULT_CARD_WIDTH = 440;
    private static final String TONE_KEY = "paperDialog.tone";
    private static final String LISTENER_KEY = "paperDialog.listener";
    private static final double SHADOW_MARGIN = 22;
    /** Lề mỗi bên dùng để tính bề rộng wrap; nhỏ hơn lề thật (~15) một chút để nhãn không bao giờ bị ép hẹp hơn mức đã đo. */
    private static final double INNER_MARGIN = 18;

    private PaperDialog() { }

    /** Tạo kiểu cho hộp thoại đã có tiêu đề ({@code headerText}), nội dung và nút; gọi trước khi hiện. */
    public static void style(Dialog<?> dialog, Tone tone) {
        style(dialog, tone, DEFAULT_CARD_WIDTH);
    }

    /**
     * Như {@link #style(Dialog, Tone)} với chiều rộng thẻ tuỳ chọn (hộp thoại nhiều nút cần rộng hơn).
     *
     * @param cardWidth chiều rộng tối thiểu của tấm thẻ, không tính lề đổ bóng
     */
    public static void style(Dialog<?> dialog, Tone tone, double cardWidth) {
        DialogPane pane = dialog.getDialogPane();
        pane.getStylesheets().setAll(css(BASE_CSS), css(DIALOG_CSS));
        pane.getStyleClass().removeIf(c -> c.equals("paper-dialog") || c.startsWith("tone-"));
        pane.getStyleClass().addAll("paper-dialog", tone.styleClass);
        pane.setGraphic(null);   // bỏ biểu tượng mặc định của Alert, huy hiệu nằm trong phần đầu
        pane.setMinWidth(cardWidth + 2 * SHADOW_MARGIN);
        pane.setPrefWidth(cardWidth + 2 * SHADOW_MARGIN);

        Node header = buildHeader(dialog, tone, headerTitle(dialog));
        pane.setHeader(header);

        // Nội dung dựng bằng Label tự xuống dòng (nhãn mặc định của DialogPane bị cắt "..." khi câu dài).
        String message = pane.getContentText();
        if (pane.getContent() == null && message != null && !message.isBlank()) {
            double wrapWidth = cardWidth - 2 * INNER_MARGIN;   // bề rộng thật của vùng nội dung trong thẻ
            Label body = new WrappingLabel(message, wrapWidth);
            body.getStyleClass().add("dialog-message");
            body.setMaxWidth(wrapWidth);
            body.setPrefWidth(wrapWidth);
            body.setMinHeight(Region.USE_PREF_SIZE);
            pane.setContent(body);
        }

        styleButtons(pane, tone);
        // Nút thêm sau (setAll lần nữa) cũng được tạo kiểu; chỉ gắn một lần, tone mới nhất được dùng.
        pane.getProperties().put(TONE_KEY, tone);
        if (pane.getProperties().putIfAbsent(LISTENER_KEY, Boolean.TRUE) == null) {
            pane.getButtonTypes().addListener((javafx.collections.ListChangeListener<ButtonType>) c ->
                    styleButtons(pane, (Tone) pane.getProperties().get(TONE_KEY)));
        }

        // Cửa sổ trong suốt, không viền hệ điều hành: tấm thẻ giấy tự vẽ viền + bóng.
        dialog.initStyle(StageStyle.TRANSPARENT);
        Scene scene = pane.getScene();
        if (scene != null) scene.setFill(Color.TRANSPARENT);
        // Áp CSS ngay để cửa sổ được đo bằng đúng cỡ chữ; nếu không, lần đo đầu dùng chữ nhỏ mặc định
        // và câu dài bị cắt khi chữ thật to hơn.
        pane.applyCss();
    }

    /**
     * Hộp thoại xác nhận (chặn). Trả về {@code true} nếu người chơi bấm nút xác nhận.
     * Có cửa sổ cha thì chỉ chặn cửa sổ đó.
     */
    public static boolean confirm(Window owner, Tone tone, String title, String header, String message,
                                  String okText, String cancelText) {
        ButtonType ok = new ButtonType(okText, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType(cancelText, ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ok, cancel);
        if (owner != null) {
            alert.initOwner(owner);
            alert.initModality(Modality.WINDOW_MODAL);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        style(alert, tone);
        Optional<ButtonType> res = alert.showAndWait();
        return res.isPresent() && res.get() == ok;
    }

    /** Thông báo một nút "Đóng", không chặn. */
    public static void notice(Window owner, Tone tone, String title, String header, String message) {
        ButtonType close = new ButtonType("Đóng", ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.NONE, message, close);
        if (owner != null) alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(header);
        style(alert, tone);
        // Chỉ có một nút nên DialogPane không tự đóng bằng ESC; cửa sổ cũng không còn nút X hệ điều hành.
        alert.getDialogPane().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                alert.close();
                e.consume();
            }
        });
        alert.show();
    }

    // ------------------------------------------------------------------ nội bộ

    private static String headerTitle(Dialog<?> dialog) {
        String text = dialog.getHeaderText();
        return text == null || text.isBlank() ? dialog.getTitle() : text;
    }

    private static Node buildHeader(Dialog<?> dialog, Tone tone, String title) {
        Label glyph = new Label(tone.glyph);
        glyph.getStyleClass().add("dialog-badge-glyph");
        StackPane badge = new StackPane(glyph);
        badge.getStyleClass().add("dialog-badge");
        badge.setAlignment(Pos.CENTER);

        Label titleLabel = new Label(title == null ? "" : title);
        titleLabel.getStyleClass().add("dialog-title");
        titleLabel.setWrapText(true);
        HBox.setHgrow(titleLabel, javafx.scene.layout.Priority.ALWAYS);
        titleLabel.setMaxWidth(Double.MAX_VALUE);

        HBox row = new HBox(14, badge, titleLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("dialog-header");

        Region divider = new Region();
        divider.getStyleClass().add("dialog-divider");

        VBox header = new VBox(14, row, divider);
        enableDrag(dialog, row);
        return header;
    }

    /** Kéo cửa sổ bằng phần tiêu đề (cửa sổ không còn thanh tiêu đề hệ điều hành). */
    private static void enableDrag(Dialog<?> dialog, Node handle) {
        final double[] offset = new double[2];
        handle.setOnMousePressed(e -> {
            Window w = dialog.getDialogPane().getScene() == null ? null : dialog.getDialogPane().getScene().getWindow();
            if (w == null) return;
            offset[0] = e.getScreenX() - w.getX();
            offset[1] = e.getScreenY() - w.getY();
        });
        handle.setOnMouseDragged(e -> {
            Window w = dialog.getDialogPane().getScene() == null ? null : dialog.getDialogPane().getScene().getWindow();
            if (w == null) return;
            w.setX(e.getScreenX() - offset[0]);
            w.setY(e.getScreenY() - offset[1]);
        });
    }

    /** Nút "mặc định" (xác nhận) tô đặc, các nút còn lại viền mực. */
    private static void styleButtons(DialogPane pane, Tone tone) {
        for (ButtonType type : pane.getButtonTypes()) {
            Node node = pane.lookupButton(type);
            if (!(node instanceof Button button)) continue;
            ButtonBar.setButtonUniformSize(button, false);   // nút rộng theo chữ, không bị cắt "..."
            button.getStyleClass().removeAll("btn-primary", "btn-outline", "btn-danger");
            if (isAffirmative(type.getButtonData())) {
                button.getStyleClass().add(tone.destructive() ? "btn-danger" : "btn-primary");
            } else {
                button.getStyleClass().add("btn-outline");
            }
        }
    }

    /**
     * Nhãn xuống dòng có chiều cao tính theo bề rộng cố định. Cửa sổ hộp thoại được đo trước khi nhãn có bề rộng
     * thật, lúc đó nhãn mặc định chỉ tính một dòng nên câu dài bị cắt "...".
     */
    private static final class WrappingLabel extends Label {
        private final double wrapWidth;

        WrappingLabel(String text, double wrapWidth) {
            super(text);
            this.wrapWidth = wrapWidth;
            setWrapText(true);
        }

        /**
         * Luôn đo ở bề rộng wrap, kể cả khi {@code DialogPane} truyền vào bề rộng cả cửa sổ (rộng hơn vùng nội dung
         * thật vì còn lề) — đo theo bề rộng đó thì câu dài chỉ ra một dòng và bị cắt.
         */
        @Override
        protected double computePrefHeight(double width) {
            return super.computePrefHeight(wrapWidth);
        }
    }

    private static boolean isAffirmative(ButtonBar.ButtonData data) {
        return switch (data) {
            case OK_DONE, YES, APPLY, FINISH -> true;
            default -> false;
        };
    }

    private static String css(String path) {
        return Objects.requireNonNull(PaperDialog.class.getResource(path), path).toExternalForm();
    }
}
