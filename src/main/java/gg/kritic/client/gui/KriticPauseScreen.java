package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.module.ModuleRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Custom Kritic Client Pause Menu styled cleanly with frosted glass backdrop,
 * Kritic logo header, live theme accent color, boxStyle shapes, and zero Store button.
 */
public class KriticPauseScreen extends Screen {
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF9AA4B2;
    private static final int BORDER = 0x30FFFFFF;

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;
    private final PauseScreen vanillaPause;
    private boolean vanillaInitialized = false;

    private record PauseItem(String label, String kind, boolean primary, int x, int y, int w, int h) {}

    private final List<PauseItem> items = new ArrayList<>();

    public KriticPauseScreen(KriticConfig config, ModuleRegistry registry, KriticHudOverlay hudOverlay, PauseScreen vanillaPause) {
        super(Component.literal("Kritic Pause Menu"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
        this.vanillaPause = vanillaPause;
    }

    @Override
    protected void init() {
        super.init();
        if (!vanillaInitialized && this.minecraft != null) {
            vanillaPause.init(this.width, this.height);
            vanillaInitialized = true;
        }
        rebuildItems();
    }

    private void rebuildItems() {
        items.clear();
        int btnW = 210;
        int halfW = (btnW - 8) / 2;
        int h = 24;
        int gap = 6;
        int cx = this.width / 2;
        int startY = this.height / 2 - 58;

        items.add(new PauseItem("Back to Game", "resume", true, cx - btnW / 2, startY, btnW, h));
        startY += h + gap;

        items.add(new PauseItem("Kritic Mods", "mods", false, cx - btnW / 2, startY, halfW, h));
        items.add(new PauseItem("Edit HUD", "hud", false, cx - btnW / 2 + halfW + 8, startY, halfW, h));
        startY += h + gap;

        items.add(new PauseItem("Installed Mods", "installed", false, cx - btnW / 2, startY, halfW, h));
        items.add(new PauseItem("Waypoints", "waypoints", false, cx - btnW / 2 + halfW + 8, startY, halfW, h));
        startY += h + gap;

        items.add(new PauseItem("Options...", "options", false, cx - btnW / 2, startY, halfW, h));
        items.add(new PauseItem("Advancements", "advancements", false, cx - btnW / 2 + halfW + 8, startY, halfW, h));
        startY += h + gap;

        items.add(new PauseItem("Statistics", "stats", false, cx - btnW / 2, startY, halfW, h));
        items.add(new PauseItem("Chat", "chat", false, cx - btnW / 2 + halfW + 8, startY, halfW, h));
        startY += h + gap + 4;

        boolean singleplayer = this.minecraft != null && this.minecraft.isLocalServer();
        String quitLabel = singleplayer ? "Save & Quit to Title" : "Disconnect";
        items.add(new PauseItem(quitLabel, "quit", false, cx - btnW / 2, startY, btnW, h));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Invoked once inside extractRenderState to avoid duplicate blur calls in 26.2
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (config.guiBlur) {
            this.extractBlurredBackground(g);
        }

        int accent = config.accentArgb();
        int accentHover = config.accentHoverArgb();
        int bgAlpha = Math.max(0x33, Math.min(0xCC, Math.round(config.guiOpacity * 165f)));
        g.fill(0, 0, this.width, this.height, (bgAlpha << 24) | 0x0007090C);

        int cx = this.width / 2;
        int logoY = this.height / 2 - 96;
        g.fill(cx - 120, logoY - 14, cx + 120, logoY + 26, (0x16 << 24) | config.accentRgb());

        drawKriticCrest(g, cx - 50, logoY + 4, accent);
        g.text(font, "KRITIC CLIENT", cx - 32, logoY, TEXT, true);
        String ver = "26.2 · Fabric";
        g.text(font, ver, cx - font.width(ver) / 2, logoY + 13, MUTED, false);

        rebuildItems();

        for (PauseItem item : items) {
            boolean hover = hit(mouseX, mouseY, item.x, item.y, item.w, item.h);
            int fill;
            int border;
            int fg;

            if (item.primary) {
                fill = hover ? accentHover : accent;
                border = accent;
                fg = 0xFFFFFFFF;
            } else if ("quit".equals(item.kind)) {
                fill = hover ? 0xDD5A1F24 : 0xAA171C24;
                border = hover ? 0xCCF87171 : BORDER;
                fg = hover ? 0xFFFCA5A5 : TEXT;
            } else {
                fill = hover ? 0xDD222A36 : 0xAA141921;
                border = hover ? accent : BORDER;
                fg = hover ? accent : TEXT;
            }

            drawStyledBox(g, item.x, item.y, item.w, item.h, fill, border);
            g.text(font, item.label, item.x + (item.w - font.width(item.label)) / 2, item.y + (item.h - font.lineHeight) / 2 + 1, fg, item.primary);
        }

        String hint = "Right Shift: Mod Menu  ·  B: Quick Waypoint";
        g.text(font, hint, cx - font.width(hint) / 2, this.height - 22, 0xFF6B7685, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || this.minecraft == null) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        for (PauseItem item : items) {
            if (!hit(mx, my, item.x, item.y, item.w, item.h)) continue;
            switch (item.kind) {
                case "resume" -> onClose();
                case "mods" -> this.minecraft.gui.setScreen(
                        new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.MODULES));
                case "hud" -> this.minecraft.gui.setScreen(
                        new KriticHudEditorScreen(config, registry, hudOverlay, this));
                case "installed" -> this.minecraft.gui.setScreen(
                        new KriticInstalledModsScreen(config, registry, hudOverlay, this));
                case "waypoints" -> this.minecraft.gui.setScreen(
                        new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.WAYPOINTS));
                case "chat" -> this.minecraft.gui.setScreen(
                        new KriticChatScreen(config, this));
                case "options" -> triggerVanillaButton(event, "options");
                case "advancements" -> triggerVanillaButton(event, "advancements");
                case "stats" -> triggerVanillaButton(event, "statistics");
                case "quit" -> {
                    if (!triggerVanillaButton(event, "quit") && !triggerVanillaButton(event, "disconnect")) {
                        this.minecraft.gui.setScreen(vanillaPause);
                    }
                }
            }
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean triggerVanillaButton(MouseButtonEvent event, String keyword) {
        for (GuiEventListener child : vanillaPause.children()) {
            if (child instanceof Button btn) {
                String text = btn.getMessage().getString().toLowerCase(Locale.ROOT);
                if (text.contains(keyword)) {
                    btn.onPress(event);
                    return true;
                }
            }
        }
        return false;
    }

    private void drawKriticCrest(GuiGraphicsExtractor g, int cx, int cy, int accent) {
        g.fill(cx - 1, cy - 8, cx + 1, cy + 8, accent);
        g.fill(cx - 3, cy - 6, cx + 3, cy + 6, accent);
        g.fill(cx - 6, cy - 3, cx + 6, cy + 3, accent);
        g.fill(cx - 4, cy - 3, cx + 4, cy + 3, 0xFF0A0C10);
        g.fill(cx - 2, cy - 2, cx - 1, cy + 3, TEXT);
        g.fill(cx - 1, cy, cx + 1, cy + 1, TEXT);
        g.fill(cx + 1, cy - 2, cx + 2, cy, TEXT);
        g.fill(cx + 1, cy + 1, cx + 2, cy + 3, TEXT);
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
    public boolean isPauseScreen() {
        return true;
    }
}
