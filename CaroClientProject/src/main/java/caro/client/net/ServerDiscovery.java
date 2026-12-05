package caro.client.net;

import caro.common.protocol.Protocol;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Optional;

/**
 * Tìm CaroServer trong mạng LAN bằng UDP broadcast (FE-22, mục 10.4).
 */
public final class ServerDiscovery {
    public static final String DISCOVER_REQUEST = "CARO_DISCOVER";
    public static final String RESPONSE_PREFIX = "CARO_SERVER|";
    public static final int DEFAULT_TIMEOUT_MS = 3000;

    public record DiscoveredServer(String host, int port, String serverName) { }

    private ServerDiscovery() { }

    /** Tìm server trên cổng UDP mặc định {@link Protocol#UDP_PORT} trong tối đa 3 giây. */
    public static Optional<DiscoveredServer> discover() {
        return discover(Protocol.UDP_PORT, DEFAULT_TIMEOUT_MS);
    }

    /**
     * Gửi {@code CARO_DISCOVER} qua UDP broadcast tới {@code udpPort} và chờ phản hồi
     * {@code CARO_SERVER|<tcpPort>|<tên máy>}.
     */
    public static Optional<DiscoveredServer> discover(int udpPort, int timeoutMs) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setBroadcast(true);
            socket.setSoTimeout(timeoutMs);

            byte[] req = DISCOVER_REQUEST.getBytes(StandardCharsets.UTF_8);

            // Gửi broadcast chung 255.255.255.255
            sendQuietly(socket, req, InetAddress.getByName("255.255.255.255"), udpPort);

            // Gửi thêm tới broadcast address của từng card mạng đang bật (hỗ trợ Windows có nhiều card ảo)
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress broadcast = ia.getBroadcast();
                    if (broadcast != null) {
                        sendQuietly(socket, req, broadcast, udpPort);
                    }
                }
            }

            byte[] buf = new byte[512];
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                int remaining = (int) Math.max(1, deadline - System.currentTimeMillis());
                socket.setSoTimeout(remaining);
                DatagramPacket packet = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(packet);
                } catch (SocketTimeoutException e) {
                    return Optional.empty();
                }

                String resp = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();
                Optional<DiscoveredServer> parsed = parseResponse(packet.getAddress().getHostAddress(), resp);
                if (parsed.isPresent()) {
                    return parsed;
                }
            }
        } catch (IOException e) {
            System.err.println("[ServerDiscovery] Lỗi UDP: " + e.getMessage());
        }
        return Optional.empty();
    }

    static Optional<DiscoveredServer> parseResponse(String sourceIp, String payload) {
        if (payload == null || !payload.startsWith(RESPONSE_PREFIX)) return Optional.empty();
        String[] parts = payload.split("\\|", -1);
        if (parts.length < 2) return Optional.empty();
        try {
            int port = Integer.parseInt(parts[1].trim());
            if (port < 1 || port > 65535) return Optional.empty();
            String name = parts.length >= 3 && !parts[2].isBlank() ? parts[2].trim() : "CaroServer";
            return Optional.of(new DiscoveredServer(sourceIp, port, name));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static void sendQuietly(DatagramSocket socket, byte[] data, InetAddress addr, int port) {
        try {
            socket.send(new DatagramPacket(data, data.length, addr, port));
        } catch (IOException ignored) { }
    }
}
