package gg.kritic.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class KriticConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("kritic-client.json");

    public boolean hudEnabled = true;
    public boolean hideInF1 = true;
    public boolean showWorldWaypoints = true;
    public boolean hudSnapEnabled = true;
    public boolean hudShowGrid = false;
    public boolean autoUpdate = true;

    // ClickGUI & Launcher theme
    public boolean guiBlur = true;
    public float guiOpacity = 0.78f;
    public float guiScale = 1.0f;
    public float titleScale = 1.0f;
    public boolean customPauseMenu = true;
    public boolean customTitleScreen = true;
    public String themeColorHex = "#3B82F6"; // Lunar Blue default; customizable in Settings
    public String boxStyle = "rounded";      // "rounded", "rounded-square", "square"
    public String activeProfile = "Default";

    // Global Kritic Chat & Frameless In-Window YouTube Shorts HUD settings
    public static final String PRE_CHAT_URL = "https://ais-pre-2njl3dfono6htqgd5tv6bg-1051650402980.asia-southeast1.run.app";
    public static final String LIVE_CHAT_URL = "https://ais-dev-2njl3dfono6htqgd5tv6bg-1051650402980.asia-southeast1.run.app";
    public String chatServerUrl = PRE_CHAT_URL;
    public String chatRegion = "Global";
    public List<String> doomscrollLinks = new ArrayList<>();
    public boolean shortsHudPinned = false;
    public float shortsX = 0.02f;
    public float shortsY = 0.14f;
    public int shortsW = 200;
    public int shortsH = 356;

    public Map<String, HudPosition> hudLayout = new LinkedHashMap<>();
    public Map<String, ModuleState> modules = new LinkedHashMap<>();
    public List<Waypoint> waypoints = new ArrayList<>();

    public static class HudPosition {
        public float xPct;
        public float yPct;
        public float scale;

        public HudPosition() {
            this.xPct = 0.015f;
            this.yPct = 0.02f;
            this.scale = 1.0f;
        }

        public HudPosition(float xPct, float yPct, float scale) {
            this.xPct = xPct;
            this.yPct = yPct;
            this.scale = scale;
        }
    }

    public int accentRgb() {
        return parseHexRgb(themeColorHex, 0x3B82F6);
    }

    public int accentArgb() {
        return 0xFF000000 | accentRgb();
    }

    public int accentArgb(int alpha) {
        int a = Math.max(0, Math.min(255, alpha));
        return (a << 24) | accentRgb();
    }

    public int accentHoverArgb() {
        int rgb = accentRgb();
        int r = Math.min(255, ((rgb >> 16) & 0xFF) + 28);
        int g = Math.min(255, ((rgb >> 8) & 0xFF) + 28);
        int b = Math.min(255, (rgb & 0xFF) + 28);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static String currentServerKey(Minecraft mc) {
        if (mc == null) return "global";
        ServerData server = mc.getCurrentServer();
        if (server != null && server.ip != null && !server.ip.isBlank()) {
            return "mp:" + server.ip.trim().toLowerCase(Locale.ROOT);
        }
        if (mc.getSingleplayerServer() != null) {
            try {
                String worldName = mc.getSingleplayerServer().getWorldData().getLevelName();
                if (worldName != null && !worldName.isBlank()) {
                    return "sp:" + worldName.trim().toLowerCase(Locale.ROOT);
                }
            } catch (Throwable ignored) {
            }
            return "sp:world";
        }
        return "global";
    }

    public static String currentServerLabel(Minecraft mc) {
        if (mc == null) return "Global";
        ServerData server = mc.getCurrentServer();
        if (server != null && server.ip != null && !server.ip.isBlank()) {
            return server.ip.trim();
        }
        if (mc.getSingleplayerServer() != null) {
            try {
                String worldName = mc.getSingleplayerServer().getWorldData().getLevelName();
                if (worldName != null && !worldName.isBlank()) {
                    return "World: " + worldName.trim();
                }
            } catch (Throwable ignored) {
            }
            return "Singleplayer";
        }
        return "Global";
    }

    public HudPosition getHudPos(String id, float defaultXPct, float defaultYPct, float defaultScale) {
        if (hudLayout == null) {
            hudLayout = new LinkedHashMap<>();
        }
        HudPosition pos = hudLayout.get(id);
        if (pos == null) {
            pos = new HudPosition(defaultXPct, defaultYPct, defaultScale);
            hudLayout.put(id, pos);
        }
        if (pos.scale < 0.5f || pos.scale > 2.5f || Float.isNaN(pos.scale)) {
            pos.scale = defaultScale;
        }
        if (Float.isNaN(pos.xPct)) pos.xPct = defaultXPct;
        if (Float.isNaN(pos.yPct)) pos.yPct = defaultYPct;
        return pos;
    }

    public void resetHudLayout() {
        if (hudLayout == null) {
            hudLayout = new LinkedHashMap<>();
        } else {
            hudLayout.clear();
        }
        save();
    }

    public static class ModuleState {
        public boolean enabled;
        public boolean favorite;
        public Map<String, Object> settings = new LinkedHashMap<>();
    }

    public static class Waypoint {
        public String name;
        public String dimension;
        public String serverId;
        public int x;
        public int y;
        public int z;
        public String colorHex;
        public boolean enabled;

        public Waypoint(String name, String dimension, int x, int y, int z, String colorHex) {
            this(name, dimension, "global", x, y, z, colorHex);
        }

        public Waypoint(String name, String dimension, String serverId, int x, int y, int z, String colorHex) {
            this.name = name;
            this.dimension = dimension;
            this.serverId = (serverId == null || serverId.isBlank()) ? "global" : serverId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.colorHex = colorHex == null || colorHex.isBlank() ? "#29B06B" : colorHex;
            this.enabled = true;
        }

        public boolean matchesServer(String currentKey) {
            if (serverId == null || serverId.isBlank() || "global".equalsIgnoreCase(serverId)) {
                return true;
            }
            return currentKey != null && serverId.equalsIgnoreCase(currentKey);
        }

        public int argbColor() {
            try {
                String clean = (colorHex == null ? "29B06B" : colorHex).replace("#", "").trim();
                if (clean.length() == 6) {
                    return 0xFF000000 | Integer.parseInt(clean, 16);
                }
            } catch (NumberFormatException ignored) {
            }
            return 0xFF29B06B;
        }
    }

    public static KriticConfig load() {
        if (Files.exists(CONFIG_PATH)) {
            try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
                KriticConfig loaded = GSON.fromJson(reader, KriticConfig.class);
                if (loaded != null) {
                    if (loaded.modules == null) loaded.modules = new LinkedHashMap<>();
                    if (loaded.waypoints == null) loaded.waypoints = new ArrayList<>();
                    if (loaded.hudLayout == null) loaded.hudLayout = new LinkedHashMap<>();
                    if (loaded.guiOpacity < 0.2f || loaded.guiOpacity > 0.96f || Float.isNaN(loaded.guiOpacity)) {
                        loaded.guiOpacity = 0.78f;
                    }
                    if (loaded.guiScale < 0.7f || loaded.guiScale > 1.35f || Float.isNaN(loaded.guiScale)) {
                        loaded.guiScale = 1.0f;
                    }
                    if (loaded.titleScale < 0.7f || loaded.titleScale > 1.35f || Float.isNaN(loaded.titleScale)) {
                        loaded.titleScale = 1.0f;
                    }
                    if (loaded.themeColorHex == null || loaded.themeColorHex.isBlank()) {
                        loaded.themeColorHex = "#3B82F6";
                    }
                    if (loaded.boxStyle == null || (!loaded.boxStyle.equals("rounded")
                            && !loaded.boxStyle.equals("rounded-square")
                            && !loaded.boxStyle.equals("square"))) {
                        loaded.boxStyle = "rounded";
                    }
                    if (loaded.activeProfile == null || loaded.activeProfile.isBlank()) {
                        loaded.activeProfile = "Default";
                    }
                    if (loaded.chatServerUrl == null || loaded.chatServerUrl.isBlank()) {
                        loaded.chatServerUrl = PRE_CHAT_URL;
                    }
                    if (Float.isNaN(loaded.shortsX) || loaded.shortsX < 0f || loaded.shortsX > 0.95f) {
                        loaded.shortsX = 0.02f;
                    }
                    if (Float.isNaN(loaded.shortsY) || loaded.shortsY < 0f || loaded.shortsY > 0.95f) {
                        loaded.shortsY = 0.14f;
                    }
                    if (loaded.shortsW < 120 || loaded.shortsW > 1280) {
                        loaded.shortsW = 200;
                    }
                    if (loaded.shortsH < 180 || loaded.shortsH > 1280) {
                        loaded.shortsH = 356;
                    }
                    for (Waypoint wp : loaded.waypoints) {
                        if (wp != null && (wp.serverId == null || wp.serverId.isBlank())) {
                            wp.serverId = "global";
                        }
                    }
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
