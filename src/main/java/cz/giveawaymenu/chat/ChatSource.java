package cz.giveawaymenu.chat;

import java.util.function.Consumer;

/** Zdroj zprav z chatu. Zpravy i stavy chodi z jinych vlaken. */
public interface ChatSource {
    void start(Consumer<ChatMessage> onMessage, Consumer<String> onStatus);

    void stop();
}
