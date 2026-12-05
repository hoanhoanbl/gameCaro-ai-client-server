package caro.server.net;

import caro.common.protocol.Protocol;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

/**
 * FE-22 (mở rộng): lắng nghe gói UDP broadcast {@code CARO_DISCOVER} trên cổng {@link Protocol#UDP_PORT}
 * và trả unicast {@code CARO_SERVER|<tcpPort>|<tên máy>} để client trong LAN tự tìm server.
 */
public class DiscoveryResponder implements Runnable {
    public static final String DISCOVER_REQUEST = "CARO_DISCOVER";
    public static final String RESPONSE_PREFIX = "CARO_SERVER|";

    private final int udpPort;
    private final int tcpPort;
    private final String serverName;
    private volatile boolean running = true;
    private volatile DatagramSocket socket;

    public DiscoveryResponder(int tcpPort) {
        this(Protocol.UDP_PORT, tcpPort);
    }

    public DiscoveryResponder(int udpPort, int tcpPort) {
        this.udpPort = udpPort;
        this.tcpPort = tcpPort;
        this.serverName = resolveHostName();
    }

    private static String resolveHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "CaroServer";
        }
    }

    @Override
    public void run() {
        try (DatagramSocket sock = new DatagramSocket(udpPort)) {
            sock.setBroadcast(true);
            this.socket = sock;
            System.out.println("[UDP] Đang lắng nghe tìm server trên cổng " + sock.getLocalPort() + "...");

            byte[] buf = new byte[256];
            while (running && !sock.isClosed()) {
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    sock.receive(packet);
                } catch (SocketException e) {
                    if (!running) break;
                    throw e;
                }

                String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();
                if (DISCOVER_REQUEST.equals(msg)) {
                    byte[] resp = (RESPONSE_PREFIX + tcpPort + "|" + serverName).getBytes(StandardCharsets.UTF_8);
                    DatagramPacket reply = new DatagramPacket(resp, resp.length, packet.getAddress(), packet.getPort());
                    sock.send(reply);
                }
            }
        } catch (IOException e) {
            if (running) {
                System.out.println("[UDP] Không thể khởi chạy DiscoveryResponder: " + e.getMessage());
            }
        } finally {
            this.socket = null;
        }
    }

    public int getLocalPort() {
        DatagramSocket s = this.socket;
        return s != null ? s.getLocalPort() : -1;
    }

    public void stop() {
        running = false;
        DatagramSocket s = this.socket;
        if (s != null && !s.isClosed()) {
            s.close();
        }
    }
}
