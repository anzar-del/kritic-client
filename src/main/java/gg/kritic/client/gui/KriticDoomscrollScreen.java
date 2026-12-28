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
 * Frameless, borderless, cornerless, resizable & draggable YouTube Shorts HUD
 * rendered INSIDE the exact same Minecraft window (powered by MCEF Modern).
 *  - Zero external browser windows
 *  - Zero borders, zero corners, edge-to-edge live HD YouTube Shorts video
 *  - Hover-only translucent controls (drag to move, pin over gameplay, reload, home, close)
 *  - Smooth drag-to-resize from any edge or bottom-right corner (persisted in config)
 *  - Real infinite YouTube Shorts scrolling directly on the player's Wi-Fi
 */
public class KriticDoomscrollScreen extends Screen {
    private static final int MIN_W = 120;
    private static final int MIN_H = 180;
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
        pw = Math.max(MIN_W, Math.min(this.width, config.shortsW));
        ph = Math.max(MIN_H, Math.min(this.height, config.shortsH));
        px = Math.round(config.shortsX * Math.max(1, this.width - pw));
        py = Math.round(config.shortsY * Math.max(1, this.height - ph));
        clampGeometry();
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

    private void clampGeometry() {
        pw = Math.max(MIN_W, Math.min(this.width, pw));
        ph = Math.max(MIN_H, Math.min(this.height, ph));
        px = Math.max(0, Math.min(Math.max(0, this.width - pw), px));
        py = Math.max(0, Math.min(Math.max(0, this.height - ph), py));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Completely transparent backdrop — gameplay stays visible right behind the frameless Short!
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        KriticShortsBrowser.ensureStarted(pw, ph);

        // Edge-to-edge pure frameless live YouTube Shorts texture (NO border, NO corner frame)
        boolean drewVideo = KriticShortsBrowser.renderTexture(g, px, py, pw, ph);
        if (!drewVideo) {
            // Subtle dark translucent surface ONLY while the engine downloads/buffers its first frame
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

        // Hover-only ultra-clean translucent control strip (zero clutter while watching)
        boolean hovering = mouseX >= px - EDGE_GRAB && mouseX <= px + pw + EDGE_GRAB
                && mouseY >= py - EDGE_GRAB && mouseY <= py + ph + EDGE_GRAB;

        if (hovering || draggingMove || isResizing() || !drewVideo) {
            // Top subtle fade bar with drag grip + minimal icon controls
            g.fill(px, py, px + pw, py + TOP_BAR_H, 0x99080A0E);

            int cx = px + pw - 4;

            // Close (×)
            cx -= 15;
            boolean hClose = hit(mouseX, mouseY, cx, py + 2, 15, 14);
            if (hClose) g.fill(cx, py + 2, cx + 15, py + 16, 0xCCEF4444);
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
            boolean hRel = hit(mouseX, mouseY, cx, py + 2, 14, 14);
            if (hRel) g.fill(cx, py + 2, cx + 14, py + 16, 0x55FFFFFF);
            g.text(font, "↻", cx + 3, py + 5, 0xFFE2E8F0, false);

            // Feed Home (⌂)
            cx -= 16;
            boolean hHome = hit(mouseX, mouseY, cx, py + 2, 14, 14);
            if (hHome) g.fill(cx, py + 2, cx + 14, py + 16, 0x55FFFFFF);
            g.text(font, "⌂", cx + 3, py + 5, 0xFFE2E8F0, false);

            // Subtle drag dots on left
            g.text(font, "⋮⋮", px + 5, py + 5, 0xAAFFFFFF, false);

            // Tiny corner resize indicator (bottom-right only, appears only on hover)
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
            // Check top hover bar controls first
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
                // Drag anywhere else on the top bar to move the frameless HUD
                draggingMove = true;
                dragOffX = (int) mx - px;
                dragOffY = (int) my - py;
                return true;
            }

            // Check edges/corners for smooth resizing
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

        // Click inside the video passes straight to real YouTube Shorts
        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.setFocus(true);
            KriticShortsBrowser.mouseClicked(event, doubleClick, px, py);
            return true;
        }

        // Clicking outside closes cleanly (keeps playing as HUD if pinned!)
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
            clampGeometry();
            return true;
        }

        if (isResizing()) {
            int dx = (int) mx - resizeStartX;
            int dy = (int) my - resizeStartY;
            if (resizingRight) {
                pw = Math.max(MIN_W, Math.min(this.width - origX, origW + dx));
            }
            if (resizingBottom) {
                ph = Math.max(MIN_H, Math.min(this.height - origY, origH + dy));
            }
            if (resizingLeft) {
                int newW = Math.max(MIN_W, origW - dx);
                int newX = origX + (origW - newW);
                if (newX < 0) {
                    newW += newX;
                    newX = 0;
                }
                px = newX;
                pw = Math.max(MIN_W, newW);
            }
            if (resizingTop) {
                int newH = Math.max(MIN_H, origH - dy);
                int newY = origY + (origH - newH);
                if (newY < 0) {
                    newH += newY;
                    newY = 0;
                }
                py = newY;
                ph = Math.max(MIN_H, newH);
            }
            clampGeometry();
            KriticShortsBrowser.resize(pw, ph);
            return true;
        }

        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.mouseMoved(mx, my, px, py);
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
            KriticShortsBrowser.resize(pw, ph);
            return true;
        }
        KriticShortsBrowser.mouseReleased(event, px, py);
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (hit(x, y, px, py, pw, ph)) {
            KriticShortsBrowser.mouseMoved(x, y, px, py);
        }
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (hit(mx, my, px, py, pw, ph)) {
            KriticShortsBrowser.mouseScrolled(mx, my, vAmount, px, py);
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
