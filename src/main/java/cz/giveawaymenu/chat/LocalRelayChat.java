package cz.giveawaymenu.chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Misto primeho cteni chatu (TikTok nema otevrene API) posloucha na lokalnim portu.
 * Jiny nastroj, ktery chat cte, muze na kazdou zpravu zavolat adresu:
 * http://127.0.0.1:8765/chat?user=NICK&msg=TEXT
 */
public class LocalRelayChat implements ChatSource {
    public static final int PORT = 8765;

    private final String platform;
    private volatile boolean stopped;
    private ServerSocket server;
    private Thread thread;

    public LocalRelayChat(String platform) {
        this.platform = platform;
    }

    @Override
    public void start(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        try {
            server = new ServerSocket(PORT, 20, InetAddress.getLoopbackAddress());
        } catch (IOException e) {
            onStatus.accept(platform + ": nemuzu otevrit port " + PORT + " (" + e.getMessage() + ")");
            return;
        }
        onStatus.accept(platform + ": cekam na zpravy na http://127.0.0.1:" + PORT + "/chat?user=NICK&msg=TEXT");
        thread = new Thread(() -> loop(onMessage), "giveaway-relay");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void stop() {
        stopped = true;
        try {
            if (server != null) {
                server.close();
            }
        } catch (IOException ignored) {
        }
    }

    private void loop(Consumer<ChatMessage> onMessage) {
        while (!stopped) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(3000);
                BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                handle(r.readLine(), onMessage);
                s.getOutputStream().write(
                        "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                                .getBytes(StandardCharsets.US_ASCII));
            } catch (IOException e) {
                if (stopped) {
                    return;
                }
            }
        }
    }

    private void handle(String requestLine, Consumer<ChatMessage> onMessage) {
        if (requestLine == null) {
            return;
        }
        String[] parts = requestLine.split(" ");
        if (parts.length < 2 || !parts[0].equals("GET") || !parts[1].startsWith("/chat?")) {
            return;
        }
        Map<String, String> params = new HashMap<>();
        for (String pair : parts[1].substring(6).split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                params.put(pair.substring(0, eq),
                        URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        String user = params.get("user");
        String msg = params.getOrDefault("msg", params.getOrDefault("text", params.get("comment")));
        if (user != null && !user.isBlank() && msg != null) {
            onMessage.accept(new ChatMessage(platform, user, msg));
        }
    }
}
