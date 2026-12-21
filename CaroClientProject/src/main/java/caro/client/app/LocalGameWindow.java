package caro.client.app;

import caro.client.controller.LocalGameController;
import caro.client.view.BrandLogo;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Cửa sổ riêng cho ván hai người trên cùng một máy. Không dùng {@link SceneManager} để cửa sổ chính
 * (màn hình kết nối/sảnh và phiên với server) giữ nguyên. Mỗi lúc chỉ có một cửa sổ: mở lại thì đưa lên trước.
 * <p>
 * Cửa sổ không đặt owner: Stage có owner luôn nằm đè lên owner, mà cửa sổ này to bằng cửa sổ chính
 * nên sẽ che mất nó. {@code owner} chỉ dùng để đặt vị trí.
 */
public final class LocalGameWindow {
    private static Stage stage;

    private LocalGameWindow() { }

    /** Mở cửa sổ ván hai người, hoặc đưa cửa sổ đang mở lên trước. */
    public static void open(Window owner) {
        if (stage != null) {
            if (stage.isIconified()) stage.setIconified(false);
            stage.show();
            stage.toFront();
            stage.requestFocus();
            return;
        }

        FXMLLoader loader = new FXMLLoader(LocalGameWindow.class.getResource("/caro/client/view/local-game.fxml"));
        Region root;
        try {
            root = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        LocalGameController controller = loader.getController();

        Stage s = new Stage();
        s.setTitle("Cờ Caro · 2 người");
        s.getIcons().setAll(BrandLogo.windowIcons());
        s.setScene(new Scene(root, 1180, 800));
        s.setMinWidth(1020);
        s.setMinHeight(700);
        if (owner != null) {
            s.setX(owner.getX() + 40);
            s.setY(owner.getY() + 40);
        }
        // Nút X của cửa sổ: hỏi trước nếu ván đang dở.
        s.setOnCloseRequest(e -> {
            if (!controller.confirmClose()) e.consume();
        });
        s.setOnHidden(e -> {
            controller.dispose();
            stage = null;
        });
        stage = s;
        s.show();
    }
}
