package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

/**
 * Interactive HSV color picker matching the user's reference layout:
 *  - Left: live color preview swatch square
 *  - Right: 2D Saturation x Value gradient box with white ring cursor
 *  - Bottom: full Rainbow Hue slider bar with circular white thumb
 *  - Footer: live HEX color readout (#RRGGBB)
 */
public class KriticColorPicker {
    private float hue = 0.58f;   // 0..1
    private float sat = 0.76f;   // 0..1
    private float val = 0.96f;   // 0..1
    private String draggingPart = null; // "sv" or "hue"

    // Last rendered bounds for drag interaction
    private int svX, svY, svW, svH;
    private int hueX, hueY, hueW, hueH;

    public KriticColorPicker(String hex) {
        setFromHex(hex);
    }

    public void setFromHex(String hex) {
        int rgb = KriticConfig.parseHexRgb(hex, 0x3B82F6);
        float[] hsv = rgbToHsv(rgb);
        this.hue = hsv[0];
        this.sat = hsv[1];
        this.val = hsv[2];
    }

    public String getHex() {
        int rgb = hsvToRgb(hue, sat, val);
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public int getRgb() {
        return hsvToRgb(hue, sat, val) & 0xFFFFFF;
    }

    public int getArgb() {
        return 0xFF000000 | getRgb();
    }

    public boolean isDragging() {
        return draggingPart != null;
    }

    public void stopDrag() {
        draggingPart = null;
    }

    /**
     * Draws the full interactive HSV picker inside (x, y, width, height).
     * Recommended size: width >= 180, height >= 94.
     */
    public void render(GuiGraphicsExtractor g, Font font, int x, int y, int width, int height) {
        int pad = 6;
        int footerH = 14;
        int hueBarH = 10;
        int gap = 6;

        int topH = Math.max(40, height - pad * 2 - hueBarH - footerH - gap * 2);
        int previewW = Math.min(72, Math.max(36, (int) (width * 0.27f)));

        int previewX = x + pad;
        int previewY = y + pad;
        this.svX = previewX + previewW + gap;
        this.svY = previewY;
        this.svW = Math.max(60, width - pad * 2 - previewW - gap);
        this.svH = topH;

        this.hueX = previewX;
        this.hueY = previewY + topH + gap;
        this.hueW = width - pad * 2;
        this.hueH = hueBarH;

        // Outer sleek panel
        g.fill(x, y, x + width, y + height, 0xF215171A);
        drawOutline(g, x, y, width, height, 0xFF3E4147);

        // Left: live color preview swatch
        int currentArgb = getArgb();
        g.fill(previewX, previewY, previewX + previewW, previewY + topH, currentArgb);
        drawOutline(g, previewX, previewY, previewW, topH, 0x55FFFFFF);

        // Right: 2D Saturation x Value gradient box (rendered in crisp 3px blocks for fast FPS)
        int stepX = 3;
        int stepY = 3;
        for (int py = 0; py < svH; py += stepY) {
            float v = 1f - ((py + stepY * 0.5f) / svH);
            int y1 = Math.min(svH, py + stepY);
            for (int px = 0; px < svW; px += stepX) {
                float s = (px + stepX * 0.5f) / svW;
                int rgb = hsvToRgb(hue, Math.max(0f, Math.min(1f, s)), Math.max(0f, Math.min(1f, v)));
                int x1 = Math.min(svW, px + stepX);
                g.fill(svX + px, svY + py, svX + x1, svY + y1, 0xFF000000 | rgb);
            }
        }
        drawOutline(g, svX, svY, svW, svH, 0x44FFFFFF);

        // White circular ring cursor on the 2D gradient box
        int cx = svX + Math.round(sat * (svW - 1));
        int cy = svY + Math.round((1f - val) * (svH - 1));
        drawRing(g, cx, cy, 4, 0xFFFFFFFF);

        // Bottom: Full rainbow Hue bar
        int hStep = 2;
        for (int px = 0; px < hueW; px += hStep) {
            float h = px / (float) Math.max(1, hueW - 1);
            int rgb = hsvToRgb(h, 1f, 1f);
            int x1 = Math.min(hueW, px + hStep);
            g.fill(hueX + px, hueY + 1, hueX + x1, hueY + hueH - 1, 0xFF000000 | rgb);
        }
        drawOutline(g, hueX, hueY + 1, hueW, hueH - 2, 0x33FFFFFF);

        // Hue thumb circle
        int hx = hueX + Math.round(hue * (hueW - 1));
        int hy = hueY + hueH / 2;
        g.fill(hx - 4, hy - 5, hx + 5, hy + 5, 0xFFFFFFFF);
        g.fill(hx - 3, hy - 4, hx + 4, hy + 4, 0xFF000000 | hsvToRgb(hue, 1f, 1f));

        // Footer HEX readout
        String hexLabel = "HEX  " + getHex();
        g.text(font, hexLabel, x + (width - font.width(hexLabel)) / 2, hueY + hueH + 4, 0xFFE5E7EB, true);
    }

    public boolean mouseClicked(double mx, double my) {
        if (hit(mx, my, svX - 2, svY - 2, svW + 4, svH + 4)) {
            draggingPart = "sv";
            updateAt(mx, my);
            return true;
        }
        if (hit(mx, my, hueX - 2, hueY - 4, hueW + 4, hueH + 8)) {
            draggingPart = "hue";
            updateAt(mx, my);
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mx, double my) {
        if (draggingPart == null) return false;
        updateAt(mx, my);
        return true;
    }

    private void updateAt(double mx, double my) {
        if ("sv".equals(draggingPart)) {
            sat = (float) Math.max(0.0, Math.min(1.0, (mx - svX) / Math.max(1.0, svW - 1.0)));
            val = (float) Math.max(0.0, Math.min(1.0, 1.0 - (my - svY) / Math.max(1.0, svH - 1.0)));
        } else if ("hue".equals(draggingPart)) {
            hue = (float) Math.max(0.0, Math.min(1.0, (mx - hueX) / Math.max(1.0, hueW - 1.0)));
        }
    }

    private static void drawRing(GuiGraphicsExtractor g, int cx, int cy, int r, int col) {
        g.fill(cx - r, cy - r, cx + r + 1, cy - r + 1, col);
        g.fill(cx - r, cy + r, cx + r + 1, cy + r + 1, col);
        g.fill(cx - r, cy - r, cx - r + 1, cy + r + 1, col);
        g.fill(cx + r, cy - r, cx + r + 1, cy + r + 1, col);
    }

    private static void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y, x + 1, y + h, col);
        g.fill(x + w - 1, y, x + w, y + h, col);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static int hsvToRgb(float h, float s, float v) {
        float hh = ((h % 1f) + 1f) % 1f * 6f;
        int i = (int) Math.floor(hh);
        float f = hh - i;
        float p = v * (1f - s);
        float q = v * (1f - f * s);
        float t = v * (1f - (1f - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        int ri = Math.max(0, Math.min(255, Math.round(r * 255f)));
        int gi = Math.max(0, Math.min(255, Math.round(g * 255f)));
        int bi = Math.max(0, Math.min(255, Math.round(b * 255f)));
        return (ri << 16) | (gi << 8) | bi;
    }

    public static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h = 0f;
        if (d > 1e-5f) {
            if (max == r) {
                h = ((g - b) / d + (g < b ? 6f : 0f)) / 6f;
            } else if (max == g) {
                h = ((b - r) / d + 2f) / 6f;
            } else {
                h = ((r - g) / d + 4f) / 6f;
            }
        }
        float s = max <= 1e-5f ? 0f : d / max;
        return new float[]{h, s, max};
    }
}
