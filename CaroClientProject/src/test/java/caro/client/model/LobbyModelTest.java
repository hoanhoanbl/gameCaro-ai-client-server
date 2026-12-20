package caro.client.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class LobbyModelTest {

    @Test
    void testUpdateFromEncoded() {
        LobbyModel model = new LobbyModel();
        String encoded = "R1:an:WAITING;R2:binh:PLAYING";
        model.updateFromEncoded(encoded);

        assertEquals(2, model.getRooms().size());

        RoomInfo r1 = model.getRooms().get(0);
        assertEquals("R1", r1.getId());
        assertEquals("an", r1.getOwner());
        assertEquals("WAITING", r1.getStatus());
        assertTrue(r1.isWaiting());

        RoomInfo r2 = model.getRooms().get(1);
        assertEquals("R2", r2.getId());
        assertEquals("binh", r2.getOwner());
        assertEquals("PLAYING", r2.getStatus());
        assertFalse(r2.isWaiting());
    }

    @Test
    void testUpdateFromEmptyString() {
        LobbyModel model = new LobbyModel();
        model.updateFromEncoded("R1:an:WAITING");
        assertEquals(1, model.getRooms().size());

        model.updateFromEncoded("");
        assertTrue(model.getRooms().isEmpty());

        model.updateFromEncoded(null);
        assertTrue(model.getRooms().isEmpty());
    }

    @Test
    void testUpdateFriendsFromEncoded() {
        LobbyModel model = new LobbyModel();
        model.updateFriendsFromEncoded("binh:binh@example.com:ONLINE;cuong:cuong@example.com:OFFLINE", "dung:dung@example.com");

        assertEquals(2, model.getFriends().size());
        assertEquals("binh", model.getFriends().get(0).username());
        assertTrue(model.getFriends().get(0).online());
        assertEquals("cuong", model.getFriends().get(1).username());
        assertFalse(model.getFriends().get(1).online());

        assertEquals(1, model.getPendingRequests().size());
        assertEquals("dung", model.getPendingRequests().get(0).username());
        assertEquals("dung@example.com", model.getPendingRequests().get(0).email());
    }

    @Test
    void testUpdateHistoryFromEncoded() {
        LobbyModel model = new LobbyModel();
        model.updateHistoryFromEncoded("10,binh,X,WIN,FIVE,false,0,15,20/12/2026 10:00;11,BOT,X,LOSS,SURRENDER,true,2,12,20/12/2026 10:15");

        assertEquals(2, model.getHistory().size());
        HistoryItem first = model.getHistory().get(0);
        assertEquals(10, first.id());
        assertEquals("binh", first.getOpponentDisplay());
        assertEquals("Thắng", first.getResultDisplay());
        assertEquals("5 quân", first.getReasonDisplay());

        HistoryItem second = model.getHistory().get(1);
        assertEquals("BOT (Mức 2)", second.getOpponentDisplay());
        assertEquals("Thua", second.getResultDisplay());
    }
}
