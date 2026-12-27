package gg.kritic.client.hud;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.ModuleRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.Locale;

public class KriticHudOverlay implements HudRenderCallback {
    private static final int BG_COLOR = 0xCC0B0D10;
    private static final int ACCENT_COLOR = 0xFF4ADE80;
    private static final int ACCENT_BORDER = 0xAA4ADE80;
    private static final int TEXT_COLOR = 0xFFF2F4F7;
    private static final int MUTED_COLOR = 0xFF9AA4B2;
    private static final int DANGER_COLOR = 0xFFF87171;
    private static final int TEAL_COLOR = 0xFF5EEAD4;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private final KriticConfig config;
    private final ModuleRegistry registry;

    private final Deque<Long> leftClicks = new ArrayDeque<>();
    private final Deque<Long> rightClicks = new ArrayDeque<>();
    private boolean prevAttackDown = false;
    private boolean prevUseDown = false;

    // Live combat tracking
    private int comboCount = 0;
    private double lastReachBlocks = 0.0;
    private long lastHitMs = 0L;

    public KriticHudOverlay(KriticConfig config, ModuleRegistry registry) {
        this.config = config;
        this.registry = registry;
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
    public void onHudRender(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!config.hudEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (config.hideInF1 && mc.options.hideGui) {
            return;
        }

        Font font = mc.font;
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        float tickDelta = deltaTracker.getGameTimeDeltaPartialTick(true);

        Vec3 camPos = mc.player.getEyePosition(tickDelta);
        float camYaw = mc.player.getViewYRot(tickDelta);
        float camPitch = mc.player.getViewXRot(tickDelta);
        double fov = mc.options.fov().get();

        // 1) World-space Waypoints (UNLIMITED distance: works at 10k, 50k, 500k blocks away!)
        if (config.showWorldWaypoints && registry.isEnabled("waypoints") && !config.waypoints.isEmpty()) {
            renderWorldWaypoints(graphics, font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 2) TNT Fuse Timer over loaded primed TNT entities
        if (registry.isEnabled("tnt-timer")) {
            renderTntTimers(graphics, font, mc, camPos, camYaw, camPitch, fov, screenWidth, screenHeight);
        }

        // 3) Direction Compass (top center)
        if (registry.isEnabled("direction-hud")) {
            renderDirectionCompass(graphics, font, camYaw, screenWidth);
        }

        // 4) Top-left HUD stack (kept exact and crisp as requested)
        KriticModule hudMod = registry.get("hud-suite");
        boolean hudOn = hudMod != null && hudMod.enabled;
        int leftX = 10;
        int leftY = 10;

        if (hudOn && hudMod.getBool("showFps", true)) {
            String num = String.valueOf(mc.getFps());
            String suffix = " FPS";
            int w = font.width(num + suffix);
            graphics.fill(leftX, leftY, leftX + w + 10, leftY + 14, BG_COLOR);
            graphics.drawString(font, num, leftX + 5, leftY + 3, ACCENT_COLOR, false);
            graphics.drawString(font, suffix, leftX + 5 + font.width(num), leftY + 3, TEXT_COLOR, false);
            leftY += 17;
        }

        if (hudOn && hudMod.getBool("showPing", true)) {
            drawPill(graphics, font, resolvePing(mc) + " ms", leftX, leftY, TEXT_COLOR);
            leftY += 17;
        }

        if (hudOn && hudMod.getBool("showCps", true)) {
            drawPill(graphics, font, leftClicks.size() + " · " + rightClicks.size() + " CPS", leftX, leftY, TEXT_COLOR);
            leftY += 17;
        }

        if (hudOn && hudMod.getBool("showCoords", true)) {
            BlockPos pos = mc.player.blockPosition();
            String dir = mc.player.getDirection().getName().substring(0, 1).toUpperCase(Locale.ROOT);
            String coords = "X: " + pos.getX() + " · Y: " + pos.getY() + " · Z: " + pos.getZ() + " (" + dir + ")";
            drawPill(graphics, font, coords, leftX, leftY, 0xFFE2E8F0);
            leftY += 17;
        }

        if (registry.isEnabled("toggle-sprint")) {
            KriticModule ts = registry.get("toggle-sprint");
            if (ts != null && ts.getBool("showStatus", true) && mc.player.isSprinting()) {
                drawPill(graphics, font, "Sprinting (Toggled)", leftX, leftY, ACCENT_COLOR);
                leftY += 17;
            }
        }

        if (registry.isEnabled("combo-counter") && comboCount > 0) {
            String reachStr = String.format(Locale.US, "%d Combo · %.2fb", comboCount, lastReachBlocks);
            drawPill(graphics, font, reachStr, leftX, leftY, ACCENT_COLOR);
            leftY += 17;
        }

        // 5) Potion Effects (left side mid)
        if (registry.isEnabled("potion-effects")) {
            renderPotionEffects(graphics, font, mc, leftX, Math.max(leftY + 12, screenHeight / 2 - 36));
        }

        // 6) Top-right Keystrokes (kept exact and crisp as requested)
        if (hudOn && hudMod.getBool("showKeystrokes", true)) {
            drawKeystrokes(graphics, font, mc, screenWidth - 68, 10);
        }

        // 7) Bottom-right Armor Status (actual armor item icons + durability bar)
        if (registry.isEnabled("armor-status")) {
            renderArmorStatus(graphics, font, mc, screenWidth, screenHeight);
        }

        // 8) Custom Crosshair Editor overlay (only if user wants custom reticle)
        if (registry.isEnabled("crosshair-editor")) {
            renderCustomCrosshair(graphics, screenWidth / 2, screenHeight / 2);
        }
    }

    /**
     * Renders every enabled waypoint in the player's current dimension using 3D-to-2D math.
     * Because it projects mathematically rather than reading loaded chunks, waypoints stay
     * visible even 10,000+ or 100,000+ blocks away, matching the exact HUD preview design:
     * dark rounded card + green border + colored name + " · " + white distance + diamond pin.
     */
    private void renderWorldWaypoints(
            GuiGraphics graphics,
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

        String currentDim = mc.level.dimension().location().toString();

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

            // Keep badge safely inside viewport edges
            drawX = Math.max(4, Math.min(screenWidth - boxW - 4, drawX));
            drawY = Math.max(4, Math.min(screenHeight - boxH - 12, drawY));

            drawRoundedBorderBox(graphics, drawX, drawY, boxW, boxH, BG_COLOR, borderArgb);

            int tx = drawX + padX;
            int ty = drawY + 4;
            graphics.drawString(font, nameText, tx, ty, accentArgb, false);
            tx += font.width(nameText);
            graphics.drawString(font, sep, tx, ty, 0xFFCBD5E1, false);
            tx += font.width(sep);
            graphics.drawString(font, distText, tx, ty, TEXT_COLOR, false);

            if (showPin) {
                int pinX = drawX + boxW / 2;
                int pinY = drawY + boxH + 5;
                drawDiamondPin(graphics, pinX, pinY, accentArgb);
            }
        }
    }

    private void renderTntTimers(
            GuiGraphics graphics,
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
            int color = seconds < 1.2 ? DANGER_COLOR : seconds < 2.5 ? 0xFFFACC15 : ACCENT_COLOR;
            int w = font.width(label) + 8;
            int x = Math.round(proj.screenX - w / 2f);
            int y = Math.round(proj.screenY - 14);
            drawRoundedBorderBox(graphics, x, y, w, 13, BG_COLOR, (color & 0x00FFFFFF) | 0x99000000);
            graphics.drawString(font, label, x + 4, y + 3, color, false);
        }
    }

    private void renderDirectionCompass(GuiGraphics graphics, Font font, float yawDeg, int screenWidth) {
        KriticModule mod = registry.get("direction-hud");
        boolean showDeg = mod == null || mod.getBool("showDegrees", true);

        int barW = 180;
        int startX = (screenWidth - barW) / 2;
        int startY = 8;
        graphics.fill(startX, startY, startX + barW, startY + 14, BG_COLOR);
        graphics.fill(startX, startY + 14, startX + barW, startY + 15, 0x33FFFFFF);

        float normalized = ((yawDeg % 360f) + 360f) % 360f;
        String[] dirs = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        for (int i = 0; i < dirs.length; i++) {
            float dirYaw = i * 45f;
            float diff = wrapDegrees(dirYaw - normalized);
            if (Math.abs(diff) <= 85f) {
                int x = startX + barW / 2 + Math.round((diff / 85f) * (barW / 2f - 10));
                String lbl = dirs[i];
                int col = lbl.equals("N") ? ACCENT_COLOR : (lbl.length() == 1 ? TEXT_COLOR : MUTED_COLOR);
                graphics.drawString(font, lbl, x - font.width(lbl) / 2, startY + 3, col, false);
            }
        }

        // Center notch
        graphics.fill(screenWidth / 2, startY, screenWidth / 2 + 1, startY + 3, ACCENT_COLOR);

        if (showDeg) {
            String degText = Math.round(normalized) + "°";
            graphics.drawString(font, degText, screenWidth / 2 - font.width(degText) / 2, startY + 17, MUTED_COLOR, false);
        }
    }

    private void renderPotionEffects(GuiGraphics graphics, Font font, Minecraft mc, int x, int startY) {
        Collection<MobEffectInstance> effects = mc.player.getActiveEffects();
        if (effects.isEmpty()) return;

        KriticModule mod = registry.get("potion-effects");
        boolean compact = mod != null && mod.getBool("compact", false);

        int y = startY;
        for (MobEffectInstance effect : effects) {
            int totalSec = Math.max(0, effect.getDuration() / 20);
            String time = effect.isInfiniteDuration() ? "∞" : String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60);
            String name = effect.getEffect().value().getDisplayName().getString();
            int amp = effect.getAmplifier();
            String label = compact
                    ? (name.length() > 6 ? name.substring(0, 6) : name) + " " + time
                    : name + (amp > 0 ? " " + (amp + 1) : "") + " · " + time;
            drawPill(graphics, font, label, x, y, totalSec <= 10 && !effect.isInfiniteDuration() ? DANGER_COLOR : TEXT_COLOR);
            y += 15;
        }
    }

    private void renderArmorStatus(GuiGraphics graphics, Font font, Minecraft mc, int screenWidth, int screenHeight) {
        KriticModule mod = registry.get("armor-status");
        boolean showBar = mod == null || mod.getBool("showBar", true);
        boolean showPct = mod != null && mod.getBool("showPercent", false);

        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem()) count++;
        }
        if (count == 0) return;

        int rowH = 22;
        int panelH = count * rowH + 6;
        int slotY = screenHeight - panelH - 10;

        int maxTextW = 54;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                int max = stack.getMaxDamage();
                int rem = max - stack.getDamageValue();
                String text = showPct
                        ? Math.round((rem * 100f) / max) + "%"
                        : rem + " / " + max;
                maxTextW = Math.max(maxTextW, font.width(text));
            }
        }

        int panelW = 28 + maxTextW + 10;
        int panelX = screenWidth - panelW - 10;
        drawRoundedBorderBox(graphics, panelX, slotY, panelW, panelH, BG_COLOR, 0x22FFFFFF);

        int y = slotY + 4;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = mc.player.getItemBySlot(slot);
            if (!stack.isEmpty() && stack.isDamageableItem()) {
                int max = stack.getMaxDamage();
                int rem = max - stack.getDamageValue();
                float ratio = Math.max(0f, Math.min(1f, (float) rem / max));
                int valColor = ratio < 0.2f ? DANGER_COLOR : (ratio >= 0.92f ? ACCENT_COLOR : TEXT_COLOR);
                int barColor = ratio < 0.2f ? DANGER_COLOR : (ratio >= 0.92f ? ACCENT_COLOR : TEAL_COLOR);

                String text = showPct ? Math.round(ratio * 100f) + "%" : rem + " / " + max;
                // Actual equipped armor icon!
                graphics.renderItem(stack, panelX + 5, y + 2);
                graphics.drawString(font, text, panelX + 26, y + (showBar ? 3 : 6), valColor, false);

                if (showBar) {
                    int barX = panelX + 26;
                    int barY = y + 14;
                    graphics.fill(barX, barY, barX + maxTextW, barY + 2, 0x33FFFFFF);
                    graphics.fill(barX, barY, barX + Math.round(maxTextW * ratio), barY + 2, barColor);
                }
                y += rowH;
            }
        }
    }

    private void renderCustomCrosshair(GuiGraphics graphics, int cx, int cy) {
        KriticModule mod = registry.get("crosshair-editor");
        int gap = mod != null ? mod.getInt("gap", 2) : 2;
        int len = mod != null ? mod.getInt("length", 4) : 4;
        boolean dot = mod != null && mod.getBool("centerDot", false);
        int rgb = KriticConfig.parseHexRgb(mod != null ? mod.getString("color", "#FFFFFF") : "#FFFFFF", 0xFFFFFF);
        int argb = 0xDD000000 | rgb;

        // Top, bottom, left, right arms
        graphics.fill(cx, cy - gap - len, cx + 1, cy - gap, argb);
        graphics.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + len, argb);
        graphics.fill(cx - gap - len, cy, cx - gap, cy + 1, argb);
        graphics.fill(cx + gap + 1, cy, cx + gap + 1 + len, cy + 1, argb);
        if (dot) {
            graphics.fill(cx, cy, cx + 1, cy + 1, argb);
        }
    }

    private void drawKeystrokes(GuiGraphics graphics, Font font, Minecraft mc, int startX, int startY) {
        int size = 18;
        int gap = 2;

        drawKeyCap(graphics, font, "W", startX + size + gap, startY, size, mc.options.keyUp.isDown());
        drawKeyCap(graphics, font, "A", startX, startY + size + gap, size, mc.options.keyLeft.isDown());
        drawKeyCap(graphics, font, "S", startX + size + gap, startY + size + gap, size, mc.options.keyDown.isDown());
        drawKeyCap(graphics, font, "D", startX + (size + gap) * 2, startY + size + gap, size, mc.options.keyRight.isDown());

        int spaceW = size * 3 + gap * 2;
        int spaceY = startY + (size + gap) * 2;
        boolean jumpDown = mc.options.keyJump.isDown();
        graphics.fill(startX, spaceY, startX + spaceW, spaceY + 12, jumpDown ? ACCENT_COLOR : BG_COLOR);
        graphics.fill(startX + 12, spaceY + 5, startX + spaceW - 12, spaceY + 7, jumpDown ? 0xFF07120A : TEXT_COLOR);
    }

    private void drawKeyCap(GuiGraphics graphics, Font font, String label, int x, int y, int size, boolean pressed) {
        graphics.fill(x, y, x + size, y + size, pressed ? ACCENT_COLOR : BG_COLOR);
        int textX = x + (size - font.width(label)) / 2;
        int textY = y + (size - font.lineHeight) / 2 + 1;
        graphics.drawString(font, label, textX, textY, pressed ? 0xFF07120A : TEXT_COLOR, false);
    }

    private void drawPill(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        int w = font.width(text) + 10;
        graphics.fill(x, y, x + w, y + 14, BG_COLOR);
        graphics.drawString(font, text, x + 5, y + 3, color, false);
    }

    private void drawRoundedBorderBox(GuiGraphics g, int x, int y, int w, int h, int bg, int border) {
        // Soft chamfered rounded rectangle look
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
        // 1px border
        g.fill(x + 1, y, x + w - 1, y + 1, border);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + 1, y + h - 1, border);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
    }

    private void drawDiamondPin(GuiGraphics g, int cx, int cy, int color) {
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
