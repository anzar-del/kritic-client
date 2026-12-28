package gg.kritic.client.hud;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.ModuleRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class KriticHudOverlay implements HudElement {
    // Exact slate-blue translucent pill palette matching reference HUD
    private static final int PILL_BG = 0xBC45505E;
    private static final int PILL_BORDER = 0x26FFFFFF;
    private static final int KEY_BG = 0xBC3C4654;
    private static final int TEXT_COLOR = 0xFFFFFFFF;
    private static final int MUTED_COLOR = 0xFFE2E8F0;
    private static final int WARN_COLOR = 0xFFFACC15;
    private static final int DANGER_COLOR = 0xFFF87171;
    private static final int TEAL_COLOR = 0xFF5EEAD4;
    private static final int GOOD_COLOR = 0xFF4ADE80;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    public static final String ID_FPS = "fps";
    public static final String ID_PING = "ping";
    public static final String ID_CPS = "cps";
    public static final String ID_COORDS = "coords";
    public static final String ID_FACING = "facing";
    public static final String ID_BIOME = "biome";
    public static final String ID_COMPASS = "compass";
    public static final String ID_MINIMAP = "minimap";
    public static final String ID_POTIONS = "potions";
    public static final String ID_HELD_ITEM = "held-item";
    public static final String ID_KEYSTROKES = "keystrokes";
    public static final String ID_ARMOR = "armor";
    public static final String ID_SPRINT = "sprint";
    public static final String ID_COMBO = "combo";
    public static final String ID_CLOCK = "clock";
    public static final String ID_RAM = "ram";
    public static final String ID_SERVER_IP = "server-ip";
    public static final String ID_DAY = "day";
    public static final String ID_TOTEMS = "totems";
    public static final String ID_PEARLS = "pearls";
    public static final String ID_SPEED = "speed";
    public static final String ID_ENTITIES = "entities";
    public static final String ID_FRAMETIME = "frametime";
    public static final String ID_SATURATION = "saturation";
    public static final String ID_LIGHT = "light";
    public static final String ID_TARGET = "target";

    private static final DateTimeFormatter CLOCK_12H = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);
    private static final DateTimeFormatter CLOCK_24H = DateTimeFormatter.ofPattern("HH:mm", Locale.US);
    private final long sessionStartMs = System.currentTimeMillis();

    // Motion blur velocity state
    private boolean hasPrevCam = false;
    private float prevCamYaw = 0f;
    private float prevCamPitch = 0f;
    private float smoothVelYaw = 0f;
    private float smoothVelPitch = 0f;

    // Frame time smoothing state
    private long lastFrameNanos = System.nanoTime();
    private double smoothedFrameMs = 4.2;

    // Live minimap cache (34x34 surface grid refreshed every ~180ms for zero FPS drop)
    private static final int MAP_GRID = 34;
    private final int[] mapColors = new int[MAP_GRID * MAP_GRID];
    private long lastMapUpdateMs = 0L;
    private int lastMapCenterX = Integer.MIN_VALUE;
    private int lastMapCenterZ = Integer.MIN_VALUE;
    private final BlockPos.MutableBlockPos mapProbePos = new BlockPos.MutableBlockPos();

    public static class HudBox {
        public final String id;
        public final String label;
        public final int x;
        public final int y;
        public final int width;
        public final int height;
        public final float baseW;
        public final float baseH;
        public final float scale;

        public HudBox(String id, String label, int x, int y, float baseW, float baseH, float scale) {
            this.id = id;
            this.label = label;
            this.x = x;
            this.y = y;
            this.baseW = baseW;
            this.baseH = baseH;
            this.scale = scale;
            this.width = Math.max(12, Math.round(baseW * scale));
            this.height = Math.max(12, Math.round(baseH * scale));
        }
    }

    private final KriticConfig config;
    private final ModuleRegistry registry;

    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private boolean prevAttackDown = false;
    private boolean prevUseDown = false;

    private int comboCount = 0;
    private double lastReachBlocks = 0.0;
    private long lastHitMs = 0L;

    private final Map<String, HudBox> lastBoxes = new LinkedHashMap<>();

    public KriticHudOverlay(KriticConfig config, ModuleRegistry registry) {
        this.config = config;
        this.registry = registry;
    }

    public List<HudBox> getEditableBoxes() {
        return new ArrayList<>(lastBoxes.values());
    }

    public HudBox getBox(String id) {
        return lastBoxes.get(id);
    }

    public void tickClicks(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean attackDown = mc.options.keyAttack.isDown();
        boolean useDown = mc.options.keyUse.isDown();

        if (attackDown && !prevAttackDown) {
            leftClicks.addLast(now);
            if (mc.crosshairPickEntity != null && mc.player != null) {
                comboCount++;
                lastHitMs = now;
                lastReachBlocks = mc.player.getEyePosition(1.0f).distanceTo(mc.crosshairPickEntity.getBoundingBox().getCenter());
            }
        }
        if (useDown && !prevUseDown) {
            rightClicks.addLast(now);
        }

        prevAttackDown = attackDown;
        prevUseDown = useDown;

        long cutoff = now - 1000L;
        while (!leftClicks.isEmpty() && leftClicks.peekFirst() < cutoff) {
            leftClicks.removeFirst();
        }
        while (!rightClicks.isEmpty() && rightClicks.peekFirst() < cutoff) {
            rightClicks.removeFirst();
        }

        KriticModule comboMod = registry.get("combo-counter");
        int resetSec = comboMod != null ? comboMod.getInt("resetSec", 3) : 3;
        if (comboCount > 0 && now - lastHitMs > resetSec * 1000L) {
            comboCount = 0;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        long nowNanos = System.nanoTime();
        double dtMs = (nowNanos - lastFrameNanos) / 1_000_000.0;
        lastFrameNanos = nowNanos;
        if (dtMs > 0.1 && dtMs < 250.0) {
            smoothedFrameMs = smoothedFrameMs * 0.88 + dtMs * 0.12;
        }

        if (!config.hudEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            hasPrevCam = false;
            return;
        }
        if (mc.gui.screen() instanceof gg.kritic.client.gui.KriticHudEditorScreen) {
            return;
        }

        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);

        Vec3 camPos = mc.player.getEyePosition(tickDelta);
        float camYaw = mc.player.getViewYRot(tickDelta);
        float camPitch = mc.player.getViewXRot(tickDelta);
        double fov = mc.options.fov().get();

        // 0) Enhanced velocity-reactive Motion Blur overlay (Sodium & Iris safe)
        if (registry.isEnabled("motion-blur") && mc.gui.screen() == null) {
            renderMotionBlur(graphics, mc, screenWidth, screenHeight, camYaw, camPitch);
        } else {
            smoothVelYaw *= 0.65f;
            smoothVelPitch *= 0.65f;
            prevCamYaw = camYaw;
            prevCamPitch = camPitch;
            hasPrevCam = true;
        }

        // 1) Per-server 3D Waypoints (unlimited distance)
        if (config.showWorldWaypoints && registry.isEnabled("waypoints") && !config.waypoints.isEmpty()) {
            renderWorldWaypoints(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 2) TNT Fuse Timers
        if (registry.isEnabled("tnt-timer")) {
            renderTntTimers(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 3) Draggable / resizable HUD modules
        renderAllModules(graphics, mc, screenWidth, screenHeight, camYaw, false);

        // 4) Custom Crosshair Editor overlay
        if (registry.isEnabled("crosshair-editor")) {
            renderCustomCrosshair(graphics, screenWidth / 2, screenHeight / 2);
        }
    }

    /**
     * Significantly boosted velocity-reactive motion blur streaks & trailing camera veil.
     * Lower threshold (0.05f) and smooth exponential decay (0.80f) so default strength is
     * clearly visible on everyday turns without requiring custom GLSL post-shaders.
     */
    private void renderMotionBlur(
            GuiGraphicsExtractor g,
            Minecraft mc,
            int screenW,
            int screenH,
            float camYaw,
            float camPitch
    ) {
        if (!hasPrevCam) {
            prevCamYaw = camYaw;
            prevCamPitch = camPitch;
            hasPrevCam = true;
            return;
        }

        float dYaw = wrapDegrees(camYaw - prevCamYaw);
        float dPitch = camPitch - prevCamPitch;
        prevCamYaw = camYaw;
        prevCamPitch = camPitch;

        KriticModule mb = registry.get("motion-blur");
        float strengthPct = mb != null ? Math.max(10f, Math.min(90f, mb.getInt("strength", 40))) : 40f;
        float strength = strengthPct / 90f; // 0.11 .. 1.0

        // Responsive ramp-up with buttery trailing decay
        smoothVelYaw = smoothVelYaw * 0.78f + Math.max(-36f, Math.min(36f, dYaw)) * 0.42f;
        smoothVelPitch = smoothVelPitch * 0.78f + Math.max(-24f, Math.min(24f, dPitch)) * 0.42f;

        float turnMag = (float) Math.hypot(smoothVelYaw, smoothVelPitch);
        double moveSpeed = mc.player != null ? mc.player.getDeltaMovement().horizontalDistance() * 20.0 : 0.0;
        float speedFactor = (float) Math.max(0.0, Math.min(1.0, (moveSpeed - 4.0) / 5.0));

        if (turnMag < 0.05f && speedFactor < 0.05f) {
            return;
        }

        // Global atmospheric smear veil scaled strongly so even 30-40% is unmistakable
        float veilIntensity = Math.min(1f, (turnMag / 9f) * (0.55f + strength * 0.85f));
        int veilAlpha = Math.min(95, Math.round(veilIntensity * (22f + 56f * strength)));
        if (veilAlpha > 1) {
            g.fill(0, 0, screenW, screenH, (veilAlpha << 24) | 0x00CBD5E1);
        }

        // Multi-band feathered horizontal velocity streaks
        float absYaw = Math.abs(smoothVelYaw);
        if (absYaw > 0.08f) {
            float dirNorm = Math.min(1f, absYaw / 8.5f);
            int maxBandW = Math.max(28, Math.round(screenW * (0.20f + 0.24f * strength)));
            int bands = 10;
            boolean turningRight = smoothVelYaw > 0;
            for (int i = 0; i < bands; i++) {
                float t = 1f - (i / (float) bands);
                int alpha = Math.min(82, Math.round(dirNorm * (0.4f + 0.7f * strength) * t * 44f));
                if (alpha <= 1) continue;
                int bw = Math.round(maxBandW * t);
                int trail = (alpha << 24) | 0x00E2E8F0;
                int lead = ((alpha * 2 / 3) << 24) | 0x00FFFFFF;
                if (turningRight) {
                    g.fill(0, 0, bw, screenH, trail);
                    g.fill(screenW - Math.max(10, bw / 2), 0, screenW, screenH, lead);
                } else {
                    g.fill(screenW - bw, 0, screenW, screenH, trail);
                    g.fill(0, 0, Math.max(10, bw / 2), screenH, lead);
                }
            }
            // Subtle speedline streaks across screen during fast flicks
            if (absYaw > 1.8f) {
                int lineAlpha = Math.min(58, Math.round(dirNorm * strength * 42f));
                int lineColor = (lineAlpha << 24) | 0x00F8FAFC;
                int count = 6;
                for (int i = 0; i < count; i++) {
                    int ly = ((i * 2 + 1) * screenH) / (count * 2);
                    int lh = 2;
                    int lw = Math.round(screenW * (0.14f + 0.16f * strength) * (0.65f + (i % 2) * 0.35f));
                    if (turningRight) {
                        g.fill(0, ly, lw, ly + lh, lineColor);
                    } else {
                        g.fill(screenW - lw, ly, screenW, ly + lh, lineColor);
                    }
                }
            }
        }

        // Vertical pitch smear bands
        float absPitch = Math.abs(smoothVelPitch);
        if (absPitch > 0.08f) {
            float dirNorm = Math.min(1f, absPitch / 8f);
            int maxBandH = Math.max(20, Math.round(screenH * (0.16f + 0.18f * strength)));
            int bands = 6;
            boolean lookingDown = smoothVelPitch > 0;
            for (int i = 0; i < bands; i++) {
                float t = 1f - (i / (float) bands);
                int alpha = Math.min(68, Math.round(dirNorm * (0.4f + 0.65f * strength) * t * 38f));
                if (alpha <= 1) continue;
                int bh = Math.round(maxBandH * t);
                int col = (alpha << 24) | 0x00CBD5E1;
                if (lookingDown) {
                    g.fill(0, 0, screenW, bh, col);
                } else {
                    g.fill(0, screenH - bh, screenW, screenH, col);
                }
            }
        }

        // Sprint peripheral motion vignette
        if (speedFactor > 0.05f) {
            int vigAlpha = Math.min(48, Math.round(speedFactor * (0.35f + 0.65f * strength) * 34f));
            if (vigAlpha > 1) {
                int w = Math.max(18, screenW / 10);
                int h = Math.max(12, screenH / 12);
                int c = (vigAlpha << 24) | 0x00E2E8F0;
                g.fill(0, 0, w, screenH, c);
                g.fill(screenW - w, 0, screenW, screenH, c);
                g.fill(0, 0, screenW, h, c);
                g.fill(0, screenH - h, screenW, screenH, c);
            }
        }
    }

    public void renderForEditor(GuiGraphicsExtractor graphics, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        renderAllModules(graphics, mc, screenWidth, screenHeight, mc.player.getYRot(), true);
    }

    private void renderAllModules(
            GuiGraphicsExtractor graphics,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            float camYaw,
            boolean editorMode
    ) {
        Font font = mc.font;
        lastBoxes.clear();

        KriticModule hudMod = registry.get("hud-suite");
        boolean hudOn = hudMod != null && hudMod.enabled;
        BlockPos pos = mc.player.blockPosition();

        // === TOP-LEFT EXACT STACK ===
        // 1) FPS: 317
        if (hudOn && hudMod.getBool("showFps", true)) {
            int fpsVal = editorMode ? Math.max(240, mc.getFps()) : mc.getFps();
            drawLabelPill(graphics, font, ID_FPS, "FPS", 0.008f, 0.012f, "FPS: " + fpsVal, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 2) CPS: 0 | 0
        if (hudOn && hudMod.getBool("showCps", true)) {
            String txt = editorMode ? "CPS: 12 | 9" : ("CPS: " + leftClicks.size() + " | " + rightClicks.size());
            drawLabelPill(graphics, font, ID_CPS, "CPS", 0.008f, 0.068f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 3) XYZ: -1169 99 240
        if (hudOn && hudMod.getBool("showCoords", true)) {
            String coords = "XYZ: " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
            drawLabelPill(graphics, font, ID_COORDS, "XYZ", 0.008f, 0.124f, coords, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 4) Facing: SE 315°
        if (hudOn && hudMod.getBool("showFacing", true)) {
            float normYaw = ((camYaw % 360f) + 360f) % 360f;
            String facing = facingLabel(normYaw) + " " + Math.round(normYaw) + "°";
            drawLabelPill(graphics, font, ID_FACING, "Facing", 0.008f, 0.180f, "Facing: " + facing, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 5) Biome: Cherry Grove
        if (hudOn && hudMod.getBool("showBiome", true)) {
            String biomeName = readBiomeName(mc, pos);
            drawLabelPill(graphics, font, ID_BIOME, "Biome", 0.008f, 0.236f, "Biome: " + biomeName, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 6) Compact Direction Compass bar right underneath Biome (NE  E  SE  S  SW)
        if (registry.isEnabled("direction-hud")) {
            renderDirectionCompass(graphics, font, camYaw, screenWidth, screenHeight);
        }

        // === TOP-RIGHT EXACT CLUSTER ===
        // 7) Live Square Minimap (top-right corner with coords below)
        if (registry.isEnabled("minimap")) {
            renderMinimap(graphics, font, mc, pos, camYaw, screenWidth, screenHeight, editorMode);
        }

        // 8) Potion Effects card (directly left of minimap)
        if (registry.isEnabled("potion-effects")) {
            renderPotionEffects(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // 9) Held Item Count pill (directly below potions, beside minimap)
        if (hudOn && hudMod.getBool("showHeldItem", true)) {
            renderHeldItemPill(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // 10) Right-middle Keystrokes (W / A S D / LMB / RMB directly below minimap coords)
        if (hudOn && hudMod.getBool("showKeystrokes", true)) {
            renderKeystrokes(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // 11) Right-bottom Armor + Held Tool durability column
        if (registry.isEnabled("armor-status")) {
            renderArmorStatus(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // === OPTIONAL EXTRA MODULES (only drawn when toggled ON in ClickGUI) ===
        if (hudOn && hudMod.getBool("showPing", false)) {
            String txt = (editorMode ? 18 : resolvePing(mc)) + " ms";
            drawLabelPill(graphics, font, ID_PING, "Ping", 0.008f, 0.355f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("toggle-sprint")) {
            KriticModule ts = registry.get("toggle-sprint");
            boolean show = ts != null && ts.getBool("showStatus", false) && (editorMode || mc.player.isSprinting());
            if (show) {
                drawLabelPill(graphics, font, ID_SPRINT, "Sprint", 0.008f, 0.41f, "Sprinting (Toggled)", config.accentArgb(), screenWidth, screenHeight);
            }
        }

        if (registry.isEnabled("combo-counter") && (editorMode || comboCount > 0)) {
            String reachStr = editorMode
                    ? "4 Combo · 2.84b"
                    : String.format(Locale.US, "%d Combo · %.2fb", comboCount, lastReachBlocks);
            drawLabelPill(graphics, font, ID_COMBO, "Combo", 0.008f, 0.465f, reachStr, GOOD_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("clock-hud")) {
            KriticModule clockMod = registry.get("clock-hud");
            boolean use24h = clockMod != null && clockMod.getBool("use24Hour", false);
            boolean showSession = clockMod == null || clockMod.getBool("showSession", true);
            String timeStr = LocalTime.now().format(use24h ? CLOCK_24H : CLOCK_12H);
            String display = timeStr;
            if (showSession) {
                long totalSec = Math.max(0L, (System.currentTimeMillis() - sessionStartMs) / 1000L);
                long mins = totalSec / 60L;
                long secs = totalSec % 60L;
                long hrs = mins / 60L;
                String sessionStr = hrs > 0
                        ? String.format(Locale.US, "%d:%02d:%02d", hrs, mins % 60L, secs)
                        : String.format(Locale.US, "%d:%02d", mins, secs);
                display = timeStr + " · " + sessionStr;
            }
            drawLabelPill(graphics, font, ID_CLOCK, "Clock", 0.008f, 0.92f, display, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("ram-hud")) {
            KriticModule ramMod = registry.get("ram-hud");
            boolean showPct = ramMod == null || ramMod.getBool("showPercent", true);
            Runtime rt = Runtime.getRuntime();
            long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
            long maxMb = Math.max(1L, rt.maxMemory() / (1024L * 1024L));
            int pct = (int) Math.min(100L, Math.round((usedMb * 100.0) / maxMb));
            String txt = showPct
                    ? "RAM: " + usedMb + "/" + maxMb + " MB (" + pct + "%)"
                    : "RAM: " + usedMb + " / " + maxMb + " MB";
            int col = pct >= 85 ? DANGER_COLOR : (pct >= 70 ? WARN_COLOR : TEXT_COLOR);
            drawLabelPill(graphics, font, ID_RAM, "RAM", 0.008f, 0.52f, txt, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("biome-hud")) {
            String biomeName = readBiomeName(mc, pos);
            drawLabelPill(graphics, font, ID_BIOME + "-extra", "Biome2", 0.008f, 0.575f, "Biome: " + biomeName, TEAL_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("server-ip-hud")) {
            ServerData server = mc.getCurrentServer();
            String addr = server != null ? server.ip : "Singleplayer";
            drawLabelPill(graphics, font, ID_SERVER_IP, "Server", 0.008f, 0.63f, addr, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("day-counter")) {
            long day = mc.level != null ? (Math.max(0L, mc.level.getOverworldClockTime()) / 24000L + 1L) : 1L;
            drawLabelPill(graphics, font, ID_DAY, "Day", 0.008f, 0.685f, "Day " + day, WARN_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("totem-counter")) {
            int count = editorMode ? 3 : countInventoryItem(mc, Items.TOTEM_OF_UNDYING);
            int col = count == 0 ? DANGER_COLOR : WARN_COLOR;
            drawLabelPill(graphics, font, ID_TOTEMS, "Totems", 0.008f, 0.74f, "Totems: " + count, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("pearl-counter")) {
            int count = editorMode ? 12 : countInventoryItem(mc, Items.ENDER_PEARL);
            int col = count == 0 ? DANGER_COLOR : TEAL_COLOR;
            drawLabelPill(graphics, font, ID_PEARLS, "Pearls", 0.008f, 0.795f, "Pearls: " + count, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("speed-hud")) {
            double speed = editorMode ? 5.61 : mc.player.getDeltaMovement().horizontalDistance() * 20.0;
            String txt = String.format(Locale.US, "%.2f b/s", speed);
            drawLabelPill(graphics, font, ID_SPEED, "Speed", 0.008f, 0.85f, txt, GOOD_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("entity-counter")) {
            int count = 0;
            if (mc.level != null) {
                count = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(64.0)).size();
            }
            if (editorMode && count == 0) count = 24;
            drawLabelPill(graphics, font, ID_ENTITIES, "Entities", 0.16f, 0.012f, "Entities: " + count, TEXT_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("frame-time-hud")) {
            String txt = String.format(Locale.US, "%.1f ms", editorMode ? 4.2 : smoothedFrameMs);
            int col = smoothedFrameMs > 16.6 ? WARN_COLOR : GOOD_COLOR;
            drawLabelPill(graphics, font, ID_FRAMETIME, "FrameTime", 0.16f, 0.068f, txt, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("saturation-hud")) {
            int food = mc.player.getFoodData().getFoodLevel();
            float sat = mc.player.getFoodData().getSaturationLevel();
            String txt = String.format(Locale.US, "Food: %d · Sat: %.1f", food, sat);
            drawLabelPill(graphics, font, ID_SATURATION, "Food/Sat", 0.16f, 0.124f, txt, WARN_COLOR, screenWidth, screenHeight);
        }

        if (registry.isEnabled("light-level-hud")) {
            int light = mc.level != null ? mc.level.getMaxLocalRawBrightness(pos) : 15;
            int col = light == 0 ? DANGER_COLOR : (light < 8 ? WARN_COLOR : GOOD_COLOR);
            String warn = light == 0 ? " (Spawn!)" : "";
            drawLabelPill(graphics, font, ID_LIGHT, "Light", 0.16f, 0.180f, "Light: " + light + warn, col, screenWidth, screenHeight);
        }

        if (registry.isEnabled("target-hud")) {
            if (mc.crosshairPickEntity instanceof LivingEntity living) {
                String name = living.getDisplayName().getString();
                int hp = Math.round(Math.max(0f, living.getHealth()));
                int maxHp = Math.max(1, Math.round(living.getMaxHealth()));
                float ratio = Math.max(0f, Math.min(1f, hp / (float) maxHp));
                int col = ratio < 0.3f ? DANGER_COLOR : (ratio < 0.65f ? WARN_COLOR : GOOD_COLOR);
                drawLabelPill(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, name + " · " + hp + "/" + maxHp + " HP", col, screenWidth, screenHeight);
            } else if (editorMode) {
                drawLabelPill(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, "Zombie · 14/20 HP", GOOD_COLOR, screenWidth, screenHeight);
            }
        }
    }

    private String readBiomeName(Minecraft mc, BlockPos pos) {
        if (mc.level == null) return "Plains";
        Holder<Biome> holder = mc.level.getBiome(pos);
        Optional<ResourceKey<Biome>> key = holder.unwrapKey();
        if (key.isPresent()) {
            return formatIdentifierName(key.get().identifier().getPath());
        }
        return "Plains";
    }

    private String facingLabel(float normYaw) {
        // Minecraft yaw: 0=S, 90=W, 180=N, 270=E
        int sector = Math.round(normYaw / 45f) % 8;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        return dirs[sector];
    }

    /**
     * Exact square live surface minimap (top-right corner) matching reference HUD.
     */
    private void renderMinimap(
            GuiGraphicsExtractor g,
            Font font,
            Minecraft mc,
            BlockPos playerPos,
            float camYaw,
            int screenW,
            int screenH,
            boolean editorMode
    ) {
        KriticModule mod = registry.get("minimap");
        boolean showCoords = mod == null || mod.getBool("showCoords", true);
        boolean showNorth = mod == null || mod.getBool("showNorth", true);
        int zoom = mod != null ? Math.max(1, Math.min(4, mod.getInt("zoom", 2))) : 2; // blocks per cell

        int mapPx = MAP_GRID * 2; // 68x68 crisp square
        float totalH = mapPx + (showCoords ? 11 : 0);
        HudBox box = placeBox(ID_MINIMAP, "Minimap", 0.992f - (mapPx / (float) Math.max(1, screenW)), 0.012f, mapPx, totalH, screenW, screenH);

        updateMinimapCache(mc, playerPos.getX(), playerPos.getZ(), zoom, editorMode);

        g.pose().pushMatrix();
        g.pose().translate(box.x, box.y);
        g.pose().scale(box.scale, box.scale);

        // Outer soft border frame
        g.fill(-1, -1, mapPx + 1, mapPx + 1, 0xAA242C36);

        for (int gz = 0; gz < MAP_GRID; gz++) {
            for (int gx = 0; gx < MAP_GRID; gx++) {
                int col = mapColors[gz * MAP_GRID + gx];
                g.fill(gx * 2, gz * 2, gx * 2 + 2, gz * 2 + 2, col);
            }
        }

        // North marker inside top center
        if (showNorth) {
            g.text(font, "N", mapPx / 2 - font.width("N") / 2, 2, 0xFFFFFFFF, true);
        }

        // Player directional white arrow at center
        int cx = mapPx / 2;
        int cy = mapPx / 2;
        double rad = Math.toRadians(camYaw);
        double fx = -Math.sin(rad);
        double fz = Math.cos(rad);
        int tx = cx + (int) Math.round(fx * 4.5);
        int tz = cy + (int) Math.round(fz * 4.5);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
        g.fill(tx - 1, tz - 1, tx + 1, tz + 1, 0xFFFFFFFF);
        g.fill(cx + (int) Math.round(fx * 2.5), cy + (int) Math.round(fz * 2.5),
                cx + (int) Math.round(fx * 2.5) + 1, cy + (int) Math.round(fz * 2.5) + 1, 0xFFFFFFFF);

        // Coordinates directly underneath map
        if (showCoords) {
            String coordStr = playerPos.getX() + " " + playerPos.getZ();
            g.text(font, coordStr, mapPx / 2 - font.width(coordStr) / 2, mapPx + 2, 0xFFF1F5F9, true);
        }

        g.pose().popMatrix();
    }

    private void updateMinimapCache(Minecraft mc, int centerX, int centerZ, int step, boolean editorMode) {
        long now = System.currentTimeMillis();
        if (now - lastMapUpdateMs < 180L && centerX == lastMapCenterX && centerZ == lastMapCenterZ) {
            return;
        }
        lastMapUpdateMs = now;
        lastMapCenterX = centerX;
        lastMapCenterZ = centerZ;

        if (mc.level == null) {
            for (int i = 0; i < mapColors.length; i++) {
                mapColors[i] = 0xFF3E6B2E;
            }
            return;
        }

        int half = MAP_GRID / 2;
        int[] heights = new int[MAP_GRID * MAP_GRID];

        for (int gz = 0; gz < MAP_GRID; gz++) {
            int wz = centerZ + (gz - half) * step;
            for (int gx = 0; gx < MAP_GRID; gx++) {
                int wx = centerX + (gx - half) * step;
                int idx = gz * MAP_GRID + gx;

                if (!mc.level.hasChunk(wx >> 4, wz >> 4)) {
                    mapColors[idx] = editorMode ? ((gx + gz) % 3 == 0 ? 0xFF5D923A : 0xFF4F8232) : 0xFF28303B;
                    heights[idx] = 64;
                    continue;
                }

                int topY = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz);
                int sampleY = topY - 1;
                if (sampleY < -64) sampleY = -64;
                heights[idx] = sampleY;

                mapProbePos.set(wx, sampleY, wz);
                BlockState state = mc.level.getBlockState(mapProbePos);
                MapColor mcCol = state.getMapColor(mc.level, mapProbePos);
                int rgb = (mcCol != null && mcCol.col != 0) ? mcCol.col : 0x4E7F2F;

                // Subtle topographic shading based on north neighbor
                float shade = 1.0f;
                if (gz > 0) {
                    int diff = sampleY - heights[(gz - 1) * MAP_GRID + gx];
                    if (diff > 0) shade = 1.12f;
                    else if (diff < 0) shade = 0.86f;
                }

                int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * shade)));
                int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * shade)));
                int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * shade)));
                mapColors[idx] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
    }

    private void renderDirectionCompass(GuiGraphicsExtractor graphics, Font font, float yawDeg, int screenWidth, int screenHeight) {
        KriticModule mod = registry.get("direction-hud");
        boolean showDeg = mod != null && mod.getBool("showDegrees", false);

        float barW = 136f;
        float barH = showDeg ? 24f : 14f;
        HudBox box = placeBox(ID_COMPASS, "Compass", 0.008f, 0.292f, barW, barH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int iw = (int) barW;
        drawStyledBox(graphics, 0, 0, iw, 13, PILL_BG, PILL_BORDER);

        float normalized = ((yawDeg % 360f) + 360f) % 360f;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < dirs.length; i++) {
            float dirYaw = i * 45f;
            float diff = wrapDegrees(dirYaw - normalized);
            if (Math.abs(diff) <= 95f) {
                int x = iw / 2 + Math.round((diff / 95f) * (iw / 2f - 10));
                String lbl = dirs[i];
                int col = lbl.equals("N") ? 0xFFFCA5A5 : TEXT_COLOR;
                graphics.text(font, lbl, x - font.width(lbl) / 2, 3, col, true);
            }
        }

        // Small center tick marker
        graphics.fill(iw / 2, 0, iw / 2 + 1, 2, TEXT_COLOR);

        if (showDeg) {
            String degText = Math.round(normalized) + "°";
            graphics.text(font, degText, iw / 2 - font.width(degText) / 2, 15, MUTED_COLOR, true);
        }
        graphics.pose().popMatrix();
    }

    /**
     * Single translucent slate-blue Potion Effects panel to the left of the minimap.
     */
    private void renderPotionEffects(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
        KriticModule mod = registry.get("potion-effects");
        boolean compact = mod != null && mod.getBool("compact", false);

        List<String> names = new ArrayList<>();
        List<String> times = new ArrayList<>();
        List<Integer> tCols = new ArrayList<>();
        List<Integer> dotCols = new ArrayList<>();

        if (effects.isEmpty()) {
            if (!editorMode) return;
            names.add(compact ? "Speed" : "Speed II");
            times.add("∞");
            tCols.add(TEXT_COLOR);
            dotCols.add(0xFF7DD3FC);
            names.add("Strength");
            times.add("∞");
            tCols.add(TEXT_COLOR);
            dotCols.add(0xFFFCA5A5);
            names.add(compact ? "FireRes" : "Fire Resistance");
            times.add("∞");
            tCols.add(TEXT_COLOR);
            dotCols.add(0xFFFDBA74);
        } else {
            for (MobEffectInstance effect : effects) {
                int totalSec = Math.max(0, effect.getDuration() / 20);
                String time = effect.isInfiniteDuration() ? "∞" : String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60);
                String base = effect.getEffect().value().getDisplayName().getString();
                int amp = effect.getAmplifier();
                String nm = compact
                        ? (base.length() > 8 ? base.substring(0, 8) : base)
                        : base + (amp > 0 ? " " + roman(amp + 1) : "");
                names.add(nm);
                times.add(time);
                tCols.add(totalSec <= 10 && !effect.isInfiniteDuration() ? DANGER_COLOR : MUTED_COLOR);
                dotCols.add(0xFF000000 | (effect.getEffect().value().getColor() & 0x00FFFFFF));
            }
        }

        int maxNameW = 0;
        int maxTimeW = 0;
        for (int i = 0; i < names.size(); i++) {
            maxNameW = Math.max(maxNameW, font.width(names.get(i)));
            maxTimeW = Math.max(maxTimeW, font.width(times.get(i)));
        }
        float boxW = 18 + maxNameW + 14 + maxTimeW + 8;
        float boxH = names.size() * 11 + 8;
        float defX = Math.max(0.55f, (screenWidth - 78 - boxW) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_POTIONS, "Potions", defX, 0.012f, boxW, boxH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        drawStyledBox(graphics, 0, 0, (int) boxW, (int) boxH, PILL_BG, PILL_BORDER);

        for (int i = 0; i < names.size(); i++) {
            int ry = 5 + i * 11;
            // Small crisp color badge representing effect icon
            graphics.fill(6, ry + 1, 12, ry + 7, dotCols.get(i));
            graphics.fill(7, ry + 2, 11, ry + 6, (0xAA << 24) | (dotCols.get(i) & 0x00FFFFFF));
            graphics.text(font, names.get(i), 16, ry, TEXT_COLOR, true);
            String tm = times.get(i);
            graphics.text(font, tm, (int) boxW - 6 - font.width(tm), ry, tCols.get(i), true);
        }
        graphics.pose().popMatrix();
    }

    /**
     * Compact Held Item Count pill right below Potions (matches [diamond sword] 1 in reference HUD).
     */
    private void renderHeldItemPill(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        ItemStack stack = mc.player.getMainHandItem();
        if (stack.isEmpty() && !editorMode) {
            return;
        }
        String countTxt = stack.isEmpty() ? "1" : String.valueOf(stack.getCount());
        float bw = 28 + font.width(countTxt) + 4;
        float bh = 22;
        float defX = Math.max(0.65f, (screenWidth - 78 - bw) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_HELD_ITEM, "HeldItem", defX, 0.142f, bw, bh, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        drawStyledBox(graphics, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        if (!stack.isEmpty()) {
            graphics.item(stack, 4, 3);
        } else {
            graphics.item(new ItemStack(Items.DIAMOND_SWORD), 4, 3);
        }
        graphics.text(font, countTxt, 24, 7, TEXT_COLOR, true);

        graphics.pose().popMatrix();
    }

    /**
     * Right-middle Keystrokes matching reference HUD: W / A S D / LMB 0 CPS / RMB 0 CPS.
     */
    private void renderKeystrokes(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        int keyS = 18;
        int gap = 2;
        float bw = keyS * 3 + gap * 2; // 58px
        float bh = (keyS + gap) * 2 + 19; // 59px
        float defX = Math.max(0.75f, (screenWidth - bw - 6) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_KEYSTROKES, "Keystrokes", defX, 0.25f, bw, bh, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int accent = config.accentArgb();
        boolean wDown = mc.options.keyUp.isDown();
        drawKeyCap(graphics, font, "W", keyS + gap, 0, keyS, keyS, wDown, accent);
        drawKeyCap(graphics, font, "A", 0, keyS + gap, keyS, keyS, mc.options.keyLeft.isDown(), accent);
        drawKeyCap(graphics, font, "S", keyS + gap, keyS + gap, keyS, keyS, mc.options.keyDown.isDown(), accent);
        drawKeyCap(graphics, font, "D", (keyS + gap) * 2, keyS + gap, keyS, keyS, mc.options.keyRight.isDown(), accent);

        int mouseY = (keyS + gap) * 2;
        int mouseW = ((int) bw - gap) / 2;
        int lCps = editorMode ? 12 : leftClicks.size();
        int rCps = editorMode ? 8 : rightClicks.size();
        drawMouseCap(graphics, font, "LMB", lCps + " CPS", 0, mouseY, mouseW, 19, mc.options.keyAttack.isDown(), accent);
        drawMouseCap(graphics, font, "RMB", rCps + " CPS", mouseW + gap, mouseY, (int) bw - mouseW - gap, 19, mc.options.keyUse.isDown(), accent);

        graphics.pose().popMatrix();
    }

    /**
     * Armor + Held Tool durability column.
     * Supports switching between Numbers & Percentage, Icon-Left / Numbers-Left,
     * optional background pill, optional durability bar, and configurable slot gap!
     */
    private void renderArmorStatus(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        KriticModule mod = registry.get("armor-status");
        boolean showPct = mod != null && mod.getBool("showPercent", false);
        boolean showHeld = mod == null || mod.getBool("showHeld", true);
        boolean numbersLeft = mod != null && mod.getBool("numbersLeft", false);
        boolean showBg = mod == null || mod.getBool("showBg", true);
        boolean showBar = mod != null && mod.getBool("showBar", false);
        int slotGap = mod != null ? Math.max(0, Math.min(10, mod.getInt("gap", 2))) : 2;

        List<ItemStack> stacks = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                stacks.add(stack);
            }
        }
        if (showHeld) {
            ItemStack hand = mc.player.getMainHandItem();
            if (!hand.isEmpty() && hand.isDamageableItem()) {
                stacks.add(hand);
            }
        }

        if (stacks.isEmpty() && !editorMode) {
            return;
        }

        // Preview stacks for HUD editor when empty
        boolean usePreview = stacks.isEmpty();
        int count = usePreview ? 5 : stacks.size();

        List<String> labels = new ArrayList<>();
        List<Float> ratios = new ArrayList<>();
        if (usePreview) {
            int[] cur = {363, 528, 495, 429, 1561};
            int[] max = {407, 592, 555, 481, 1561};
            for (int i = 0; i < 5; i++) {
                float r = cur[i] / (float) max[i];
                ratios.add(r);
                labels.add(showPct ? Math.round(r * 100f) + "%" : String.valueOf(cur[i]));
            }
            stacks.add(new ItemStack(Items.DIAMOND_HELMET));
            stacks.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            stacks.add(new ItemStack(Items.DIAMOND_LEGGINGS));
            stacks.add(new ItemStack(Items.DIAMOND_BOOTS));
            stacks.add(new ItemStack(Items.DIAMOND_SWORD));
        } else {
            for (ItemStack stack : stacks) {
                if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                    int max = stack.getMaxDamage();
                    int rem = Math.max(0, max - stack.getDamageValue());
                    float r = Math.max(0f, Math.min(1f, rem / (float) max));
                    ratios.add(r);
                    labels.add(showPct ? Math.round(r * 100f) + "%" : String.valueOf(rem));
                } else {
                    ratios.add(1.0f);
                    labels.add(stack.getCount() > 1 ? String.valueOf(stack.getCount()) : "");
                }
            }
        }

        int maxTextW = 24;
        for (String s : labels) {
            maxTextW = Math.max(maxTextW, font.width(s));
        }

        int rowH = showBar ? 20 : 17;
        int padX = showBg ? 5 : 2;
        int padY = showBg ? 4 : 1;
        float panelW = padX * 2 + 18 + 4 + maxTextW;
        float panelH = padY * 2 + count * rowH + Math.max(0, count - 1) * slotGap;

        float defX = Math.max(0.75f, (screenWidth - panelW - 6) / Math.max(1f, screenWidth));
        HudBox box = placeBox(ID_ARMOR, "Armor", defX, 0.56f, panelW, panelH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        if (showBg) {
            drawStyledBox(graphics, 0, 0, (int) panelW, (int) panelH, PILL_BG, PILL_BORDER);
        }

        int y = padY;
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            String txt = labels.get(i);
            float ratio = ratios.get(i);
            int valColor = ratio < 0.18f ? DANGER_COLOR : (ratio < 0.40f ? WARN_COLOR : TEXT_COLOR);

            if (numbersLeft) {
                int tx = padX + maxTextW - font.width(txt);
                graphics.text(font, txt, tx, y + 4, valColor, true);
                graphics.item(stack, padX + maxTextW + 5, y);
            } else {
                graphics.item(stack, padX, y);
                graphics.text(font, txt, padX + 20, y + 4, valColor, true);
            }

            if (showBar && stack.isDamageableItem()) {
                int bx = numbersLeft ? padX : padX + 20;
                int bw = maxTextW;
                int barCol = ratio < 0.2f ? DANGER_COLOR : (ratio < 0.5f ? WARN_COLOR : GOOD_COLOR);
                graphics.fill(bx, y + 15, bx + bw, y + 17, 0x44000000);
                graphics.fill(bx, y + 15, bx + Math.round(bw * ratio), y + 17, barCol);
            }
            y += rowH + slotGap;
        }

        graphics.pose().popMatrix();
    }

    private void renderWorldWaypoints(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            Vec3 camPos,
            float camYaw,
            float camPitch,
            double fov,
            int screenWidth,
            int screenHeight
    ) {
        KriticModule wpMod = registry.get("waypoints");
        boolean clamp = wpMod == null || wpMod.getBool("showOffscreen", true);
        boolean useKm = wpMod != null && wpMod.getBool("useKm", false);
        boolean showPin = wpMod == null || wpMod.getBool("showPin", true);

        String currentDim = mc.level.dimension().identifier().toString();
        String serverKey = KriticConfig.currentServerKey(mc);

        for (KriticConfig.Waypoint wp : config.waypoints) {
            if (!wp.enabled || !currentDim.equals(wp.dimension) || !wp.matchesServer(serverKey)) {
                continue;
            }

            WorldProjection.ProjectedPoint proj = WorldProjection.project(
                    camPos.x, camPos.y, camPos.z,
                    camYaw, camPitch,
                    fov,
                    screenWidth, screenHeight,
                    wp.x + 0.5, wp.y + 1.2, wp.z + 0.5,
                    clamp,
                    48, 28
            );

            if (!proj.onScreen && !clamp) {
                continue;
            }

            int accentArgb = wp.argbColor();
            int borderArgb = (accentArgb & 0x00FFFFFF) | 0xAA000000;
            String distText = WorldProjection.formatDistance(proj.distance, useKm);
            String sep = " · ";
            String nameText = wp.name == null || wp.name.isBlank() ? "Waypoint" : wp.name;

            int textW = font.width(nameText) + font.width(sep) + font.width(distText);
            int padX = 7;
            int boxW = textW + padX * 2;
            int boxH = 16;

            int drawX = Math.round(proj.screenX - boxW / 2f);
            int drawY = Math.round(proj.screenY - boxH - (showPin ? 8 : 0));

            drawX = Math.max(4, Math.min(screenWidth - boxW - 4, drawX));
            drawY = Math.max(4, Math.min(screenHeight - boxH - 12, drawY));

            drawStyledBox(graphics, drawX, drawY, boxW, boxH, 0xCC11161F, borderArgb);

            int tx = drawX + padX;
            int ty = drawY + 4;
            graphics.text(font, nameText, tx, ty, accentArgb, true);
            tx += font.width(nameText);
            graphics.text(font, sep, tx, ty, 0xFFCBD5E1, true);
            tx += font.width(sep);
            graphics.text(font, distText, tx, ty, TEXT_COLOR, true);

            if (showPin) {
                drawDiamondPin(graphics, drawX + boxW / 2, drawY + boxH + 5, accentArgb);
            }
        }
    }

    private void renderTntTimers(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            Vec3 camPos,
            float camYaw,
            float camPitch,
            double fov,
            int screenWidth,
            int screenHeight
    ) {
        KriticModule tntMod = registry.get("tnt-timer");
        boolean decimals = tntMod == null || tntMod.getBool("decimals", true);
        AABB box = mc.player.getBoundingBox().inflate(48.0);

        for (Entity entity : mc.level.getEntities(mc.player, box, e -> e instanceof PrimedTnt)) {
            PrimedTnt tnt = (PrimedTnt) entity;
            int fuse = tnt.getFuse();
            if (fuse <= 0) continue;

            WorldProjection.ProjectedPoint proj = WorldProjection.project(
                    camPos.x, camPos.y, camPos.z,
                    camYaw, camPitch,
                    fov,
                    screenWidth, screenHeight,
                    tnt.getX(), tnt.getY() + 1.35, tnt.getZ(),
                    false, 20, 20
            );
            if (!proj.onScreen) continue;

            double seconds = fuse / 20.0;
            String label = decimals
                    ? String.format(Locale.US, "%.2fs", seconds)
                    : String.format(Locale.US, "%ds", (int) Math.ceil(seconds));
            int color = seconds < 1.2 ? DANGER_COLOR : seconds < 2.5 ? WARN_COLOR : GOOD_COLOR;
            int w = font.width(label) + 8;
            int x = Math.round(proj.screenX - w / 2f);
            int y = Math.round(proj.screenY - 14);
            drawStyledBox(graphics, x, y, w, 13, 0xCC11161F, (color & 0x00FFFFFF) | 0x99000000);
            graphics.text(font, label, x + 4, y + 3, color, true);
        }
    }

    private void renderCustomCrosshair(GuiGraphicsExtractor graphics, int cx, int cy) {
        KriticModule mod = registry.get("crosshair-editor");
        int gap = mod != null ? mod.getInt("gap", 2) : 2;
        int len = mod != null ? mod.getInt("length", 4) : 4;
        boolean dot = mod != null && mod.getBool("centerDot", false);
        int rgb = KriticConfig.parseHexRgb(mod != null ? mod.getString("color", "#FFFFFF") : "#FFFFFF", 0xFFFFFF);
        int argb = 0xDD000000 | rgb;

        graphics.fill(cx, cy - gap - len, cx + 1, cy - gap, argb);
        graphics.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, argb);
        graphics.fill(cx - gap - len, cy, cx - gap, cy + 1, argb);
        graphics.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, argb);
        if (dot) {
            graphics.fill(cx, cy, cx + 1, cy + 1, argb);
        }
    }

    private void drawLabelPill(
            GuiGraphicsExtractor graphics,
            Font font,
            String id,
            String label,
            float defXPct,
            float defYPct,
            String text,
            int color,
            int screenW,
            int screenH
    ) {
        float bw = font.width(text) + 10;
        float bh = 14;
        HudBox box = placeBox(id, label, defXPct, defYPct, bw, bh, screenW, screenH);
        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);
        drawStyledBox(graphics, 0, 0, (int) bw, (int) bh, PILL_BG, PILL_BORDER);
        graphics.text(font, text, 5, 3, color, true);
        graphics.pose().popMatrix();
    }

    private void drawKeyCap(GuiGraphicsExtractor graphics, Font font, String label, int x, int y, int w, int h, boolean pressed, int accent) {
        int bg = pressed ? accent : KEY_BG;
        drawStyledBox(graphics, x, y, w, h, bg, PILL_BORDER);
        int textX = x + (w - font.width(label)) / 2;
        int textY = y + (h - font.lineHeight) / 2 + 1;
        graphics.text(font, label, textX, textY, 0xFFFFFFFF, !pressed);
    }

    private void drawMouseCap(GuiGraphicsExtractor graphics, Font font, String label, String sub, int x, int y, int w, int h, boolean pressed, int accent) {
        int bg = pressed ? accent : KEY_BG;
        drawStyledBox(graphics, x, y, w, h, bg, PILL_BORDER);
        graphics.text(font, label, x + (w - font.width(label)) / 2, y + 3, 0xFFFFFFFF, !pressed);
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + w / 2f, y + 12f);
        graphics.pose().scale(0.66f, 0.66f);
        graphics.text(font, sub, -font.width(sub) / 2, 0, 0xFFE2E8F0, !pressed);
        graphics.pose().popMatrix();
    }

    private void drawStyledBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        String style = config.boxStyle == null ? "rounded" : config.boxStyle;
        if ("square".equals(style)) {
            g.fill(x, y, x + w, y + h, bg);
            if ((border >>> 24) > 0) {
                g.fill(x, y, x + w, y + 1, border);
                g.fill(x, y + h - 1, x + w, y + h, border);
                g.fill(x, y, x + 1, y + h, border);
                g.fill(x + w - 1, y, x + w, y + h, border);
            }
        } else if ("rounded-square".equals(style)) {
            g.fill(x + 1, y, x + w - 1, y + h, bg);
            g.fill(x, y + 1, x + 1, y + h - 1, bg);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
            if ((border >>> 24) > 0) {
                g.fill(x + 1, y, x + w - 1, y + 1, border);
                g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
                g.fill(x, y + 1, x + 1, y + h - 1, border);
                g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
            }
        } else {
            // Smooth rounded pill silhouette matching reference HUD
            if (w >= 6 && h >= 6) {
                g.fill(x + 2, y, x + w - 2, y + h, bg);
                g.fill(x + 1, y + 1, x + 2, y + h - 1, bg);
                g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, bg);
                g.fill(x, y + 2, x + 1, y + h - 2, bg);
                g.fill(x + w - 1, y + 2, x + w, y + h - 2, bg);
                if ((border >>> 24) > 0) {
                    g.fill(x + 2, y, x + w - 2, y + 1, border);
                    g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
                    g.fill(x, y + 2, x + 1, y + h - 2, border);
                    g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
                }
            } else {
                g.fill(x, y, x + w, y + h, bg);
            }
        }
    }

    private HudBox placeBox(
            String id,
            String label,
            float defXPct,
            float defYPct,
            float baseW,
            float baseH,
            int screenW,
            int screenH
    ) {
        KriticConfig.HudPosition pos = config.getHudPos(id, defXPct, defYPct, 1.0f);
        float scale = Math.max(0.5f, Math.min(2.5f, pos.scale));
        int scaledW = Math.round(baseW * scale);
        int scaledH = Math.round(baseH * scale);
        int x = Math.round(pos.xPct * screenW);
        int y = Math.round(pos.yPct * screenH);
        x = Math.max(0, Math.min(Math.max(0, screenW - scaledW), x));
        y = Math.max(0, Math.min(Math.max(0, screenH - scaledH), y));
        HudBox box = new HudBox(id, label, x, y, baseW, baseH, scale);
        lastBoxes.put(id, box);
        return box;
    }

    private int countInventoryItem(Minecraft mc, Item item) {
        if (mc.player == null) return 0;
        int total = 0;
        int size = mc.player.getInventory().getContainerSize();
        for (int i = 0; i < size; i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private String formatIdentifierName(String path) {
        if (path == null || path.isEmpty()) return "Unknown";
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.isEmpty() ? "Unknown" : sb.toString();
    }

    private String roman(int n) {
        return switch (n) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    private void drawDiamondPin(GuiGraphicsExtractor g, int cx, int cy, int color) {
        g.fill(cx, cy - 3, cx + 1, cy + 4, color);
        g.fill(cx - 1, cy - 2, cx + 2, cy + 3, color);
        g.fill(cx - 2, cy - 1, cx + 3, cy + 2, color);
        g.fill(cx - 3, cy, cx + 4, cy + 1, color);
    }

    private int resolvePing(Minecraft mc) {
        if (mc.getConnection() == null || mc.player == null) return 0;
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return info != null ? info.getLatency() : 0;
    }

    private float wrapDegrees(float deg) {
        float value = deg % 360f;
        if (value >= 180f) value -= 360f;
        if (value < -180f) value += 360f;
        return value;
    }
}
