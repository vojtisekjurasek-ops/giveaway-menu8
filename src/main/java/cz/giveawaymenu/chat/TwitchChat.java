package cz.giveawaymenu.chat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.Random;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cte Twitch chat anonymne pres IRC (bez prihlaseni a bez klice). */
public class TwitchChat implements ChatSource {
    private static final Pattern CHANNEL = Pattern.compile("twitch\\.tv/(?:popout/)?([A-Za-z0-9_]{3,25})");

    private final String channel;
    private volatile WebSocket socket;
    private volatile boolean stopped;

    public TwitchChat(String link) {
        Matcher m = CHANNEL.matcher(link);
        this.channel = m.find() ? m.group(1).toLowerCase() : null;
    }

    @Override
    public void start(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        if (channel == null) {
            onStatus.accept("Twitch: v odkazu nevidim nazev kanalu");
            return;
        }
        onStatus.accept("Twitch: pripojuji se na #" + channel + " ...");
        HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create("wss://irc-ws.chat.twitch.tv:443"), new Listener(onMessage, onStatus))
                .whenComplete((ws, err) -> {
                    if (err != null) {
                        onStatus.accept("Twitch: nepodarilo se pripojit (" + err.getMessage() + ")");
                    } else {
                        socket = ws;
                        if (stopped) {
                            ws.abort();
                        }
                    }
                });
    }

    @Override
    public void stop() {
        stopped = true;
        WebSocket ws = socket;
        if (ws != null) {
            ws.abort();
        }
    }

    private class Listener implements WebSocket.Listener {
        private final Consumer<ChatMessage> onMessage;
        private final Consumer<String> onStatus;
        private final StringBuilder buffer = new StringBuilder();

        Listener(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
            this.onMessage = onMessage;
            this.onStatus = onStatus;
        }

        @Override
        public void onOpen(WebSocket ws) {
            ws.sendText("PASS SCHMOOPIIE\r\n", true)
                    .thenCompose(w -> w.sendText("NICK justinfan" + (10000 + new Random().nextInt(80000)) + "\r\n", true))
                    .thenCompose(w -> w.sendText("JOIN #" + channel + "\r\n", true));
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                String all = buffer.toString();
                buffer.setLength(0);
                for (String line : all.split("\r\n")) {
                    handle(ws, line);
                }
            }
            ws.request(1);
            return null;
        }

        private void handle(WebSocket ws, String line) {
            if (line.startsWith("PING")) {
                try {
                    ws.sendText("PONG :tmi.twitch.tv\r\n", true);
                } catch (Exception ignored) {
                }
                return;
            }
            if (line.contains(" 366 ")) {
                onStatus.accept("Twitch: pripojeno k #" + channel);
                return;
            }
            int i = line.indexOf(" PRIVMSG ");
            if (i > 0 && line.startsWith(":")) {
                int bang = line.indexOf('!');
                String user = bang > 1 && bang < i ? line.substring(1, bang) : "?";
                int colon = line.indexOf(" :", i);
                if (colon > 0) {
                    onMessage.accept(new ChatMessage("Twitch", user, line.substring(colon + 2)));
                }
            }
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            if (!stopped) {
                onStatus.accept("Twitch: chyba spojeni");
            }
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
            if (!stopped) {
                onStatus.accept("Twitch: spojeni ukonceno");
            }
            return null;
        }
    }
}
