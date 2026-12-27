package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.hud.WorldProjection;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.KriticModule.Category;
import gg.kritic.client.module.ModuleRegistry;
import gg.kritic.client.update.KriticAutoUpdater;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Kritic Mod Menu / ClickGUI inspired by classic Badlion/Lunar card-grid menus.
 * Updated for Minecraft 26.2 (GuiGraphicsExtractor, extractRenderState, MouseButtonEvent).
 */
public class KriticClickGuiScreen extends Screen {
    public enum Tab {
        MODULES,
        WAYPOINTS,
        HUD,
        SETTINGS
    }

    private static final int BACKDROP = 0xAA06080B;
    private static final int PANEL_BG = 0xF50E1116;
    private static final int CARD_BG = 0xFF151920;
    private static final int CARD_HOVER = 0xFF1B212A;
    private static final int BORDER = 0x26FFFFFF;
    private static final int ACCENT = 0xFF4ADE80;
    private static final int ENABLED_BG = 0xFF1D5E37;
    private static final int ENABLED_BORDER = 0xFF4ADE80;
    private static final int DISABLED_BG = 0xFF232830;
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF8B96A5;

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;

    private Tab activeTab;
    private Category filterCategory = null;
    private boolean favoritesOnly = false;
    private KriticModule editingModule = null;
    private double scrollOffset = 0;

    private EditBox searchBox;
    private EditBox wpNameBox;
    private EditBox wpXBox;
    private EditBox wpYBox;
    private EditBox wpZBox;
    private String wpColorHex = "#4ADE80";
    private static final String[] WP_COLORS = {"#4ADE80", "#5EEAD4", "#60A5FA", "#FACC15", "#F87171", "#C084FC"};

    private int winX, winY, winW, winH;

    public KriticClickGuiScreen(KriticConfig config, ModuleRegistry registry, KriticHudOverlay hudOverlay, Tab initialTab) {
        super(Component.literal("Kritic Mod Menu"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
        this.activeTab = initialTab;
    }

    @Override
    protected void init() {
        super.init();
        computeWindowBounds();

        searchBox = new EditBox(this.font, winX + winW - 180, winY + 46, 128, 18, Component.literal("Search"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Search..."));
        searchBox.setBordered(true);
        searchBox.setResponder(s -> scrollOffset = 0);
        addRenderableWidget(searchBox);

        BlockPos pos = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.blockPosition()
                : BlockPos.ZERO;

        wpNameBox = new EditBox(this.font, winX + 14, winY + 72, 130, 18, Component.literal("Name"));
        wpNameBox.setHint(Component.literal("Base Name"));
        wpXBox = new EditBox(this.font, winX + 150, winY + 72, 54, 18, Component.literal("X"));
        wpXBox.setValue(String.valueOf(pos.getX()));
        wpYBox = new EditBox(this.font, winX + 210, winY + 72, 46, 18, Component.literal("Y"));
        wpYBox.setValue(String.valueOf(pos.getY()));
        wpZBox = new EditBox(this.font, winX + 262, winY + 72, 54, 18, Component.literal("Z"));
        wpZBox.setValue(String.valueOf(pos.getZ()));

        addRenderableWidget(wpNameBox);
        addRenderableWidget(wpXBox);
        addRenderableWidget(wpYBox);
        addRenderableWidget(wpZBox);

        syncWidgetVisibility();
    }

    private void computeWindowBounds() {
        winW = Math.min(this.width - 36, 590);
        winH = Math.min(this.height - 36, 355);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;
    }

    private void syncWidgetVisibility() {
        boolean showSearch = activeTab == Tab.MODULES && editingModule == null;
        searchBox.visible = showSearch;
        searchBox.active = showSearch;

        boolean showWp = activeTab == Tab.WAYPOINTS;
        wpNameBox.visible = showWp;
        wpNameBox.active = showWp;
        wpXBox.visible = showWp;
        wpXBox.active = showWp;
        wpYBox.visible = showWp;
        wpYBox.active = showWp;
        wpZBox.visible = showWp;
        wpZBox.active = showWp;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        computeWindowBounds();
        syncWidgetVisibility();

        g.fill(0, 0, this.width, this.height, BACKDROP);
        drawBox(g, winX, winY, winW, winH, PANEL_BG, BORDER);

        renderTopTabs(g, mouseX, mouseY);

        if (activeTab == Tab.MODULES) {
            if (editingModule != null) {
                renderModuleSettingsView(g, mouseX, mouseY);
            } else {
                renderFilterRow(g, mouseX, mouseY);
                renderModuleGrid(g, mouseX, mouseY);
            }
        } else if (activeTab == Tab.WAYPOINTS) {
            renderWaypointsTab(g, mouseX, mouseY);
        } else if (activeTab == Tab.HUD) {
            renderHudTab(g, mouseX, mouseY);
        } else {
            renderSettingsTab(g, mouseX, mouseY);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderTopTabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int barY = winY + 10;
        int x = winX + 12;

        Tab[] tabs = {Tab.MODULES, Tab.WAYPOINTS, Tab.HUD, Tab.SETTINGS};
        String[] labels = {"MOD MENU", "Waypoints", "HUD", "Settings"};

        for (int i = 0; i < tabs.length; i++) {
            boolean isActive = activeTab == tabs[i];
            int tw = font.width(labels[i]) + (i == 0 ? 22 : 16);
            boolean hover = hit(mouseX, mouseY, x, barY, tw, 24);
            int bg = isActive ? ACCENT : (hover ? CARD_HOVER : CARD_BG);
            int border = isActive ? ACCENT : BORDER;
            int fg = isActive ? 0xFF07120A : TEXT;
            drawBox(g, x, barY, tw, 24, bg, border);
            g.text(font, labels[i], x + (tw - font.width(labels[i])) / 2, barY + 8, fg, false);
            x += tw + 6;
        }

        // Quick Edit HUD button in top bar
        int editW = font.width("Edit HUD") + 16;
        boolean editHover = hit(mouseX, mouseY, x, barY, editW, 24);
        drawBox(g, x, barY, editW, 24, editHover ? 0xFF62E593 : 0xFF1D5E37, ENABLED_BORDER);
        g.text(font, "Edit HUD", x + 8, barY + 8, editHover ? 0xFF07120A : TEXT, false);

        int closeX = winX + winW - 34;
        boolean closeHover = hit(mouseX, mouseY, closeX, barY, 22, 24);
        drawBox(g, closeX, barY, 22, 24, closeHover ? 0xFF7F1D1D : CARD_BG, BORDER);
        g.text(font, "×", closeX + 8, barY + 8, TEXT, false);

        String countText = registry.all().stream().filter(m -> m.enabled).count() + " active";
        g.text(font, countText, closeX - font.width(countText) - 10, barY + 8, MUTED, false);

        g.fill(winX + 12, winY + 39, winX + winW - 12, winY + 40, BORDER);
    }

    private void renderFilterRow(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int ry = winY + 46;
        int x = winX + 12;

        Category[] cats = {null, Category.RENDERING, Category.MEMORY, Category.COMBAT, Category.HUD};
        String[] names = {"All", "Render", "Memory", "Combat", "HUD"};

        for (int i = 0; i < cats.length; i++) {
            boolean active = filterCategory == cats[i];
            int tw = font.width(names[i]) + 14;
            boolean hover = hit(mouseX, mouseY, x, ry, tw, 18);
            int bg = active ? 0xFF1F2D24 : (hover ? CARD_HOVER : CARD_BG);
            int border = active ? ACCENT : BORDER;
            int fg = active ? ACCENT : MUTED;
            drawBox(g, x, ry, tw, 18, bg, border);
            g.text(font, names[i], x + 7, ry + 5, fg, false);
            x += tw + 5;
        }

        int favX = winX + winW - 44;
        boolean favHover = hit(mouseX, mouseY, favX, ry, 30, 18);
        drawBox(g, favX, ry, 30, 18, favoritesOnly ? 0xFF1F2D24 : (favHover ? CARD_HOVER : CARD_BG), favoritesOnly ? ACCENT : BORDER);
        g.text(font, favoritesOnly ? "★" : "☆", favX + 11, ry + 5, favoritesOnly ? ACCENT : MUTED, false);
    }

    private void renderModuleGrid(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        String query = searchBox != null ? searchBox.getValue() : "";
        List<KriticModule> items = registry.filter(filterCategory, query, favoritesOnly);

        int gridTop = winY + 72;
        int gridBottom = winY + winH - 12;
        int gridLeft = winX + 12;
        int gridWidth = winW - 24;

        int cols = 4;
        int gap = 7;
        int cardW = (gridWidth - gap * (cols - 1)) / cols;
        int cardH = 82;

        int rows = (int) Math.ceil(items.size() / (double) cols);
        int contentH = Math.max(0, rows * (cardH + gap) - gap);
        int viewH = gridBottom - gridTop;
        double maxScroll = Math.max(0, contentH - viewH);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        g.enableScissor(gridLeft, gridTop, gridLeft + gridWidth, gridBottom);

        if (items.isEmpty()) {
            String msg = favoritesOnly ? "No favorite modules yet. Click ★ on a card." : "No modules match your search.";
            g.text(font, msg, gridLeft + (gridWidth - font.width(msg)) / 2, gridTop + 40, MUTED, false);
        } else {
            for (int i = 0; i < items.size(); i++) {
                KriticModule mod = items.get(i);
                int col = i % cols;
                int row = i / cols;
                int cx = gridLeft + col * (cardW + gap);
                int cy = (int) Math.round(gridTop + row * (cardH + gap) - scrollOffset);

                if (cy + cardH < gridTop || cy > gridBottom) continue;

                boolean cardHover = hit(mouseX, mouseY, cx, cy, cardW, cardH) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                drawBox(g, cx, cy, cardW, cardH, cardHover ? CARD_HOVER : CARD_BG, mod.enabled ? 0x444ADE80 : BORDER);

                if (mod.isNew) {
                    g.fill(cx + 5, cy + 4, cx + 24, cy + 12, ACCENT);
                    g.text(font, "NEW", cx + 7, cy + 4, 0xFF07120A, false);
                }

                int starX = cx + cardW - 15;
                int starY = cy + 4;
                g.text(font, mod.favorite ? "★" : "☆", starX, starY, mod.favorite ? ACCENT : 0xFF5A6573, false);

                int titleY = mod.isNew ? cy + 15 : cy + 7;
                String title = font.plainSubstrByWidth(mod.name, cardW - 22);
                g.text(font, title, cx + 7, titleY, TEXT, false);

                drawModuleIcon(g, mod, cx + cardW / 2, cy + 41);

                int btnY = cy + cardH - 22;
                int gearW = 18;
                boolean gearHover = hit(mouseX, mouseY, cx + 6, btnY, gearW, 16) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                drawBox(g, cx + 6, btnY, gearW, 16, gearHover ? 0xFF2D3542 : 0xFF1F242C, BORDER);
                g.text(font, "⚙", cx + 11, btnY + 4, TEXT, false);

                int togX = cx + 27;
                int togW = cardW - 33;
                boolean togHover = hit(mouseX, mouseY, togX, btnY, togW, 16) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                int togBg = mod.enabled ? (togHover ? 0xFF267848 : ENABLED_BG) : (togHover ? 0xFF2E3540 : DISABLED_BG);
                int togBorder = mod.enabled ? ENABLED_BORDER : BORDER;
                drawBox(g, togX, btnY, togW, 16, togBg, togBorder);
                String stateTxt = mod.enabled ? "Enabled" : "Disabled";
                g.text(font, stateTxt, togX + (togW - font.width(stateTxt)) / 2, btnY + 4, mod.enabled ? TEXT : MUTED, false);
            }
        }

        g.disableScissor();

        if (maxScroll > 0) {
            int barX = winX + winW - 6;
            int thumbH = Math.max(20, (int) ((viewH / (double) contentH) * viewH));
            int thumbY = gridTop + (int) ((scrollOffset / maxScroll) * (viewH - thumbH));
            g.fill(barX, gridTop, barX + 3, gridBottom, 0x22FFFFFF);
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, ACCENT);
        }
    }

    private void renderModuleSettingsView(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int sx = winX + 16;
        int sy = winY + 50;

        boolean backHover = hit(mouseX, mouseY, sx, sy, 58, 20);
        drawBox(g, sx, sy, 58, 20, backHover ? CARD_HOVER : CARD_BG, BORDER);
        g.text(font, "← Back", sx + 10, sy + 6, TEXT, false);

        g.text(font, editingModule.name, sx + 70, sy + 6, TEXT, false);
        String tag = editingModule.category.label + (editingModule.isNative ? " · Built-in" : " · Companion Mod Profile");
        g.text(font, tag, winX + winW - font.width(tag) - 16, sy + 6, ACCENT, false);

        g.text(font, font.plainSubstrByWidth(editingModule.description, winW - 36), sx, sy + 28, MUTED, false);

        int ry = sy + 50;
        drawBox(g, sx, ry, winW - 32, 26, CARD_BG, BORDER);
        g.text(font, "Module State", sx + 10, ry + 9, TEXT, false);
        String state = editingModule.enabled ? "Enabled" : "Disabled";
        int bw = 72;
        int bx = winX + winW - 16 - bw - 8;
        drawBox(g, bx, ry + 4, bw, 18, editingModule.enabled ? ENABLED_BG : DISABLED_BG, editingModule.enabled ? ENABLED_BORDER : BORDER);
        g.text(font, state, bx + (bw - font.width(state)) / 2, ry + 9, TEXT, false);
        ry += 34;

        List<KriticModule.Setting> settings = editingModule.settingList();
        if (settings.isEmpty()) {
            g.text(font, "No extra settings for this module.", sx, ry + 8, MUTED, false);
            return;
        }

        for (KriticModule.Setting s : settings) {
            if (ry > winY + winH - 36) break;
            drawBox(g, sx, ry, winW - 32, 26, CARD_BG, BORDER);
            g.text(font, s.label, sx + 10, ry + 9, TEXT, false);

            int ctrlRight = winX + winW - 24;
            if (s.type == KriticModule.SettingType.BOOLEAN) {
                boolean val = s.asBool();
                String txt = val ? "ON" : "OFF";
                drawBox(g, ctrlRight - 46, ry + 4, 46, 18, val ? ENABLED_BG : DISABLED_BG, val ? ENABLED_BORDER : BORDER);
                g.text(font, txt, ctrlRight - 23 - font.width(txt) / 2, ry + 9, TEXT, false);
            } else if (s.type == KriticModule.SettingType.INT) {
                int val = s.asInt();
                drawBox(g, ctrlRight - 82, ry + 4, 20, 18, DISABLED_BG, BORDER);
                g.text(font, "-", ctrlRight - 75, ry + 9, TEXT, false);
                String num = String.valueOf(val);
                g.text(font, num, ctrlRight - 42 - font.width(num) / 2, ry + 9, ACCENT, false);
                drawBox(g, ctrlRight - 20, ry + 4, 20, 18, DISABLED_BG, BORDER);
                g.text(font, "+", ctrlRight - 13, ry + 9, TEXT, false);
            } else {
                String txt = s.asString();
                drawBox(g, ctrlRight - 96, ry + 4, 96, 18, 0xFF0B0D10, BORDER);
                g.text(font, font.plainSubstrByWidth(txt, 86), ctrlRight - 91, ry + 9, ACCENT, false);
            }
            ry += 32;
        }
    }

    private void renderWaypointsTab(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int sx = winX + 14;
        g.text(font, "Add Global Waypoint (visible from anywhere, even 10k+ blocks)", sx, winY + 52, TEXT, false);

        int cx = winX + 324;
        for (String hex : WP_COLORS) {
            int argb = 0xFF000000 | KriticConfig.parseHexRgb(hex, 0x4ADE80);
            boolean sel = hex.equalsIgnoreCase(wpColorHex);
            drawBox(g, cx, winY + 72, 16, 18, argb, sel ? 0xFFFFFFFF : BORDER);
            cx += 19;
        }

        int saveX = winX + winW - 118;
        boolean saveHover = hit(mouseX, mouseY, saveX, winY + 71, 104, 20);
        drawBox(g, saveX, winY + 71, 104, 20, saveHover ? 0xFF62E593 : ACCENT, ACCENT);
        String saveTxt = "Add Waypoint";
        g.text(font, saveTxt, saveX + (104 - font.width(saveTxt)) / 2, winY + 77, 0xFF07120A, false);

        int listTop = winY + 102;
        int listBottom = winY + winH - 14;
        int rowH = 26;
        g.fill(sx, listTop - 4, winX + winW - 14, listTop - 3, BORDER);

        if (config.waypoints.isEmpty()) {
            String msg = "No waypoints saved yet. Add one above or press B in-game.";
            g.text(font, msg, winX + (winW - font.width(msg)) / 2, listTop + 36, MUTED, false);
            return;
        }

        BlockPos playerPos = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.blockPosition()
                : BlockPos.ZERO;

        int ry = listTop;
        for (int i = 0; i < config.waypoints.size() && ry + rowH <= listBottom; i++) {
            KriticConfig.Waypoint wp = config.waypoints.get(i);
            drawBox(g, sx, ry, winW - 28, rowH - 2, CARD_BG, wp.enabled ? 0x554ADE80 : BORDER);

            int dotCol = wp.argbColor();
            g.fill(sx + 8, ry + 8, sx + 16, ry + 16, dotCol);

            double dist = Math.sqrt(playerPos.distSqr(new BlockPos(wp.x, wp.y, wp.z)));
            String distStr = WorldProjection.formatDistance(dist, false);
            g.text(font, wp.name + " · " + distStr, sx + 22, ry + 8, dotCol, false);

            String coords = wp.x + ", " + wp.y + ", " + wp.z;
            g.text(font, coords, sx + 220, ry + 8, MUTED, false);

            int delX = winX + winW - 58;
            drawBox(g, delX, ry + 4, 38, 16, 0xFF3F1D21, 0x77F87171);
            g.text(font, "Del", delX + 11, ry + 8, 0xFFFCA5A5, false);

            int togX = delX - 54;
            drawBox(g, togX, ry + 4, 48, 16, wp.enabled ? ENABLED_BG : DISABLED_BG, wp.enabled ? ENABLED_BORDER : BORDER);
            String tTxt = wp.enabled ? "Shown" : "Hidden";
            g.text(font, tTxt, togX + (48 - font.width(tTxt)) / 2, ry + 8, TEXT, false);

            ry += rowH;
        }
    }

    private void renderHudTab(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int sx = winX + 16;
        int sy = winY + 54;
        g.text(font, "HUD Quick Toggles", sx, sy, TEXT, false);

        int btnW = 138;
        int btnX = winX + winW - 16 - btnW;
        boolean editHover = hit(mouseX, mouseY, btnX, sy - 4, btnW, 18);
        drawBox(g, btnX, sy - 4, btnW, 18, editHover ? 0xFF62E593 : ACCENT, ACCENT);
        String editLbl = "Drag / Resize HUD";
        g.text(font, editLbl, btnX + (btnW - font.width(editLbl)) / 2, sy + 1, 0xFF07120A, false);

        sy += 18;

        String[] labels = {
                "Master HUD Overlay",
                "Global 3D Waypoints (10k+ blocks)",
                "FPS, Ping, CPS, Keystrokes & Coords",
                "Visual Armor Status (Item Icons)",
                "Active Potion Effects",
                "Top Direction Compass",
                "Custom Crosshair Overlay"
        };
        boolean[] states = {
                config.hudEnabled,
                config.showWorldWaypoints,
                registry.isEnabled("hud-suite"),
                registry.isEnabled("armor-status"),
                registry.isEnabled("potion-effects"),
                registry.isEnabled("direction-hud"),
                registry.isEnabled("crosshair-editor")
        };

        for (int i = 0; i < labels.length; i++) {
            drawBox(g, sx, sy, winW - 32, 26, CARD_BG, BORDER);
            g.text(font, labels[i], sx + 10, sy + 9, TEXT, false);
            int bx = winX + winW - 16 - 58;
            boolean on = states[i];
            drawBox(g, bx, sy + 4, 50, 18, on ? ENABLED_BG : DISABLED_BG, on ? ENABLED_BORDER : BORDER);
            String txt = on ? "ON" : "OFF";
            g.text(font, txt, bx + (50 - font.width(txt)) / 2, sy + 9, TEXT, false);
            sy += 32;
        }
    }

    private void renderSettingsTab(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int sx = winX + 16;
        int sy = winY + 54;
        g.text(font, "Kritic Client Keybinds & Options", sx, sy, TEXT, false);
        sy += 20;

        String[][] binds = {
                {"Right Shift", "Open Mod Menu (ClickGUI)"},
                {"B", "Quick-add Waypoint at current coords"},
                {"N", "Toggle Waypoints visibility"},
                {"M", "Open Waypoint Manager directly"},
                {"I", "Toggle Sprint"},
                {"G", "Toggle Fullbright"},
                {"C", "Hold Precision Zoom"}
        };

        for (String[] row : binds) {
            drawBox(g, sx, sy, winW - 32, 22, CARD_BG, BORDER);
            g.text(font, row[0], sx + 10, sy + 7, ACCENT, false);
            g.text(font, row[1], sx + 120, sy + 7, TEXT, false);
            sy += 25;
        }

        sy += 8;
        drawBox(g, sx, sy, winW - 32, 26, CARD_BG, BORDER);
        g.text(font, "Auto-Update (" + KriticAutoUpdater.getStatus() + ")", sx + 10, sy + 9, TEXT, false);

        int chkX = winX + winW - 16 - 122;
        boolean chkHover = hit(mouseX, mouseY, chkX, sy + 4, 64, 18);
        drawBox(g, chkX, sy + 4, 64, 18, chkHover ? CARD_HOVER : DISABLED_BG, BORDER);
        String chkLbl = "Check";
        g.text(font, chkLbl, chkX + (64 - font.width(chkLbl)) / 2, sy + 9, TEXT, false);

        int auX = winX + winW - 16 - 54;
        drawBox(g, auX, sy + 4, 46, 18, config.autoUpdate ? ENABLED_BG : DISABLED_BG, config.autoUpdate ? ENABLED_BORDER : BORDER);
        String auLbl = config.autoUpdate ? "ON" : "OFF";
        g.text(font, auLbl, auX + (46 - font.width(auLbl)) / 2, sy + 9, TEXT, false);
        sy += 34;

        boolean rstHover = hit(mouseX, mouseY, sx, sy, 140, 24);
        drawBox(g, sx, sy, 140, 24, rstHover ? 0xFF7F1D1D : CARD_BG, 0x77F87171);
        g.text(font, "Reset Module Defaults", sx + 12, sy + 8, 0xFFFCA5A5, false);
    }

    private void drawModuleIcon(GuiGraphicsExtractor g, KriticModule mod, int cx, int cy) {
        int color = mod.enabled ? ACCENT : 0xFF6B7685;
        switch (mod.category) {
            case RENDERING -> {
                g.fill(cx - 8, cy - 6, cx + 8, cy - 5, color);
                g.fill(cx - 8, cy + 5, cx + 8, cy + 6, color);
                g.fill(cx - 8, cy - 6, cx - 7, cy + 6, color);
                g.fill(cx + 7, cy - 6, cx + 8, cy + 6, color);
                g.fill(cx - 3, cy - 2, cx + 3, cy + 3, mod.enabled ? 0x664ADE80 : 0x339AA4B2);
            }
            case MEMORY -> {
                g.fill(cx - 6, cy - 6, cx + 6, cy + 6, mod.enabled ? 0x334ADE80 : 0x229AA4B2);
                g.fill(cx - 6, cy - 6, cx + 6, cy - 5, color);
                g.fill(cx - 6, cy + 5, cx + 6, cy + 6, color);
                g.fill(cx - 9, cy - 3, cx - 6, cy - 2, color);
                g.fill(cx - 9, cy + 2, cx - 6, cy + 3, color);
                g.fill(cx + 6, cy - 3, cx + 9, cy - 2, color);
                g.fill(cx + 6, cy + 2, cx + 9, cy + 3, color);
            }
            case COMBAT -> {
                g.fill(cx - 1, cy - 8, cx + 1, cy + 8, color);
                g.fill(cx - 8, cy - 1, cx + 8, cy + 1, color);
                g.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF0E1116);
                g.fill(cx - 1, cy - 1, cx + 1, cy + 1, color);
            }
            case HUD -> {
                if (mod.id.equals("waypoints")) {
                    g.fill(cx - 1, cy - 7, cx + 1, cy + 7, color);
                    g.fill(cx - 3, cy - 5, cx + 3, cy + 5, color);
                    g.fill(cx - 5, cy - 3, cx + 5, cy + 3, color);
                    g.fill(cx - 7, cy - 1, cx + 7, cy + 1, color);
                } else {
                    g.fill(cx - 9, cy - 6, cx + 9, cy + 6, mod.enabled ? 0x224ADE80 : 0x189AA4B2);
                    g.fill(cx - 9, cy - 6, cx + 9, cy - 5, color);
                    g.fill(cx - 6, cy - 2, cx - 1, cy, color);
                    g.fill(cx - 6, cy + 2, cx + 4, cy + 4, color);
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) return false;
        double mouseX = event.x();
        double mouseY = event.y();

        int barY = winY + 10;
        int x = winX + 12;
        Tab[] tabs = {Tab.MODULES, Tab.WAYPOINTS, Tab.HUD, Tab.SETTINGS};
        String[] labels = {"MOD MENU", "Waypoints", "HUD", "Settings"};
        for (int i = 0; i < tabs.length; i++) {
            int tw = font.width(labels[i]) + (i == 0 ? 22 : 16);
            if (hit(mouseX, mouseY, x, barY, tw, 24)) {
                activeTab = tabs[i];
                editingModule = null;
                scrollOffset = 0;
                return true;
            }
            x += tw + 6;
        }

        int editW = font.width("Edit HUD") + 16;
        if (hit(mouseX, mouseY, x, barY, editW, 24)) {
            openHudEditor();
            return true;
        }

        if (hit(mouseX, mouseY, winX + winW - 34, barY, 22, 24)) {
            onClose();
            return true;
        }

        if (activeTab == Tab.MODULES) {
            return editingModule != null
                    ? clickModuleSettings(mouseX, mouseY)
                    : clickModuleGrid(mouseX, mouseY);
        } else if (activeTab == Tab.WAYPOINTS) {
            return clickWaypoints(mouseX, mouseY);
        } else if (activeTab == Tab.HUD) {
            return clickHudTab(mouseX, mouseY);
        } else {
            return clickSettingsTab(mouseX, mouseY);
        }
    }

    private boolean clickModuleGrid(double mouseX, double mouseY) {
        int ry = winY + 46;
        int fx = winX + 12;
        Category[] cats = {null, Category.RENDERING, Category.MEMORY, Category.COMBAT, Category.HUD};
        String[] names = {"All", "Render", "Memory", "Combat", "HUD"};
        for (int i = 0; i < cats.length; i++) {
            int tw = font.width(names[i]) + 14;
            if (hit(mouseX, mouseY, fx, ry, tw, 18)) {
                filterCategory = cats[i];
                scrollOffset = 0;
                return true;
            }
            fx += tw + 5;
        }

        if (hit(mouseX, mouseY, winX + winW - 44, ry, 30, 18)) {
            favoritesOnly = !favoritesOnly;
            scrollOffset = 0;
            return true;
        }

        String query = searchBox != null ? searchBox.getValue() : "";
        List<KriticModule> items = registry.filter(filterCategory, query, favoritesOnly);
        int gridTop = winY + 72;
        int gridBottom = winY + winH - 12;
        int gridLeft = winX + 12;
        int gridWidth = winW - 24;
        if (!hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, gridBottom - gridTop)) {
            return false;
        }

        int cols = 4;
        int gap = 7;
        int cardW = (gridWidth - gap * (cols - 1)) / cols;
        int cardH = 82;

        for (int i = 0; i < items.size(); i++) {
            KriticModule mod = items.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridLeft + col * (cardW + gap);
            int cy = (int) Math.round(gridTop + row * (cardH + gap) - scrollOffset);

            if (hit(mouseX, mouseY, cx + cardW - 18, cy + 2, 16, 14)) {
                mod.favorite = !mod.favorite;
                registry.saveToConfig(config);
                return true;
            }

            int btnY = cy + cardH - 22;
            if (hit(mouseX, mouseY, cx + 6, btnY, 18, 16)) {
                editingModule = mod;
                return true;
            }

            if (hit(mouseX, mouseY, cx + 27, btnY, cardW - 33, 16)) {
                mod.enabled = !mod.enabled;
                registry.saveToConfig(config);
                return true;
            }
        }
        return false;
    }

    private boolean clickModuleSettings(double mouseX, double mouseY) {
        int sx = winX + 16;
        int sy = winY + 50;
        if (hit(mouseX, mouseY, sx, sy, 58, 20)) {
            editingModule = null;
            return true;
        }

        int ry = sy + 50;
        int bw = 72;
        int bx = winX + winW - 16 - bw - 8;
        if (hit(mouseX, mouseY, bx, ry + 4, bw, 18)) {
            editingModule.enabled = !editingModule.enabled;
            registry.saveToConfig(config);
            return true;
        }
        ry += 34;

        for (KriticModule.Setting s : editingModule.settingList()) {
            int ctrlRight = winX + winW - 24;
            if (s.type == KriticModule.SettingType.BOOLEAN) {
                if (hit(mouseX, mouseY, ctrlRight - 46, ry + 4, 46, 18)) {
                    s.value = !s.asBool();
                    registry.saveToConfig(config);
                    return true;
                }
            } else if (s.type == KriticModule.SettingType.INT) {
                int step = (s.max - s.min) >= 80 ? 10 : 1;
                if (hit(mouseX, mouseY, ctrlRight - 82, ry + 4, 20, 18)) {
                    s.value = Math.max(s.min, s.asInt() - step);
                    registry.saveToConfig(config);
                    return true;
                }
                if (hit(mouseX, mouseY, ctrlRight - 20, ry + 4, 20, 18)) {
                    s.value = Math.min(s.max, s.asInt() + step);
                    registry.saveToConfig(config);
                    return true;
                }
            } else {
                if (hit(mouseX, mouseY, ctrlRight - 96, ry + 4, 96, 18)) {
                    if (s.key.toLowerCase().contains("color")) {
                        String cur = s.asString();
                        int idx = 0;
                        for (int ci = 0; ci < WP_COLORS.length; ci++) {
                            if (WP_COLORS[ci].equalsIgnoreCase(cur)) {
                                idx = (ci + 1) % WP_COLORS.length;
                                break;
                            }
                        }
                        s.value = WP_COLORS[idx];
                    } else {
                        String[] presets = {"gg", "GG!", "Good game!", "gf"};
                        String cur = s.asString();
                        int idx = 0;
                        for (int pi = 0; pi < presets.length; pi++) {
                            if (presets[pi].equals(cur)) {
                                idx = (pi + 1) % presets.length;
                                break;
                            }
                        }
                        s.value = presets[idx];
                    }
                    registry.saveToConfig(config);
                    return true;
                }
            }
            ry += 32;
        }
        return false;
    }

    private boolean clickWaypoints(double mouseX, double mouseY) {
        int cx = winX + 324;
        for (String hex : WP_COLORS) {
            if (hit(mouseX, mouseY, cx, winY + 72, 16, 18)) {
                wpColorHex = hex;
                return true;
            }
            cx += 19;
        }

        int saveX = winX + winW - 118;
        if (hit(mouseX, mouseY, saveX, winY + 71, 104, 20)) {
            Minecraft mc = Minecraft.getInstance();
            String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "minecraft:overworld";
            String name = wpNameBox.getValue().trim();
            if (name.isEmpty()) name = "Point " + (config.waypoints.size() + 1);
            int x = parseIntSafe(wpXBox.getValue(), 0);
            int y = parseIntSafe(wpYBox.getValue(), 64);
            int z = parseIntSafe(wpZBox.getValue(), 0);
            config.waypoints.add(new KriticConfig.Waypoint(name, dim, x, y, z, wpColorHex));
            config.save();
            wpNameBox.setValue("");
            return true;
        }

        int listTop = winY + 102;
        int rowH = 26;
        int ry = listTop;
        for (int i = 0; i < config.waypoints.size(); i++) {
            int delX = winX + winW - 58;
            int togX = delX - 54;
            if (hit(mouseX, mouseY, delX, ry + 4, 38, 16)) {
                config.waypoints.remove(i);
                config.save();
                return true;
            }
            if (hit(mouseX, mouseY, togX, ry + 4, 48, 16)) {
                KriticConfig.Waypoint wp = config.waypoints.get(i);
                wp.enabled = !wp.enabled;
                config.save();
                return true;
            }
            ry += rowH;
        }
        return false;
    }

    private boolean clickHudTab(double mouseX, double mouseY) {
        int btnW = 138;
        int btnX = winX + winW - 16 - btnW;
        if (hit(mouseX, mouseY, btnX, winY + 50, btnW, 18)) {
            openHudEditor();
            return true;
        }

        int sy = winY + 72;
        int bx = winX + winW - 16 - 58;
        for (int i = 0; i < 7; i++) {
            if (hit(mouseX, mouseY, bx, sy + 4, 50, 18)) {
                switch (i) {
                    case 0 -> config.hudEnabled = !config.hudEnabled;
                    case 1 -> config.showWorldWaypoints = !config.showWorldWaypoints;
                    case 2 -> toggleById("hud-suite");
                    case 3 -> toggleById("armor-status");
                    case 4 -> toggleById("potion-effects");
                    case 5 -> toggleById("direction-hud");
                    case 6 -> toggleById("crosshair-editor");
                }
                registry.saveToConfig(config);
                return true;
            }
            sy += 32;
        }
        return false;
    }

    private boolean clickSettingsTab(double mouseX, double mouseY) {
        int sx = winX + 16;
        int auY = winY + 54 + 20 + 7 * 25 + 8;

        int chkX = winX + winW - 16 - 122;
        if (hit(mouseX, mouseY, chkX, auY + 4, 64, 18)) {
            KriticAutoUpdater.checkAsync(config, true);
            return true;
        }

        int auX = winX + winW - 16 - 54;
        if (hit(mouseX, mouseY, auX, auY + 4, 46, 18)) {
            config.autoUpdate = !config.autoUpdate;
            config.save();
            return true;
        }

        int sy = auY + 34;
        if (hit(mouseX, mouseY, sx, sy, 140, 24)) {
            registry.resetDefaults(config);
            return true;
        }
        return false;
    }

    private void toggleById(String id) {
        KriticModule mod = registry.get(id);
        if (mod != null) mod.enabled = !mod.enabled;
    }

    private void openHudEditor() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new KriticHudEditorScreen(config, registry, hudOverlay, this));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab == Tab.MODULES && editingModule == null) {
            scrollOffset -= verticalAmount * 22.0;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void onClose() {
        if (editingModule != null) {
            editingModule = null;
            return;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void drawBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + 1, y + h - 1, bg);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
        g.fill(x + 1, y, x + w - 1, y + 1, border);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + 1, y + h - 1, border);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
    }

    private int parseIntSafe(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
