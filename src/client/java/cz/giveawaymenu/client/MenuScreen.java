package cz.giveawaymenu.client;

import cz.giveawaymenu.Giveaway;
import cz.giveawaymenu.Minigame;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;

public class MenuScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFFF55;

    private TextFieldWidget linkField;
    private TextFieldWidget keywordField;
    private ButtonWidget gameButton;
    private ButtonWidget timeButton;
    private ButtonWidget botButton;
    private ButtonWidget serverChatButton;
    private ButtonWidget startButton;

    public MenuScreen() {
        super(Text.literal("Giveaway menu"));
    }

    private boolean idle() {
        return Giveaway.phase() == Giveaway.Phase.IDLE || Giveaway.phase() == Giveaway.Phase.DONE;
    }

    @Override
    protected void init() {
        int x = 12;
        int w = 210;

        linkField = new TextFieldWidget(this.textRenderer, x, 40, w, 20, Text.literal("Odkaz"));
        linkField.setMaxLength(300);
        linkField.setPlaceholder(Text.literal("twitch.tv/... / youtube / tiktok"));
        linkField.setText(Giveaway.link);
        linkField.setChangedListener(s -> Giveaway.link = s);
        addDrawableChild(linkField);

        keywordField = new TextFieldWidget(this.textRenderer, x, 80, w, 20, Text.literal("Text"));
        keywordField.setMaxLength(100);
        keywordField.setPlaceholder(Text.literal("napr. !join"));
        keywordField.setText(Giveaway.keyword);
        keywordField.setChangedListener(s -> Giveaway.keyword = s);
        addDrawableChild(keywordField);

        gameButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            if (idle()) {
                Minigame[] v = Minigame.values();
                Giveaway.minigame = v[(Giveaway.minigame.ordinal() + 1) % v.length];
            }
        }).dimensions(x, 108, w, 20).build());

        timeButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            if (idle()) {
                Giveaway.joinIndex = (Giveaway.joinIndex + 1) % Giveaway.JOIN_SECONDS.length;
            }
        }).dimensions(x, 132, w, 20).build());

        botButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            if (idle()) {
                Giveaway.botIndex = (Giveaway.botIndex + 1) % Giveaway.BOT_TARGETS.length;
            }
        }).dimensions(x, 156, w, 20).build());

        serverChatButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            Giveaway.sendToServerChat = !Giveaway.sendToServerChat;
        }).dimensions(x, 180, w, 20).build());

        startButton = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            if (idle()) {
                Giveaway.link = linkField.getText();
                Giveaway.keyword = keywordField.getText();
                Giveaway.start(GiveawayMenuClient::say);
            } else {
                Giveaway.stop(GiveawayMenuClient::say);
            }
        }).dimensions(x, 208, w, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.literal("Zavrit"), b -> close())
                .dimensions(x, 232, w, 20).build());
    }

    private void updateLabels() {
        gameButton.setMessage(Text.literal("Minihra: " + Giveaway.minigame.displayName()));
        timeButton.setMessage(Text.literal("Cas na prihlaseni: " + Giveaway.JOIN_SECONDS[Giveaway.joinIndex] + " s"));
        int bots = Giveaway.BOT_TARGETS[Giveaway.botIndex];
        botButton.setMessage(Text.literal(bots == 0 ? "Boti: vypnuti" : "Boti: doplnit na " + bots + " hracu"));
        serverChatButton.setMessage(Text.literal("Vyherce do chatu serveru: "
                + (Giveaway.sendToServerChat ? "ZAP" : "VYP")));
        startButton.setMessage(Text.literal(idle() ? "SPUSTIT GIVEAWAY" : "ZRUSIT GIVEAWAY"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        updateLabels();
        super.render(ctx, mouseX, mouseY, delta);

        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Giveaway menu"), 12, 12, WHITE);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Odkaz na stream (Twitch / YouTube / TikTok)"), 12, 29, GRAY);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Co maji divaci napsat do chatu"), 12, 69, GRAY);

        int px = 236;
        int py = 12;
        int pw = this.width - px - 12;
        int ph = this.height - 24;
        if (pw < 80) {
            return;
        }
        ctx.fill(px, py, px + pw, py + ph, 0xAA000000);

        int ty = py + 6;
        ty = line(ctx, phaseLine(), px + 6, ty, pw, YELLOW);
        ty = line(ctx, "Prihlaseno: " + Giveaway.joinedCount() + " (z toho botu: " + Giveaway.botCount() + ")",
                px + 6, ty, pw, WHITE);
        if (!Giveaway.status().isEmpty()) {
            ty = line(ctx, Giveaway.status(), px + 6, ty, pw, GRAY);
        }
        if (Giveaway.winner() != null) {
            ty = line(ctx, "Vyherce: " + Giveaway.winner(), px + 6, ty, pw, GREEN);
        }
        ty += 4;

        int arenaH = Math.min(190, (py + ph - ty) * 2 / 3);
        if (arenaH >= 110) {
            ArenaView.render(ctx, this.textRenderer, px + 6, ty, pw - 12, arenaH);
            ty += arenaH + 6;
        }

        List<String> lines = Giveaway.logSnapshot();
        int max = Math.max(0, (py + ph - ty - 4) / 10);
        for (int i = Math.max(0, lines.size() - max); i < lines.size(); i++) {
            String l = lines.get(i);
            int color = l.startsWith(">") ? GREEN : (l.startsWith("+") ? YELLOW : WHITE);
            ctx.drawTextWithShadow(this.textRenderer,
                    Text.literal(this.textRenderer.trimToWidth(l, pw - 12)), px + 6, ty, color);
            ty += 10;
        }
    }

    private int line(DrawContext ctx, String text, int x, int y, int pw, int color) {
        ctx.drawTextWithShadow(this.textRenderer,
                Text.literal(this.textRenderer.trimToWidth(text, pw - 12)), x, y, color);
        return y + 11;
    }

    private String phaseLine() {
        return switch (Giveaway.phase()) {
            case IDLE -> "Pripraveno - nastav vlevo a spust";
            case COLLECTING -> "Sber prihlasek: zbyva " + Giveaway.secondsLeft() + " s";
            case PLAYING -> "Minihra bezi, zbyva hracu: " + Giveaway.aliveCount();
            case DONE -> "Hotovo";
        };
    }
}
