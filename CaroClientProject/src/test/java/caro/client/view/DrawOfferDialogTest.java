package caro.client.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class DrawOfferDialogTest {
    @Test
    void textsOfferTwoClearChoices() {
        assertEquals("Đề nghị hòa", DrawOfferDialog.TITLE);
        assertEquals("Đồng ý hòa", DrawOfferDialog.ACCEPT_TEXT);
        assertEquals("Từ chối", DrawOfferDialog.DECLINE_TEXT);
    }

    @Test
    void messageNamesTheOfferer() {
        assertTrue(DrawOfferDialog.message("An").startsWith("An đề nghị hòa"));
    }

    @Test
    void messageFallsBackToOpponentWhenNameMissing() {
        assertTrue(DrawOfferDialog.message("").startsWith("Đối thủ đề nghị hòa"));
        assertTrue(DrawOfferDialog.message(null).startsWith("Đối thủ đề nghị hòa"));
    }
}
