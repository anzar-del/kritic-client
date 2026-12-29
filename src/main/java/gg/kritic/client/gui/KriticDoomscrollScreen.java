package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.shorts.KriticShortsBrowser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Frameless, borderless, cornerless, 9:16-locked resizable & draggable YouTube Shorts HUD
 * rendered INSIDE the exact same Minecraft window (powered by MCEF Modern).
 *  - Locked strictly to true 9:16 portrait ratio in both windowed and fullscreen modes
 *  - Zero external browser windows, zero borders, zero corners
 *  - Hover-only translucent controls (drag to move, pin over gameplay, reload, home, close)
 *  - Smooth aspect-locked resize from any edge or corner (persisted in config)
 */
public class KriticDoomscrollScreen extends Screen {
    private static final int MIN_H = 160;
    private static final int EDGE_GRAB = 7;
    private static final int TOP_BAR_H = 18;

    private final KriticConfig config;
    private final Screen parent;

    private int px;
    private int py;
    private int pw;
    private int ph;

    private boolean draggingMove = false;
    private int dragOffX = 0;
    private int dragOffY = 0;

    private boolean resizingRight = false;
    private boolean resizingBottom = false;
    private boolean resizingLeft = false;
    private boolean resizingTop = false;
    private int resizeStartX = 0;
    private int resizeStartY = 0;
    private int origX = 0;
    private int origY = 0;
    private int origW = 0;
    private int origH = 0;

    public KriticDoomscrollScreen(KriticConfig config, Screen parent) {
        super(Component.literal("Shorts"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        loadGeometry();
        KriticShortsBrowser.ensureStarted(pw, ph);
        KriticShortsBrowser.setFocus(true);
    }

    @Override
    public void tick() {
        super.tick();
        KriticShortsBrowser.ensureStarted(pw, ph);
    }

    private void loadGeometry() {
        int[] sized = KriticShortsBrowser.fit9x16(config.shortsH, MIN_H, this.width, this.height);
        pw = sized[0];
        ph = sized[1];
        px = Math.round(config.shortsX * Math.max(1, this.width - pw));
        py = Math.round(config.shortsY * Math.max(1, this.height - ph));
        clampPosition();
    }

    private void saveGeometry() {
        int maxX = Math.max(1, this.width - pw);
        int maxY = Math.max(1, this.height - ph);
        config.shortsX = Math.max(0f, Math.min(1f, px / (float) maxX));
        config.shortsY = Math.max(0f, Math.min(1f, py / (float) maxY));
        config.shortsW = pw;
        config.shortsH = ph;
        config.save();
    }

    private void clampPosition() {
        px = Math.max(0, Math.min(Math.max(0, this.width - pw), px));
        py = Math.max(0, Math.min(Math.max(0, this.height - ph), py));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Transparent backdrop — gameplay stays visible right behind the frameless 9:16 Short
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Always stay exact 9:16 even after Minecraft window toggle / fullscreen resize
        int[] fitted = KriticShortsBrowser.fit9x16(ph, MIN_H, this.width, this.height);
        if (fitted[0] != pw || fitted[1] != ph) {
            pw = fitted[0];
            ph = fitted[1];
            clampPosition();
            KriticShortsBrowser.syncResolution(pw);
        }

        KriticShortsBrowser.ensureStarted(pw, ph);

        // Edge-to-edge pure frameless 9:16 live YouTube Shorts texture (NO border, NO corner frame)
        boolean drewVideo = KriticShortsBrowser.renderTexture(g, px, py, pw, ph);
        if (!drewVideo) {
            g.fill(px, py, px + pw, py + ph, 0xCC0A0C10);
            String status = KriticShortsBrowser.getStatusText();
            String trimmed = font.plainSubstrByWidth(status, Math.max(40, pw - 16));
            g.text(font, trimmed, px + (pw - font.width(trimmed)) / 2, py + ph / 2 - 6, 0xFFE2E8F0, true);

            float progress = KriticShortsBrowser.getProgress();
            if (progress >= 0f && progress < 1f) {
                int barW = Math.max(40, pw - 36);
                int bx = px + (pw - barW) / 2;
                int by = py + ph / 2 + 8;
                g.fill(bx, by, bx + barW, by + 3, 0x44FFFFFF);
                g.fill(bx, by, bx + Math.round(barW * progress), by + 3, 0xFFEF4444);
            }
        }

        // Hover-only ultra-clean translucent control strip
        boolean hovering = mouseX >= px - EDGE_GRAB && mouseX <= px + pw + EDGE_GRAB
                && mouseY >= py - EDGE_GRAB && mouseY <= py + ph + EDGE_GRAB;

        if (hovering || draggingMove || isResizing() || !drewVideo) {
            g.fill(px, py, px + pw, py + TOP_BAR_H, 0x99080A0E);

            int cx = px + pw - 4;

            // Close (×)
            cx -= 15;
            if (hit(mouseX, mouseY, cx, py + 2, 15, 14)) g.fill(cx, py + 2, cx + 15, py + 16, 0xCCEF4444);
            g.text(font, "×", cx + 5, py + 5, 0xFFFFFFFF, true);

            // Pin as live In-Game HUD
            cx -= 28;
            boolean hPin = hit(mouseX, mouseY, cx, py + 2, 26, 14);
            if (config.shortsHudPinned || hPin) {
                g.fill(cx, py + 2, cx + 26, py + 16, config.shortsHudPinned ? 0xCC3B82F6 : 0x55FFFFFF);
            }
            g.text(font, config.shortsHudPinned ? "PIN" : "pin", cx + 5, py + 5,
                    config.shortsHudPinned ? 0xFFFFFFFF : 0xFFCBD5E1, config.shortsHudPinned);

            // Reload (↻)
            cx -= 16;
            if (hit(mouseX, mouseY, cx, py + 2, 14, 14)) g.fill(cx, py + 2, cx + 14, py + 16, 0x55FFFFFF);
            g.text(font, "↻", cx + 3, py + 5, 0xFFE2E8F0, false);

            // Feed Home (⌂)
            cx -= 16;
            if (hit(mouseX, mouseY, cx, py + 2, 14, 14)) g.fill(cx, py + 2, cx + 14, py + 16, 0x55FFFFFF);
            g.text(font, "⌂", cx + 3, py + 5, 0xFFE2E8F0, false);

            // Subtle drag grip on left
            g.text(font, "⋮⋮", px + 5, py + 5, 0xAAFFFFFF, false);

            // Tiny corner resize indicator (appears only on hover)
            g.fill(px + pw - 9, py + ph - 2, px + pw - 1, py + ph - 1, 0xAAFFFFFF);
            g.fill(px + pw - 2, py + ph - 9, px + pw - 1, py + ph - 1, 0xAAFFFFFF);
        }

        if (hovering && !isResizing() && !draggingMove && mouseY > py + TOP_BAR_H) {
            KriticShortsBrowser.applyCursor(g);
        }
    }

    private boolean isResizing() {
        return resizingLeft || resizingRight || resizingTop || resizingBottom;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int btn = event.button();

        if (btn == 0) {
            if (hit(mx, my, px, py, pw, TOP_BAR_H)) {
                int cx = px + pw - 4;
                cx -= 15;
                if (hit(mx, my, cx, py + 2, 15, 14)) {
                    onClose();
                    return true;
                }
                cx -= 28;
                if (hit(mx, my, cx, py + 2, 26, 14)) {
                    config.shortsHudPinned = !config.shortsHudPinned;
                    config.save();
                    return true;
                }
                cx -= 16;
                if (hit(mx, my, cx, py + 2, 14, 14)) {
                    KriticShortsBrowser.reload();
                    return true;
                }
                cx -= 16;
                if (hit(mx, my, cx, py + 2, 14, 14)) {
                    KriticShortsBrowser.loadUrl(KriticShortsBrowser.INFINITE_SHORTS_URL);
                    return true;
                }
                draggingMove = true;
                dragOffX = (int) mx - px;
                dragOffY = (int) my - py;
                return true;
            }

            boolean nearLeft = Math.abs(mx - px) <= EDGE_GRAB && my >= py - EDGE_GRAB && my <= py + ph + EDGE_GRAB;
            boolean nearRight = Math.abs(mx - (px + pw)) <= EDGE_GRAB && my >= py - EDGE_GRAB && my <= py + ph + EDGE_GRAB;
            boolean nearTop = Math.abs(my - py) <= EDGE_GRAB && mx >= px - EDGE_GRAB && mx <= px + pw + EDGE_GRAB;
            boolean nearBottom = Math.abs(my - (py + ph)) <= EDGE_GRAB && mx >= px - EDGE_GRAB && mx <= px + pw + EDGE_GRAB;
            if (nearLeft || nearRight || nearTop || nearBottom) {
                resizingLeft = nearLeft;
                resizingRight = nearRight;
                resizingTop = nearTop;
                resizingBottom = nearBottom;
                resizeStartX = (int) mx;
                resizeStartY = (int) my;
                origX = px;
                origY = py;
                origW = pw;
                origH = ph;
                return true;
            }
        }

        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.setFocus(true);
            KriticShortsBrowser.mouseClicked(event, doubleClick, px, py, pw, ph);
            return true;
        }

        if (btn == 0 && !hit(mx, my, px, py, pw, ph)) {
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mx = event.x();
        double my = event.y();

        if (draggingMove) {
            px = (int) mx - dragOffX;
            py = (int) my - dragOffY;
            clampPosition();
            return true;
        }

        if (isResizing()) {
            int dx = (int) mx - resizeStartX;
            int dy = (int) my - resizeStartY;

            // Compute desired height while keeping exact 9:16 video + side button rail ratio
            int desiredH = origH;
            if (resizingBottom && !resizingTop) {
                desiredH = origH + dy;
            } else if (resizingTop && !resizingBottom) {
                desiredH = origH - dy;
            } else if (resizingRight) {
                desiredH = Math.round((origW + dx) * KriticShortsBrowser.FRAME_H_OVER_W);
            } else if (resizingLeft) {
                desiredH = Math.round((origW - dx) * KriticShortsBrowser.FRAME_H_OVER_W);
            }

            int maxAvailW = resizingLeft ? (origX + origW) : (this.width - origX);
            int maxAvailH = resizingTop ? (origY + origH) : (this.height - origY);
            int[] fitted = KriticShortsBrowser.fit9x16(desiredH, MIN_H, maxAvailW, maxAvailH);
            pw = fitted[0];
            ph = fitted[1];

            if (resizingLeft) {
                px = origX + origW - pw;
            }
            if (resizingTop) {
                py = origY + origH - ph;
            }
            clampPosition();
            KriticShortsBrowser.syncResolution(pw);
            return true;
        }

        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.mouseMoved(mx, my, px, py, pw, ph);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingMove || isResizing()) {
            draggingMove = false;
            resizingLeft = false;
            resizingRight = false;
            resizingTop = false;
            resizingBottom = false;
            saveGeometry();
            KriticShortsBrowser.syncResolution(pw);
            return true;
        }
        KriticShortsBrowser.mouseReleased(event, px, py, pw, ph);
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (hit(x, y, px, py, pw, ph)) {
            KriticShortsBrowser.mouseMoved(x, y, px, py, pw, ph);
        }
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.mouseScrolled(mx, my, vAmount, px, py, pw, ph);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_DOWN) {
            KriticShortsBrowser.nextShort();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_UP) {
            KriticShortsBrowser.prevShort();
            return true;
        }
        KriticShortsBrowser.keyPressed(event);
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        KriticShortsBrowser.keyReleased(event);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        KriticShortsBrowser.charTyped(event);
        return true;
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        saveGeometry();
        if (!config.shortsHudPinned) {
            KriticShortsBrowser.close();
        }
        if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
