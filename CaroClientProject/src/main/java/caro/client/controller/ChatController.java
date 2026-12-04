package caro.client.controller;

import caro.client.model.ChatLine;
import caro.client.model.ChatModel;
import caro.client.model.ClientSession;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;

/**
 * Khung chat nhúng trong màn hình ván ({@code chat.fxml}, FE-15). Gửi {@code CHAT|text}; nhận
 * {@code CHAT_MSG|from|text} (server gửi cả cho người gửi nên không tự thêm dòng) và đưa vào {@link ChatModel}.
 */
public class ChatController {
    /** Số ký tự tối đa của một tin (tiếng Việt có dấu tối đa ~3 byte/ký tự, vẫn dưới giới hạn 1024 byte của dòng). */
    static final int MAX_LENGTH = 200;

    @FXML private VBox chatRoot;
    @FXML private ListView<ChatLine> chatList;
    @FXML private TextField chatInput;
    @FXML private Button chatSend;

    private final ChatModel model = new ChatModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();

    @FXML
    public void initialize() {
        chatList.setItems(model.lines);
        chatList.setCellFactory(lv -> new ListCell<>() {
            {
                setWrapText(true);
                prefWidthProperty().bind(lv.widthProperty().subtract(24));
            }

            @Override
            protected void updateItem(ChatLine line, boolean empty) {
                super.updateItem(line, empty);
                setText(empty || line == null ? null : displayText(line, ClientSession.get().playerName()));
            }
        });

        // Tự hủy đăng ký khi màn hình bị thay.
        subscriptions.on(Command.CHAT_MSG, msg -> {
            applyChatMsg(model, msg);
            if (!model.lines.isEmpty()) chatList.scrollTo(model.lines.size() - 1);
        }).bindTo(chatRoot);
    }

    /** Nút Gửi hoặc Enter trong ô nhập. */
    @FXML
    private void send() {
        String text = sanitize(chatInput.getText());
        if (text.isEmpty()) return;
        ClientSession.get().send(new Message(Command.CHAT.name(), text));
        chatInput.clear();
    }

    /**
     * Làm sạch tin trước khi gửi: xuống dòng → một khoảng trắng, {@code |} → {@code /}, cắt khoảng trắng hai đầu,
     * tối đa {@link #MAX_LENGTH} ký tự. Tin rỗng sau khi làm sạch thì không gửi.
     */
    static String sanitize(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[\\r\\n]+", " ").replace('|', '/').trim();
        if (s.length() > MAX_LENGTH) s = s.substring(0, MAX_LENGTH).trim();
        return s;
    }

    /** Dòng hiển thị: tin của mình ghi "Bạn", của người kia ghi tên. */
    static String displayText(ChatLine line, String myName) {
        boolean mine = myName != null && myName.equalsIgnoreCase(line.from());
        return (mine ? "Bạn" : line.from()) + ": " + line.text();
    }

    /** {@code CHAT_MSG|fromName|text} → thêm một dòng; thiếu tham số thì bỏ qua. */
    static void applyChatMsg(ChatModel model, Message msg) {
        if (msg.argCount() < 2) return;
        model.add(msg.arg(0), msg.arg(1));
    }
}
