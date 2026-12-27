package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.hud.KriticHudOverlay.HudBox;
import gg.kritic.client.module.ModuleRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * In-game drag, resize, and magnetic snap HUD layout editor for Minecraft 26.2.
 * Uses GuiGraphicsExtractor, Matrix3x2fStack, and MouseButtonEvent.
 */
public class KriticHudEditorScreen extends Screen {
    private static final int BACKDROP = 0x5506080B;
    private static final int PANEL_BG = 0xEB0E1116;
    private static final int BTN_BG = 0xFF171C24;
    private static final int BTN_HOVER = 0xFF212936;
    private static final int BORDER = 0x33FFFFFF;
    private static final int ACCENT = 0xFF4ADE80;
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF9AA4B2;

    private static final int SNAP_THRESHOLD = 6;
    private static final int EDGE_MARGIN = 6;
    private static final float MIN_SCALE = 0.5f;
    private static final float MAX_SCALE = 2.5f;
    private static final int HANDLE_SIZE = 7;

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;
    private final Screen parent;

    private String selectedId = null;
    private String draggingId = null;
    private String resizingId = null;

    private double dragOffsetX = 0;
    private double dragOffsetY = 0;
    private double resizeStartX = 0;
    private double resizeStartY = 0;
    private float resizeStartScale = 1.0f;
    private float resizeBaseW = 40f;
    private float resizeBaseH = 20f;

    private Integer snapGuideX = null;
    private Integer snapGuideY = null;

    public KriticHudEditorScreen(KriticConfig config, ModuleRegistry registry, KriticHudOverlay hudOverlay, Screen parent) {
        super(Component.literal("Kritic HUD Editor"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
        this.parent = parent;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, BACKDROP);

        // Optional alignment grid
        if (config.hudShowGrid) {
            int gridColor = 0x1AFFFFFF;
            for (int gx = 0; gx < this.width; gx += 24) {
                g.fill(gx, 0, gx + 1, this.height, gridColor);
            }
            for (int gy = 0; gy < this.height; gy += 24) {
                g.fill(0, gy, this.width, gy + 1, gridColor);
            }
        }

        // Subtle center guide crosshair lines
        g.fill(this.width / 2, 0, this.width / 2 + 1, this.height, 0x18FFFFFF);
        g.fill(0, this.height / 2, this.width, this.height / 2 + 1, 0x18FFFFFF);

        // Render live HUD widgets at their saved positions & scales
        hudOverlay.renderForEditor(g, this.width, this.height);

        // Active magnetic snap guide lines
        if (snapGuideX != null) {
            g.fill(snapGuideX, 0, snapGuideX + 1, this.height, ACCENT);
        }
        if (snapGuideY != null) {
            g.fill(0, snapGuideY, this.width, snapGuideY + 1, ACCENT);
        }

        // Draw selection outlines, scale badges, and corner resize handles
        List<HudBox> boxes = hudOverlay.getEditableBoxes();
        for (HudBox box : boxes) {
            boolean isSel = box.id.equals(selectedId);
            boolean isHover = hit(mouseX, mouseY, box.x - 2, box.y - 2, box.width + 8, box.height + 8);
            if (!isSel && !isHover) continue;

            int outline = isSel ? ACCENT : 0x884ADE80;
            drawOutline(g, box.x - 1, box.y - 1, box.width + 2, box.height + 2, outline);

            // Corner resize handle (bottom-right)
            int hx = box.x + box.width - 3;
            int hy = box.y + box.height - 3;
            g.fill(hx, hy, hx + HANDLE_SIZE, hy + HANDLE_SIZE, ACCENT);
            drawOutline(g, hx, hy, HANDLE_SIZE, HANDLE_SIZE, 0xFF07120A);

            if (isSel) {
                String badge = box.label + " · " + Math.round(box.scale * 100) + "%";
                int bw = font.width(badge) + 8;
                int bx = Math.max(2, Math.min(this.width - bw - 2, box.x));
                int by = box.y >= 16 ? box.y - 14 : box.y + box.height + 4;
                g.fill(bx, by, bx + bw, by + 12, 0xEE0B0D10);
                drawOutline(g, bx, by, bw, 12, 0x664ADE80);
                g.text(font, badge, bx + 4, by + 2, ACCENT, false);
            }
        }

        renderToolbar(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderToolbar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int barW = Math.min(this.width - 16, 404);
        int barH = 26;
        int barX = (this.width - barW) / 2;
        int barY = this.height - barH - 12;

        g.fill(barX, barY, barX + barW, barY + barH, PANEL_BG);
        drawOutline(g, barX, barY, barW, barH, BORDER);

        int x = barX + 6;
        int y = barY + 4;

        // Snap toggle
        String snapTxt = config.hudSnapEnabled ? "Snap: ON" : "Snap: OFF";
        int snapW = 58;
        drawBtn(g, x, y, snapW, 18, snapTxt, config.hudSnapEnabled, hit(mouseX, mouseY, x, y, snapW, 18));
        x += snapW + 4;

        // Grid toggle
        String gridTxt = config.hudShowGrid ? "Grid: ON" : "Grid";
        int gridW = 46;
        drawBtn(g, x, y, gridW, 18, gridTxt, config.hudShowGrid, hit(mouseX, mouseY, x, y, gridW, 18));
        x += gridW + 6;

        // Scale - / readout / +
        HudBox sel = selectedId != null ? hudOverlay.getBox(selectedId) : null;
        drawBtn(g, x, y, 18, 18, "-", false, sel != null && hit(mouseX, mouseY, x, y, 18, 18));
        x += 20;

        String pct = sel != null ? Math.round(sel.scale * 100) + "%" : "—";
        g.text(font, pct, x + (34 - font.width(pct)) / 2, y + 5, sel != null ? ACCENT : MUTED, false);
        x += 36;

        drawBtn(g, x, y, 18, 18, "+", false, sel != null && hit(mouseX, mouseY, x, y, 18, 18));
        x += 24;

        // Hint when narrow enough
        int rightX = barX + barW - 6;

        // Done button
        int doneW = 48;
        rightX -= doneW;
        g.fill(rightX, y, rightX + doneW, y + 18, hit(mouseX, mouseY, rightX, y, doneW, 18) ? 0xFF62E593 : ACCENT);
        g.text(font, "Done", rightX + (doneW - font.width("Done")) / 2, y + 5, 0xFF07120A, false);
        rightX -= 4;

        // Reset button
        int rstW = 46;
        rightX -= rstW;
        drawBtn(g, rightX, y, rstW, 18, "Reset", false, hit(mouseX, mouseY, rightX, y, rstW, 18));

        if (rightX - x > 70) {
            String hint = "Drag corner to resize";
            g.text(font, hint, x + 2, y + 5, MUTED, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) return super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();

        // Check toolbar clicks first
        int barW = Math.min(this.width - 16, 404);
        int barH = 26;
        int barX = (this.width - barW) / 2;
        int barY = this.height - barH - 12;
        if (hit(mx, my, barX, barY, barW, barH)) {
            int x = barX + 6;
            int y = barY + 4;
            if (hit(mx, my, x, y, 58, 18)) {
                config.hudSnapEnabled = !config.hudSnapEnabled;
                config.save();
                return true;
            }
            x += 62;
            if (hit(mx, my, x, y, 46, 18)) {
                config.hudShowGrid = !config.hudShowGrid;
                config.save();
                return true;
            }
            x += 52;
            if (hit(mx, my, x, y, 18, 18)) {
                nudgeSelectedScale(-0.1f);
                return true;
            }
            x += 56;
            if (hit(mx, my, x, y, 18, 18)) {
                nudgeSelectedScale(0.1f);
                return true;
            }

            int rightX = barX + barW - 6 - 48;
            if (hit(mx, my, rightX, y, 48, 18)) {
                onClose();
                return true;
            }
            rightX -= 50;
            if (hit(mx, my, rightX, y, 46, 18)) {
                config.resetHudLayout();
                selectedId = null;
                return true;
            }
            return true;
        }

        // Check HUD resize handles & boxes (reverse order so top-most wins)
        List<HudBox> boxes = hudOverlay.getEditableBoxes();
        for (int i = boxes.size() - 1; i >= 0; i--) {
            HudBox box = boxes.get(i);
            int hx = box.x + box.width - 4;
            int hy = box.y + box.height - 4;
            if (hit(mx, my, hx, hy, HANDLE_SIZE + 4, HANDLE_SIZE + 4)) {
                selectedId = box.id;
                resizingId = box.id;
                draggingId = null;
                resizeStartX = mx;
                resizeStartY = my;
                resizeStartScale = box.scale;
                resizeBaseW = box.baseW;
                resizeBaseH = box.baseH;
                return true;
            }
            if (hit(mx, my, box.x - 1, box.y - 1, box.width + 2, box.height + 2)) {
                selectedId = box.id;
                draggingId = box.id;
                resizingId = null;
                dragOffsetX = mx - box.x;
                dragOffsetY = my - box.y;
                return true;
            }
        }

        selectedId = null;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() != 0) return super.mouseDragged(event, deltaX, deltaY);
        double mx = event.x();
        double my = event.y();

        if (resizingId != null) {
            HudBox box = hudOverlay.getBox(resizingId);
            KriticConfig.HudPosition pos = config.hudLayout.get(resizingId);
            if (box != null && pos != null) {
                double dx = mx - resizeStartX;
                double dy = my - resizeStartY;
                float origW = resizeBaseW * resizeStartScale;
                float origH = resizeBaseH * resizeStartScale;
                float scaleX = (float) ((origW + dx) / Math.max(1f, resizeBaseW));
                float scaleY = (float) ((origH + dy) / Math.max(1f, resizeBaseH));
                float nextScale = (scaleX + scaleY) * 0.5f;
                if (config.hudSnapEnabled) {
                    nextScale = Math.round(nextScale * 10f) / 10f;
                }
                pos.scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, nextScale));
            }
            snapGuideX = null;
            snapGuideY = null;
            return true;
        }

        if (draggingId != null) {
            HudBox box = hudOverlay.getBox(draggingId);
            KriticConfig.HudPosition pos = config.hudLayout.get(draggingId);
            if (box != null && pos != null) {
                int newX = (int) Math.round(mx - dragOffsetX);
                int newY = (int) Math.round(my - dragOffsetY);
                newX = Math.max(0, Math.min(Math.max(0, this.width - box.width), newX));
                newY = Math.max(0, Math.min(Math.max(0, this.height - box.height), newY));

                snapGuideX = null;
                snapGuideY = null;

                if (config.hudSnapEnabled) {
                    int bestDx = SNAP_THRESHOLD + 1;
                    int snappedX = newX;
                    int guideX = -1;

                    int bestDy = SNAP_THRESHOLD + 1;
                    int snappedY = newY;
                    int guideY = -1;

                    int[] xTargets = {EDGE_MARGIN, this.width / 2, this.width - EDGE_MARGIN};
                    int[] yTargets = {EDGE_MARGIN, this.height / 2, this.height - EDGE_MARGIN};
                    int[] xAnchors = {0, box.width / 2, box.width};
                    int[] yAnchors = {0, box.height / 2, box.height};

                    for (int a : xAnchors) {
                        for (int t : xTargets) {
                            int d = Math.abs(newX + a - t);
                            if (d < bestDx) {
                                bestDx = d;
                                snappedX = t - a;
                                guideX = t;
                            }
                        }
                    }
                    for (int a : yAnchors) {
                        for (int t : yTargets) {
                            int d = Math.abs(newY + a - t);
                            if (d < bestDy) {
                                bestDy = d;
                                snappedY = t - a;
                                guideY = t;
                            }
                        }
                    }

                    // Snap against other visible HUD elements
                    for (HudBox other : hudOverlay.getEditableBoxes()) {
                        if (other.id.equals(draggingId)) continue;
                        int[] ox = {other.x, other.x + other.width / 2, other.x + other.width};
                        int[] oy = {other.y, other.y + other.height / 2, other.y + other.height};
                        for (int a : xAnchors) {
                            for (int t : ox) {
                                int d = Math.abs(newX + a - t);
                                if (d < bestDx) {
                                    bestDx = d;
                                    snappedX = t - a;
                                    guideX = t;
                                }
                            }
                        }
                        for (int a : yAnchors) {
                            for (int t : oy) {
                                int d = Math.abs(newY + a - t);
                                if (d < bestDy) {
                                    bestDy = d;
                                    snappedY = t - a;
                                    guideY = t;
                                }
                            }
                        }
                    }

                    if (guideX >= 0) {
                        newX = Math.max(0, Math.min(Math.max(0, this.width - box.width), snappedX));
                        snapGuideX = guideX;
                    }
                    if (guideY >= 0) {
                        newY = Math.max(0, Math.min(Math.max(0, this.height - box.height), snappedY));
                        snapGuideY = guideY;
                    }
                }

                pos.xPct = newX / (float) Math.max(1, this.width);
                pos.yPct = newY / (float) Math.max(1, this.height);
            }
            return true;
        }

        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingId != null || resizingId != null) {
            draggingId = null;
            resizingId = null;
            snapGuideX = null;
            snapGuideY = null;
            config.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        for (HudBox box : hudOverlay.getEditableBoxes()) {
            if (hit(mouseX, mouseY, box.x - 2, box.y - 2, box.width + 6, box.height + 6)) {
                selectedId = box.id;
                nudgeSelectedScale(verticalAmount > 0 ? 0.1f : -0.1f);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void nudgeSelectedScale(float delta) {
        if (selectedId == null) return;
        KriticConfig.HudPosition pos = config.hudLayout.get(selectedId);
        if (pos == null) return;
        float next = Math.round((pos.scale + delta) * 10f) / 10f;
        pos.scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, next));
        config.save();
    }

    @Override
    public void onClose() {
        config.save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void drawBtn(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, boolean active, boolean hover) {
        int bg = active ? 0xFF1F3D29 : (hover ? BTN_HOVER : BTN_BG);
        int border = active ? ACCENT : BORDER;
        int fg = active ? ACCENT : TEXT;
        g.fill(x, y, x + w, y + h, bg);
        drawOutline(g, x, y, w, h, border);
        g.text(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2 + 1, fg, false);
    }

    private void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
