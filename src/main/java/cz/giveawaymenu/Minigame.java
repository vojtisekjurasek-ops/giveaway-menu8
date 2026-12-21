package cz.giveawaymenu;

public enum Minigame {
    BOAT_RACE("Boat race"),
    KING_OF_THE_HILL("King of the hill"),
    PVP_ARENA("PvP arena");

    private final String displayName;

    Minigame(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
