package dev.nightmarenight;

import net.minecraft.ChatFormatting;

/**
 * Original takes on folklore / creepypasta figures. Mechanics and names are ours;
 * only the underlying legends are public folklore.
 */
public enum Role {
    // ---- Saviours (blue wheel) ----
    SASQUATCH("sasquatch", "Sasquatch", Team.SAVIOUR, 3, "Forest Roar", 25,
            "Pacific Northwest legend. Shrugs off blows; roars enemies away.", ChatFormatting.DARK_GREEN, MobKind.ZOMBIE),
    MOTHMAN("mothman", "Mothman", Team.SAVIOUR, 3, "Red-Eyed Omen", 30,
            "Point Pleasant harbinger. Glides, sees in the dark, marks nightmares.", ChatFormatting.RED, MobKind.ZOMBIE),
    EL_SILBON("el_silbon", "El Silbon", Team.SAVIOUR, 4, "The Whistle", 28,
            "Llanos legend. His whistle freezes the guilty in place.", ChatFormatting.YELLOW, MobKind.ZOMBIE),
    KRAMPUS("krampus", "Krampus", Team.SAVIOUR, 4, "Chain Lash", 22,
            "Alpine winter demon turned guardian. Drags enemies into reach.", ChatFormatting.GOLD, MobKind.ZOMBIE),
    KITSUNE("kitsune", "Kitsune", Team.SAVIOUR, 3, "Foxfire Veil", 26,
            "Japanese fox spirit. Vanishes and runs on foxfire.", ChatFormatting.AQUA, MobKind.ZOMBIE),

    // ---- Nightmares (red wheel) ----
    WENDIGO("wendigo", "Wendigo", Team.NIGHTMARE, 5, "Famine Howl", 24,
            "Algonquian winter spirit of hunger. Starves and slows its prey.", ChatFormatting.DARK_RED, MobKind.HUSK),
    BANSHEE("banshee", "Banshee", Team.NIGHTMARE, 3, "Death Wail", 22,
            "Irish herald of death. Her wail wrecks senses. Flies through walls.", ChatFormatting.WHITE, MobKind.VEX),
    KUCHISAKE_ONNA("kuchisake_onna", "Kuchisake-Onna", Team.NIGHTMARE, 5, "Am I Pretty?", 20,
            "Japanese urban legend. Appears behind you.", ChatFormatting.LIGHT_PURPLE, MobKind.ZOMBIE),
    DOPPELGANGER("doppelganger", "Doppelganger", Team.NIGHTMARE, 4, "Borrowed Place", 26,
            "German double-walker. Swaps places with a saviour, then hides.", ChatFormatting.GRAY, MobKind.ZOMBIE),
    HOLLOW_WARDEN("hollow_warden", "The Hollow Warden", Team.NIGHTMARE, 5, "Lights Out", 35,
            "Original. Keeper of the unlit hours. Drowns saviours in darkness.", ChatFormatting.DARK_GRAY, MobKind.ZOMBIE);

    public enum MobKind { ZOMBIE, HUSK, VEX }

    public final String id, display, abilityName, blurb;
    public final Team team;
    public final int stars, cooldownSeconds;
    public final ChatFormatting color;
    public final MobKind mobKind;

    Role(String id, String display, Team team, int stars, String abilityName, int cooldownSeconds,
         String blurb, ChatFormatting color, MobKind mobKind) {
        this.id = id; this.display = display; this.team = team; this.stars = stars;
        this.abilityName = abilityName; this.cooldownSeconds = cooldownSeconds;
        this.blurb = blurb; this.color = color; this.mobKind = mobKind;
    }

    public String stars() { return "\u2605".repeat(stars) + "\u2606".repeat(5 - stars); }
}
