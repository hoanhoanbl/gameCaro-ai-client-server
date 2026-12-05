package caro.client.net;

import caro.client.net.ServerDiscovery.DiscoveredServer;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ServerDiscoveryTest {

    @Test
    void parsesValidResponse() {
        Optional<DiscoveredServer> res = ServerDiscovery.parseResponse("192.168.1.10", "CARO_SERVER|5000|DESKTOP-ABC");
        assertTrue(res.isPresent());
        assertEquals("192.168.1.10", res.get().host());
        assertEquals(5000, res.get().port());
        assertEquals("DESKTOP-ABC", res.get().serverName());
    }

    @Test
    void usesFallbackNameWhenMissing() {
        Optional<DiscoveredServer> res = ServerDiscovery.parseResponse("192.168.1.10", "CARO_SERVER|5050|");
        assertTrue(res.isPresent());
        assertEquals(5050, res.get().port());
        assertEquals("CaroServer", res.get().serverName());
    }

    @Test
    void rejectsInvalidResponses() {
        assertTrue(ServerDiscovery.parseResponse("192.168.1.10", null).isEmpty());
        assertTrue(ServerDiscovery.parseResponse("192.168.1.10", "WRONG|5000|PC").isEmpty());
        assertTrue(ServerDiscovery.parseResponse("192.168.1.10", "CARO_SERVER|abc|PC").isEmpty());
        assertTrue(ServerDiscovery.parseResponse("192.168.1.10", "CARO_SERVER|70000|PC").isEmpty());
    }
}
