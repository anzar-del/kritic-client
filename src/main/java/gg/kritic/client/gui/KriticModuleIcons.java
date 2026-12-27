package gg.kritic.client.gui;

import gg.kritic.client.module.KriticModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Unique pixel-art vector icons ("pfp") for every Kritic Client module.
 */
public final class KriticModuleIcons {
    private KriticModuleIcons() {}

    public static void drawIcon(GuiGraphicsExtractor g, KriticModule mod, int cx, int cy) {
        int col = mod.enabled ? 0xFF4ADE80 : 0xFF7B8796;
        int dim = mod.enabled ? 0x444ADE80 : 0x229AA4B2;
        int bg = mod.enabled ? 0xFF14241B : 0xFF1D222B;

        switch (mod.id) {
            case "sodium-pipeline" -> { // Isometric chunk cube
                g.fill(cx - 7, cy - 3, cx + 7, cy + 7, dim);
                g.fill(cx - 7, cy - 6, cx + 7, cy - 2, col);
                g.fill(cx - 7, cy - 2, cx, cy + 7, mod.enabled ? 0xFF2EB864 : 0xFF5D6875);
                g.fill(cx, cy - 2, cx + 7, cy + 7, col);
                g.fill(cx - 7, cy - 6, cx + 7, cy - 5, 0xFFE2E8F0);
            }
            case "entity-culling" -> { // Eye icon
                g.fill(cx - 8, cy - 2, cx + 8, cy + 2, dim);
                g.fill(cx - 6, cy - 4, cx + 6, cy + 4, dim);
                g.fill(cx - 8, cy, cx - 6, cy + 1, col);
                g.fill(cx + 6, cy, cx + 8, cy + 1, col);
                g.fill(cx - 6, cy - 4, cx + 6, cy - 3, col);
                g.fill(cx - 6, cy + 3, cx + 6, cy + 4, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF0E1116);
            }
            case "immediate-batch" -> { // Stacked layers
                g.fill(cx - 8, cy + 3, cx + 8, cy + 6, col);
                g.fill(cx - 6, cy - 1, cx + 6, cy + 2, mod.enabled ? 0xAA4ADE80 : 0x887B8796);
                g.fill(cx - 4, cy - 5, cx + 4, cy - 2, 0xFFE2E8F0);
            }
            case "iris-shaders" -> { // Rainbow prism triangle
                g.fill(cx - 8, cy + 4, cx + 8, cy + 6, 0xFF60A5FA);
                g.fill(cx - 6, cy + 1, cx + 6, cy + 4, 0xFF4ADE80);
                g.fill(cx - 4, cy - 2, cx + 4, cy + 1, 0xFFFACC15);
                g.fill(cx - 2, cy - 5, cx + 2, cy - 2, 0xFFF87171);
            }
            case "fullbright" -> { // Glowing sun
                int sun = mod.enabled ? 0xFFFACC15 : col;
                g.fill(cx - 4, cy - 4, cx + 4, cy + 4, sun);
                g.fill(cx - 1, cy - 8, cx + 1, cy - 5, sun);
                g.fill(cx - 1, cy + 5, cx + 1, cy + 8, sun);
                g.fill(cx - 8, cy - 1, cx - 5, cy + 1, sun);
                g.fill(cx + 5, cy - 1, cx + 8, cy + 1, sun);
            }
            case "time-changer" -> { // Half sun / crescent moon
                g.fill(cx - 5, cy - 5, cx + 5, cy + 5, mod.enabled ? 0xFF60A5FA : col);
                g.fill(cx - 1, cy - 4, cx + 6, cy + 4, bg);
                g.fill(cx + 3, cy - 6, cx + 5, cy - 4, 0xFFFACC15);
            }
            case "motion-blur" -> { // Three trailing speed squares
                g.fill(cx - 9, cy - 4, cx - 3, cy + 4, dim);
                g.fill(cx - 4, cy - 4, cx + 2, cy + 4, mod.enabled ? 0xAA4ADE80 : 0x777B8796);
                g.fill(cx + 1, cy - 4, cx + 7, cy + 4, col);
            }
            case "block-outline" -> { // Wireframe cube corners
                g.fill(cx - 7, cy - 7, cx - 3, cy - 6, col);
                g.fill(cx - 7, cy - 7, cx - 6, cy - 3, col);
                g.fill(cx + 3, cy - 7, cx + 7, cy - 6, col);
                g.fill(cx + 6, cy - 7, cx + 7, cy - 3, col);
                g.fill(cx - 7, cy + 6, cx - 3, cy + 7, col);
                g.fill(cx - 7, cy + 3, cx - 6, cy + 7, col);
                g.fill(cx + 3, cy + 6, cx + 7, cy + 7, col);
                g.fill(cx + 6, cy + 3, cx + 7, cy + 7, col);
            }
            case "item-physics" -> { // Tilted dropped item on ground line
                g.fill(cx - 9, cy + 5, cx + 9, cy + 6, 0x88FFFFFF);
                g.fill(cx - 5, cy + 1, cx + 5, cy + 5, col);
                g.fill(cx - 3, cy - 1, cx + 3, cy + 1, 0xFFE2E8F0);
            }
            case "ferrite-core" -> { // Compact RAM stick
                g.fill(cx - 9, cy - 3, cx + 9, cy + 3, col);
                g.fill(cx - 7, cy - 2, cx - 4, cy + 1, bg);
                g.fill(cx - 2, cy - 2, cx + 1, cy + 1, bg);
                g.fill(cx + 3, cy - 2, cx + 6, cy + 1, bg);
                g.fill(cx - 7, cy + 3, cx - 5, cy + 5, 0xFFFACC15);
                g.fill(cx - 1, cy + 3, cx + 1, cy + 5, 0xFFFACC15);
                g.fill(cx + 5, cy + 3, cx + 7, cy + 5, 0xFFFACC15);
            }
            case "lithium-logic" -> { // Lightning bolt
                g.fill(cx - 1, cy - 8, cx + 4, cy - 3, col);
                g.fill(cx - 4, cy - 3, cx + 3, cy, col);
                g.fill(cx - 2, cy, cx + 5, cy + 3, col);
                g.fill(cx - 3, cy + 3, cx + 1, cy + 8, col);
            }
            case "gc-tuner" -> { // Smooth waveform line
                g.fill(cx - 9, cy + 2, cx - 5, cy + 3, col);
                g.fill(cx - 5, cy - 4, cx - 3, cy + 3, col);
                g.fill(cx - 3, cy - 4, cx, cy + 5, col);
                g.fill(cx, cy - 1, cx + 9, cy, col);
            }
            case "ram-hud" -> { // Memory bars gauge
                g.fill(cx - 8, cy - 5, cx + 8, cy + 5, dim);
                g.fill(cx - 6, cy + 1, cx - 3, cy + 4, col);
                g.fill(cx - 2, cy - 1, cx + 1, cy + 4, col);
                g.fill(cx + 2, cy - 3, cx + 5, cy + 4, 0xFF5EEAD4);
            }
            case "frame-time-hud" -> { // Oscilloscope pulse
                g.fill(cx - 9, cy - 6, cx + 9, cy + 6, dim);
                g.fill(cx - 8, cy, cx - 3, cy + 1, col);
                g.fill(cx - 3, cy - 4, cx - 2, cy + 1, col);
                g.fill(cx - 2, cy - 4, cx, cy + 4, col);
                g.fill(cx, cy, cx + 8, cy + 1, col);
            }
            case "hit-color" -> { // Heart splash / flash
                int red = mod.enabled ? 0xFFF87171 : col;
                g.fill(cx - 6, cy - 4, cx - 1, cy + 1, red);
                g.fill(cx + 1, cy - 4, cx + 6, cy + 1, red);
                g.fill(cx - 5, cy + 1, cx + 5, cy + 3, red);
                g.fill(cx - 3, cy + 3, cx + 3, cy + 5, red);
                g.fill(cx - 1, cy + 5, cx + 1, cy + 6, red);
            }
            case "low-fire" -> { // Flame icon
                int fire = mod.enabled ? 0xFFFB923C : col;
                g.fill(cx - 5, cy, cx + 5, cy + 6, fire);
                g.fill(cx - 3, cy - 3, cx + 3, cy, fire);
                g.fill(cx - 1, cy - 6, cx + 1, cy - 3, fire);
                g.fill(cx - 2, cy + 2, cx + 2, cy + 5, 0xFFFACC15);
            }
            case "toggle-sprint" -> { // Winged sprint chevrons
                g.fill(cx - 7, cy - 4, cx - 4, cy + 4, dim);
                g.fill(cx - 2, cy - 5, cx, cy + 5, col);
                g.fill(cx + 2, cy - 4, cx + 4, cy + 4, col);
                g.fill(cx + 4, cy - 2, cx + 7, cy + 2, col);
            }
            case "freelook" -> { // 360 camera ring
                g.fill(cx - 7, cy - 5, cx + 7, cy - 4, col);
                g.fill(cx - 7, cy + 4, cx + 7, cy + 5, col);
                g.fill(cx - 7, cy - 5, cx - 6, cy + 5, col);
                g.fill(cx + 6, cy - 5, cx + 7, cy + 5, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFF5EEAD4);
            }
            case "combo-counter" -> { // Crossed swords / X hit
                for (int i = -6; i <= 6; i++) {
                    g.fill(cx + i, cy + i, cx + i + 2, cy + i + 2, col);
                    g.fill(cx + i, cy - i, cx + i + 2, cy - i + 2, 0xFF5EEAD4);
                }
            }
            case "tnt-timer" -> { // Red TNT block with white band
                int red = mod.enabled ? 0xFFEF4444 : col;
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, red);
                g.fill(cx - 6, cy - 2, cx + 6, cy + 2, 0xFFF2F4F7);
                g.fill(cx - 4, cy - 1, cx - 2, cy + 1, 0xFF0E1116);
                g.fill(cx, cy - 1, cx + 1, cy + 1, 0xFF0E1116);
                g.fill(cx + 3, cy - 1, cx + 5, cy + 1, 0xFF0E1116);
            }
            case "particle-multiplier" -> { // Sparkle stars
                g.fill(cx - 1, cy - 7, cx + 1, cy + 1, col);
                g.fill(cx - 4, cy - 4, cx + 4, cy - 2, col);
                g.fill(cx + 3, cy + 1, cx + 5, cy + 6, 0xFFFACC15);
                g.fill(cx + 1, cy + 3, cx + 7, cy + 4, 0xFFFACC15);
                g.fill(cx - 6, cy + 2, cx - 3, cy + 5, 0xFF5EEAD4);
            }
            case "nametag-tweaks" -> { // Tag badge
                g.fill(cx - 8, cy - 4, cx + 8, cy + 4, dim);
                g.fill(cx - 8, cy - 4, cx + 8, cy - 3, col);
                g.fill(cx - 5, cy - 1, cx + 5, cy + 1, 0xFFF2F4F7);
            }
            case "totem-counter" -> { // Golden Totem of Undying
                int gold = mod.enabled ? 0xFFFACC15 : col;
                g.fill(cx - 3, cy - 6, cx + 3, cy, gold);
                g.fill(cx - 6, cy - 2, cx + 6, cy + 1, gold);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 6, gold);
                g.fill(cx - 2, cy - 4, cx - 1, cy - 2, 0xFF4ADE80);
                g.fill(cx + 1, cy - 4, cx + 2, cy - 2, 0xFF4ADE80);
            }
            case "pearl-counter" -> { // Ender Pearl orb
                int teal = mod.enabled ? 0xFF14B8A6 : col;
                g.fill(cx - 5, cy - 5, cx + 5, cy + 5, teal);
                g.fill(cx - 6, cy - 3, cx + 6, cy + 3, teal);
                g.fill(cx - 3, cy - 6, cx + 3, cy + 6, teal);
                g.fill(cx - 2, cy - 3, cx + 1, cy - 1, 0xFF99F6E4);
            }
            case "target-hud" -> { // Target bullseye
                g.fill(cx - 7, cy - 7, cx + 7, cy - 6, col);
                g.fill(cx - 7, cy + 6, cx + 7, cy + 7, col);
                g.fill(cx - 7, cy - 7, cx - 6, cy + 7, col);
                g.fill(cx + 6, cy - 7, cx + 7, cy + 7, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFF87171);
            }
            case "hud-suite" -> { // Mini HUD layout window
                g.fill(cx - 9, cy - 6, cx + 9, cy + 6, dim);
                g.fill(cx - 9, cy - 6, cx + 9, cy - 5, col);
                g.fill(cx - 7, cy - 3, cx - 2, cy - 1, col);
                g.fill(cx + 2, cy - 3, cx + 7, cy + 1, 0xFF5EEAD4);
                g.fill(cx - 7, cy + 2, cx + 2, cy + 4, 0xFFF2F4F7);
            }
            case "smooth-zoom" -> { // Spyglass / magnifying glass
                g.fill(cx - 6, cy - 6, cx + 2, cy + 2, dim);
                g.fill(cx - 6, cy - 6, cx + 2, cy - 5, col);
                g.fill(cx - 6, cy + 1, cx + 2, cy + 2, col);
                g.fill(cx - 6, cy - 6, cx - 5, cy + 2, col);
                g.fill(cx + 1, cy - 6, cx + 2, cy + 2, col);
                g.fill(cx + 2, cy + 2, cx + 7, cy + 7, col);
            }
            case "waypoints" -> { // Diamond pin
                g.fill(cx - 1, cy - 7, cx + 1, cy + 7, col);
                g.fill(cx - 3, cy - 5, cx + 3, cy + 5, col);
                g.fill(cx - 5, cy - 3, cx + 5, cy + 3, col);
                g.fill(cx - 7, cy - 1, cx + 7, cy + 1, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFF0E1116);
            }
            case "armor-status" -> { // Diamond chestplate
                int armor = mod.enabled ? 0xFF5EEAD4 : col;
                g.fill(cx - 7, cy - 6, cx - 3, cy - 3, armor);
                g.fill(cx + 3, cy - 6, cx + 7, cy - 3, armor);
                g.fill(cx - 8, cy - 3, cx + 8, cy + 1, armor);
                g.fill(cx - 5, cy + 1, cx + 5, cy + 6, armor);
                g.fill(cx - 2, cy - 3, cx + 2, cy - 1, bg);
            }
            case "potion-effects" -> { // Potion flask
                int pot = mod.enabled ? 0xFFC084FC : col;
                g.fill(cx - 2, cy - 7, cx + 2, cy - 3, 0xFFE2E8F0);
                g.fill(cx - 4, cy - 3, cx + 4, cy, pot);
                g.fill(cx - 6, cy, cx + 6, cy + 6, pot);
                g.fill(cx - 3, cy + 1, cx - 1, cy + 4, 0x88FFFFFF);
            }
            case "direction-hud" -> { // Compass bar
                g.fill(cx - 9, cy - 3, cx + 9, cy + 3, dim);
                g.fill(cx - 9, cy + 2, cx + 9, cy + 3, col);
                g.fill(cx - 1, cy - 5, cx + 1, cy + 2, 0xFFF87171);
                g.fill(cx - 6, cy - 1, cx - 4, cy + 1, 0xFFF2F4F7);
                g.fill(cx + 4, cy - 1, cx + 6, cy + 1, 0xFFF2F4F7);
            }
            case "crosshair-editor" -> { // Crisp crosshair reticle
                g.fill(cx, cy - 7, cx + 1, cy - 2, col);
                g.fill(cx, cy + 3, cx + 1, cy + 8, col);
                g.fill(cx - 7, cy, cx - 2, cy + 1, col);
                g.fill(cx + 3, cy, cx + 8, cy + 1, col);
                g.fill(cx, cy, cx + 1, cy + 1, 0xFFF87171);
            }
            case "scoreboard-editor" -> { // Sidebar card
                g.fill(cx - 6, cy - 7, cx + 6, cy + 7, dim);
                g.fill(cx - 6, cy - 7, cx + 6, cy - 5, col);
                g.fill(cx - 4, cy - 2, cx + 3, cy - 1, 0xFFF2F4F7);
                g.fill(cx - 4, cy + 1, cx + 2, cy + 2, 0xFFF2F4F7);
                g.fill(cx - 4, cy + 4, cx + 4, cy + 5, 0xFFF87171);
            }
            case "auto-gg" -> { // Speech bubble with sparkles
                g.fill(cx - 8, cy - 6, cx + 8, cy + 3, col);
                g.fill(cx - 5, cy + 3, cx - 2, cy + 6, col);
                g.fill(cx - 5, cy - 2, cx - 1, cy, bg);
                g.fill(cx + 1, cy - 2, cx + 5, cy, bg);
            }
            case "chat-utilities" -> { // Chat lines icon
                g.fill(cx - 8, cy - 6, cx + 8, cy + 4, dim);
                g.fill(cx - 6, cy - 3, cx + 6, cy - 2, col);
                g.fill(cx - 6, cy, cx + 4, cy + 1, 0xFFF2F4F7);
                g.fill(cx - 6, cy + 3, cx + 2, cy + 4, 0xFF9AA4B2);
            }
            case "clock-hud" -> { // Analog clock face
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 6, cy + 5, cx + 6, cy + 6, col);
                g.fill(cx - 6, cy - 6, cx - 5, cy + 6, col);
                g.fill(cx + 5, cy - 6, cx + 6, cy + 6, col);
                g.fill(cx, cy - 4, cx + 1, cy + 1, 0xFFF2F4F7);
                g.fill(cx, cy, cx + 4, cy + 1, col);
            }
            case "biome-hud" -> { // Pixel pine tree
                g.fill(cx - 1, cy + 2, cx + 1, cy + 7, 0xFFA16207);
                g.fill(cx - 6, cy + 1, cx + 6, cy + 3, col);
                g.fill(cx - 4, cy - 3, cx + 4, cy + 1, col);
                g.fill(cx - 2, cy - 7, cx + 2, cy - 3, col);
            }
            case "server-ip-hud" -> { // Globe / network node
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, 0xFF60A5FA);
                g.fill(cx - 6, cy + 5, cx + 6, cy + 6, 0xFF60A5FA);
                g.fill(cx - 6, cy - 1, cx + 6, cy, 0xFF60A5FA);
                g.fill(cx - 1, cy - 6, cx + 1, cy + 6, 0xFF60A5FA);
            }
            case "day-counter" -> { // Calendar page
                g.fill(cx - 6, cy - 5, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 5, cx + 6, cy - 2, 0xFFFACC15);
                g.fill(cx - 4, cy - 7, cx - 2, cy - 5, 0xFFF2F4F7);
                g.fill(cx + 2, cy - 7, cx + 4, cy - 5, 0xFFF2F4F7);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 4, col);
            }
            case "speed-hud" -> { // Speedometer arc
                g.fill(cx - 7, cy - 3, cx + 7, cy - 1, dim);
                g.fill(cx - 7, cy - 1, cx - 5, cy + 5, col);
                g.fill(cx + 5, cy - 1, cx + 7, cy + 5, 0xFFF87171);
                g.fill(cx, cy, cx + 5, cy - 3, 0xFFF2F4F7);
                g.fill(cx - 1, cy + 2, cx + 2, cy + 5, col);
            }
            case "entity-counter" -> { // Mini mob face
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, col);
                g.fill(cx - 4, cy - 3, cx - 1, cy, bg);
                g.fill(cx + 1, cy - 3, cx + 4, cy, bg);
                g.fill(cx - 2, cy + 1, cx + 2, cy + 5, bg);
            }
            case "saturation-hud" -> { // Golden apple / food bar
                int food = mod.enabled ? 0xFFF59E0B : col;
                g.fill(cx - 5, cy - 3, cx + 5, cy + 5, food);
                g.fill(cx - 3, cy - 5, cx + 3, cy - 3, food);
                g.fill(cx, cy - 7, cx + 1, cy - 5, 0xFF4ADE80);
                g.fill(cx - 3, cy - 1, cx - 1, cy + 1, 0x88FFFFFF);
            }
            case "light-level-hud" -> { // Torch / bulb
                int light = mod.enabled ? 0xFFFACC15 : col;
                g.fill(cx - 2, cy - 1, cx + 2, cy + 7, 0xFFA16207);
                g.fill(cx - 3, cy - 6, cx + 3, cy - 1, light);
                g.fill(cx - 1, cy - 8, cx + 1, cy - 6, 0xFFFFFFFF);
            }
            default -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, dim);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, col);
                g.fill(cx - 2, cy - 2, cx + 2, cy + 2, col);
            }
        }
    }
}
