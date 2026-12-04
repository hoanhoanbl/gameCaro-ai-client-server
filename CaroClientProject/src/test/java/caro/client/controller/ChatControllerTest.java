package caro.client.controller;

import caro.client.model.ChatLine;
import caro.client.model.ChatModel;
import caro.common.protocol.Message;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ChatControllerTest {
    @Test
    void sanitizeTrimsReplacesPipeAndNewlines() {
        assertEquals("a/b c", ChatController.sanitize("  a|b\nc  "));
        assertEquals("x y", ChatController.sanitize("x\r\n\r\ny"));
    }

    @Test
    void sanitizeBlankGivesEmpty() {
        assertEquals("", ChatController.sanitize(null));
        assertEquals("", ChatController.sanitize(""));
        assertEquals("", ChatController.sanitize("   \n  "));
    }

    @Test
    void sanitizeCutsToMaxLength() {
        String s = ChatController.sanitize("a".repeat(500));
        assertEquals(ChatController.MAX_LENGTH, s.length());
        String tail = ChatController.sanitize("a".repeat(ChatController.MAX_LENGTH - 1) + "   b");
        assertEquals("a".repeat(ChatController.MAX_LENGTH - 1), tail, "cắt xong phải trim lại");
    }

    @Test
    void sanitizedTextNeverBreaksTheProtocolLine() {
        Message m = new Message("CHAT", ChatController.sanitize("a|b|c\nd"));
        assertEquals("CHAT|a/b/c d", m.format());
        assertEquals(1, Message.parse(m.format()).argCount());
    }

    @Test
    void displayTextMarksOwnMessages() {
        assertEquals("Bạn: hi", ChatController.displayText(new ChatLine("An", "hi"), "an"));
        assertEquals("Bình: hi", ChatController.displayText(new ChatLine("Bình", "hi"), "an"));
        assertEquals("An: hi", ChatController.displayText(new ChatLine("An", "hi"), null));
    }

    @Test
    void chatMsgIsAddedToModel() {
        ChatModel model = new ChatModel();
        ChatController.applyChatMsg(model, Message.parse("CHAT_MSG|an|xin chào"));
        assertEquals(1, model.lines.size());
        assertEquals(new ChatLine("an", "xin chào"), model.lines.get(0));
    }

    @Test
    void malformedChatMsgIsIgnored() {
        ChatModel model = new ChatModel();
        ChatController.applyChatMsg(model, Message.parse("CHAT_MSG|an"));
        ChatController.applyChatMsg(model, Message.parse("CHAT_MSG"));
        assertTrue(model.lines.isEmpty());
    }
}
