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
    private static final int BG_COLOR = 0xCC0B0D10;
    private static final int ACCENT_COLOR = 0xFF4ADE80;
    private static final int TEXT_COLOR = 0xFFF2F4F7;
    private static final int MUTED_COLOR = 0xFF9AA4B2;
    private static final int WARN_COLOR = 0xFFFACC15;
    private static final int DANGER_COLOR = 0xFFF87171;
    private static final int TEAL_COLOR = 0xFF5EEAD4;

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
    public static final String ID_SPRINT = "sprint";
    public static final String ID_COMBO = "combo";
    public static final String ID_POTIONS = "potions";
    public static final String ID_COMPASS = "compass";
    public static final String ID_KEYSTROKES = "keystrokes";
    public static final String ID_ARMOR = "armor";
    public static final String ID_CLOCK = "clock";
    public static final String ID_RAM = "ram";
    public static final String ID_BIOME = "biome";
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
        // Hide live duplicate draw while KriticHudEditorScreen is rendering its interactive copy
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

        // 0) Lightweight velocity-reactive Motion Blur overlay (Sodium & Iris safe)
        if (registry.isEnabled("motion-blur") && mc.gui.screen() == null) {
            renderMotionBlur(graphics, mc, screenWidth, screenHeight, camYaw, camPitch);
        } else {
            smoothVelYaw *= 0.7f;
            smoothVelPitch *= 0.7f;
            prevCamYaw = camYaw;
            prevCamPitch = camPitch;
            hasPrevCam = true;
        }

        // 1) Global Waypoints (UNLIMITED distance: works at 10k, 50k, 500k+ blocks away!)
        if (config.showWorldWaypoints && registry.isEnabled("waypoints") && !config.waypoints.isEmpty()) {
            renderWorldWaypoints(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 2) TNT Fuse Timer over loaded primed TNT entities
        if (registry.isEnabled("tnt-timer")) {
            renderTntTimers(graphics, mc.font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 3) Draggable / resizable HUD modules
        renderAllModules(graphics, mc, screenWidth, screenHeight, camYaw, false);

        // 4) Custom Crosshair Editor overlay (always centered)
        if (registry.isEnabled("crosshair-editor")) {
            renderCustomCrosshair(graphics, screenWidth / 2, screenHeight / 2);
        }
    }

    /**
     * Renders a smooth velocity-reactive directional blur veil & edge streaks scaled by
     * camera turn speed, sprint speed, and the Motion Blur "strength" setting.
     * Works safely alongside Sodium and Iris without custom shader crashes.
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
        float strengthPct = mb != null ? Math.max(5f, Math.min(80f, mb.getInt("strength", 25))) : 25f;
        float strength = strengthPct / 80f; // 0.0625 .. 1.0

        // Smooth velocity with buttery decay so blur trails naturally after flicks
        smoothVelYaw = smoothVelYaw * 0.72f + Math.max(-28f, Math.min(28f, dYaw)) * 0.28f;
        smoothVelPitch = smoothVelPitch * 0.72f + Math.max(-20f, Math.min(20f, dPitch)) * 0.28f;

        float turnMag = (float) Math.hypot(smoothVelYaw, smoothVelPitch);
        double moveSpeed = mc.player != null ? mc.player.getDeltaMovement().horizontalDistance() * 20.0 : 0.0;
        float speedFactor = (float) Math.max(0.0, Math.min(1.0, (moveSpeed - 4.2) / 5.5));

        if (turnMag < 0.15f && speedFactor < 0.05f) {
            return;
        }

        // Subtle global motion veil when turning quickly
        float veilIntensity = Math.min(1f, (turnMag / 14f) * (0.45f + strength * 0.85f));
        int veilAlpha = Math.round(veilIntensity * 34f * strength);
        if (veilAlpha > 1) {
            g.fill(0, 0, screenW, screenH, (veilAlpha << 24) | 0x00DCE6F2);
        }

        // Horizontal directional edge streaks on yaw turns
        float absYaw = Math.abs(smoothVelYaw);
        if (absYaw > 0.2f) {
            float dirNorm = Math.min(1f, absYaw / 12f) * (0.5f + strength * 0.8f);
            int maxBandW = Math.max(18, Math.round(screenW * (0.14f + 0.16f * strength)));
            int bands = 7;
            boolean turningRight = smoothVelYaw > 0;
            for (int i = 0; i < bands; i++) {
                float t = 1f - (i / (float) bands);
                int alpha = Math.round(dirNorm * strength * t * 38f);
                if (alpha <= 1) continue;
                int bw = Math.round(maxBandW * t);
                int color = (alpha << 24) | 0x00CBD5E1;
                if (turningRight) {
                    g.fill(0, 0, bw, screenH, color);
                    // Lighter leading edge smear
                    g.fill(screenW - Math.max(6, bw / 2), 0, screenW, screenH, ((alpha / 2) << 24) | 0x00FFFFFF);
                } else {
                    g.fill(screenW - bw, 0, screenW, screenH, color);
                    g.fill(0, 0, Math.max(6, bw / 2), screenH, ((alpha / 2) << 24) | 0x00FFFFFF);
                }
            }
        }

        // Vertical directional edge streaks on pitch turns
        float absPitch = Math.abs(smoothVelPitch);
        if (absPitch > 0.2f) {
            float dirNorm = Math.min(1f, absPitch / 10f) * (0.5f + strength * 0.7f);
            int maxBandH = Math.max(14, Math.round(screenH * (0.12f + 0.12f * strength)));
            int bands = 5;
            boolean lookingDown = smoothVelPitch > 0;
            for (int i = 0; i < bands; i++) {
                float t = 1f - (i / (float) bands);
                int alpha = Math.round(dirNorm * strength * t * 32f);
                if (alpha <= 1) continue;
                int bh = Math.round(maxBandH * t);
                int color = (alpha << 24) | 0x00CBD5E1;
                if (lookingDown) {
                    g.fill(0, 0, screenW, bh, color);
                } else {
                    g.fill(0, screenH - bh, screenW, screenH, color);
                }
            }
        }

        // Subtle sprint peripheral motion vignette
        if (speedFactor > 0.05f) {
            int vigAlpha = Math.round(speedFactor * strength * 22f);
            if (vigAlpha > 1) {
                int w = Math.max(12, screenW / 12);
                int h = Math.max(10, screenH / 14);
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

        // FPS
        if (hudOn && hudMod.getBool("showFps", true)) {
            String num = String.valueOf(editorMode ? Math.max(240, mc.getFps()) : mc.getFps());
            String suffix = " FPS";
            float bw = font.width(num + suffix) + 10;
            float bh = 14;
            HudBox box = placeBox(ID_FPS, "FPS", 0.015f, 0.02f, bw, bh, screenWidth, screenHeight);
            graphics.pose().pushMatrix();
            graphics.pose().translate(box.x, box.y);
            graphics.pose().scale(box.scale, box.scale);
            graphics.fill(0, 0, (int) bw, (int) bh, BG_COLOR);
            graphics.text(font, num, 5, 3, ACCENT_COLOR, false);
            graphics.text(font, suffix, 5 + font.width(num), 3, TEXT_COLOR, false);
            graphics.pose().popMatrix();
        }

        // Ping
        if (hudOn && hudMod.getBool("showPing", true)) {
            String txt = (editorMode ? 18 : resolvePing(mc)) + " ms";
            drawSimpleTextBox(graphics, font, ID_PING, "Ping", 0.015f, 0.075f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        // CPS
        if (hudOn && hudMod.getBool("showCps", true)) {
            String txt = editorMode ? "12 · 9 CPS" : (leftClicks.size() + " · " + rightClicks.size() + " CPS");
            drawSimpleTextBox(graphics, font, ID_CPS, "CPS", 0.015f, 0.13f, txt, TEXT_COLOR, screenWidth, screenHeight);
        }

        // Coords
        if (hudOn && hudMod.getBool("showCoords", true)) {
            BlockPos pos = mc.player.blockPosition();
            String dir = mc.player.getDirection().getName().substring(0, 1).toUpperCase(Locale.ROOT);
            String coords = "X: " + pos.getX() + " · Y: " + pos.getY() + " · Z: " + pos.getZ() + " (" + dir + ")";
            drawSimpleTextBox(graphics, font, ID_COORDS, "Coords", 0.015f, 0.185f, coords, 0xFFE2E8F0, screenWidth, screenHeight);
        }

        // Toggle Sprint status
        if (registry.isEnabled("toggle-sprint")) {
            KriticModule ts = registry.get("toggle-sprint");
            boolean show = ts != null && ts.getBool("showStatus", true) && (editorMode || mc.player.isSprinting());
            if (show) {
                drawSimpleTextBox(graphics, font, ID_SPRINT, "Sprint", 0.015f, 0.24f, "Sprinting (Toggled)", ACCENT_COLOR, screenWidth, screenHeight);
            }
        }

        // Combo & Reach
        if (registry.isEnabled("combo-counter") && (editorMode || comboCount > 0)) {
            String reachStr = editorMode
                    ? "4 Combo · 2.84b"
                    : String.format(Locale.US, "%d Combo · %.2fb", comboCount, lastReachBlocks);
            drawSimpleTextBox(graphics, font, ID_COMBO, "Combo", 0.015f, 0.295f, reachStr, ACCENT_COLOR, screenWidth, screenHeight);
        }

        // Potion Effects
        if (registry.isEnabled("potion-effects")) {
            renderPotionEffects(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // Direction Compass
        if (registry.isEnabled("direction-hud")) {
            renderDirectionCompass(graphics, font, camYaw, screenWidth, screenHeight);
        }

        // Keystrokes
        if (hudOn && hudMod.getBool("showKeystrokes", true)) {
            renderKeystrokes(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // Armor Status (with configurable slot gap!)
        if (registry.isEnabled("armor-status")) {
            renderArmorStatus(graphics, font, mc, screenWidth, screenHeight, editorMode);
        }

        // Clock & Session Timer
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
            drawSimpleTextBox(graphics, font, ID_CLOCK, "Clock", 0.015f, 0.92f, display, TEXT_COLOR, screenWidth, screenHeight);
        }

        // --- 12 Additional Built-in Modules ---

        // 1. Memory / RAM Display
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
            drawSimpleTextBox(graphics, font, ID_RAM, "RAM", 0.015f, 0.35f, txt, col, screenWidth, screenHeight);
        }

        // 2. Biome Display
        if (registry.isEnabled("biome-hud")) {
            String biomeName = "Plains";
            if (mc.level != null) {
                Holder<Biome> holder = mc.level.getBiome(mc.player.blockPosition());
                Optional<ResourceKey<Biome>> key = holder.unwrapKey();
                if (key.isPresent()) {
                    biomeName = formatIdentifierName(key.get().identifier().getPath());
                }
            }
            drawSimpleTextBox(graphics, font, ID_BIOME, "Biome", 0.015f, 0.62f, "Biome: " + biomeName, TEAL_COLOR, screenWidth, screenHeight);
        }

        // 3. Server IP Display
        if (registry.isEnabled("server-ip-hud")) {
            ServerData server = mc.getCurrentServer();
            String addr = server != null ? server.ip : "Singleplayer";
            drawSimpleTextBox(graphics, font, ID_SERVER_IP, "Server", 0.015f, 0.675f, addr, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 4. Day Counter
        if (registry.isEnabled("day-counter")) {
            long day = mc.level != null ? (Math.max(0L, mc.level.getOverworldClockTime()) / 24000L + 1L) : 1L;
            drawSimpleTextBox(graphics, font, ID_DAY, "Day", 0.015f, 0.73f, "Day " + day, WARN_COLOR, screenWidth, screenHeight);
        }

        // 5. Totem Counter
        if (registry.isEnabled("totem-counter")) {
            int count = editorMode ? 3 : countInventoryItem(mc, Items.TOTEM_OF_UNDYING);
            int col = count == 0 ? DANGER_COLOR : WARN_COLOR;
            drawSimpleTextBox(graphics, font, ID_TOTEMS, "Totems", 0.84f, 0.40f, "Totems: " + count, col, screenWidth, screenHeight);
        }

        // 6. Ender Pearl Counter
        if (registry.isEnabled("pearl-counter")) {
            int count = editorMode ? 12 : countInventoryItem(mc, Items.ENDER_PEARL);
            int col = count == 0 ? DANGER_COLOR : TEAL_COLOR;
            drawSimpleTextBox(graphics, font, ID_PEARLS, "Pearls", 0.84f, 0.455f, "Pearls: " + count, col, screenWidth, screenHeight);
        }

        // 7. Speed Display (b/s)
        if (registry.isEnabled("speed-hud")) {
            double speed = editorMode ? 5.61 : mc.player.getDeltaMovement().horizontalDistance() * 20.0;
            String txt = String.format(Locale.US, "%.2f b/s", speed);
            drawSimpleTextBox(graphics, font, ID_SPEED, "Speed", 0.84f, 0.51f, txt, ACCENT_COLOR, screenWidth, screenHeight);
        }

        // 8. Entity Counter
        if (registry.isEnabled("entity-counter")) {
            int count = 0;
            if (mc.level != null) {
                count = mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(64.0)).size();
            }
            if (editorMode && count == 0) count = 24;
            drawSimpleTextBox(graphics, font, ID_ENTITIES, "Entities", 0.84f, 0.345f, "Entities: " + count, TEXT_COLOR, screenWidth, screenHeight);
        }

        // 9. Frame Time (ms)
        if (registry.isEnabled("frame-time-hud")) {
            String txt = String.format(Locale.US, "%.1f ms frame", editorMode ? 4.2 : smoothedFrameMs);
            int col = smoothedFrameMs > 16.6 ? WARN_COLOR : ACCENT_COLOR;
            drawSimpleTextBox(graphics, font, ID_FRAMETIME, "FrameTime", 0.015f, 0.785f, txt, col, screenWidth, screenHeight);
        }

        // 10. Saturation & Food
        if (registry.isEnabled("saturation-hud")) {
            int food = mc.player.getFoodData().getFoodLevel();
            float sat = mc.player.getFoodData().getSaturationLevel();
            String txt = String.format(Locale.US, "Food: %d · Sat: %.1f", food, sat);
            drawSimpleTextBox(graphics, font, ID_SATURATION, "Food/Sat", 0.015f, 0.84f, txt, WARN_COLOR, screenWidth, screenHeight);
        }

        // 11. Light Level HUD
        if (registry.isEnabled("light-level-hud")) {
            int light = mc.level != null ? mc.level.getMaxLocalRawBrightness(mc.player.blockPosition()) : 15;
            int col = light == 0 ? DANGER_COLOR : (light < 8 ? WARN_COLOR : ACCENT_COLOR);
            String warn = light == 0 ? " (Spawn!)" : "";
            drawSimpleTextBox(graphics, font, ID_LIGHT, "Light", 0.84f, 0.565f, "Light: " + light + warn, col, screenWidth, screenHeight);
        }

        // 12. Target Info HUD
        if (registry.isEnabled("target-hud")) {
            if (mc.crosshairPickEntity instanceof LivingEntity living) {
                String name = living.getDisplayName().getString();
                int hp = Math.round(Math.max(0f, living.getHealth()));
                int maxHp = Math.max(1, Math.round(living.getMaxHealth()));
                float ratio = Math.max(0f, Math.min(1f, hp / (float) maxHp));
                int col = ratio < 0.3f ? DANGER_COLOR : (ratio < 0.65f ? WARN_COLOR : ACCENT_COLOR);
                drawSimpleTextBox(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, name + " · " + hp + "/" + maxHp + " HP", col, screenWidth, screenHeight);
            } else if (editorMode) {
                drawSimpleTextBox(graphics, font, ID_TARGET, "Target", 0.42f, 0.62f, "Zombie · 14/20 HP", ACCENT_COLOR, screenWidth, screenHeight);
            }
        }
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

    private void drawSimpleTextBox(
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
        graphics.fill(0, 0, (int) bw, (int) bh, BG_COLOR);
        graphics.text(font, text, 5, 3, color, false);
        graphics.pose().popMatrix();
    }

    private void renderDirectionCompass(GuiGraphicsExtractor graphics, Font font, float yawDeg, int screenWidth, int screenHeight) {
        KriticModule mod = registry.get("direction-hud");
        boolean showDeg = mod == null || mod.getBool("showDegrees", true);

        float barW = 180f;
        float barH = showDeg ? 26f : 16f;
        HudBox box = placeBox(ID_COMPASS, "Compass", 0.36f, 0.02f, barW, barH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int iw = (int) barW;
        graphics.fill(0, 0, iw, 14, BG_COLOR);
        graphics.fill(0, 14, iw, 15, 0x33FFFFFF);

        float normalized = ((yawDeg % 360f) + 360f) % 360f;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < dirs.length; i++) {
            float dirYaw = i * 45f;
            float diff = wrapDegrees(dirYaw - normalized);
            if (Math.abs(diff) <= 85f) {
                int x = iw / 2 + Math.round((diff / 85f) * (iw / 2f - 10));
                String lbl = dirs[i];
                int col = lbl.equals("N") ? ACCENT_COLOR : (lbl.length() == 1 ? TEXT_COLOR : MUTED_COLOR);
                graphics.text(font, lbl, x - font.width(lbl) / 2, 3, col, false);
            }
        }

        graphics.fill(iw / 2, 0, iw / 2 + 1, 3, ACCENT_COLOR);

        if (showDeg) {
            String degText = Math.round(normalized) + "°";
            graphics.text(font, degText, iw / 2 - font.width(degText) / 2, 17, MUTED_COLOR, false);
        }
        graphics.pose().popMatrix();
    }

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

        List<String> lines = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();

        if (effects.isEmpty()) {
            if (!editorMode) return;
            lines.add(compact ? "Speed 1:42" : "Speed II · 1:42");
            colors.add(TEXT_COLOR);
            lines.add(compact ? "FireRe 3:10" : "Fire Res · 3:10");
            colors.add(TEXT_COLOR);
        } else {
            for (MobEffectInstance effect : effects) {
                int totalSec = Math.max(0, effect.getDuration() / 20);
                String time = effect.isInfiniteDuration() ? "∞" : String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60);
                String name = effect.getEffect().value().getDisplayName().getString();
                int amp = effect.getAmplifier();
                String label = compact
                        ? (name.length() > 6 ? name.substring(0, 6) : name) + " " + time
                        : name + (amp > 0 ? " " + (amp + 1) : "") + " · " + time;
                lines.add(label);
                colors.add(totalSec <= 10 && !effect.isInfiniteDuration() ? DANGER_COLOR : TEXT_COLOR);
            }
        }

        float maxW = 0;
        for (String line : lines) {
            maxW = Math.max(maxW, font.width(line) + 10);
        }
        float totalH = lines.size() * 15 - 1;
        HudBox box = placeBox(ID_POTIONS, "Potions", 0.015f, 0.42f, maxW, totalH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int y = 0;
        for (int i = 0; i < lines.size(); i++) {
            String txt = lines.get(i);
            int w = font.width(txt) + 10;
            graphics.fill(0, y, w, y + 14, BG_COLOR);
            graphics.text(font, txt, 5, y + 3, colors.get(i), false);
            y += 15;
        }
        graphics.pose().popMatrix();
    }

    private void renderKeystrokes(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        int size = 18;
        int gap = 2;
        float bw = size * 3 + gap * 2;
        float bh = (size + gap) * 2 + 12;
        HudBox box = placeBox(ID_KEYSTROKES, "Keystrokes", 0.86f, 0.025f, bw, bh, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        boolean wDown = editorMode || mc.options.keyUp.isDown();
        drawKeyCap(graphics, font, "W", size + gap, 0, size, wDown);
        drawKeyCap(graphics, font, "A", 0, size + gap, size, mc.options.keyLeft.isDown());
        drawKeyCap(graphics, font, "S", size + gap, size + gap, size, mc.options.keyDown.isDown());
        drawKeyCap(graphics, font, "D", (size + gap) * 2, size + gap, size, mc.options.keyRight.isDown());

        int spaceW = size * 3 + gap * 2;
        int spaceY = (size + gap) * 2;
        boolean jumpDown = mc.options.keyJump.isDown();
        graphics.fill(0, spaceY, spaceW, spaceY + 12, jumpDown ? ACCENT_COLOR : BG_COLOR);
        graphics.fill(12, spaceY + 5, spaceW - 12, spaceY + 7, jumpDown ? 0xFF07120A : TEXT_COLOR);
        graphics.pose().popMatrix();
    }

    private void renderArmorStatus(
            GuiGraphicsExtractor graphics,
            Font font,
            Minecraft mc,
            int screenWidth,
            int screenHeight,
            boolean editorMode
    ) {
        KriticModule mod = registry.get("armor-status");
        boolean showBar = mod == null || mod.getBool("showBar", true);
        boolean showPct = mod != null && mod.getBool("showPercent", false);
        int slotGap = mod != null ? Math.max(0, Math.min(12, mod.getInt("gap", 4))) : 4;

        List<ItemStack> stacks = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                stacks.add(stack);
            }
        }

        if (stacks.isEmpty() && !editorMode) {
            return;
        }

        int cardH = 22;
        int count = stacks.isEmpty() ? 4 : stacks.size();
        int maxTextW = 54;
        if (stacks.isEmpty()) {
            maxTextW = Math.max(maxTextW, font.width(showPct ? "92%" : "363 / 407"));
        } else {
            for (ItemStack stack : stacks) {
                int max = stack.getMaxDamage();
                int rem = max - stack.getDamageValue();
                String text = showPct ? Math.round((rem * 100f) / max) + "%" : rem + " / " + max;
                maxTextW = Math.max(maxTextW, font.width(text));
            }
        }

        float panelW = 28 + maxTextW + 10;
        float panelH = count * cardH + Math.max(0, count - 1) * slotGap;
        HudBox box = placeBox(ID_ARMOR, "Armor", 0.82f, 0.64f, panelW, panelH, screenWidth, screenHeight);

        graphics.pose().pushMatrix();
        graphics.pose().translate(box.x, box.y);
        graphics.pose().scale(box.scale, box.scale);

        int y = 0;
        if (stacks.isEmpty()) {
            // Editor preview when no armor is equipped — individual spaced cards!
            String[] labels = {"Helm", "Chest", "Legs", "Boots"};
            int[] cur = {363, 540, 512, 468};
            int[] max = {407, 592, 555, 481};
            for (int i = 0; i < 4; i++) {
                float ratio = (float) cur[i] / max[i];
                int col = ratio >= 0.92f ? ACCENT_COLOR : TEAL_COLOR;
                String text = showPct ? Math.round(ratio * 100f) + "%" : cur[i] + " / " + max[i];
                drawRoundedBorderBox(graphics, 0, y, (int) panelW, cardH, BG_COLOR, 0x2EFFFFFF);
                graphics.fill(5, y + 3, 21, y + 19, 0x335EEAD4);
                graphics.text(font, labels[i].substring(0, 1), 10, y + 7, TEAL_COLOR, false);
                graphics.text(font, text, 26, y + (showBar ? 3 : 7), col, false);
                if (showBar) {
                    graphics.fill(26, y + 15, 26 + maxTextW, y + 17, 0x33FFFFFF);
                    graphics.fill(26, y + 15, 26 + Math.round(maxTextW * ratio), y + 17, col);
                }
                y += cardH + slotGap;
            }
        } else {
            for (ItemStack stack : stacks) {
                int max = stack.getMaxDamage();
                int rem = max - stack.getDamageValue();
                float ratio = Math.max(0f, Math.min(1f, (float) rem / max));
                int valColor = ratio < 0.2f ? DANGER_COLOR : (ratio >= 0.92f ? ACCENT_COLOR : TEXT_COLOR);
                int barColor = ratio < 0.2f ? DANGER_COLOR : (ratio >= 0.92f ? ACCENT_COLOR : TEAL_COLOR);

                String text = showPct ? Math.round(ratio * 100f) + "%" : rem + " / " + max;
                drawRoundedBorderBox(graphics, 0, y, (int) panelW, cardH, BG_COLOR, 0x2EFFFFFF);
                graphics.item(stack, 5, y + 3);
                graphics.text(font, text, 26, y + (showBar ? 3 : 7), valColor, false);

                if (showBar) {
                    graphics.fill(26, y + 15, 26 + maxTextW, y + 17, 0x33FFFFFF);
                    graphics.fill(26, y + 15, 26 + Math.round(maxTextW * ratio), y + 17, barColor);
                }
                y += cardH + slotGap;
            }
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

        for (KriticConfig.Waypoint wp : config.waypoints) {
            if (!wp.enabled || !currentDim.equals(wp.dimension)) {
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

            drawRoundedBorderBox(graphics, drawX, drawY, boxW, boxH, BG_COLOR, borderArgb);

            int tx = drawX + padX;
            int ty = drawY + 4;
            graphics.text(font, nameText, tx, ty, accentArgb, false);
            tx += font.width(nameText);
            graphics.text(font, sep, tx, ty, 0xFFCBD5E1, false);
            tx += font.width(sep);
            graphics.text(font, distText, tx, ty, TEXT_COLOR, false);

            if (showPin) {
                int pinX = drawX + boxW / 2;
                int pinY = drawY + boxH + 5;
                drawDiamondPin(graphics, pinX, pinY, accentArgb);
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
            int color = seconds < 1.2 ? DANGER_COLOR : seconds < 2.5 ? WARN_COLOR : ACCENT_COLOR;
            int w = font.width(label) + 8;
            int x = Math.round(proj.screenX - w / 2f);
            int y = Math.round(proj.screenY - 14);
            drawRoundedBorderBox(graphics, x, y, w, 13, BG_COLOR, (color & 0x00FFFFFF) | 0x99000000);
            graphics.text(font, label, x + 4, y + 3, color, false);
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

    private void drawKeyCap(GuiGraphicsExtractor graphics, Font font, String label, int x, int y, int size, boolean pressed) {
        graphics.fill(x, y, x + size, y + size, pressed ? ACCENT_COLOR : BG_COLOR);
        int textX = x + (size - font.width(label)) / 2;
        int textY = y + (size - font.lineHeight) / 2 + 1;
        graphics.text(font, label, textX, textY, pressed ? 0xFF07120A : TEXT_COLOR, false);
    }

    private void drawRoundedBorderBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
        g.fill(x + 1, y, x + w - 1, y + 1, border);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + 1, y + h - 1, border);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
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

