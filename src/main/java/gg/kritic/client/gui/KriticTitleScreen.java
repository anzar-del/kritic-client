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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Kritic Client home / opening screen featuring the moody dark mountain
 * watchtower artwork, clean floating Kritic logo (no grey box), configurable
 * Home Screen scale (titleScale), zero Store button, and zero advertisements.
 */
public class KriticTitleScreen extends Screen {
    private static final Identifier HOME_BG =
            Identifier.fromNamespaceAndPath("kritic", "textures/gui/home_bg.png");
    private static final int BG_W = 1151;
    private static final int BG_H = 531;

    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFFB0B8C5;
    private static final int BTN_BG = 0xC8111419;
    private static final int BTN_HOVER = 0xE61A202B;
    private static final int BTN_BORDER = 0x38FFFFFF;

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

    private float titleScale() {
        return Math.max(0.70f, Math.min(1.35f, config.titleScale));
    }

    private double toScaledX(double rawX) {
        float cx = this.width / 2f;
        return cx + (rawX - cx) / titleScale();
    }

    private double toScaledY(double rawY) {
        float cy = this.height / 2f;
        return cy + (rawY - cy) / titleScale();
    }

    private void rebuildLayout() {
        buttons.clear();
        int cx = this.width / 2;
        int cy = this.height / 2;

        // Center stacked main buttons (clean dark minimalist stack — no Store!)
        int bw = 196;
        int bh = 24;
        int gap = 5;
        int startY = cy - 72;

        buttons.add(new ActionRect("singleplayer", "Singleplayer", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("multiplayer", "Multiplayer", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("mods", "Kritic Mods", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("installed", "Installed Mods", cx - bw / 2, startY, bw, bh));
        startY += bh + gap;
        buttons.add(new ActionRect("chat", "Chat With Friends", cx - bw / 2, startY, bw, bh));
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
    public void extractRenderState(GuiGraphicsExtractor g, int rawMouseX, int rawMouseY, float partialTick) {
        rebuildLayout();

        int accent = config.accentArgb();

        // 1) Full-screen cover-fit dark mountain watchtower background (no stretching!)
        drawCoverBackground(g);

        // Soft ambient edge vignette so foreground logo & buttons read crisply
        g.fill(0, 0, this.width, this.height, 0x3805070B);
        g.fill(0, 0, this.width, 46, 0x30040608);
        g.fill(0, this.height - 68, this.width, this.height, 0x4805070B);

        // 2) Apply configurable Home Screen scale around screen center
        double mouseX = toScaledX(rawMouseX);
        double mouseY = toScaledY(rawMouseY);
        float scale = titleScale();
        float cxF = this.width / 2f;
        float cyF = this.height / 2f;

        g.pose().pushMatrix();
        g.pose().translate(cxF, cyF);
        g.pose().scale(scale, scale);
        g.pose().translate(-cxF, -cyF);

        // Top-right player badge pill
        String username = this.minecraft != null && this.minecraft.getUser() != null
                ? this.minecraft.getUser().getName()
                : "Player";
        int badgeW = Math.max(82, font.width(username) + 34);
        int topY = 18;
        int iconAreaW = 4 * 32;
        int badgeX = this.width - 20 - iconAreaW - badgeW - 4;
        drawStyledBox(g, badgeX, topY, badgeW, 26, BTN_BG, BTN_BORDER);
        g.fill(badgeX + 6, topY + 6, badgeX + 20, topY + 20, 0xFF272B33);
        g.fill(badgeX + 8, topY + 8, badgeX + 18, topY + 18, accent);
        g.fill(badgeX + 10, topY + 11, badgeX + 12, topY + 13, 0xFF0A0C0F);
        g.fill(badgeX + 14, topY + 11, badgeX + 16, topY + 13, 0xFF0A0C0F);
        g.text(font, username, badgeX + 26, topY + 9, TEXT, true);

        // Left vertical server quick dock panel
        int dockW = 34;
        int dockItemS = 24;
        int dockGap = 8;
        int dockH = DOCK_SERVERS.length * dockItemS + (DOCK_SERVERS.length - 1) * dockGap + 14;
        int dockX = 10;
        int dockY = (this.height - dockH) / 2;
        drawStyledBox(g, dockX, dockY, dockW, dockH, 0xC40D1014, 0x2EFFFFFF);

        // Clean floating Kritic Client emblem & title (no boxy rectangle behind it!)
        int cx = this.width / 2;
        int logoY = this.height / 2 - 104;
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
                drawStyledBox(g, b.x, b.y, b.w, b.h, hover ? 0xEE1F242E : 0xCC15181F, hover ? accent : 0x2EFFFFFF);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 8, ic, true);
                g.fill(b.x + b.w - 4, b.y - 1, b.x + b.w + 1, b.y + 4, 0xFF22C55E);
                if (hover) {
                    hoveredDockName = DOCK_SERVERS[idx][1];
                    hoveredDockY = b.y + 5;
                }
            } else if ("quit".equals(b.id)) {
                int bg = hover ? 0xE64C1D24 : 0xB8261216;
                int border = hover ? 0xCCF87171 : 0x55EF4444;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 9, hover ? 0xFFFCA5A5 : 0xFFE11D48, true);
            } else if (b.id.startsWith("top_")) {
                int bg = "top_quit".equals(b.id) && hover ? 0xEE5C1B22 : (hover ? BTN_HOVER : BTN_BG);
                int border = hover ? accent : BTN_BORDER;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                g.text(font, b.label, b.x + (b.w - font.width(b.label)) / 2, b.y + 9, hover ? TEXT : MUTED, true);
            } else {
                int bg = hover ? BTN_HOVER : BTN_BG;
                int border = hover ? accent : BTN_BORDER;
                drawStyledBox(g, b.x, b.y, b.w, b.h, bg, border);
                int labelW = font.width(b.label);
                int totalW = labelW + 14;
                int startX = b.x + (b.w - totalW) / 2;
                drawMiniGlyph(g, b.id, startX + 4, b.y + b.h / 2, hover ? accent : TEXT);
                g.text(font, b.label, startX + 14, b.y + (b.h - font.lineHeight) / 2 + 1, TEXT, true);
            }
        }

        if (hoveredDockName != null) {
            int tw = font.width(hoveredDockName) + 12;
            drawStyledBox(g, dockX + dockW + 8, hoveredDockY - 3, tw, 18, 0xEE111419, 0x44FFFFFF);
            g.text(font, hoveredDockName, dockX + dockW + 14, hoveredDockY + 2, TEXT, true);
        }

        String ver = "Kritic Client 26.2 · Fabric";
        g.text(font, ver, cx - font.width(ver) / 2, this.height - 20, 0xFFCBD5E1, true);

        g.pose().popMatrix();

        super.extractRenderState(g, rawMouseX, rawMouseY, partialTick);
    }

    private void drawCoverBackground(GuiGraphicsExtractor g) {
        g.fill(0, 0, this.width, this.height, 0xFF0A0D14);
        if (this.width <= 0 || this.height <= 0) return;

        float screenAspect = this.width / (float) this.height;
        float imgAspect = BG_W / (float) BG_H;
        float u = 0f;
        float v = 0f;
        int regionW = BG_W;
        int regionH = BG_H;

        if (screenAspect > imgAspect) {
            // Screen is wider than image -> crop top/bottom slightly
            regionH = Math.max(1, Math.round(BG_W / screenAspect));
            v = (BG_H - regionH) * 0.5f;
        } else {
            // Screen is taller than image -> crop sides centered
            regionW = Math.max(1, Math.round(BG_H * screenAspect));
            u = (BG_W - regionW) * 0.5f;
        }

        g.blit(RenderPipelines.GUI_TEXTURED, HOME_BG, 0, 0, u, v, this.width, this.height, regionW, regionH, BG_W, BG_H);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || this.minecraft == null) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = toScaledX(event.x());
        double my = toScaledY(event.y());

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
                case "installed" -> this.minecraft.gui.setScreen(
                        new KriticInstalledModsScreen(config, registry, hudOverlay, this));
                case "chat" -> this.minecraft.gui.setScreen(new KriticChatScreen(config, this));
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
            case "mods", "installed" -> {
                g.fill(cx - 4, cy - 4, cx - 1, cy - 1, col);
                g.fill(cx + 1, cy - 4, cx + 4, cy - 1, col);
                g.fill(cx - 4, cy + 1, cx - 1, cy + 4, col);
                g.fill(cx + 1, cy + 1, cx + 4, cy + 4, col);
            }
            case "chat" -> {
                g.fill(cx - 4, cy - 3, cx + 4, cy + 2, col);
                g.fill(cx - 2, cy + 2, cx, cy + 4, col);
            }
            default -> {
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, col);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF111419);
            }
        }
    }

    private void drawKriticLogo(GuiGraphicsExtractor g, int cx, int cy, int accent) {
        g.fill(cx - 1, cy - 11, cx + 1, cy + 11, accent);
        g.fill(cx - 4, cy - 9, cx + 4, cy + 9, accent);
        g.fill(cx - 7, cy - 6, cx + 7, cy + 6, accent);
        g.fill(cx - 10, cy - 3, cx + 10, cy + 3, accent);
        g.fill(cx - 6, cy - 5, cx + 6, cy + 5, 0xFF0B0E13);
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
