package caro.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ChatModelTest {
    @Test
    void addAppendsInOrder() {
        ChatModel m = new ChatModel();
        m.add("an", "một");
        m.add("binh", "hai");
        assertEquals(new ChatLine("an", "một"), m.lines.get(0));
        assertEquals(new ChatLine("binh", "hai"), m.lines.get(1));
    }

    @Test
    void keepsOnlyLatestMaxLines() {
        ChatModel m = new ChatModel();
        for (int i = 0; i < ChatModel.MAX_LINES + 5; i++) m.add("an", "tin " + i);
        assertEquals(ChatModel.MAX_LINES, m.lines.size());
        assertEquals("tin 5", m.lines.get(0).text());
        assertEquals("tin " + (ChatModel.MAX_LINES + 4), m.lines.get(m.lines.size() - 1).text());
    }

    @Test
    void clearEmptiesTheList() {
        ChatModel m = new ChatModel();
        m.add("an", "hi");
        m.clear();
        assertTrue(m.lines.isEmpty());
    }
}
