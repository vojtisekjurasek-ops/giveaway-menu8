package cz.giveawaymenu.chat;

public final class ChatSources {
    private ChatSources() {
    }

    /** Vrati zdroj chatu podle odkazu, nebo null, kdyz odkaz nezname. */
    public static ChatSource fromLink(String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        String l = link.toLowerCase();
        if (l.contains("twitch.tv")) {
            return new TwitchChat(link);
        }
        if (l.contains("youtube.com") || l.contains("youtu.be")) {
            return new YouTubeChat(link);
        }
        if (l.contains("tiktok.com")) {
            return new LocalRelayChat("TikTok");
        }
        return null;
    }
}
