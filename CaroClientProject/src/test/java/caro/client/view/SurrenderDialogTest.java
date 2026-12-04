package caro.client.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SurrenderDialogTest {
    @Test
    void textsAskClearlyAndOfferTwoChoices() {
        assertEquals("Đầu hàng?", SurrenderDialog.TITLE);
        assertEquals("Đầu hàng", SurrenderDialog.CONFIRM_TEXT);
        assertEquals("Hủy", SurrenderDialog.CANCEL_TEXT);
        assertTrue(SurrenderDialog.MESSAGE.contains("thua"));
    }
}
