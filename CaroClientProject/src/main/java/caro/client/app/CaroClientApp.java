package caro.client.app;

import caro.client.net.NetworkClient;
import caro.client.view.BrandLogo;
import javafx.application.Application;
import caro.client.view.PaperDialog;
import javafx.stage.Stage;

public class CaroClientApp extends Application {
    @Override
    public void start(Stage stage) {
        stage.setTitle("Cờ Caro");
        stage.getIcons().setAll(BrandLogo.windowIcons());
        SceneManager.get().init(stage);

        // Mất kết nối ngoài ý muốn (server tắt, rớt mạng) → về màn hình kết nối và báo lý do.
        NetworkClient.get().setOnConnectionLost(reason -> {
            SceneManager.get().show(Screen.CONNECT);
            PaperDialog.notice(stage, PaperDialog.Tone.WARNING, "Mất kết nối", "Đã mất kết nối tới server", reason);
        });

        SceneManager.get().show(Screen.CONNECT);
    }

    @Override
    public void stop() {
        NetworkClient.get().disconnect();
    }

    public static void main(String[] args) { launch(args); }
}
