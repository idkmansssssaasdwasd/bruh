package dev.nightmarenight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** All tunables. Written to config/nightmare_night.json on first start. */
public final class NNConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("nightmare_night.json"); }

    // --- triggering ---
    public boolean randomNightEnabled = true;
    public double randomNightChancePerNight = 0.08;   // rolled once at dusk
    public int cooldownMinutes = 30;                  // between events
    public int minPlayers = 1;                        // 1 lets you solo-test (AI nightmares fill in)

    // --- voting ---
    public int voteTimeoutSeconds = 45;

    // --- waves ---
    public double specialWaveChance = 0.12;           // 10 nightmares vs 1 saviour
    public int normalNightmareCount = 5;
    public double saviourPlayerFraction = 0.5;        // share of players who become saviours (min 1)
    public int specialNightmareCount = 10;
    public boolean fillWithMobs = true;               // AI nightmares fill empty nightmare slots
    public int allyBuffSeconds = 180;                 // special wave: buffs for non-saviour players

    // --- timing ---
    public int wheelSeconds = 8;
    public int eventDurationSeconds = 600;            // survive this long = dawn, saviours win

    // --- world ---
    public boolean forceFullMoon = true;
    public int searchRadius = 700;
    public int minSpacing = 40;                       // between nightmare spawn points
    public int maxNearbyPlayers = 2;                  // non-participants allowed near a spot
    public int nearbyPlayerRadius = 64;
    public int maxSearchAttempts = 500;
    public boolean preferTaiga = true;
    public long maxInhabitedTicks = 6000;             // chunk "visited" heuristic for "naturally generated"

    // --- AI nightmare tuning ---
    public double aiHealth = 40.0;
    public double aiDamage = 6.0;
    public double aiSpeed = 0.30;

    public static NNConfig load() {
        NNConfig defaults = new NNConfig();
        try {
            Path configPath = path();
            Files.createDirectories(configPath.getParent());
            if (Files.exists(configPath)) {
                JsonObject merged = GSON.toJsonTree(defaults).getAsJsonObject();
                JsonObject stored = JsonParser.parseString(Files.readString(configPath)).getAsJsonObject();
                // Gson does not run field initializers when deserializing. Merge first so
                // configs created by older versions keep defaults for newly added fields.
                for (var entry : stored.entrySet()) {
                    JsonElement value = entry.getValue();
                    if (value != null && !value.isJsonNull()) merged.add(entry.getKey(), value);
                }
                NNConfig c = GSON.fromJson(merged, NNConfig.class);
                if (c != null) { c.save(); return c; }
            }
        } catch (Exception e) {
            NightmareNight.LOG.error("Bad config, using defaults", e);
        }
        defaults.save();
        return defaults;
    }

    public void save() {
        try {
            Path configPath = path();
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, GSON.toJson(this));
        } catch (Exception e) {
            NightmareNight.LOG.error("Could not save config", e);
        }
    }
}
