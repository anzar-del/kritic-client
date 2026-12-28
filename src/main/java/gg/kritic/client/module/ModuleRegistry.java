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
        // --- Core HUD (Exact Match to Reference Layout) ---
        register(new KriticModule("hud-suite", "HUD Telemetry", Category.HUD,
                "Clean slate pills for FPS, CPS, XYZ coordinates, Facing direction, Biome, and Keystrokes.", true, false, true)
                .addBool("showFps", "FPS Counter", true)
                .addBool("showCps", "CPS Tracker", true)
                .addBool("showCoords", "XYZ Coordinates", true)
                .addBool("showFacing", "Facing Angle", true)
                .addBool("showBiome", "Biome Label", true)
                .addBool("showKeystrokes", "Keystrokes", true)
                .addBool("showHeldItem", "Held Item Pill", true)
                .addBool("showPing", "Ping Display", false));

        register(new KriticModule("minimap", "Minimap", Category.HUD,
                "Live high-detail terrain minimap (Square or Circle) with entity dots, waypoint pins, and coordinates.", true, true, true)
                .addBool("circleShape", "Circle Shape", false)
                .addBool("showCoords", "Show X, Y, Z", true)
                .addBool("showNorth", "Show N/E/S/W", true)
                .addBool("showEntities", "Entity Dots", true)
                .addBool("showWaypoints", "Waypoint Pins", true)
                .addInt("mapSize", "Map Size (px)", 92, 68, 132)
                .addInt("zoom", "Map Zoom (blocks/px)", 2, 1, 4));

        register(new KriticModule("direction-hud", "Direction Bar", Category.HUD,
                "Compact cardinal compass bar (NE · E · SE · S · SW) with live yaw tracking.", true, false, true)
                .addBool("showDegrees", "Show Degrees", false));

        register(new KriticModule("armor-status", "Armor Status", Category.HUD,
                "Shows equipped armor pieces and held tool durability with numbers or percentage.", true, false, true)
                .addBool("showPercent", "Show % Instead", false)
                .addBool("showHeld", "Include Held Tool", true)
                .addBool("numbersLeft", "Numbers On Left", false)
                .addBool("showBg", "Show Background", true)
                .addBool("showBar", "Durability Bar", false)
                .addInt("gap", "Slot Gap (px)", 2, 0, 10));

        register(new KriticModule("potion-effects", "Effect Timer", Category.HUD,
                "Clean potion icons with countdown timers and live shrinking duration bars.", true, true, true)
                .addBool("showNames", "Show Effect Names", false)
                .addBool("showBar", "Show Duration Bar", true)
                .addBool("compact", "Compact Layout", false));

        register(new KriticModule("smooth-zoom", "Zoom", Category.HUD,
                "Silky smooth spyglass camera zoom while holding C.", true, false, true)
                .addInt("zoomFov", "Target FOV", 24, 10, 50));

        register(new KriticModule("waypoints", "Waypoints", Category.HUD,
                "Per-server 3D-projected waypoint pins visible from any distance.", true, true, true)
                .addBool("showOffscreen", "Clamp Off-Screen", true)
                .addBool("useKm", "Format >1km as km", false)
                .addBool("showPin", "Diamond Marker", true));

        // --- Rendering ---
        register(new KriticModule("motion-blur", "Motion Blur", Category.RENDERING,
                "Smooth feathered velocity & radial motion blur lens (Sodium/Iris safe).", false, true, true)
                .addInt("strength", "Blur Strength %", 45, 10, 90)
                .addInt("directionBoost", "Trail Boost %", 55, 0, 100)
                .addBool("speedBlur", "Sprint Radial Blur", true)
                .addBool("zoomStyle", "Center Radial Mode", true));

        register(new KriticModule("fullbright", "Fullbright", Category.RENDERING,
                "Raises cave and night gamma uniformly for crisp visibility.", true, false, true)
                .addInt("gamma", "Gamma Boost", 12, 2, 16));

        register(new KriticModule("sodium-pipeline", "Chunk Engine", Category.RENDERING,
                "Multi-threaded chunk meshing and zero-allocation buffers (pairs with Sodium).", true, false, false));

        register(new KriticModule("entity-culling", "Entity Culling", Category.RENDERING,
                "Skips occluded players, chests, and armor stands off-screen.", true, false, false));

        register(new KriticModule("immediate-batch", "Draw Batching", Category.RENDERING,
                "Batches GUI quads, text, and particles to reduce draw calls.", true, false, false));

        register(new KriticModule("iris-shaders", "Shader Support", Category.RENDERING,
                "Compatibility profile for Complementary, BSL, and Photon shaderpacks.", false, false, false));

        register(new KriticModule("time-changer", "Time Changer", Category.RENDERING,
                "Lock client sky brightness preset for duel clarity or clips.", false, false, true)
                .addInt("hour", "Sky Hour (0-23)", 12, 0, 23));

        register(new KriticModule("block-outline", "Block Outline", Category.RENDERING,
                "Razor-sharp 3D glowing neon wireframe outline for targeted blocks.", true, true, true)
                .addInt("thickness", "Border Width", 2, 1, 5)
                .addString("color", "Hex Color", "#6EE7B7"));

        register(new KriticModule("item-physics", "Item Physics", Category.RENDERING,
                "Ground-rest rotation speed preference for dropped items.", false, false, true)
                .addInt("spinSpeed", "Rotation Speed", 1, 0, 5));

        register(new KriticModule("entity-counter", "Entity Count", Category.RENDERING,
                "Displays count of loaded entities near your player.", false, false, true));

        register(new KriticModule("light-level-hud", "Light Level", Category.RENDERING,
                "Shows current block light level (0-15) with spawn warning.", false, false, true));

        // --- Combat & Movement ---
        register(new KriticModule("toggle-sprint", "Toggle Sprint", Category.COMBAT,
                "Auto-sprint smoothly without holding your sprint key.", true, false, true)
                .addBool("showStatus", "Show Status Tag", false));

        register(new KriticModule("freelook", "Freelook 360", Category.COMBAT,
                "Unlock 360° camera look while moving forward (hold V).", true, true, true)
                .addBool("invertPitch", "Invert Pitch", false));

        register(new KriticModule("hit-color", "Hit Flash", Category.COMBAT,
                "Customize damage flash tint and opacity for PvP clarity.", true, false, true)
                .addInt("opacity", "Flash Opacity %", 45, 10, 100)
                .addString("color", "Flash Hex", "#3B82F6"));

        register(new KriticModule("low-fire", "Low Fire", Category.COMBAT,
                "Lowers first-person fire and raised shield overlays.", true, false, true)
                .addInt("fireOffset", "Fire Lower %", 35, 0, 60));

        register(new KriticModule("combo-counter", "Combo & Reach", Category.COMBAT,
                "Tracks consecutive melee hits and last hit reach distance.", false, false, true)
                .addInt("resetSec", "Reset Delay (s)", 3, 1, 8));

        register(new KriticModule("tnt-timer", "TNT Fuse", Category.COMBAT,
                "Projects precise countdown badges over primed TNT.", true, true, true)
                .addBool("decimals", "Show Decimals", true));

        register(new KriticModule("particle-multiplier", "Particles", Category.COMBAT,
                "Scale combat hit particles or cut explosion clutter.", false, false, true)
                .addInt("scale", "Multiplier %", 125, 0, 300));

        register(new KriticModule("nametag-tweaks", "Nametags", Category.COMBAT,
                "Compact nameplate background and clarity tuning.", true, false, true)
                .addInt("bgOpacity", "Background %", 35, 0, 100));

        register(new KriticModule("totem-counter", "Totem Tracker", Category.COMBAT,
                "Floating Totem of Undying icon with bold overlaid count.", false, true, true)
                .addBool("showBg", "Show Background", false));

        register(new KriticModule("pearl-counter", "Pearl Tracker", Category.COMBAT,
                "Floating Ender Pearl icon with bold overlaid count.", false, false, true)
                .addBool("showBg", "Show Background", false));

        register(new KriticModule("target-hud", "Target Display", Category.COMBAT,
                "Shows name and health of the entity under your crosshair.", false, true, true));

        // --- Memory & Performance ---
        register(new KriticModule("ferrite-core", "Memory Dedupe", Category.MEMORY,
                "Compresses duplicate blockstate tables (pairs with FerriteCore).", true, false, false));

        register(new KriticModule("lithium-logic", "Physics Engine", Category.MEMORY,
                "Streamlines collision sweeps and AI queues (pairs with Lithium).", true, false, false));

        register(new KriticModule("gc-tuner", "GC Optimizer", Category.MEMORY,
                "Low-pause garbage collector profile for stutter-free frames.", true, false, false));

        register(new KriticModule("ram-hud", "RAM Monitor", Category.MEMORY,
                "Displays live Java heap memory usage on screen.", false, false, true)
                .addBool("showPercent", "Show Percentage", true));

        register(new KriticModule("frame-time-hud", "Frame Time", Category.MEMORY,
                "Live frame render time in milliseconds for smoothness checks.", false, false, true));

        // --- Extra HUD & Utility ---
        register(new KriticModule("crosshair-editor", "Crosshair", Category.HUD,
                "Custom pixel-aligned crosshair gap, arm length, dot, and color.", true, false, true)
                .addInt("gap", "Gap", 2, 0, 8)
                .addInt("length", "Arm Length", 4, 2, 12)
                .addBool("centerDot", "Center Dot", false)
                .addString("color", "Hex Color", "#FFFFFF"));

        register(new KriticModule("scoreboard-editor", "Scoreboard", Category.HUD,
                "Clean sidebar panel with optional hidden red numbers.", true, false, true)
                .addBool("hideNumbers", "Hide Numbers", true)
                .addInt("bgOpacity", "Background %", 45, 0, 100));

        register(new KriticModule("auto-gg", "Auto GG", Category.HUD,
                "Auto-sends end-of-match greeting and quick chat macros.", false, false, true)
                .addString("message", "Message", "gg"));

        register(new KriticModule("chat-utilities", "Chat Tweaks", Category.HUD,
                "Timestamps, stacked duplicates, and clean chat background.", true, false, true)
                .addBool("timestamps", "Timestamps", true)
                .addBool("compactBg", "Compact Bg", true));

        register(new KriticModule("clock-hud", "Clock & Timer", Category.HUD,
                "Live local clock and current play session duration.", false, false, true)
                .addBool("use24Hour", "24-Hour Format", false)
                .addBool("showSession", "Session Timer", true));

        register(new KriticModule("biome-hud", "Biome Badge", Category.HUD,
                "Standalone biome readout pill (when separated from HUD Telemetry).", false, false, true));

        register(new KriticModule("server-ip-hud", "Server Address", Category.HUD,
                "Shows current multiplayer server IP or Singleplayer.", false, false, true));

        register(new KriticModule("day-counter", "Day Counter", Category.HUD,
                "Tracks the current in-game world day number.", false, false, true));

        register(new KriticModule("speed-hud", "Speed Meter", Category.HUD,
                "Measures live movement speed in blocks per second.", false, false, true));

        register(new KriticModule("saturation-hud", "Food & Sat", Category.HUD,
                "Shows exact hunger points and hidden saturation level.", false, false, true));

        // --- New PvP, Utility, Social & Performance Pack ---
        register(new KriticModule("player-radar", "Nearby Players", Category.COMBAT,
                "Live radar pill showing nearby players, distance, and direction arrow.", false, true, true)
                .addInt("range", "Scan Range (m)", 96, 32, 160));

        register(new KriticModule("gapple-counter", "Gapple Count", Category.COMBAT,
                "Floating Golden Apple icon with bold count (plus optional God Apple).", false, true, true)
                .addBool("showEnchanted", "Show God Apples", true)
                .addBool("showBg", "Show Background", false));

        register(new KriticModule("death-waypoint", "Death Point", Category.HUD,
                "Automatically drops a per-server waypoint at your last death coordinates.", true, true, true)
                .addString("color", "Pin Color", "#EF4444"));

        register(new KriticModule("enchant-preview", "Enchant Peek", Category.HUD,
                "Shows free bonus enchantment odds beside the Enchanting Table GUI.", true, true, true));

        register(new KriticModule("kritic-chat", "Kritic Chat", Category.HUD,
                "Global cross-region chat with friends, DMs, public channels, and group chats.", true, true, true));

        register(new KriticModule("doomscroller", "Shorts Feed", Category.HUD,
                "Lightweight zero-lag YouTube Shorts scroller (DrDonut inspired).", true, true, true));

        register(new KriticModule("fps-limiter", "Smart FPS Saver", Category.MEMORY,
                "Caps background FPS when Minecraft is unfocused to stop GPU lag & heat.", true, true, true)
                .addInt("unfocusedFps", "Unfocused Cap", 30, 10, 60));

        register(new KriticModule("fast-math-hud", "Turbo Optimizer", Category.MEMORY,
                "Adapts minimap & blur refresh rate dynamically during FPS dips for smoother play.", true, true, true)
                .addBool("smartMapTick", "Adaptive Map Tick", true));

        register(new KriticModule("particle-culler", "No Lag FX", Category.MEMORY,
                "Simplifies outline shadow passes and HUD fx overhead for max FPS.", false, true, true));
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
        return filterByTag(category, query, favoritesOnly, false);
    }

    public List<KriticModule> filterByTag(Category category, String query, boolean favoritesOnly, boolean newOnly) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<KriticModule> out = new ArrayList<>();
        for (KriticModule mod : modules.values()) {
            if (category != null && mod.category != category) {
                continue;
            }
            if (favoritesOnly && !mod.favorite) {
                continue;
            }
            if (newOnly && !mod.isNew) {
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

    public void applyProfile(String profileName, KriticConfig config) {
        config.activeProfile = profileName;
        if ("PvP".equalsIgnoreCase(profileName)) {
            for (KriticModule mod : modules.values()) {
                if (mod.id.equals("hud-suite") || mod.id.equals("armor-status")
                        || mod.id.equals("potion-effects") || mod.id.equals("toggle-sprint")
                        || mod.id.equals("combo-counter") || mod.id.equals("low-fire")
                        || mod.id.equals("hit-color") || mod.id.equals("crosshair-editor")
                        || mod.id.equals("fullbright") || mod.id.equals("smooth-zoom")
                        || mod.id.equals("tnt-timer") || mod.id.equals("sodium-pipeline")
                        || mod.id.equals("entity-culling") || mod.id.equals("direction-hud")
                        || mod.id.equals("minimap") || mod.id.equals("waypoints")) {
                    mod.enabled = true;
                }
            }
        } else if ("Minimal".equalsIgnoreCase(profileName)) {
            for (KriticModule mod : modules.values()) {
                mod.enabled = mod.id.equals("hud-suite") || mod.id.equals("fullbright")
                        || mod.id.equals("smooth-zoom") || mod.id.equals("toggle-sprint")
                        || mod.id.equals("sodium-pipeline") || mod.id.equals("entity-culling");
            }
        } else if ("Survival".equalsIgnoreCase(profileName)) {
            for (KriticModule mod : modules.values()) {
                if (mod.id.equals("hud-suite") || mod.id.equals("minimap")
                        || mod.id.equals("direction-hud") || mod.id.equals("armor-status")
                        || mod.id.equals("potion-effects") || mod.id.equals("waypoints")
                        || mod.id.equals("day-counter") || mod.id.equals("light-level-hud")
                        || mod.id.equals("fullbright") || mod.id.equals("smooth-zoom")) {
                    mod.enabled = true;
                }
            }
        }
        saveToConfig(config);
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
        config.activeProfile = "Default";
        saveToConfig(config);
    }
}
