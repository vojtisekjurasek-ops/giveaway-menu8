package cz.giveawaymenu.chat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cte zivy chat z YouTube bez API klice (stejnou cestou jako webova stranka).
 * Neoficialni zpusob - YouTube ho muze kdykoliv zmenit.
 */
public class YouTubeChat implements ChatSource {
    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36";

    private final String link;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private volatile boolean stopped;
    private Thread thread;

    public YouTubeChat(String link) {
        this.link = link;
    }

    @Override
    public void start(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        thread = new Thread(() -> run(onMessage, onStatus), "giveaway-youtube");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void stop() {
        stopped = true;
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void run(Consumer<ChatMessage> onMessage, Consumer<String> onStatus) {
        try {
            onStatus.accept("YouTube: nacitam stream ...");
            String html = get(pageUrl(link));
            String key = find(html, "\"INNERTUBE_API_KEY\":\"([^\"]+)\"");
            String version = find(html, "\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"([^\"]+)\"");
            if (version == null) {
                version = "2.20240101.00.00";
            }
            String cont = find(html,
                    "\"liveChatRenderer\":\\{\"continuations\":\\[\\{\"reloadContinuationData\":\\{\"continuation\":\"([^\"]+)\"");
            if (cont == null) {
                cont = find(html, "\"reloadContinuationData\":\\{\"continuation\":\"([^\"]+)\"");
            }
            if (key == null || cont == null) {
                onStatus.accept("YouTube: nenasel jsem zivy chat (stream nebezi nebo je chat vypnuty)");
                return;
            }
            cont = unescape(cont);
            onStatus.accept("YouTube: pripojeno");

            boolean first = true;
            while (!stopped && cont != null) {
                JsonObject context = new JsonObject();
                JsonObject client = new JsonObject();
                client.addProperty("clientName", "WEB");
                client.addProperty("clientVersion", version);
                context.add("client", client);
                JsonObject body = new JsonObject();
                body.add("context", context);
                body.addProperty("continuation", cont);

                String resp = post("https://www.youtube.com/youtubei/v1/live_chat/get_live_chat?key=" + key
                        + "&prettyPrint=false", body.toString());
                JsonElement lcc = path(JsonParser.parseString(resp), "continuationContents", "liveChatContinuation");
                if (lcc == null || !lcc.isJsonObject()) {
                    onStatus.accept("YouTube: chat skoncil");
                    return;
                }

                // prvni davka je historie chatu pred startem - ta se nepocita
                JsonElement actions = path(lcc, "actions");
                if (!first && actions != null && actions.isJsonArray()) {
                    for (JsonElement a : (JsonArray) actions) {
                        JsonElement r = path(a, "addChatItemAction", "item", "liveChatTextMessageRenderer");
                        if (r == null) {
                            continue;
                        }
                        String user = str(path(r, "authorName", "simpleText"));
                        JsonElement runs = path(r, "message", "runs");
                        StringBuilder text = new StringBuilder();
                        if (runs != null && runs.isJsonArray()) {
                            for (JsonElement run : (JsonArray) runs) {
                                String t = str(path(run, "text"));
                                if (t != null) {
                                    text.append(t);
                                }
                            }
                        }
                        if (user != null) {
                            onMessage.accept(new ChatMessage("YouTube", user, text.toString()));
                        }
                    }
                }
                first = false;

                cont = null;
                long wait = 3000;
                JsonElement conts = path(lcc, "continuations");
                if (conts != null && conts.isJsonArray() && ((JsonArray) conts).size() > 0
                        && ((JsonArray) conts).get(0).isJsonObject()) {
                    for (Map.Entry<String, JsonElement> e : ((JsonArray) conts).get(0).getAsJsonObject().entrySet()) {
                        String c = str(path(e.getValue(), "continuation"));
                        if (c != null) {
                            cont = c;
                            JsonElement t = path(e.getValue(), "timeoutMs");
                            if (t != null && t.isJsonPrimitive()) {
                                wait = Math.max(1000, Math.min(10000, t.getAsLong()));
                            }
                        }
                    }
                }
                Thread.sleep(wait);
            }
        } catch (InterruptedException ignored) {
            // stop()
        } catch (Exception e) {
            if (!stopped) {
                onStatus.accept("YouTube: chyba - " + e.getMessage());
            }
        }
    }

    private static String pageUrl(String raw) {
        String l = raw.trim();
        if (!l.startsWith("http")) {
            l = "https://" + l;
        }
        String lower = l.toLowerCase();
        if (lower.contains("watch?v=") || lower.contains("youtu.be/") || lower.contains("/live/")
                || lower.endsWith("/live")) {
            return l;
        }
        while (l.endsWith("/")) {
            l = l.substring(0, l.length() - 1);
        }
        return l + "/live";
    }

    private String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAI")
                .timeout(Duration.ofSeconds(15))
                .GET().build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).body();
    }

    private String post(String url, String json) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", UA)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return http.send(req, HttpResponse.BodyHandlers.ofString()).body();
    }

    private static String find(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String unescape(String s) {
        try {
            return JsonParser.parseString("\"" + s + "\"").getAsString();
        } catch (Exception e) {
            return s;
        }
    }

    private static JsonElement path(JsonElement e, String... keys) {
        for (String k : keys) {
            if (e == null || !e.isJsonObject()) {
                return null;
            }
            e = e.getAsJsonObject().get(k);
        }
        return e;
    }

    private static String str(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }
}
