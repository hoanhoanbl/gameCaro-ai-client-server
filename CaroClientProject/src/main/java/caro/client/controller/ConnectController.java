package caro.client.controller;

import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import caro.client.app.LocalGameWindow;
import caro.client.app.SceneManager;
import caro.client.app.Screen;
import caro.client.net.NetworkClient;
import caro.client.net.ServerDiscovery;
import caro.client.net.ServerDiscovery.DiscoveredServer;
import caro.common.protocol.Protocol;

import java.util.Optional;

public class ConnectController {

    @FXML private TextField hostField;
    @FXML private TextField portField;
    @FXML private Label statusLabel;
    @FXML private Button connectButton;
    @FXML private Button discoverButton;
    @FXML private HBox endpointFields;

    @FXML
    public void initialize() {
        NetworkClient net = NetworkClient.get();
        hostField.setText(net.lastHost() == null ? "localhost" : net.lastHost());
        portField.setText(String.valueOf(net.lastHost() == null ? Protocol.TCP_PORT : net.lastPort()));
        statusLabel.managedProperty().bind(statusLabel.visibleProperty());
    }

    @FXML
    private void handleConnect() {
        String input = hostField.getText().trim();
        String host = input.isEmpty() ? "localhost" : input;

        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            showStatus("error", "Nhập số cổng từ 1 đến 65535.");
            portField.requestFocus();
            return;
        }
        if (port < 1 || port > 65535) {
            showStatus("error", "Nhập số cổng từ 1 đến 65535.");
            portField.requestFocus();
            return;
        }

        String endpoint = host + ":" + port;
        showStatus("pending", "Đang kết nối tới " + endpoint + "…");
        setBusy(true);

        // connect có thể chặn tới 3 giây: chạy trên luồng nền để giao diện không bị treo.
        Thread t = new Thread(() -> {
            boolean ok = NetworkClient.get().connect(host, port);
            Platform.runLater(() -> {
                setBusy(false);
                if (ok) SceneManager.get().show(Screen.LOGIN);
                else showStatus("error", "Không kết nối được tới " + endpoint + ". Kiểm tra địa chỉ, cổng và máy chủ.");
            });
        }, "CaroClient-Connect");
        t.setDaemon(true);
        t.start();
    }

    @FXML
    private void handleDiscover() {
        showStatus("pending", "Đang tìm máy chủ trong mạng LAN…");
        setBusy(true);

        Thread t = new Thread(() -> {
            Optional<DiscoveredServer> found = ServerDiscovery.discover();
            Platform.runLater(() -> onDiscoverResult(found));
        }, "CaroClient-Discover");
        t.setDaemon(true);
        t.start();
    }

    /** Mở ván hai người trên máy này trong cửa sổ riêng; không cần kết nối server. */
    @FXML
    private void handleLocalGame() {
        LocalGameWindow.open(hostField.getScene() == null ? null : hostField.getScene().getWindow());
    }

    private void onDiscoverResult(Optional<DiscoveredServer> found) {
        setBusy(false);
        if (found.isPresent()) {
            DiscoveredServer s = found.get();
            hostField.setText(s.host());
            portField.setText(String.valueOf(s.port()));
            showStatus("success", "Đã tìm thấy " + s.serverName() + ". Chọn Kết nối để vào game.");
            connectButton.requestFocus();
        } else {
            showStatus("error", "Không tìm thấy máy chủ trong LAN. Kiểm tra mạng hoặc nhập địa chỉ IP.");
        }
    }

    private void setBusy(boolean busy) {
        endpointFields.setDisable(busy);
        connectButton.setDisable(busy);
        discoverButton.setDisable(busy);
    }

    private void showStatus(String state, String text) {
        statusLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("error"), state.equals("error"));
        statusLabel.pseudoClassStateChanged(PseudoClass.getPseudoClass("success"), state.equals("success"));
        statusLabel.setText(text);
        statusLabel.setVisible(true);
    }
}
