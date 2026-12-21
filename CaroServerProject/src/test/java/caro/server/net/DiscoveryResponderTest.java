package caro.server.net;

import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class DiscoveryResponderTest {

    @Test
    void respondsUnicastToDiscoverPacket() throws Exception {
        DiscoveryResponder responder = new DiscoveryResponder(0, 5055);
        Thread t = new Thread(responder, "Test-UDP-Responder");
        t.setDaemon(true);
        t.start();

        try {
            int udpPort = -1;
            for (int i = 0; i < 40; i++) {
                udpPort = responder.getLocalPort();
                if (udpPort > 0) break;
                Thread.sleep(25);
            }
            assertTrue(udpPort > 0, "DiscoveryResponder phải mở cổng UDP");

            try (DatagramSocket client = new DatagramSocket()) {
                client.setSoTimeout(2000);
                byte[] req = DiscoveryResponder.DISCOVER_REQUEST.getBytes(StandardCharsets.UTF_8);
                client.send(new DatagramPacket(req, req.length, InetAddress.getLoopbackAddress(), udpPort));

                byte[] buf = new byte[256];
                DatagramPacket resp = new DatagramPacket(buf, buf.length);
                client.receive(resp);

                String text = new String(resp.getData(), 0, resp.getLength(), StandardCharsets.UTF_8);
                assertTrue(text.startsWith("CARO_SERVER|5055|"), "Phản hồi nhận được: " + text);
            }
        } finally {
            responder.stop();
        }
    }
}
