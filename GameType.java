package id.zetminigames.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

public enum GameType {
    POF("Pillar of Fortune", "PILLAROFFORTUNE", 2, 20, 1),
    DEATHSWAP("Deathswap", "DEATHSWAP", 2, 10, 1),
    MACE("Mace Roulette", "MACEROULETTE", 2, 10, 1),
    BATTLEROYALE("Battle Royale", "BATTLEROYALE", 2, 48, 1);

    public final String label;
    /** Tag chat tanpa kurung, contoh BATTLEROYALE → [BATTLEROYALE] */
    public final String chatTag;
    public final int min;
    public final int max;
    public final int testMin;

    GameType(String label, String chatTag, int min, int max, int testMin) {
        this.label = label;
        this.chatTag = chatTag;
        this.min = min;
        this.max = max;
        this.testMin = testMin;
    }

    public Component prefix() {
        return Component.text("[" + chatTag + "] ", NamedTextColor.GOLD);
    }
}
