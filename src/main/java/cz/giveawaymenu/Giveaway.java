package cz.giveawaymenu;

import cz.giveawaymenu.chat.ChatMessage;
import cz.giveawaymenu.chat.ChatSource;
import cz.giveawaymenu.chat.ChatSources;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/** Stav a logika giveawaye. Vse krome fronty zprav se vola z hlavniho vlakna hry. */
public final class Giveaway {
    public enum Phase { IDLE, COLLECTING, PLAYING, DONE }

    public record Player(String name, boolean bot) {
    }

    public static final int[] JOIN_SECONDS = {30, 60, 120, 300, 600};
    public static final int[] BOT_TARGETS = {0, 4, 8, 16};
    private static final String[] BOT_NAMES = {"Steve", "Alex", "Creeper", "Enderman", "Zombie", "Skeleton",
            "Villager", "Piglin"};

    // nastaveni z menu
    public static String link = "";
    public static String keyword = "!join";
    public static Minigame minigame = Minigame.BOAT_RACE;
    public static int joinIndex = 1;
    public static int botIndex = 2;
    public static boolean sendToServerChat = false;

    private static Phase phase = Phase.IDLE;
    private static volatile String status = "";
    private static long endMillis;
    private static int tickCounter;
    private static ChatSource source;
    private static String winner;
    private static Player lastRealEliminated;

    private static final ConcurrentLinkedQueue<ChatMessage> incoming = new ConcurrentLinkedQueue<>();
    private static final ArrayDeque<String> log = new ArrayDeque<>();
    private static final LinkedHashMap<String, Player> joined = new LinkedHashMap<>();
    private static final List<Player> alive = new ArrayList<>();
    private static final Random RNG = new Random();

    private Giveaway() {
    }

    // ---------- ovladani ----------

    public static void start(Consumer<String> say) {
        if (phase == Phase.COLLECTING || phase == Phase.PLAYING) {
            return;
        }
        reset();
        phase = Phase.COLLECTING;
        endMillis = System.currentTimeMillis() + JOIN_SECONDS[joinIndex] * 1000L;

        source = ChatSources.fromLink(link);
        if (source != null) {
            source.start(incoming::add, s -> status = s);
        } else if (link.isBlank()) {
            status = "Bez streamu - na konci se doplni boti";
        } else {
            status = "Neznamy odkaz (Twitch, YouTube, TikTok) - pokracuji jen s boty";
        }
        announce(say, "Giveaway zacal! Minihra: " + minigame.displayName() + ". Napis do chatu: "
                + (keyword.isBlank() ? "cokoliv" : keyword.trim()) + " (zbyva " + JOIN_SECONDS[joinIndex] + " s)");
    }

    public static void stop(Consumer<String> say) {
        if (phase == Phase.IDLE) {
            return;
        }
        stopSource();
        phase = Phase.IDLE;
        announce(say, "Giveaway zruseno.");
    }

    public static void tick(Consumer<String> say, Consumer<String> serverSay) {
        ChatMessage m;
        while ((m = incoming.poll()) != null) {
            addLog("[" + m.platform() + "] " + m.user() + ": " + m.text());
            if (phase == Phase.COLLECTING) {
                tryJoin(m);
            }
        }
        if (phase == Phase.COLLECTING && System.currentTimeMillis() >= endMillis) {
            finishCollecting(say, serverSay);
        } else if (phase == Phase.PLAYING && ++tickCounter >= 30) {
            tickCounter = 0;
            playRound(say, serverSay);
        }
    }

    // ---------- vnitrni logika ----------

    private static void reset() {
        stopSource();
        incoming.clear();
        log.clear();
        joined.clear();
        alive.clear();
        winner = null;
        lastRealEliminated = null;
        tickCounter = 0;
        status = "";
    }

    private static void stopSource() {
        if (source != null) {
            source.stop();
            source = null;
        }
    }

    private static void tryJoin(ChatMessage m) {
        String text = m.text() == null ? "" : m.text();
        if (!keyword.isBlank() && !text.toLowerCase().contains(keyword.trim().toLowerCase())) {
            return;
        }
        String key = m.user().toLowerCase();
        if (joined.containsKey(key) || joined.size() >= 500) {
            return;
        }
        joined.put(key, new Player(m.user(), false));
        addLog("+ " + m.user() + " se prihlasil");
    }

    private static void finishCollecting(Consumer<String> say, Consumer<String> serverSay) {
        stopSource();
        int real = joined.size();
        int target = BOT_TARGETS[botIndex];
        while (joined.size() < target) {
            String name = "[BOT] " + BOT_NAMES[RNG.nextInt(BOT_NAMES.length)] + (10 + RNG.nextInt(90));
            joined.putIfAbsent(name.toLowerCase(), new Player(name, true));
        }
        if (joined.isEmpty()) {
            phase = Phase.DONE;
            announce(say, "Nikdo se neprihlasil a boti jsou vypnuti - zadny vyherce.");
            return;
        }
        alive.addAll(joined.values());
        phase = Phase.PLAYING;
        tickCounter = 0;
        if (real == 0) {
            announce(say, "Nikdo se neprihlasil - hraji jen boti, skutecny vyherce nebude.");
        }
        announce(say, "Sber skoncil: " + real + " hracu + " + (joined.size() - real) + " botu. Startuje "
                + minigame.displayName() + "!");
        if (alive.size() == 1) {
            finishGame(say, serverSay);
        }
    }

    private static void playRound(Consumer<String> say, Consumer<String> serverSay) {
        int n = Math.max(1, alive.size() / 12);
        int out = 0;
        for (int i = 0; i < n && alive.size() > 1; i++) {
            Player p = alive.remove(RNG.nextInt(alive.size()));
            if (!p.bot()) {
                lastRealEliminated = p;
            }
            out++;
            if (n == 1) {
                announce(say, flavor(p));
            }
        }
        if (n > 1) {
            announce(say, "Vypadlo " + out + " hracu, zbyva " + alive.size() + ".");
        }
        if (alive.size() <= 1) {
            finishGame(say, serverSay);
        }
    }

    private static void finishGame(Consumer<String> say, Consumer<String> serverSay) {
        Player last = alive.get(0);
        // vyhrat muze jen skutecny divak: kdyz zbyl bot, vyhrava posledni vypadly skutecny hrac
        Player real = last.bot() ? lastRealEliminated : last;
        phase = Phase.DONE;
        if (real == null) {
            winner = null;
            announce(say, "Konec hry - skutecny vyherce nebyl (hrali jen boti).");
            return;
        }
        winner = real.name();
        announce(say, "Vyherce giveawaye: " + winner + "!");
        if (sendToServerChat) {
            serverSay.accept("Vyherce giveawaye: " + winner + "!");
        }
    }

    private static String flavor(Player p) {
        return switch (minigame) {
            case BOAT_RACE -> p.name() + " ztroskotal a vypadl ze zavodu";
            case KING_OF_THE_HILL -> p.name() + " byl svrzen z kopce";
            case PVP_ARENA -> p.name() + " byl vyrazen v arene";
        };
    }

    private static void announce(Consumer<String> say, String msg) {
        addLog("> " + msg);
        say.accept("[Giveaway] " + msg);
    }

    private static void addLog(String line) {
        log.addLast(line);
        while (log.size() > 200) {
            log.removeFirst();
        }
    }

    // ---------- cteni stavu pro menu ----------

    public static Phase phase() {
        return phase;
    }

    public static String status() {
        return status;
    }

    public static String winner() {
        return winner;
    }

    public static long secondsLeft() {
        return Math.max(0, (endMillis - System.currentTimeMillis() + 999) / 1000);
    }

    public static int joinedCount() {
        return joined.size();
    }

    public static int botCount() {
        int b = 0;
        for (Player p : joined.values()) {
            if (p.bot()) {
                b++;
            }
        }
        return b;
    }

    public static int aliveCount() {
        return alive.size();
    }

    public static List<Player> allPlayers() {
        return new ArrayList<>(joined.values());
    }

    public static Set<String> aliveNames() {
        Set<String> names = new HashSet<>();
        for (Player p : alive) {
            names.add(p.name());
        }
        return names;
    }

    public static List<String> logSnapshot() {
        return new ArrayList<>(log);
    }
}
