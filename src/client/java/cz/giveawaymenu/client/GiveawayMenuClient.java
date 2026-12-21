package cz.giveawaymenu.client;

import cz.giveawaymenu.Giveaway;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class GiveawayMenuClient implements ClientModInitializer {
    private static KeyBinding openMenuKey;

    @Override
    public void onInitializeClient() {
        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.giveawaymenu.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                KeyBinding.Category.create(Identifier.of("giveawaymenu", "main"))
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Giveaway.tick(GiveawayMenuClient::say, GiveawayMenuClient::sayToServer);
            while (openMenuKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new MenuScreen());
                }
            }
        });
    }

    /** Zprava jen pro tebe do herniho chatu (ostatni hraci ji nevidi). */
    static void say(String msg) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player != null) {
            c.player.sendMessage(Text.literal(msg), false);
        }
    }

    /** Zprava do verejneho chatu serveru. */
    static void sayToServer(String msg) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player != null && c.player.networkHandler != null) {
            c.player.networkHandler.sendChatMessage(msg);
        }
    }
}
