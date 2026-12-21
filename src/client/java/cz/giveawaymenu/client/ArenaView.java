package cz.giveawaymenu.client;

import cz.giveawaymenu.Giveaway;
import cz.giveawaymenu.Giveaway.Phase;
import cz.giveawaymenu.Giveaway.Player;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Vykresluje minihru v menu: postavicky se skiny, jmena nad hlavami, animovane scenery. */
final class ArenaView {
    private static final int[] SHIRTS = {0xFFE74C3C, 0xFF3498DB, 0xFF2ECC71, 0xFFF1C40F,
            0xFF9B59B6, 0xFFE67E22, 0xFF1ABC9C, 0xFFFD79A8};
    private static final int[] SKINS = {0xFFF1C27D, 0xFFE0AC69, 0xFFC68642, 0xFF8D5524, 0xFFFFDBAC};
    private static final int[] HAIRS = {0xFF3B2F2F, 0xFF1B1B1B, 0xFFB5651D, 0xFFE8D26A, 0xFF9B2D1F, 0xFF666666};
    private static final int[] PANTS = {0xFF3F51B5, 0xFF37474F, 0xFF4E342E, 0xFF263238};

    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GOLD = 0xFFFFD54F;
    private static final int RED_NAME = 0xFFFF7777;

    private static final long FADE_MS = 1400;
    private static final Map<String, Long> eliminatedAt = new HashMap<>();

    private record Actor(Player p, boolean alive, long age, long at) {
    }

    private ArenaView() {
    }

    static void render(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h) {
        if (w < 160 || h < 110) {
            return;
        }
        List<Player> all = Giveaway.allPlayers();
        Phase phase = Giveaway.phase();
        Set<String> alive = (phase == Phase.PLAYING || phase == Phase.DONE) ? Giveaway.aliveNames() : null;
        long now = System.currentTimeMillis();

        if (alive == null) {
            eliminatedAt.clear();
        } else {
            for (Player p : all) {
                if (!alive.contains(p.name())) {
                    eliminatedAt.putIfAbsent(p.name(), now);
                }
            }
        }

        List<Actor> actors = new ArrayList<>();
        for (Player p : all) {
            boolean a = alive == null || alive.contains(p.name());
            long at = a ? 0 : eliminatedAt.getOrDefault(p.name(), now);
            actors.add(new Actor(p, a, a ? 0 : now - at, at));
        }
        actors.sort(Comparator.comparingInt((Actor a) -> a.alive() ? 0 : 1).thenComparingLong(Actor::age));

        List<Actor> visible = new ArrayList<>();
        for (Actor a : actors) {
            if (a.alive() || a.age() < FADE_MS) {
                visible.add(a);
            }
        }

        int u = h >= 170 ? 2 : 1;
        switch (Giveaway.minigame) {
            case BOAT_RACE -> boats(ctx, tr, x, y, w, h, visible, now);
            case KING_OF_THE_HILL -> hill(ctx, tr, x, y, w, h, u, visible, now);
            case PVP_ARENA -> pvp(ctx, tr, x, y, w, h, u, actors, now);
        }

        // horni listu s nazvem a poctem zivych
        int aliveCount = alive == null ? all.size() : alive.size();
        ctx.fill(x, y, x + w, y + 11, 0xAA000000);
        ctx.drawTextWithShadow(tr, Text.literal(Giveaway.minigame.displayName()), x + 4, y + 2, GOLD);
        String right = "Zivi: " + aliveCount + " / " + all.size();
        ctx.drawTextWithShadow(tr, Text.literal(right), x + w - tr.getWidth(right) - 4, y + 2, WHITE);

        if (all.isEmpty()) {
            String s = "Tady se bude hrat";
            ctx.fill(x + w / 2 - 60, y + h / 2 - 6, x + w / 2 + 60, y + h / 2 + 8, 0x99000000);
            ctx.drawCenteredTextWithShadow(tr, Text.literal(s), x + w / 2, y + h / 2 - 3, GRAY);
        }
        if (phase == Phase.DONE && Giveaway.winner() != null) {
            winnerBanner(ctx, tr, x, y, w, h, now);
        }
    }

    // ------------------------------------------------------------ BOAT RACE

    private static void boats(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h,
                              List<Actor> actors, long t) {
        ctx.fill(x, y, x + w, y + h, 0xFF2E6FBF);
        ctx.fill(x, y, x + w, y + 14, 0xFF4C93DE);
        for (int row = 0; row < h / 10; row++) {
            int wy = y + 4 + row * 10;
            for (int wx = 0; wx < w - 8; wx += 24) {
                int ox = (int) ((wx + row * 7L + t / 70) % (w - 8));
                ctx.fill(x + ox, wy, x + ox + 6, wy + 1, 0x55FFFFFF);
            }
        }
        // cilova linka
        for (int r = 0; r < (h - 11) / 4; r++) {
            for (int c = 0; c < 2; c++) {
                ctx.fill(x + w - 8 + c * 4, y + 11 + r * 4, x + w - 4 + c * 4, y + 15 + r * 4,
                        ((r + c) & 1) == 0 ? 0xFFFFFFFF : 0xFF222222);
            }
        }

        int top = y + 13;
        int laneH = 30;
        int lanes = Math.min(actors.size(), (h - 13) / laneH);
        int trackX = x + 6;
        int trackW = w - 12 - 10;
        for (int i = 0; i < lanes; i++) {
            Actor a = actors.get(i);
            Player p = a.p();
            int ly = top + i * laneH;
            if (i > 0) {
                for (int dx = 0; dx < w - 10; dx += 10) {
                    ctx.fill(x + dx, ly - 1, x + dx + 5, ly, 0x88FFFFFF);
                }
            }
            double progress = a.alive()
                    ? (t * (0.00004 + 0.00003 * rnd(p, 1)) + rnd(p, 2)) % 1.0
                    : 0.2 + 0.5 * rnd(p, 3);
            int bx = trackX + (int) ((trackW - 24) * progress);
            int sink = a.alive() ? 0 : (int) (a.age() / 80);
            int by = ly + sink;
            if (by + laneH > y + h) {
                continue;
            }
            drawPlayer(ctx, p, bx + 6, by + 10, 1, true);
            // clun
            ctx.fill(bx, by + 23, bx + 24, by + 24, 0xFFB08850);
            ctx.fill(bx, by + 24, bx + 24, by + 28, 0xFF8D6633);
            ctx.fill(bx + 3, by + 28, bx + 21, by + 30, 0xFF6D4C2A);
            // vlnka u lode
            if (a.alive()) {
                ctx.fill(bx - 4, by + 28, bx + 2, by + 29, 0xAAFFFFFF);
            }
            nameTag(ctx, tr, p, clamp(bx + 12, x + 42, x + w - 42), ly + 1, a.alive());
        }
        if (actors.size() > lanes && lanes > 0) {
            ctx.drawTextWithShadow(tr, Text.literal("+" + (actors.size() - lanes) + " dalsich"),
                    x + 4, y + h - 10, WHITE);
        }
    }

    // ---------------------------------------------------- KING OF THE HILL

    private static void hill(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, int u,
                             List<Actor> actors, long t) {
        ctx.fill(x, y, x + w, y + h, 0xFF8FD0F0);
        ctx.fill(x, y + h * 2 / 3, x + w, y + h, 0xFF6DB33F);
        for (int k = 0; k < 3; k++) {
            int cx = x + (int) ((t / 90 + k * (long) w / 3) % (w + 40)) - 20;
            int cy = y + 16 + k * 9;
            if (cx >= x && cx + 26 <= x + w) {
                ctx.fill(cx, cy, cx + 26, cy + 6, 0xCCFFFFFF);
                ctx.fill(cx + 5, cy - 3, cx + 18, cy, 0xCCFFFFFF);
            }
        }

        int layers = 5;
        int hh = Math.min(h * 38 / 100, 60);
        int lh = Math.max(4, hh / layers);
        int baseY = y + h - 6;
        int baseW = Math.min(w - 20, 260);
        int topW = baseW * 55 / 100;
        int cx = x + w / 2;
        for (int k = 0; k < layers; k++) {
            int lw = baseW - (baseW - topW) * k / (layers - 1);
            int ly = baseY - (k + 1) * lh;
            int color = k == layers - 1 ? 0xFF5DAE3B : ((k & 1) == 0 ? 0xFF7B5B3A : 0xFF6E5033);
            ctx.fill(cx - lw / 2, ly, cx + lw / 2, ly + lh, color);
            if (k == layers - 1) {
                ctx.fill(cx - lw / 2, ly, cx + lw / 2, ly + 2, 0xFF7FD05A);
            }
        }
        int topY = baseY - layers * lh;
        int topLeft = cx - topW / 2;
        int fw = 12 * u;
        int fh = 22 * u;

        int drawn = 0;
        for (int i = 0; i < actors.size() && drawn < 16; i++) {
            Actor a = actors.get(i);
            Player p = a.p();
            double frac = rnd(p, 2);
            double sway = Math.sin(t * 0.002 * (0.6 + rnd(p, 1)) + rnd(p, 3) * 6.283) * 5;
            int px = topLeft + (int) ((topW - fw) * frac + sway);
            px = clamp(px, topLeft, topLeft + topW - fw);
            int jump = (int) (Math.max(0, Math.sin(t * 0.006 + rnd(p, 4) * 6.283)) * 3);
            int py = topY - fh - jump;
            if (!a.alive()) {
                // vyhozen z kopce
                double age = a.age();
                int dir = rnd(p, 5) < 0.5 ? -1 : 1;
                px += dir * (int) (age * 0.12);
                py = topY - fh + (int) (-age * 0.06 + age * age / 9000.0);
            }
            if (px < x || px + fw > x + w || py < y + 12 || py + fh > y + h - 2) {
                continue;
            }
            drawPlayer(ctx, p, px, py, u, false);
            nameTag(ctx, tr, p, clamp(px + fw / 2, x + 42, x + w - 42), Math.max(y + 13, py - 10 - (i % 2) * 10), a.alive());
            drawn++;
        }
        // koruna nad kopcem
        int crownX = cx - 6;
        int crownY = topY - fh - 34 - 2 * u;
        if (crownY > y + 13) {
            ctx.fill(crownX, crownY + 4, crownX + 12, crownY + 8, GOLD);
            ctx.fill(crownX, crownY, crownX + 2, crownY + 4, GOLD);
            ctx.fill(crownX + 5, crownY, crownX + 7, crownY + 4, GOLD);
            ctx.fill(crownX + 10, crownY, crownX + 12, crownY + 4, GOLD);
        }
    }

    // ------------------------------------------------------------ PVP ARENA

    private static void pvp(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, int u,
                            List<Actor> actors, long t) {
        int tile = 16;
        for (int r = 0; r * tile < h; r++) {
            for (int c = 0; c * tile < w; c++) {
                ctx.fill(x + c * tile, y + r * tile, Math.min(x + w, x + (c + 1) * tile),
                        Math.min(y + h, y + (r + 1) * tile), ((r + c) & 1) == 0 ? 0xFF4F5559 : 0xFF454B50);
            }
        }
        ctx.fill(x, y + 11, x + w, y + 14, 0xFF2B2F33);
        ctx.fill(x, y + h - 3, x + w, y + h, 0xFF2B2F33);
        ctx.fill(x, y + 11, x + 3, y + h, 0xFF2B2F33);
        ctx.fill(x + w - 3, y + 11, x + w, y + h, 0xFF2B2F33);

        int fw = 12 * u;
        int fh = 22 * u;
        int reach = 18 * u;
        int spanX = Math.max(1, w - reach - 12);
        int spanY = Math.max(1, h - fh - 30);

        // hroby vyrazenych
        int graves = 0;
        for (Actor a : actors) {
            if (!a.alive() && a.age() >= FADE_MS && graves < 24) {
                int[] g = pos(a.p(), a.at(), x, y, spanX, spanY);
                int gx = g[0];
                int gy = g[1];
                ctx.fill(gx + 3 * u, gy + 12 * u, gx + 9 * u, gy + 14 * u, 0xFF8E9AA0);
                ctx.fill(gx + 2 * u, gy + 14 * u, gx + 10 * u, gy + 22 * u, 0xFF8E9AA0);
                ctx.fill(gx + 5 * u, gy + 15 * u, gx + 7 * u, gy + 20 * u, 0xFF4F5559);
                ctx.fill(gx + 3 * u, gy + 17 * u, gx + 9 * u, gy + 18 * u, 0xFF4F5559);
                graves++;
            }
        }

        int drawn = 0;
        for (Actor a : actors) {
            if (!(a.alive() || a.age() < FADE_MS) || drawn >= 16) {
                continue;
            }
            Player p = a.p();
            int[] pos = pos(p, a.alive() ? t : a.at(), x, y, spanX, spanY);
            int px = pos[0];
            int py = pos[1];
            drawPlayer(ctx, p, px, py, u, false);
            // mec
            ctx.fill(px + 12 * u, py + 6 * u, px + 14 * u, py + 16 * u, 0xFFD0D8DC);
            ctx.fill(px + 11 * u, py + 16 * u, px + 15 * u, py + 17 * u, 0xFF8D6633);
            ctx.fill(px + 12 * u, py + 17 * u, px + 14 * u, py + 20 * u, 0xFF5D4037);
            if (a.alive()) {
                if ((t / 300 + Math.abs(p.name().hashCode())) % 5 == 0) {
                    ctx.fill(px + 15 * u, py + 3 * u, px + 18 * u, py + 6 * u, 0xFFFFEB3B);
                }
            } else if (a.age() < 600) {
                ctx.fill(px, py, px + fw, py + fh, 0x88FF0000);
            }
            nameTag(ctx, tr, p, clamp(px + fw / 2, x + 42, x + w - 42), Math.max(y + 13, py - 10), a.alive());
            drawn++;
        }
    }

    private static int[] pos(Player p, long tt, int x, int y, int spanX, int spanY) {
        double fx = 0.5 + 0.5 * Math.sin(tt * 0.001 * (0.5 + rnd(p, 1)) + rnd(p, 2) * 6.283);
        double fy = 0.5 + 0.5 * Math.cos(tt * 0.001 * (0.5 + rnd(p, 3)) + rnd(p, 4) * 6.283);
        return new int[]{x + 6 + (int) (spanX * fx), y + 24 + (int) (spanY * fy)};
    }

    // ------------------------------------------------------- spolecne kousky

    private static void winnerBanner(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, long t) {
        for (int k = 0; k < 36; k++) {
            int px = x + (int) ((k * 53 % 100) / 100.0 * (w - 4));
            int py = y + 12 + (int) ((t / 8 + k * 37L) % Math.max(1, h - 18));
            ctx.fill(px, py, px + 3, py + 3, SHIRTS[k % SHIRTS.length]);
        }
        int cx = x + w / 2;
        int cy = y + h / 2;
        int bw = Math.min(90, w / 2 - 4);
        ctx.fill(cx - bw, cy - 16, cx + bw, cy + 16, 0xDD000000);
        ctx.fill(cx - bw, cy - 16, cx + bw, cy - 14, GOLD);
        ctx.fill(cx - bw, cy + 14, cx + bw, cy + 16, GOLD);
        ctx.drawCenteredTextWithShadow(tr, Text.literal("VYHERCE"), cx, cy - 11, GOLD);
        ctx.drawCenteredTextWithShadow(tr, Text.literal(tr.trimToWidth(Giveaway.winner(), bw * 2 - 10)), cx, cy + 1, WHITE);
    }

    /** Jmeno nad hlavou na tmavem podkladu. */
    private static void nameTag(DrawContext ctx, TextRenderer tr, Player p, int cx, int y, boolean alive) {
        String s = tr.trimToWidth(p.name(), 80);
        int tw = tr.getWidth(s);
        ctx.fill(cx - tw / 2 - 2, y - 1, cx + tw / 2 + 2, y + 9, 0x88000000);
        ctx.drawCenteredTextWithShadow(tr, Text.literal(s), cx, y, alive ? WHITE : RED_NAME);
    }

    /** Minecraft-like postavicka 12u x 22u (skin se generuje z nicku; boti jsou robotici). */
    private static void drawPlayer(DrawContext ctx, Player p, int x, int y, int u, boolean sitting) {
        int skin;
        int hair;
        int shirt;
        int pants;
        int eyeW;
        int eyePupil;
        if (p.bot()) {
            skin = 0xFF9EA7AD;
            hair = 0xFF37474F;
            shirt = 0xFF546E7A;
            pants = 0xFF37474F;
            eyeW = 0xFF00E5FF;
            eyePupil = 0xFF00838F;
        } else {
            skin = SKINS[idx(p, 1, SKINS.length)];
            hair = HAIRS[idx(p, 2, HAIRS.length)];
            shirt = SHIRTS[idx(p, 3, SHIRTS.length)];
            pants = PANTS[idx(p, 4, PANTS.length)];
            eyeW = 0xFFFFFFFF;
            eyePupil = 0xFF2B3A8C;
        }
        if (!sitting) {
            ctx.fill(x + 2 * u, y + 16 * u, x + 6 * u, y + 22 * u, pants);
            ctx.fill(x + 6 * u, y + 16 * u, x + 10 * u, y + 22 * u, shade(pants, 0.85f));
            ctx.fill(x + 2 * u, y + 20 * u, x + 6 * u, y + 22 * u, 0xFF2B2B2B);
            ctx.fill(x + 6 * u, y + 20 * u, x + 10 * u, y + 22 * u, 0xFF2B2B2B);
        }
        // telo a paze
        ctx.fill(x + 2 * u, y + 8 * u, x + 10 * u, y + 16 * u, shirt);
        ctx.fill(x + 2 * u, y + 14 * u, x + 10 * u, y + 15 * u, shade(shirt, 0.7f));
        ctx.fill(x, y + 8 * u, x + 2 * u, y + 16 * u, shade(shirt, 0.9f));
        ctx.fill(x, y + 13 * u, x + 2 * u, y + 16 * u, skin);
        ctx.fill(x + 10 * u, y + 8 * u, x + 12 * u, y + 16 * u, shade(shirt, 0.9f));
        ctx.fill(x + 10 * u, y + 13 * u, x + 12 * u, y + 16 * u, skin);
        // hlava
        ctx.fill(x + 2 * u, y, x + 10 * u, y + 8 * u, skin);
        ctx.fill(x + 2 * u, y, x + 10 * u, y + 2 * u, hair);
        ctx.fill(x + 2 * u, y + 2 * u, x + 3 * u, y + 4 * u, hair);
        ctx.fill(x + 9 * u, y + 2 * u, x + 10 * u, y + 4 * u, hair);
        ctx.fill(x + 3 * u, y + 4 * u, x + 5 * u, y + 5 * u, eyeW);
        ctx.fill(x + 7 * u, y + 4 * u, x + 9 * u, y + 5 * u, eyeW);
        ctx.fill(x + 4 * u, y + 4 * u, x + 5 * u, y + 5 * u, eyePupil);
        ctx.fill(x + 7 * u, y + 4 * u, x + 8 * u, y + 5 * u, eyePupil);
        ctx.fill(x + 5 * u, y + 5 * u, x + 7 * u, y + 6 * u, shade(skin, 0.85f));
        ctx.fill(x + 4 * u, y + 6 * u, x + 8 * u, y + 7 * u, shade(skin, 0.7f));
    }

    private static int shade(int argb, float f) {
        int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * f));
        int g = Math.min(255, (int) (((argb >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((argb & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int idx(Player p, int salt, int n) {
        return Math.floorMod(new Random(p.name().hashCode() * 17L + salt).nextInt(), n);
    }

    /** Stabilni nahodne cislo 0..1 pro hrace a "sul". */
    private static float rnd(Player p, int salt) {
        return new Random(p.name().hashCode() * 31L + salt).nextFloat();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
