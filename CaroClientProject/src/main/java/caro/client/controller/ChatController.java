package caro.client.controller;

import caro.client.model.ChatLine;
import caro.client.model.ChatModel;
import caro.client.model.ClientSession;
import caro.client.model.GameInfo;
import caro.common.protocol.Command;
import caro.common.protocol.Message;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * Khung chat nhúng trong màn hình ván ({@code chat.fxml}, FE-15). Gửi {@code CHAT|text}; nhận
 * {@code CHAT_MSG|from|text} (server gửi cả cho người gửi nên không tự thêm dòng) và đưa vào {@link ChatModel}.
 */
public class ChatController {
    /** Số ký tự tối đa của một tin (tiếng Việt có dấu tối đa ~3 byte/ký tự, vẫn dưới giới hạn 1024 byte của dòng). */
    static final int MAX_LENGTH = 200;

    @FXML private VBox chatRoot;
    @FXML private Label chatOpponentLabel;
    @FXML private ListView<ChatLine> chatList;
    @FXML private TextField chatInput;
    @FXML private Button chatSend;

    private final ChatModel model = new ChatModel();
    private final BusSubscriptions subscriptions = new BusSubscriptions();

    @FXML
    public void initialize() {
        GameInfo game = ClientSession.get().currentGame();
        if (game != null && game.spectator()) {
            if (chatOpponentLabel != null) {
                chatOpponentLabel.setText(game.playerXName() + " vs " + game.playerOName());
            }
            model.add("", "Đang xem ván đấu · Chế độ khán giả");
            if (chatInput != null) {
                chatInput.setDisable(true);
                chatInput.setPromptText("Khán giả chỉ xem, không thể chat");
            }
            if (chatSend != null) {
                chatSend.setDisable(true);
            }
        } else if (game != null && !game.vsBot()) {
            if (chatOpponentLabel != null) {
                chatOpponentLabel.setText("với " + game.opponentName());
            }
            model.add("", "Ván đấu bắt đầu · Bạn cầm quân " + game.mySymbol());
        }

        chatList.setItems(model.lines);
        chatList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(ChatLine line, boolean empty) {
                super.updateItem(line, empty);
                if (empty || line == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                if (line.from() == null || line.from().isEmpty()) {
                    Label sys = new Label(line.text());
                    sys.setStyle("-fx-font-size: 12px; -fx-text-fill: #5B6377;");
                    sys.setMaxWidth(Double.MAX_VALUE);
                    sys.setAlignment(Pos.CENTER);
                    setText(null);
                    setGraphic(sys);
                    return;
                }

                String myName = ClientSession.get().playerName();
                GameInfo current = ClientSession.get().currentGame();
                boolean spectator = current != null && current.spectator();
                boolean mine = !spectator && myName != null && myName.equalsIgnoreCase(line.from());
                String senderDisplay = mine ? "Bạn" : line.from();
                String senderColor = spectator
                        ? (line.from().equalsIgnoreCase(current.playerXName()) ? "#C8283C" : "#1E4FD8")
                        : resolveSenderColor(mine, current);

                Text nameText = new Text(senderDisplay + " ");
                nameText.setStyle("-fx-font-weight: 800; -fx-font-size: 13px;");
                nameText.setFill(Color.web(senderColor));

                Text msgText = new Text(line.text());
                msgText.setStyle("-fx-font-size: 13px;");
                msgText.setFill(Color.web("#1E2A47"));

                TextFlow flow = new TextFlow(nameText, msgText);
                flow.setPrefWidth(lv.getWidth() > 40 ? lv.getWidth() - 32 : 240);
                setText(null);
                setGraphic(flow);
            }
        });

        subscriptions.on(Command.CHAT_MSG, msg -> {
            applyChatMsg(model, msg);
            if (!model.lines.isEmpty()) chatList.scrollTo(model.lines.size() - 1);
        }).bindTo(chatRoot);
    }

    private static String resolveSenderColor(boolean mine, GameInfo game) {
        if (game == null) return mine ? "#C8283C" : "#1E4FD8";
        boolean iAmX = "X".equalsIgnoreCase(game.mySymbol());
        boolean senderIsX = mine ? iAmX : !iAmX;
        return senderIsX ? "#C8283C" : "#1E4FD8";
    }

    /** Nút Gửi hoặc Enter trong ô nhập. */
    @FXML
    private void send() {
        String text = sanitize(chatInput.getText());
        if (text.isEmpty()) return;
        ClientSession.get().send(new Message(Command.CHAT.name(), text));
        chatInput.clear();
    }

    static String sanitize(String raw) {
        if (raw == null) return "";
        String s = raw.replaceAll("[\\r\\n]+", " ").replace('|', '/').trim();
        if (s.length() > MAX_LENGTH) s = s.substring(0, MAX_LENGTH).trim();
        return s;
    }

    /** Giữ lại cho unit test hiện có. */
    static String displayText(ChatLine line, String myName) {
        boolean mine = myName != null && myName.equalsIgnoreCase(line.from());
        return (mine ? "Bạn" : line.from()) + ": " + line.text();
    }

    static void applyChatMsg(ChatModel model, Message msg) {
        if (msg.argCount() < 2) return;
        model.add(msg.arg(0), msg.arg(1));
    }
}
