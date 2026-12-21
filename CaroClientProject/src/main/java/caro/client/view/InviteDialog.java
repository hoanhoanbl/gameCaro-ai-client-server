package caro.client.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Hộp thoại lời mời vào phòng theo phong cách "Vở Ô Ly", đồng bộ với giao diện Sảnh chờ.
 */
public final class InviteDialog {

    private InviteDialog() { }

    public static void show(Window owner, String roomId, String fromUser, Consumer<Boolean> onResult) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        if (owner != null) {
            stage.initOwner(owner);
            stage.initModality(Modality.WINDOW_MODAL);
        } else {
            stage.initModality(Modality.APPLICATION_MODAL);
        }
        stage.setTitle("Lời mời chơi Cờ Caro");

        AtomicBoolean accepted = new AtomicBoolean(false);
        AtomicBoolean reported = new AtomicBoolean(false);

        Runnable finish = () -> {
            if (reported.compareAndSet(false, true)) {
                onResult.accept(accepted.get());
            }
        };

        // Header: biểu tượng XO nét bút + nhãn nhóm + nút đóng
        HBox xoLogo = new HBox(2, SymbolIcon.createX(20, 2.6), SymbolIcon.createO(20, 2.6));
        xoLogo.setAlignment(Pos.CENTER_LEFT);

        Label headerTag = new Label("LỜI MỜI CHƠI CỜ CARO");
        headerTag.getStyleClass().add("group-label");

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);

        Button closeBtn = new Button("✕");
        closeBtn.getStyleClass().add("invite-close-btn");
        closeBtn.setOnAction(e -> {
            accepted.set(false);
            stage.close();
        });

        HBox header = new HBox(10, xoLogo, headerTag, headerSpacer, closeBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        // Hỗ trợ kéo cửa sổ bằng thanh tiêu đề
        final double[] dragOffset = new double[2];
        header.setOnMousePressed(e -> {
            dragOffset[0] = e.getSceneX();
            dragOffset[1] = e.getSceneY();
        });
        header.setOnMouseDragged(e -> {
            stage.setX(e.getScreenX() - dragOffset[0]);
            stage.setY(e.getScreenY() - dragOffset[1]);
        });

        Region divider = new Region();
        divider.getStyleClass().add("invite-divider");

        Label titleLabel = new Label("Bạn nhận được lời mời vào phòng " + roomId);
        titleLabel.getStyleClass().add("block-title");
        titleLabel.setWrapText(true);

        Label whoLabel = new Label("Người bạn '" + fromUser + "' đang chờ bạn trong phòng " + roomId + ".");
        whoLabel.getStyleClass().add("invite-who-text");
        whoLabel.setWrapText(true);

        Label hintLabel = new Label("Nhấn Tham gia để vào phòng đấu ngay.");
        hintLabel.getStyleClass().add("caption-text");
        hintLabel.setWrapText(true);

        VBox highlightBox = new VBox(4, whoLabel, hintLabel);
        highlightBox.getStyleClass().add("invite-highlight");

        Button declineBtn = new Button("Từ chối");
        declineBtn.getStyleClass().add("btn-outline");
        declineBtn.setCancelButton(true);
        declineBtn.setOnAction(e -> {
            accepted.set(false);
            stage.close();
        });

        Button joinBtn = new Button("Tham gia");
        joinBtn.getStyleClass().add("btn-primary");
        joinBtn.setDefaultButton(true);
        joinBtn.setOnAction(e -> {
            accepted.set(true);
            stage.close();
        });

        HBox actions = new HBox(10, declineBtn, joinBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);
        VBox.setMargin(actions, new Insets(4, 0, 0, 0));

        VBox root = new VBox(14, header, divider, titleLabel, highlightBox, actions);
        root.getStyleClass().add("invite-dialog");
        root.setPrefWidth(440);
        root.setMaxWidth(440);

        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        String baseCss = Objects.requireNonNull(
                InviteDialog.class.getResource("/caro/client/view/css/base.css")
        ).toExternalForm();
        scene.getStylesheets().add(baseCss);

        stage.setScene(scene);
        stage.setOnHidden(e -> finish.run());
        stage.show();

        // Căn giữa cửa sổ cha sau khi stage đã có kích thước thực tế
        if (owner != null) {
            stage.setX(owner.getX() + (owner.getWidth() - stage.getWidth()) / 2.0);
            stage.setY(owner.getY() + (owner.getHeight() - stage.getHeight()) / 2.0);
        }
    }
}
