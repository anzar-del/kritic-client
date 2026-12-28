package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.module.ModuleRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Kritic Client home / opening screen modeled cleanly after the sleek dark
 * minimalist client launcher layout — with Kritic logo & name, zero Store button,
 * and zero advertisements. Uses theme accent color from KriticConfig.
 */
public class KriticTitleScreen extends Screen {
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF9AA4B2;
    private static final int BTN_BG = 0xDD111419;
    private static final int BTN_HOVER = 0xEE1A1F28;
    private static final int BTN_BORDER = 0x2EFFFFFF;

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;

    private record ActionRect(String id, String label, int x, int y, int w, int h) {}

    private final List<ActionRect> buttons = new ArrayList<>();

    private static final String[][] DOCK_SERVERS = {
            {"H", "Hypixel"},
            {"M", "MMC"},
            {"D", "Donut"},
            {"P", "PvP Leg."},
            {"V", "Vanilla+"}
    };

    public KriticTitleScreen(KriticConfig config, ModuleRegistry registry, KriticHudOverlay hudOverlay) {
        super(Component.literal("Kritic Client"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
    }

    @Override
    protected void init() {
        super.init();
        rebuildLayout();
    }

    private void rebuildLayout() {
        buttons.clear();
        int cx = this.width / 2;
        int cy = this.height / 2;

        // Center stacked main buttons (clean dark minimalist stack — no Store!)
        int bw = 196;
        int bh = 28;
        int gap = 7;
        int startY = cy - 42;

        buttons.add(new ActionRect("singleplayer", "Singleplayer", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("multiplayer", "Multiplayer", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("mods", "Kritic Mods", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("options", "Options...", cx - bw / 2, startY, bw, bh));

        // Bottom muted red Quit Game pill
        int qw = 148;
        int qh = 26;
        buttons.add(new ActionRect("quit", "QUIT GAME", cx - qw / 2, this.height - 54, qw, qh));

        // Top-right utility icon buttons
        int topY = 18;
        int iconS = 26;
        int rx = this.width - 20 - iconS;
        buttons.add(new ActionRect("top_quit", "×", rx, topY, iconS, iconS));
        rx -= iconS + 6;
        buttons.add(new ActionRect("top_options", "⚙", rx, topY, iconS, iconS));
        rx -= iconS + 6;
        buttons.add(new ActionRect("top_settings", "★", rx, topY, iconS, iconS));
        rx -= iconS + 6;
        buttons.add(new ActionRect("top_mods", "⊞", rx, topY, iconS, iconS));

        // Left vertical server quick dock
        int dockW = 34;
        int dockItemS = 24;
        int dockGap = 8;
        int dockH = DOCK_SERVERS.length * dockItemS + (DOCK_SERVERS.length - 1) * dockGap + 14;
        int dockX = 10;
        int dockY = (this.height - dockH) / 2;
        for (int i = 0; i < DOCK_SERVERS.length; i++) {
            buttons.add(new ActionRect("dock_" + i, DOCK_SERVERS[i][0],
                    dockX + (dockW - dockItemS) / 2, dockY + 7 + i * (dockItemS + dockGap), dockItemS, dockItemS));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Rendered completely inside extractRenderState (zero panorama blur dependency).
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        rebuildLayout();

        int accent = config.accentArgb();
        int accentRgb = config.accentRgb();

        // Deep atmospheric monochrome dark backdrop with soft depth bands
        g.fill(0, 0, this.width, this.height, 0xFF0A0C0F);
        int gradSteps = 18;
        for (int i = 0; i < gradSteps; i++) {
            int y0 = (i * this.height) / gradSteps;
            int y1 = ((i + 1) * this.height) / gradSteps;
            float distMid = Math.abs((i + 0.5f) / gradSteps - 0.48f);
            int lum = Math.max(0, Math.round((0.55f - distMid) * 34f));
            g.fill(0, y0, this.width, y1, (0xFF << 24) | ((10 + lum) << 16) | ((12 + lum) << 8) | (16 + lum));
        }

        // Subtle horizon/vignette atmospheric bars echoing blurred landscape depth
        g.fill(0, this.height / 2 + 30, this.width, this.height, 0x4405070A);
        g.fill(0, 0, this.width, 54, 0x44040608);

        // Very soft top ambient glow tinted with launcher theme accent
        g.fill(this.width / 2 - 180, 0, this.width / 2 + 180, this.height / 3, (0x12 << 24) | accentRgb);
        g.fill(this.width / 2 - 110, 0, this.width / 2 + 110, this.height / 4, (0x18 << 24) | accentRgb);

        // Top-right player badge pill
        String username = this.minecraft != null && this.minecraft.getUser() != null
                ? this.minecraft.getUser().getName()
                : "Player";
        int badgeW = Math.max(82, font.width(username) + 34);
        int topY = 18;
        int iconAreaW = 4 * 32;
        int badgeX = this.width - 20 - iconAreaW - badgeW - 4;
        drawStyledBox(g, badgeX, topY, badgeW, 26, BTN_BG, BTN_BORDER);
        // Tiny avatar square tinted with theme accent
        g.fill(badgeX + 6, topY + 6, badgeX + 20, topY + 20, 0xFF272B33);
        g.fill(badgeX + 8, topY + 8, badgeX + 18, topY + 18, accent);
        g.fill(badgeX + 10, topY + 11, badgeX + 12, topY + 13, 0xFF0A0C0F);
        g.fill(badgeX + 14, topY + 11, badgeX + 16, topY + 13, 0xFF0A0C0F);
        g.text(font, username, badgeX + 26, topY + 9, TEXT, false);

        // Left vertical server quick dock panel
        int dockW = 34;
        int dockItemS = 24;
        int dockGap = 8;
        int dockH = DOCK_SERVERS.length * dockItemS + (DOCK_SERVERS.length - 1) * dockGap + 14;
        int dockX = 10;
        int dockY = (this.height - dockH) / 2;
        drawStyledBox(g, dockX, dockY, dockW, dockH, 0xCC0D1014, 0x24FFFFFF);

        // Center Kritic Client emblem & title
        int cx = this.width / 2;
        int logoY = this.height / 2 - 84;
        drawKriticLogo(g, cx - 56, logoY + 3, accent);
        g.text(font, "KRITIC", cx - 34, logoY - 1, TEXT, true);
        g.text(font, "CLIENT", cx - 34 + font.width("KRITIC "), logoY - 1, MUTED, true);

        // Render all buttons
        String hoveredDockName = null;
        int hoveredDockY = 0;

        for (ActionRect b : buttons) {
            boolean hover = hit(mouseX, mouseY, b.x, b.y, b.w, b.h);

            if (b.id.startsWith("dock_")) {
                int idx = Integer.parseInt(b.id.substring(5));
                int[] iconColors = {0xFFF59E0B, 0xFFEF4444, 0xFF06B6D4, 0xFFA855F7, 0xFF22C55E};
                int ic = iconColors[idx % iconColors.length];
                drawStyledBox(g, b.x, b.y, b.w, b.h, hover ? 0xFF1F242E : 0xFF15181F, hover ? accent : 0x26FFFFFF);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 8, ic, true);
                // Small online green indicator dot
                g.fill(b.x + b.w - 4, b.y - 1, b.x + b.w + 1, b.y + 4, 0xFF22C55E);
                if (hover) {
                    hoveredDockName = DOCK_SERVERS[idx][1];
                    hoveredDockY = b.y + 5;
                }
            } else if ("quit".equals(b.id)) {
                int bg = hover ? 0xDD4C1D24 : 0xAA261216;
                int border = hover ? 0xCCF87171 : 0x44EF4444;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 9, hover ? 0xFFFCA5A5 : 0xFFE11D48, false);
            } else if (b.id.startsWith("top_")) {
                int bg = "top_quit".equals(b.id) && hover ? 0xDD5C1B22 : (hover ? BTN_HOVER : BTN_BG);
                int border = hover ? accent : BTN_BORDER;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 9, hover ? TEXT : MUTED, false);
            } else {
                // Main stacked center buttons with crisp white glyph on left of label
                int bg = hover ? BTN_HOVER : BTN_BG;
                int border = hover ? accent : BTN_BORDER;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                int labelW = font.width(b.label);
                int totalW = labelW + 14;
                int startX = b.x + (b.w - totalW) / 2;
                drawMiniGlyph(g, b.id, startX + 4, b.y + b.h / 2, hover ? accent : TEXT);
                g.text(font, b.label, startX + 14, b.y + 10, TEXT, false);
            }
        }

        // Dock tooltip pill on hover
        if (hoveredDockName != null) {
            int tw = font.width(hoveredDockName) + 12;
            drawStyledBox(g, dockX + dockW + 8, hoveredDockY - 3, tw, 18, 0xEE111419, 0x44FFFFFF);
            g.text(font, hoveredDockName, dockX + dockW + 14, hoveredDockY + 2, TEXT, false);
        }

        // Subtle version footer at bottom center
        String ver = "Kritic Client 26.2 · Fabric";
        g.text(font, ver, cx - font.width(ver) / 2, this.height - 20, 0xFF6B7280, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || this.minecraft == null) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        for (ActionRect b : buttons) {
            if (!hit(mx, my, b.x, b.y, b.w, b.h)) continue;
            if (b.id.startsWith("dock_")) {
                this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this));
                return true;
            }
            switch (b.id) {
                case "singleplayer" -> this.minecraft.gui.setScreen(new SelectWorldScreen(this));
                case "multiplayer" -> this.minecraft.gui.setScreen(new JoinMultiplayerScreen(this));
                case "mods", "top_mods" -> this.minecraft.gui.setScreen(
                        new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.MODULES));
                case "top_settings" -> this.minecraft.gui.setScreen(
                        new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.SETTINGS));
                case "options", "top_options" -> this.minecraft.gui.setScreen(
                        new OptionsScreen(this, this.minecraft.options, false));
                case "quit", "top_quit" -> this.minecraft.stop();
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void drawMiniGlyph(GuiGraphicsExtractor g, String id, int cx, int cy, int col) {
        switch (id) {
            case "singleplayer" -> {
                g.fill(cx - 2, cy - 4, cx + 2, cy, col);
                g.fill(cx - 4, cy + 1, cx + 4, cy + 4, col);
            }
            case "multiplayer" -> {
                g.fill(cx - 4, cy - 3, cx - 1, cy, col);
                g.fill(cx + 1, cy - 3, cx + 4, cy, col);
                g.fill(cx - 5, cy + 1, cx, cy + 4, col);
                g.fill(cx, cy + 1, cx + 5, cy + 4, col);
            }
            case "mods" -> {
                g.fill(cx - 4, cy - 4, cx - 1, cy - 1, col);
                g.fill(cx + 1, cy - 4, cx + 4, cy - 1, col);
                g.fill(cx - 4, cy + 1, cx - 1, cy + 4, col);
                g.fill(cx + 1, cy + 1, cx + 4, cy + 4, col);
            }
            default -> {
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, col);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, BTN_BG);
            }
        }
    }

    private void drawKriticLogo(GuiGraphicsExtractor g, int cx, int cy, int accent) {
        g.fill(cx - 1, cy - 11, cx + 1, cy + 11, accent);
        g.fill(cx - 4, cy - 9, cx + 4, cy + 9, accent);
        g.fill(cx - 7, cy - 6, cx + 7, cy + 6, accent);
        g.fill(cx - 10, cy - 3, cx + 10, cy + 3, accent);
        g.fill(cx - 6, cy - 5, cx + 6, cy + 5, 0xFF0B0E13);
        // Clean white K emblem
        g.fill(cx - 3, cy - 4, cx - 1, cy + 4, TEXT);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, TEXT);
        g.fill(cx + 1, cy - 4, cx + 3, cy - 1, TEXT);
        g.fill(cx + 1, cy + 1, cx + 3, cy + 4, TEXT);
    }

    private void drawStyledBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        String style = config.boxStyle == null ? "rounded" : config.boxStyle;
        if ("square".equals(style)) {
            g.fill(x, y, x + w, y + h, bg);
            g.fill(x, y, x + w, y + 1, border);
            g.fill(x, y + h - 1, x + w, y + h, border);
            g.fill(x, y, x + 1, y + h, border);
            g.fill(x + w - 1, y, x + w, y + h, border);
        } else {
            g.fill(x + 1, y, x + w - 1, y + h, bg);
            g.fill(x, y + 1, x + 1, y + h - 1, bg);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
            g.fill(x + 1, y, x + w - 1, y + 1, border);
            g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
            g.fill(x, y + 1, x + 1, y + h - 1, border);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        }
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
