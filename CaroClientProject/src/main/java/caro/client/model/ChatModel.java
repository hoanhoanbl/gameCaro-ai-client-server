package caro.client.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Các dòng chat của ván hiện tại. Giữ tối đa {@link #MAX_LINES} dòng gần nhất. */
public class ChatModel {
    public static final int MAX_LINES = 200;

    public final ObservableList<ChatLine> lines = FXCollections.observableArrayList();

    /** Thêm một dòng; vượt {@link #MAX_LINES} thì bỏ dòng cũ nhất. */
    public void add(String from, String text) {
        lines.add(new ChatLine(from, text));
        while (lines.size() > MAX_LINES) lines.remove(0);
    }

    public void clear() { lines.clear(); }
}
