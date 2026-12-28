package gg.kritic.client.gui;

import gg.kritic.client.module.KriticModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Crisp white/monochrome Lunar-style vector icons for every Kritic Client module.
 * Supports scaled rendering for large 3-per-row ClickGUI cards.
 */
public final class KriticModuleIcons {
    private KriticModuleIcons() {}

    public static void drawIconScaled(GuiGraphicsExtractor g, KriticModule mod, int cx, int cy, float scale, boolean monochromeWhite) {
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        drawIconInternal(g, mod, 0, 0, monochromeWhite);
        g.pose().popMatrix();
    }

    public static void drawIcon(GuiGraphicsExtractor g, KriticModule mod, int cx, int cy) {
        drawIconInternal(g, mod, cx, cy, true);
    }

    private static void drawIconInternal(GuiGraphicsExtractor g, KriticModule mod, int cx, int cy, boolean whiteStyle) {
        int col = whiteStyle
                ? (mod.enabled ? 0xFFFFFFFF : 0xFFE5E7EB)
                : (mod.enabled ? 0xFF4ADE80 : 0xFF7B8796);
        int dim = whiteStyle
                ? (mod.enabled ? 0x44FFFFFF : 0x28E5E7EB)
                : (mod.enabled ? 0x444ADE80 : 0x229AA4B2);
        int bg = 0xFF25272B;

        switch (mod.id) {
            case "minimap" -> { // Radar square with N marker & arrow
                g.fill(cx - 8, cy - 7, cx + 8, cy + 7, dim);
                g.fill(cx - 8, cy - 7, cx + 8, cy - 6, col);
                g.fill(cx - 8, cy + 6, cx + 8, cy + 7, col);
                g.fill(cx - 8, cy - 7, cx - 7, cy + 7, col);
                g.fill(cx + 7, cy - 7, cx + 8, cy + 7, col);
                g.fill(cx - 1, cy - 5, cx + 1, cy - 3, col);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 3, col);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, col);
            }
            case "sodium-pipeline" -> { // Isometric chunk cube
                g.fill(cx - 7, cy - 3, cx + 7, cy + 7, dim);
                g.fill(cx - 7, cy - 6, cx + 7, cy - 2, col);
                g.fill(cx - 7, cy - 2, cx, cy + 7, 0xCCFFFFFF);
                g.fill(cx, cy - 2, cx + 7, cy + 7, col);
                g.fill(cx - 7, cy - 6, cx + 7, cy - 5, 0xFFFFFFFF);
            }
            case "entity-culling" -> { // Eye icon
                g.fill(cx - 8, cy - 2, cx + 8, cy + 2, dim);
                g.fill(cx - 6, cy - 4, cx + 6, cy + 4, dim);
                g.fill(cx - 8, cy, cx - 6, cy + 1, col);
                g.fill(cx + 6, cy, cx + 8, cy + 1, col);
                g.fill(cx - 6, cy - 4, cx + 6, cy - 3, col);
                g.fill(cx - 6, cy + 3, cx + 6, cy + 4, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, bg);
            }
            case "immediate-batch" -> { // Stacked layers
                g.fill(cx - 8, cy + 3, cx + 8, cy + 6, col);
                g.fill(cx - 6, cy - 1, cx + 6, cy + 2, 0xCCFFFFFF);
                g.fill(cx - 4, cy - 5, cx + 4, cy - 2, 0x99FFFFFF);
            }
            case "iris-shaders" -> { // Prism triangle
                g.fill(cx - 8, cy + 4, cx + 8, cy + 6, col);
                g.fill(cx - 6, cy + 1, cx + 6, cy + 4, 0xCCFFFFFF);
                g.fill(cx - 4, cy - 2, cx + 4, cy + 1, 0xAAFFFFFF);
                g.fill(cx - 2, cy - 5, cx + 2, cy - 2, col);
            }
            case "fullbright" -> { // Crisp Sun
                g.fill(cx - 4, cy - 4, cx + 4, cy + 4, col);
                g.fill(cx - 1, cy - 8, cx + 1, cy - 5, col);
                g.fill(cx - 1, cy + 5, cx + 1, cy + 8, col);
                g.fill(cx - 8, cy - 1, cx - 5, cy + 1, col);
                g.fill(cx + 5, cy - 1, cx + 8, cy + 1, col);
            }
            case "time-changer" -> { // Crescent moon
                g.fill(cx - 5, cy - 5, cx + 5, cy + 5, col);
                g.fill(cx - 1, cy - 4, cx + 6, cy + 4, bg);
                g.fill(cx + 3, cy - 6, cx + 5, cy - 4, col);
            }
            case "motion-blur" -> { // Trailing speed squares
                g.fill(cx - 9, cy - 4, cx - 3, cy + 4, dim);
                g.fill(cx - 4, cy - 4, cx + 2, cy + 4, 0xAAFFFFFF);
                g.fill(cx + 1, cy - 4, cx + 7, cy + 4, col);
            }
            case "block-outline" -> { // Cube corners
                g.fill(cx - 7, cy - 7, cx - 3, cy - 6, col);
                g.fill(cx - 7, cy - 7, cx - 6, cy - 3, col);
                g.fill(cx + 3, cy - 7, cx + 7, cy - 6, col);
                g.fill(cx + 6, cy - 7, cx + 7, cy - 3, col);
                g.fill(cx - 7, cy + 6, cx - 3, cy + 7, col);
                g.fill(cx - 7, cy + 3, cx - 6, cy + 7, col);
                g.fill(cx + 3, cy + 6, cx + 7, cy + 7, col);
                g.fill(cx + 6, cy + 3, cx + 7, cy + 7, col);
            }
            case "item-physics" -> {
                g.fill(cx - 9, cy + 5, cx + 9, cy + 6, 0x88FFFFFF);
                g.fill(cx - 5, cy + 1, cx + 5, cy + 5, col);
                g.fill(cx - 3, cy - 1, cx + 3, cy + 1, 0xCCFFFFFF);
            }
            case "ferrite-core" -> {
                g.fill(cx - 9, cy - 3, cx + 9, cy + 3, col);
                g.fill(cx - 7, cy - 2, cx - 4, cy + 1, bg);
                g.fill(cx - 2, cy - 2, cx + 1, cy + 1, bg);
                g.fill(cx + 3, cy - 2, cx + 6, cy + 1, bg);
                g.fill(cx - 7, cy + 3, cx - 5, cy + 5, 0xCCFFFFFF);
                g.fill(cx - 1, cy + 3, cx + 1, cy + 5, 0xCCFFFFFF);
                g.fill(cx + 5, cy + 3, cx + 7, cy + 5, 0xCCFFFFFF);
            }
            case "lithium-logic" -> {
                g.fill(cx - 1, cy - 8, cx + 4, cy - 3, col);
                g.fill(cx - 4, cy - 3, cx + 3, cy, col);
                g.fill(cx - 2, cy, cx + 5, cy + 3, col);
                g.fill(cx - 3, cy + 3, cx + 1, cy + 8, col);
            }
            case "gc-tuner" -> {
                g.fill(cx - 9, cy + 2, cx - 5, cy + 3, col);
                g.fill(cx - 5, cy - 4, cx - 3, cy + 3, col);
                g.fill(cx - 3, cy - 4, cx, cy + 5, col);
                g.fill(cx, cy - 1, cx + 9, cy, col);
            }
            case "ram-hud" -> {
                g.fill(cx - 8, cy - 5, cx + 8, cy + 5, dim);
                g.fill(cx - 6, cy + 1, cx - 3, cy + 4, col);
                g.fill(cx - 2, cy - 1, cx + 1, cy + 4, col);
                g.fill(cx + 2, cy - 3, cx + 5, cy + 4, col);
            }
            case "frame-time-hud" -> {
                g.fill(cx - 9, cy - 6, cx + 9, cy + 6, dim);
                g.fill(cx - 8, cy, cx - 3, cy + 1, col);
                g.fill(cx - 3, cy - 4, cx - 2, cy + 1, col);
                g.fill(cx - 2, cy - 4, cx, cy + 4, col);
                g.fill(cx, cy, cx + 8, cy + 1, col);
            }
            case "hit-color" -> {
                g.fill(cx - 6, cy - 4, cx - 1, cy + 1, col);
                g.fill(cx + 1, cy - 4, cx + 6, cy + 1, col);
                g.fill(cx - 5, cy + 1, cx + 5, cy + 3, col);
                g.fill(cx - 3, cy + 3, cx + 3, cy + 5, col);
                g.fill(cx - 1, cy + 5, cx + 1, cy + 6, col);
            }
            case "low-fire" -> {
                g.fill(cx - 5, cy, cx + 5, cy + 6, col);
                g.fill(cx - 3, cy - 3, cx + 3, cy, col);
                g.fill(cx - 1, cy - 6, cx + 1, cy - 3, col);
                g.fill(cx - 2, cy + 2, cx + 2, cy + 5, bg);
            }
            case "toggle-sprint" -> { // Running speed chevrons
                g.fill(cx - 8, cy - 4, cx - 4, cy - 3, dim);
                g.fill(cx - 8, cy, cx - 3, cy + 1, dim);
                g.fill(cx - 8, cy + 4, cx - 5, cy + 5, dim);
                g.fill(cx - 2, cy - 5, cx, cy + 5, col);
                g.fill(cx + 2, cy - 4, cx + 4, cy + 4, col);
                g.fill(cx + 4, cy - 2, cx + 7, cy + 2, col);
            }
            case "freelook" -> {
                g.fill(cx - 7, cy - 5, cx + 7, cy - 4, col);
                g.fill(cx - 7, cy + 4, cx + 7, cy + 5, col);
                g.fill(cx - 7, cy - 5, cx - 6, cy + 5, col);
                g.fill(cx + 6, cy - 5, cx + 7, cy + 5, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
            }
            case "combo-counter" -> {
                for (int i = -6; i <= 6; i++) {
                    g.fill(cx + i, cy + i, cx + i + 2, cy + i + 2, col);
                    g.fill(cx + i, cy - i, cx + i + 2, cy - i + 2, 0xCCFFFFFF);
                }
            }
            case "tnt-timer" -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, col);
                g.fill(cx - 6, cy - 2, cx + 6, cy + 2, bg);
                g.fill(cx - 4, cy - 1, cx - 2, cy + 1, col);
                g.fill(cx, cy - 1, cx + 1, cy + 1, col);
                g.fill(cx + 3, cy - 1, cx + 5, cy + 1, col);
            }
            case "particle-multiplier" -> {
                g.fill(cx - 1, cy - 7, cx + 1, cy + 1, col);
                g.fill(cx - 4, cy - 4, cx + 4, cy - 2, col);
                g.fill(cx + 3, cy + 1, cx + 5, cy + 6, col);
                g.fill(cx + 1, cy + 3, cx + 7, cy + 4, col);
                g.fill(cx - 6, cy + 2, cx - 3, cy + 5, col);
            }
            case "nametag-tweaks" -> {
                g.fill(cx - 8, cy - 4, cx + 8, cy + 4, dim);
                g.fill(cx - 8, cy - 4, cx + 8, cy - 3, col);
                g.fill(cx - 5, cy - 1, cx + 5, cy + 1, col);
            }
            case "totem-counter" -> {
                g.fill(cx - 3, cy - 6, cx + 3, cy, col);
                g.fill(cx - 6, cy - 2, cx + 6, cy + 1, col);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 6, col);
                g.fill(cx - 2, cy - 4, cx - 1, cy - 2, bg);
                g.fill(cx + 1, cy - 4, cx + 2, cy - 2, bg);
            }
            case "pearl-counter" -> {
                g.fill(cx - 5, cy - 5, cx + 5, cy + 5, col);
                g.fill(cx - 6, cy - 3, cx + 6, cy + 3, col);
                g.fill(cx - 3, cy - 6, cx + 3, cy + 6, col);
                g.fill(cx - 2, cy - 3, cx + 1, cy - 1, bg);
            }
            case "target-hud" -> {
                g.fill(cx - 7, cy - 7, cx + 7, cy - 6, col);
                g.fill(cx - 7, cy + 6, cx + 7, cy + 7, col);
                g.fill(cx - 7, cy - 7, cx - 6, cy + 7, col);
                g.fill(cx + 6, cy - 7, cx + 7, cy + 7, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
            }
            case "hud-suite" -> { // Speedometer arc like Lunar FPS icon
                g.fill(cx - 7, cy - 3, cx + 7, cy - 1, col);
                g.fill(cx - 8, cy - 1, cx - 5, cy + 5, col);
                g.fill(cx + 5, cy - 1, cx + 8, cy + 5, col);
                g.fill(cx - 1, cy + 2, cx + 2, cy + 5, col);
                g.fill(cx, cy + 2, cx + 5, cy - 3, col);
            }
            case "smooth-zoom" -> { // Crisp magnifying glass (exact Lunar Zoom look)
                g.fill(cx - 6, cy - 6, cx + 2, cy - 5, col);
                g.fill(cx - 6, cy + 1, cx + 2, cy + 2, col);
                g.fill(cx - 6, cy - 6, cx - 5, cy + 2, col);
                g.fill(cx + 1, cy - 6, cx + 2, cy + 2, col);
                g.fill(cx + 2, cy + 2, cx + 4, cy + 4, col);
                g.fill(cx + 4, cy + 4, cx + 7, cy + 7, col);
            }
            case "waypoints" -> {
                g.fill(cx - 1, cy - 7, cx + 1, cy + 7, col);
                g.fill(cx - 3, cy - 5, cx + 3, cy + 5, col);
                g.fill(cx - 5, cy - 3, cx + 5, cy + 3, col);
                g.fill(cx - 7, cy - 1, cx + 7, cy + 1, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, bg);
            }
            case "armor-status" -> { // Clean Shield outline (exact Lunar Armor Status look)
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 6, cy - 5, cx - 5, cy + 2, col);
                g.fill(cx + 5, cy - 5, cx + 6, cy + 2, col);
                g.fill(cx - 4, cy + 2, cx - 2, cy + 4, col);
                g.fill(cx + 2, cy + 2, cx + 4, cy + 4, col);
                g.fill(cx - 2, cy + 4, cx + 2, cy + 6, col);
            }
            case "potion-effects" -> {
                g.fill(cx - 2, cy - 7, cx + 2, cy - 3, col);
                g.fill(cx - 4, cy - 3, cx + 4, cy, col);
                g.fill(cx - 6, cy, cx + 6, cy + 6, col);
                g.fill(cx - 3, cy + 1, cx - 1, cy + 4, bg);
            }
            case "direction-hud" -> {
                g.fill(cx - 9, cy - 3, cx + 9, cy + 3, dim);
                g.fill(cx - 9, cy + 2, cx + 9, cy + 3, col);
                g.fill(cx - 1, cy - 5, cx + 1, cy + 2, col);
                g.fill(cx - 6, cy - 1, cx - 4, cy + 1, col);
                g.fill(cx + 4, cy - 1, cx + 6, cy + 1, col);
            }
            case "crosshair-editor" -> {
                g.fill(cx, cy - 7, cx + 1, cy - 2, col);
                g.fill(cx, cy + 3, cx + 1, cy + 8, col);
                g.fill(cx - 7, cy, cx - 2, cy + 1, col);
                g.fill(cx + 3, cy, cx + 8, cy + 1, col);
                g.fill(cx, cy, cx + 1, cy + 1, col);
            }
            case "scoreboard-editor" -> {
                g.fill(cx - 6, cy - 7, cx + 6, cy + 7, dim);
                g.fill(cx - 6, cy - 7, cx + 6, cy - 5, col);
                g.fill(cx - 4, cy - 2, cx + 3, cy - 1, col);
                g.fill(cx - 4, cy + 1, cx + 2, cy + 2, col);
                g.fill(cx - 4, cy + 4, cx + 4, cy + 5, col);
            }
            case "auto-gg" -> {
                g.fill(cx - 8, cy - 6, cx + 8, cy + 3, col);
                g.fill(cx - 5, cy + 3, cx - 2, cy + 6, col);
                g.fill(cx - 5, cy - 2, cx - 1, cy, bg);
                g.fill(cx + 1, cy - 2, cx + 5, cy, bg);
            }
            case "chat-utilities" -> {
                g.fill(cx - 8, cy - 6, cx + 8, cy + 4, dim);
                g.fill(cx - 6, cy - 3, cx + 6, cy - 2, col);
                g.fill(cx - 6, cy, cx + 4, cy + 1, col);
                g.fill(cx - 6, cy + 3, cx + 2, cy + 4, 0xAAFFFFFF);
            }
            case "clock-hud" -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 6, cy + 5, cx + 6, cy + 6, col);
                g.fill(cx - 6, cy - 6, cx - 5, cy + 6, col);
                g.fill(cx + 5, cy - 6, cx + 6, cy + 6, col);
                g.fill(cx, cy - 4, cx + 1, cy + 1, col);
                g.fill(cx, cy, cx + 4, cy + 1, col);
            }
            case "biome-hud" -> {
                g.fill(cx - 1, cy + 2, cx + 1, cy + 7, 0xCCFFFFFF);
                g.fill(cx - 6, cy + 1, cx + 6, cy + 3, col);
                g.fill(cx - 4, cy - 3, cx + 4, cy + 1, col);
                g.fill(cx - 2, cy - 7, cx + 2, cy - 3, col);
            }
            case "server-ip-hud" -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 6, cy + 5, cx + 6, cy + 6, col);
                g.fill(cx - 6, cy - 1, cx + 6, cy, col);
                g.fill(cx - 1, cy - 6, cx + 1, cy + 6, col);
            }
            case "day-counter" -> {
                g.fill(cx - 6, cy - 5, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 5, cx + 6, cy - 2, col);
                g.fill(cx - 4, cy - 7, cx - 2, cy - 5, col);
                g.fill(cx + 2, cy - 7, cx + 4, cy - 5, col);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 4, col);
            }
            case "speed-hud" -> {
                g.fill(cx - 7, cy - 3, cx + 7, cy - 1, dim);
                g.fill(cx - 7, cy - 1, cx - 5, cy + 5, col);
                g.fill(cx + 5, cy - 1, cx + 7, cy + 5, col);
                g.fill(cx, cy, cx + 5, cy - 3, col);
                g.fill(cx - 1, cy + 2, cx + 2, cy + 5, col);
            }
            case "entity-counter" -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, col);
                g.fill(cx - 4, cy - 3, cx - 1, cy, bg);
                g.fill(cx + 1, cy - 3, cx + 4, cy, bg);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 5, bg);
            }
            case "saturation-hud" -> {
                g.fill(cx - 5, cy - 3, cx + 5, cy + 5, col);
                g.fill(cx - 3, cy - 5, cx + 3, cy - 3, col);
                g.fill(cx, cy - 7, cx + 1, cy - 5, col);
                g.fill(cx - 3, cy - 1, cx - 1, cy + 1, bg);
            }
            case "light-level-hud" -> {
                g.fill(cx - 2, cy - 1, cx + 2, cy + 7, 0xCCFFFFFF);
                g.fill(cx - 3, cy - 6, cx + 3, cy - 1, col);
                g.fill(cx - 1, cy - 8, cx + 1, cy - 6, col);
            }
            case "player-radar" -> { // Radar rings + ping dot
                g.fill(cx - 7, cy - 7, cx + 7, cy - 6, dim);
                g.fill(cx - 7, cy + 6, cx + 7, cy + 7, dim);
                g.fill(cx - 7, cy - 7, cx - 6, cy + 7, dim);
                g.fill(cx + 6, cy - 7, cx + 7, cy + 7, dim);
                g.fill(cx - 4, cy - 4, cx + 4, cy + 4, dim);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, col);
                g.fill(cx + 3, cy - 5, cx + 5, cy - 3, col);
                g.fill(cx - 5, cy + 2, cx - 3, cy + 4, 0xCCFFFFFF);
            }
            case "gapple-counter" -> { // Classic apple silhouette
                g.fill(cx - 1, cy - 7, cx + 1, cy - 4, 0xCCFFFFFF);
                g.fill(cx + 1, cy - 6, cx + 4, cy - 5, col);
                g.fill(cx - 5, cy - 4, cx + 5, cy + 4, col);
                g.fill(cx - 6, cy - 2, cx + 6, cy + 2, col);
                g.fill(cx - 3, cy + 4, cx + 3, cy + 6, col);
                g.fill(cx - 3, cy - 2, cx - 1, cy, bg);
            }
            case "death-waypoint" -> { // Skull marker
                g.fill(cx - 5, cy - 6, cx + 5, cy + 2, col);
                g.fill(cx - 3, cy + 2, cx + 3, cy + 6, col);
                g.fill(cx - 3, cy - 3, cx - 1, cy, bg);
                g.fill(cx + 1, cy - 3, cx + 3, cy, bg);
                g.fill(cx - 1, cy + 2, cx, cy + 5, bg);
                g.fill(cx + 1, cy + 2, cx + 2, cy + 5, bg);
            }
            case "enchant-preview" -> { // Enchanted book with sparkle
                g.fill(cx - 6, cy - 5, cx + 6, cy + 6, col);
                g.fill(cx - 4, cy - 3, cx + 4, cy + 4, bg);
                g.fill(cx - 2, cy - 1, cx + 2, cy, col);
                g.fill(cx - 2, cy + 1, cx + 1, cy + 2, 0xCCFFFFFF);
                g.fill(cx + 4, cy - 7, cx + 5, cy - 3, col);
                g.fill(cx + 2, cy - 5, cx + 7, cy - 4, col);
            }
            case "kritic-chat" -> { // Speech bubble with dots
                g.fill(cx - 7, cy - 5, cx + 7, cy + 3, col);
                g.fill(cx - 4, cy + 3, cx - 1, cy + 6, col);
                g.fill(cx - 4, cy - 2, cx - 2, cy, bg);
                g.fill(cx - 1, cy - 2, cx + 1, cy, bg);
                g.fill(cx + 2, cy - 2, cx + 4, cy, bg);
            }
            case "doomscroller" -> { // Vertical phone play card
                g.fill(cx - 5, cy - 7, cx + 5, cy + 7, dim);
                g.fill(cx - 5, cy - 7, cx + 5, cy - 6, col);
                g.fill(cx - 5, cy + 6, cx + 5, cy + 7, col);
                g.fill(cx - 5, cy - 7, cx - 4, cy + 7, col);
                g.fill(cx + 4, cy - 7, cx + 5, cy + 7, col);
                g.fill(cx - 2, cy - 3, cx - 1, cy + 3, col);
                g.fill(cx - 1, cy - 2, cx + 1, cy + 2, col);
                g.fill(cx + 1, cy - 1, cx + 3, cy + 1, col);
            }
            case "fps-limiter" -> { // Power / frame gauge
                g.fill(cx - 6, cy - 4, cx + 6, cy + 5, dim);
                g.fill(cx - 6, cy - 4, cx + 6, cy - 3, col);
                g.fill(cx - 6, cy + 4, cx + 6, cy + 5, col);
                g.fill(cx - 6, cy - 4, cx - 5, cy + 5, col);
                g.fill(cx + 5, cy - 4, cx + 6, cy + 5, col);
                g.fill(cx - 1, cy - 6, cx + 1, cy + 1, col);
            }
            case "fast-math-hud" -> { // Turbo bolt
                g.fill(cx, cy - 7, cx + 4, cy - 2, col);
                g.fill(cx - 3, cy - 2, cx + 3, cy, col);
                g.fill(cx - 2, cy, cx + 4, cy + 2, col);
                g.fill(cx - 3, cy + 2, cx + 1, cy + 7, col);
            }
            case "particle-culler" -> { // Clean crossed-out sparkle
                g.fill(cx - 1, cy - 6, cx + 1, cy + 6, dim);
                g.fill(cx - 6, cy - 1, cx + 6, cy + 1, dim);
                for (int i = -6; i <= 6; i++) {
                    g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, col);
                }
            }
            default -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
            }
        }
    }
}
