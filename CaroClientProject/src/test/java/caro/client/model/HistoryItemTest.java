package caro.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class HistoryItemTest {
    private static HistoryItem item(String result, String reason) {
        return new HistoryItem(1, "binh", "X", result, reason, false, 0, 12, "01/01/2026 10:00");
    }

    @Test
    void agreedDrawIsShownInVietnamese() {
        HistoryItem i = item("DRAW", "AGREED");
        assertEquals("Hòa", i.getResultDisplay());
        assertEquals("Hòa thuận", i.getReasonDisplay());
    }

    @Test
    void knownReasonsKeepTheirLabels() {
        assertEquals("5 quân", item("WIN", "FIVE").getReasonDisplay());
        assertEquals("Đầy bàn", item("DRAW", "FULL").getReasonDisplay());
    }
}
