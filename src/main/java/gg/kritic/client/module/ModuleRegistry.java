package gg.kritic.client.module;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.module.KriticModule.Category;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ModuleRegistry {
    private final Map<String, KriticModule> modules = new LinkedHashMap<>();

    public ModuleRegistry() {
        // --- Rendering (9) ---
        register(new KriticModule("sodium-pipeline", "Modern Chunk Renderer", Category.RENDERING,
                "Multi-threaded chunk meshing and zero-allocation vertex buffers (pairs with Sodium).", true, false, false));
        register(new KriticModule("entity-culling", "Async Entity Culling", Category.RENDERING,
                "Skips occluded players, chests, and armor stands off-screen (pairs with EntityCulling).", true, false, false));
        register(new KriticModule("immediate-batch", "Immediate Draw Batching", Category.RENDERING,
                "Batches GUI quads, text, and particles to lower draw overhead (pairs with ImmediatelyFast).", true, false, false));
        register(new KriticModule("iris-shaders", "Shader Pipeline Support", Category.RENDERING,
                "Compatibility profile for Complementary, BSL, and Photon shaderpacks (pairs with Iris).", false, false, false));
        register(new KriticModule("fullbright", "Fullbright", Category.RENDERING,
                "Raises cave and night gamma uniformly for crisp visibility.", true, false, true)
                .addInt("gamma", "Gamma Boost", 12, 2, 16));
        register(new KriticModule("time-changer", "Time Changer", Category.RENDERING,
                "Lock client sky brightness preset for duel clarity or recording.", false, true, true)
                .addInt("hour", "Sky Hour (0-23)", 12, 0, 23));
        register(new KriticModule("motion-blur", "Motion Blur", Category.RENDERING,
                "Configurable velocity blur strength preference for capture profiles.", false, false, true)
                .addInt("strength", "Blur Strength %", 25, 5, 80));
        register(new KriticModule("block-outline", "Block Outline", Category.RENDERING,
                "Custom highlight color and border thickness for targeted blocks.", false, false, true)
                .addInt("thickness", "Border Thickness", 2, 1, 5)
                .addString("color", "Hex Color", "#4ADE80"));
        register(new KriticModule("item-physics", "Item Physics", Category.RENDERING,
                "Configure ground-rest rotation preference for dropped items.", false, false, true)
                .addInt("spinSpeed", "Rotation Speed", 1, 0, 5));

        // --- Memory (3) ---
        register(new KriticModule("ferrite-core", "Blockstate Memory Dedupe", Category.MEMORY,
                "Compresses duplicate blockstate tables to halve heap usage (pairs with FerriteCore).", true, false, false));
        register(new KriticModule("lithium-logic", "Tick & Physics Optimizer", Category.MEMORY,
                "Streamlines collision sweeps and AI queues cleanly (pairs with Lithium).", true, false, false));
        register(new KriticModule("gc-tuner", "Low-Pause GC Profile", Category.MEMORY,
                "Generational ZGC startup flags tuned to remove frame hitches.", true, false, false));

        // --- Combat (8) ---
        register(new KriticModule("hit-color", "Custom Hit Flash", Category.COMBAT,
                "Adjust damage flash tint and opacity for crisp PvP target tracking.", true, false, true)
                .addInt("opacity", "Flash Opacity %", 45, 10, 100)
                .addString("color", "Flash Hex", "#4ADE80"));
        register(new KriticModule("low-fire", "Low Fire & Clear Shield", Category.COMBAT,
                "Lowers first-person fire and raised shield overlays for clear sightlines.", true, false, true)
                .addInt("fireOffset", "Fire Lower %", 35, 0, 60));
        register(new KriticModule("toggle-sprint", "Toggle Sprint & Sneak", Category.COMBAT,
                "Persistent sprint movement without holding your sprint bind.", true, false, true)
                .addBool("showStatus", "Show Status Text", true));
        register(new KriticModule("freelook", "Freelook", Category.COMBAT,
                "Unlock 360° camera look around your player while moving forward (hold V).", true, true, true)
                .addBool("invertPitch", "Invert Pitch", false));
        register(new KriticModule("combo-counter", "Combo & Reach Display", Category.COMBAT,
                "Tracks consecutive melee hits and last recorded hit distance.", false, false, true)
                .addInt("resetSec", "Reset Delay (s)", 3, 1, 8));
        register(new KriticModule("tnt-timer", "TNT Fuse Timer", Category.COMBAT,
                "Projects precise countdown badges over primed TNT blocks.", true, true, true)
                .addBool("decimals", "Show Decimals", true));
        register(new KriticModule("particle-multiplier", "Particle Multiplier", Category.COMBAT,
                "Scale combat hit particles or cut explosion clutter.", false, false, true)
                .addInt("scale", "Multiplier %", 125, 0, 300));
        register(new KriticModule("nametag-tweaks", "Clear Nametags", Category.COMBAT,
                "Compact nameplate background and optional self-tag visibility.", true, false, true)
                .addInt("bgOpacity", "Background %", 35, 0, 100));

        // --- HUD (10) ---
        register(new KriticModule("hud-suite", "Minimal HUD Telemetry", Category.HUD,
                "Crisp FPS counter, ping readout, CPS, keystrokes, and coordinates.", true, false, true)
                .addBool("showFps", "Show FPS", true)
                .addBool("showPing", "Show Ping", true)
                .addBool("showCps", "Show CPS", true)
                .addBool("showKeystrokes", "Show Keystrokes", true)
                .addBool("showCoords", "Show Coords", true));
        register(new KriticModule("smooth-zoom", "Precision Zoom", Category.HUD,
                "Smooth camera zoom with reduced sensitivity (hold C).", true, false, true)
                .addInt("zoomFov", "Target FOV", 24, 10, 50));
        register(new KriticModule("waypoints", "Waypoints", Category.HUD,
                "Global 3D-projected waypoint pins visible from anywhere (even 10k+ blocks).", true, true, true)
                .addBool("showOffscreen", "Clamp Off-Screen", true)
                .addBool("useKm", "Format >1km as km", false)
                .addBool("showPin", "Show Diamond Pin", true));
        register(new KriticModule("armor-status", "Armor Status", Category.HUD,
                "Renders real equipped armor icons with live durability bars.", true, false, true)
                .addBool("showBar", "Durability Bar", true)
                .addBool("showPercent", "Show % Instead", false)
                .addInt("gap", "Slot Gap (px)", 4, 0, 12));
        register(new KriticModule("potion-effects", "Potion Effects", Category.HUD,
                "Compact active status effects panel with countdown timers.", true, false, true)
                .addBool("compact", "Compact Layout", false));
        register(new KriticModule("direction-hud", "Direction Compass", Category.HUD,
                "Top-center cardinal compass bar with live yaw ticks and waypoints.", false, false, true)
                .addBool("showDegrees", "Show Degrees", true));
        register(new KriticModule("crosshair-editor", "Crosshair Editor", Category.HUD,
                "Custom pixel-aligned crosshair gap, length, dot, and color.", true, false, true)
                .addInt("gap", "Gap", 2, 0, 8)
                .addInt("length", "Arm Length", 4, 2, 12)
                .addBool("centerDot", "Center Dot", false)
                .addString("color", "Hex Color", "#FFFFFF"));
        register(new KriticModule("scoreboard-editor", "Scoreboard Cleaner", Category.HUD,
                "Removes cluttered red sidebar numbers and adjusts opacity.", true, false, true)
                .addBool("hideNumbers", "Hide Red Numbers", true)
                .addInt("bgOpacity", "Background %", 45, 0, 100));
        register(new KriticModule("auto-gg", "Auto GG & Text Hotkeys", Category.HUD,
                "Auto-sends end-of-match greeting and supports quick macros.", false, false, true)
                .addString("message", "Message", "gg"));
        register(new KriticModule("chat-utilities", "Chat Utilities", Category.HUD,
                "Timestamps, stacked duplicates, and clean chat background.", true, false, true)
                .addBool("timestamps", "Show Timestamps", true)
                .addBool("compactBg", "Compact Background", true));
        register(new KriticModule("clock-hud", "Clock & Session Timer", Category.HUD,
                "Displays live local time and current play session duration.", true, true, true)
                .addBool("use24Hour", "24-Hour Format", false)
                .addBool("showSession", "Show Session Timer", true));

        // --- Additional Built-in Modules (12 new -> 43 total) ---
        register(new KriticModule("ram-hud", "Memory / RAM Display", Category.MEMORY,
                "Shows live Java heap usage (MB & percentage) on screen.", false, true, true)
                .addBool("showPercent", "Show Percentage", true));
        register(new KriticModule("biome-hud", "Biome Display", Category.HUD,
                "Displays the exact biome name you are currently standing in.", false, true, true));
        register(new KriticModule("server-ip-hud", "Server IP Display", Category.HUD,
                "Shows the current multiplayer server address or Singleplayer.", false, true, true));
        register(new KriticModule("day-counter", "Day Counter", Category.HUD,
                "Tracks the current in-game Minecraft world day number.", false, true, true));
        register(new KriticModule("totem-counter", "Totem Counter", Category.COMBAT,
                "Counts Totems of Undying in your inventory and offhand.", false, true, true));
        register(new KriticModule("pearl-counter", "Pearl Counter", Category.COMBAT,
                "Counts Ender Pearls currently available in your inventory.", false, true, true));
        register(new KriticModule("speed-hud", "Speed Display", Category.HUD,
                "Measures live movement speed in blocks per second (b/s).", false, true, true));
        register(new KriticModule("entity-counter", "Entity Counter", Category.RENDERING,
                "Shows how many entities are currently loaded near you.", false, true, true));
        register(new KriticModule("frame-time-hud", "Frame Time (ms)", Category.MEMORY,
                "Displays live frame render time in milliseconds for smoothness checks.", false, true, true));
        register(new KriticModule("saturation-hud", "Saturation & Food", Category.HUD,
                "Shows exact hunger points and hidden saturation level.", false, true, true));
        register(new KriticModule("light-level-hud", "Light Level HUD", Category.RENDERING,
                "Displays block light level (0-15) with low-light mob spawn warning.", false, true, true));
        register(new KriticModule("target-hud", "Target Info", Category.COMBAT,
                "Shows the name and health of the mob or player under your crosshair.", false, true, true));
    }

    private void register(KriticModule mod) {
        modules.put(mod.id, mod);
    }

    public List<KriticModule> all() {
        return Collections.unmodifiableList(new ArrayList<>(modules.values()));
    }

    public KriticModule get(String id) {
        return modules.get(id);
    }

    public boolean isEnabled(String id) {
        KriticModule mod = modules.get(id);
        return mod != null && mod.enabled;
    }

    public List<KriticModule> filter(Category category, String query, boolean favoritesOnly) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<KriticModule> out = new ArrayList<>();
        for (KriticModule mod : modules.values()) {
            if (category != null && mod.category != category) {
                continue;
            }
            if (favoritesOnly && !mod.favorite) {
                continue;
            }
            if (!q.isEmpty()) {
                boolean matchName = mod.name.toLowerCase(Locale.ROOT).contains(q);
                boolean matchDesc = mod.description.toLowerCase(Locale.ROOT).contains(q);
                boolean matchCat = mod.category.label.toLowerCase(Locale.ROOT).contains(q);
                if (!matchName && !matchDesc && !matchCat) {
                    continue;
                }
            }
            out.add(mod);
        }
        return out;
    }

    public void loadFromConfig(KriticConfig config) {
        for (KriticModule mod : modules.values()) {
            KriticConfig.ModuleState state = config.modules.get(mod.id);
            if (state != null) {
                mod.enabled = state.enabled;
                mod.favorite = state.favorite;
                if (state.settings != null) {
                    for (Map.Entry<String, Object> entry : state.settings.entrySet()) {
                        KriticModule.Setting setting = mod.settings.get(entry.getKey());
                        if (setting != null && entry.getValue() != null) {
                            setting.value = entry.getValue();
                        }
                    }
                }
            }
        }
    }

    public void saveToConfig(KriticConfig config) {
        for (KriticModule mod : modules.values()) {
            KriticConfig.ModuleState state = new KriticConfig.ModuleState();
            state.enabled = mod.enabled;
            state.favorite = mod.favorite;
            state.settings = new LinkedHashMap<>();
            for (KriticModule.Setting s : mod.settings.values()) {
                state.settings.put(s.key, s.value);
            }
            config.modules.put(mod.id, state);
        }
        config.save();
    }

    public void resetDefaults(KriticConfig config) {
        for (KriticModule mod : modules.values()) {
            mod.enabled = mod.defaultEnabled;
            mod.favorite = false;
            for (KriticModule.Setting s : mod.settings.values()) {
                s.value = s.defaultValue;
            }
        }
        saveToConfig(config);
    }
}
