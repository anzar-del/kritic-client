package gg.kritic.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KriticConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("kritic-client.json");

    public boolean hudEnabled = true;
    public boolean hideInF1 = true;
    public boolean showWorldWaypoints = true;

    public Map<String, ModuleState> modules = new LinkedHashMap<>();
    public List<Waypoint> waypoints = new ArrayList<>();

    public static class ModuleState {
        public boolean enabled;
        public boolean favorite;
        public Map<String, Object> settings = new LinkedHashMap<>();
    }

    public static class Waypoint {
        public String name;
        public String dimension;
        public int x;
        public int y;
        public int z;
        public String colorHex;
        public boolean enabled;

        public Waypoint(String name, String dimension, int x, int y, int z, String colorHex) {
            this.name = name;
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.colorHex = colorHex == null || colorHex.isBlank() ? "#4ADE80" : colorHex;
            this.enabled = true;
        }

        public int argbColor() {
            try {
                String clean = (colorHex == null ? "4ADE80" : colorHex).replace("#", "").trim();
                if (clean.length() == 6) {
                    return 0xFF000000 | Integer.parseInt(clean, 16);
                }
            } catch (NumberFormatException ignored) {
            }
            return 0xFF4ADE80;
        }
    }

    public static KriticConfig load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                KriticConfig loaded = GSON.fromJson(reader, KriticConfig.class);
                if (loaded != null) {
                    if (loaded.modules == null) loaded.modules = new LinkedHashMap<>();
                    if (loaded.waypoints == null) loaded.waypoints = new ArrayList<>();
                    return loaded;
                }
            } catch (IOException ignored) {
            }
        }
        KriticConfig fresh = new KriticConfig();
        fresh.save();
        return fresh;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(this, writer);
            }
        } catch (IOException ignored) {
        }
    }

    public static int parseHexRgb(String hex, int fallbackRgb) {
        if (hex == null) return fallbackRgb;
        try {
            String clean = hex.replace("#", "").trim();
            if (clean.length() == 6) {
                return Integer.parseInt(clean, 16);
            }
        } catch (NumberFormatException ignored) {
        }
        return fallbackRgb;
    }
}
