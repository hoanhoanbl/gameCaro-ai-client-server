package caro.server.model.player;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PlayerRegistryTest {

    @Test
    void nextGuestNameIncrementsSequentially() {
        PlayerRegistry registry = new PlayerRegistry();
        assertEquals("Khách-1", registry.nextGuestName());
        assertEquals("Khách-2", registry.nextGuestName());
        assertEquals("Khách-3", registry.nextGuestName());
    }
}
