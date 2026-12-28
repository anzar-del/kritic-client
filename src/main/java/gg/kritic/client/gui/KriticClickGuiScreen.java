package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.hud.WorldProjection;
import gg.kritic.client.module.KriticModule;
import gg.kritic.client.module.KriticModule.Category;
import gg.kritic.client.module.ModuleRegistry;
import gg.kritic.client.update.KriticAutoUpdater;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Kritic Mod Menu / ClickGUI featuring frosted glass blur, configurable blur-to-transparent
 * opacity, independent GUI scale, Lunar-style draggable sliders & sliding pill toggles,
 * and unique custom icons for every module.
 * Updated for Minecraft 1.21.11 (GuiGraphics, extractRenderState, MouseButtonEvent).
 */
public class KriticClickGuiScreen extends Screen {
    public enum Tab {
        MODULES,
        WAYPOINTS,
        HUD,
        SETTINGS
    }

    private static final int ACCENT = 0xFF4ADE80;
    private static final int ACCENT_BRIGHT = 0xFF62E593;
    private static final int SLIDER_THUMB = 0xFF60A5FA;
    private static final int PILL_ON_BG = 0xFF22C55E;
    private static final int PILL_OFF_BG = 0xFFE11D48;
    private static final int BORDER_GLASS = 0x38FFFFFF;
    private static final int BORDER_SUBTLE = 0x26FFFFFF;
    private static final int ENABLED_BG = 0xFF1D5E37;
    private static final int ENABLED_BORDER = 0xFF4ADE80;
    private static final int DISABLED_BG = 0xAA232830;
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFFB0BAC9;

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;

    private Tab activeTab;
    private Category filterCategory = null;
    private boolean favoritesOnly = false;
    private KriticModule editingModule = null;
    private double scrollOffset = 0;

    // Draggable slider state
    private String activeSliderKey = null; // "gui-opacity", "gui-scale", or "mod:<settingKey>"
    private int activeSliderTrackX = 0;
    private int activeSliderTrackW = 100;
    private KriticModule.Setting activeModSetting = null;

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
        syncScaledWidgetBounds();
    }

    private void computeWindowBounds() {
        winW = Math.min(this.width - 36, 596);
        winH = Math.min(this.height - 36, 360);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;
    }

    private float guiScale() {
        return Math.max(0.70f, Math.min(1.35f, config.guiScale));
    }

    private double toGuiX(double rawX) {
        float cx = this.width / 2f;
        return cx + (rawX - cx) / guiScale();
    }

    private double toGuiY(double rawY) {
        float cy = this.height / 2f;
        return cy + (rawY - cy) / guiScale();
    }

    private int toScreenX(int guiX) {
        float cx = this.width / 2f;
        return Math.round(cx + (guiX - cx) * guiScale());
    }

    private int toScreenY(int guiY) {
        float cy = this.height / 2f;
        return Math.round(cy + (guiY - cy) * guiScale());
    }

    private void syncScaledWidgetBounds() {
        if (searchBox == null || wpNameBox == null) return;
        float s = guiScale();

        placeWidget(searchBox, winX + winW - 180, winY + 46, 128, 18, s);
        placeWidget(wpNameBox, winX + 14, winY + 72, 130, 18, s);
        placeWidget(wpXBox, winX + 150, winY + 72, 54, 18, s);
        placeWidget(wpYBox, winX + 210, winY + 72, 46, 18, s);
        placeWidget(wpZBox, winX + 262, winY + 72, 54, 18, s);
    }

    private void placeWidget(EditBox box, int gx, int gy, int gw, int gh, float s) {
        box.setX(toScreenX(gx));
        box.setY(toScreenY(gy));
        box.setWidth(Math.max(24, Math.round(gw * s)));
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

    private int glassAlpha(float mult) {
        float a = Math.max(0.10f, Math.min(0.98f, config.guiOpacity * mult));
        return Math.round(a * 255f) << 24;
    }

    private int panelBg() {
        return glassAlpha(0.94f) | 0x0011161F;
    }

    private int cardBg() {
        return glassAlpha(0.76f) | 0x0018202C;
    }

    private int cardHoverBg() {
        return glassAlpha(0.90f) | 0x00222C3B;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Blurred backdrop is invoked once at the top of extractRenderState to prevent 26.2 duplicate blur error.
    }

    @Override
    public void render(GuiGraphics g, int rawMouseX, int rawMouseY, float partialTick) {
        computeWindowBounds();
        syncWidgetVisibility();
        syncScaledWidgetBounds();

        // 1) Optional frosted glass background blur (called strictly once per frame)
        if (config.guiBlur) {
            this.renderBlurredBackground(g);
        }

        // Subtle dark tint scaled smoothly by guiOpacity (blur -> transparent)
        int tintAlpha = Math.max(0x18, Math.min(0xA8, Math.round(config.guiOpacity * 145f)));
        g.fill(0, 0, this.width, this.height, (tintAlpha << 24) | 0x0007090D);

        double mouseX = toGuiX(rawMouseX);
        double mouseY = toGuiY(rawMouseY);

        float cx = this.width / 2f;
        float cy = this.height / 2f;
        float scale = guiScale();

        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.pose().translate(-cx, -cy);

        // Frosted glass panel frame with soft top emerald highlight bar
        drawBox(g, winX, winY, winW, winH, panelBg(), BORDER_GLASS);
        g.fill(winX + 12, winY + 1, winX + winW - 12, winY + 2, 0x554ADE80);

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

        g.pose().popMatrix();

        // Render EditBox widgets in screen coords (aligned with scaled slots)
        super.render(g, rawMouseX, rawMouseY, partialTick);
    }

    private void renderTopTabs(GuiGraphics g, double mouseX, double mouseY) {
        int barY = winY + 10;
        int x = winX + 12;

        Tab[] tabs = {Tab.MODULES, Tab.WAYPOINTS, Tab.HUD, Tab.SETTINGS};
        String[] labels = {"MOD MENU", "Waypoints", "HUD", "Settings"};

        for (int i = 0; i < tabs.length; i++) {
            boolean isActive = activeTab == tabs[i];
            int tw = font.width(labels[i]) + (i == 0 ? 22 : 16);
            boolean hover = hit(mouseX, mouseY, x, barY, tw, 24);
            int bg = isActive ? ACCENT : (hover ? cardHoverBg() : cardBg());
            int border = isActive ? ACCENT : BORDER_GLASS;
            int fg = isActive ? 0xFF07120A : TEXT;
            drawBox(g, x, barY, tw, 24, bg, border);
            g.drawString(font, labels[i], x + (tw - font.width(labels[i])) / 2, barY + 8, fg, false);
            x += tw + 6;
        }

        // Quick Edit HUD button in top bar
        int editW = font.width("Edit HUD") + 16;
        boolean editHover = hit(mouseX, mouseY, x, barY, editW, 24);
        drawBox(g, x, barY, editW, 24, editHover ? ACCENT_BRIGHT : 0xCC1D5E37, ENABLED_BORDER);
        g.drawString(font, "Edit HUD", x + 8, barY + 8, editHover ? 0xFF07120A : TEXT, false);

        int closeX = winX + winW - 34;
        boolean closeHover = hit(mouseX, mouseY, closeX, barY, 22, 24);
        drawBox(g, closeX, barY, 22, 24, closeHover ? 0xCC7F1D1D : cardBg(), BORDER_GLASS);
        g.drawString(font, "×", closeX + 8, barY + 8, TEXT, false);

        String countText = registry.all().stream().filter(m -> m.enabled).count() + "/" + registry.all().size() + " active";
        g.drawString(font, countText, closeX - font.width(countText) - 10, barY + 8, MUTED, false);

        g.fill(winX + 12, winY + 39, winX + winW - 12, winY + 40, BORDER_SUBTLE);
    }

    private void renderFilterRow(GuiGraphics g, double mouseX, double mouseY) {
        int ry = winY + 46;
        int x = winX + 12;

        Category[] cats = {null, Category.RENDERING, Category.MEMORY, Category.COMBAT, Category.HUD};
        String[] names = {"All", "Render", "Memory", "Combat", "HUD"};

        for (int i = 0; i < cats.length; i++) {
            boolean active = filterCategory == cats[i];
            int tw = font.width(names[i]) + 14;
            boolean hover = hit(mouseX, mouseY, x, ry, tw, 18);
            int bg = active ? 0xCC1F3527 : (hover ? cardHoverBg() : cardBg());
            int border = active ? ACCENT : BORDER_SUBTLE;
            int fg = active ? ACCENT : MUTED;
            drawBox(g, x, ry, tw, 18, bg, border);
            g.drawString(font, names[i], x + 7, ry + 5, fg, false);
            x += tw + 5;
        }

        int favX = winX + winW - 44;
        boolean favHover = hit(mouseX, mouseY, favX, ry, 30, 18);
        drawBox(g, favX, ry, 30, 18, favoritesOnly ? 0xCC1F3527 : (favHover ? cardHoverBg() : cardBg()), favoritesOnly ? ACCENT : BORDER_SUBTLE);
        g.drawString(font, favoritesOnly ? "★" : "☆", favX + 11, ry + 5, favoritesOnly ? ACCENT : MUTED, false);
    }

    private void renderModuleGrid(GuiGraphics g, double mouseX, double mouseY) {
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

        // enableScissor transforms using the active Matrix3x2fStack pose in Minecraft 1.21.11
        g.enableScissor(gridLeft, gridTop, gridLeft + gridWidth, gridBottom);

        if (items.isEmpty()) {
            String msg = favoritesOnly ? "No favorite modules yet. Click ★ on a card." : "No modules match your search.";
            g.drawString(font, msg, gridLeft + (gridWidth - font.width(msg)) / 2, gridTop + 40, MUTED, false);
        } else {
            for (int i = 0; i < items.size(); i++) {
                KriticModule mod = items.get(i);
                int col = i % cols;
                int row = i / cols;
                int cx = gridLeft + col * (cardW + gap);
                int cy = (int) Math.round(gridTop + row * (cardH + gap) - scrollOffset);

                if (cy + cardH < gridTop || cy > gridBottom) continue;

                boolean cardHover = hit(mouseX, mouseY, cx, cy, cardW, cardH) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                int bg = cardHover ? cardHoverBg() : cardBg();
                int border = mod.enabled ? 0x774ADE80 : BORDER_SUBTLE;
                drawBox(g, cx, cy, cardW, cardH, bg, border);

                if (mod.enabled) {
                    g.fill(cx + 8, cy + 1, cx + cardW - 8, cy + 2, 0x994ADE80);
                }

                if (mod.isNew) {
                    g.fill(cx + 5, cy + 4, cx + 24, cy + 12, ACCENT);
                    g.drawString(font, "NEW", cx + 7, cy + 4, 0xFF07120A, false);
                }

                int starX = cx + cardW - 15;
                int starY = cy + 4;
                g.drawString(font, mod.favorite ? "★" : "☆", starX, starY, mod.favorite ? ACCENT : 0xFF6B7685, false);

                int titleY = mod.isNew ? cy + 15 : cy + 7;
                String title = font.plainSubstrByWidth(mod.name, cardW - 22);
                g.drawString(font, title, cx + 7, titleY, TEXT, false);

                // Unique custom pixel-art icon per module!
                KriticModuleIcons.drawIcon(g, mod, cx + cardW / 2, cy + 41);

                int btnY = cy + cardH - 22;
                int gearW = 18;
                boolean gearHover = hit(mouseX, mouseY, cx + 6, btnY, gearW, 16) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                drawBox(g, cx + 6, btnY, gearW, 16, gearHover ? 0xCC334155 : 0xAA1F2937, BORDER_SUBTLE);
                g.drawString(font, "⚙", cx + 11, btnY + 4, TEXT, false);

                int togX = cx + 27;
                int togW = cardW - 33;
                boolean togHover = hit(mouseX, mouseY, togX, btnY, togW, 16) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                int togBg = mod.enabled ? (togHover ? 0xDD267848 : 0xCC1D5E37) : (togHover ? 0xCC334155 : 0xAA1F2630);
                int togBorder = mod.enabled ? ENABLED_BORDER : BORDER_SUBTLE;
                drawBox(g, togX, btnY, togW, 16, togBg, togBorder);
                String stateTxt = mod.enabled ? "Enabled" : "Disabled";
                g.drawString(font, stateTxt, togX + (togW - font.width(stateTxt)) / 2, btnY + 4, mod.enabled ? TEXT : MUTED, false);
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

    /**
     * Lunar-inspired module configuration panel:
     *  - Top bar with Back arrow, module name, and sliding pill toggle for module state.
     *  - Integer settings rendered as sleek draggable horizontal sliders with numeric readout.
     *  - Boolean settings rendered in a clean 2-column grid of sliding ON/OFF pill switches.
     */
    private void renderModuleSettingsView(GuiGraphics g, double mouseX, double mouseY) {
        int sx = winX + 18;
        int right = winX + winW - 18;
        int innerW = right - sx;
        int sy = winY + 50;

        boolean backHover = hit(mouseX, mouseY, sx, sy, 22, 20);
        drawBox(g, sx, sy, 22, 20, backHover ? cardHoverBg() : cardBg(), BORDER_GLASS);
        g.drawString(font, "←", sx + 8, sy + 6, TEXT, false);

        KriticModuleIcons.drawIcon(g, editingModule, sx + 40, sy + 10);
        g.drawString(font, editingModule.name.toUpperCase(), sx + 58, sy + 6, TEXT, false);

        // Sliding pill toggle for module enabled state on header right
        drawPillSwitch(g, right - 38, sy + 2, editingModule.enabled);
        String stateLbl = editingModule.enabled ? "ENABLED" : "DISABLED";
        g.drawString(font, stateLbl, right - 44 - font.width(stateLbl), sy + 6, editingModule.enabled ? ACCENT : MUTED, false);

        g.fill(sx, sy + 26, right, sy + 27, BORDER_SUBTLE);
        g.drawString(font, font.plainSubstrByWidth(editingModule.description, innerW - 8), sx, sy + 32, MUTED, false);

        List<KriticModule.Setting> settings = editingModule.settingList();
        if (settings.isEmpty()) {
            String note = editingModule.isNative
                    ? "This built-in module has no extra options — toggle it ON/OFF above."
                    : "Companion mod profile — install the paired Fabric mod for extra engine controls.";
            g.drawString(font, note, sx, sy + 64, MUTED, false);
            return;
        }

        // Partition settings by type: Sliders first (like Lunar), then 2-column Boolean pill toggles, then Strings
        List<KriticModule.Setting> intSettings = new ArrayList<>();
        List<KriticModule.Setting> boolSettings = new ArrayList<>();
        List<KriticModule.Setting> strSettings = new ArrayList<>();
        for (KriticModule.Setting s : settings) {
            if (s.type == KriticModule.SettingType.INT) intSettings.add(s);
            else if (s.type == KriticModule.SettingType.BOOLEAN) boolSettings.add(s);
            else strSettings.add(s);
        }

        int ry = sy + 52;

        // 1) Horizontal draggable sliders
        for (KriticModule.Setting s : intSettings) {
            if (ry > winY + winH - 36) break;
            g.drawString(font, s.label, sx, ry + 4, TEXT, false);

            int val = s.asInt();
            String numStr = String.valueOf(val);
            int numX = sx + 148;
            g.drawString(font, numStr, numX - font.width(numStr), ry + 4, ACCENT, false);

            int trackX = sx + 162;
            int trackW = right - trackX - 6;
            float pct = s.max == s.min ? 0f : Math.max(0f, Math.min(1f, (val - s.min) / (float) (s.max - s.min)));
            drawSlider(g, trackX, ry + 7, trackW, pct, SLIDER_THUMB);

            ry += 28;
        }

        if (!intSettings.isEmpty() && (!boolSettings.isEmpty() || !strSettings.isEmpty())) {
            ry += 6;
        }

        // 2) Two-column sliding pill toggles (exact Lunar Client feel)
        int colW = (innerW - 20) / 2;
        for (int i = 0; i < boolSettings.size(); i++) {
            KriticModule.Setting s = boolSettings.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = sx + col * (colW + 20);
            int by = ry + row * 24;
            if (by > winY + winH - 30) break;

            drawPillSwitch(g, bx, by, s.asBool());
            g.drawString(font, font.plainSubstrByWidth(s.label, colW - 44), bx + 44, by + 4, TEXT, false);
        }
        int boolRows = (int) Math.ceil(boolSettings.size() / 2.0);
        ry += boolRows * 24 + (boolRows > 0 ? 8 : 0);

        // 3) String presets
        for (KriticModule.Setting s : strSettings) {
            if (ry > winY + winH - 32) break;
            drawBox(g, sx, ry, innerW, 24, cardBg(), BORDER_SUBTLE);
            g.drawString(font, s.label, sx + 10, ry + 8, TEXT, false);
            String txt = s.asString();
            drawBox(g, right - 104, ry + 3, 96, 18, 0xCC0B0D10, BORDER_GLASS);
            g.drawString(font, font.plainSubstrByWidth(txt, 86), right - 98, ry + 8, ACCENT, false);
            ry += 30;
        }
    }

    private void drawPillSwitch(GuiGraphics g, int x, int y, boolean on) {
        int w = 36;
        int h = 15;
        int bg = on ? PILL_ON_BG : PILL_OFF_BG;
        int trackDark = 0xAA3A424E;
        // Outer rounded pill background
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);
        // Subtle darker track recess
        if (on) {
            g.fill(x + 2, y + 2, x + 13, y + h - 2, trackDark);
        } else {
            g.fill(x + w - 13, y + 2, x + w - 2, y + h - 2, trackDark);
        }
        // Label
        String txt = on ? "ON" : "OFF";
        int tx = on ? x + 15 : x + 4;
        g.drawString(font, txt, tx, y + 4, 0xFFFFFFFF, false);
        // Sliding crisp thumb notch
        int knobX = on ? x + 3 : x + w - 12;
        g.fill(knobX, y + 2, knobX + 9, y + h - 2, 0xBBE5E7EB);
        g.fill(knobX + 1, y + 3, knobX + 8, y + h - 3, 0xFFF8FAFC);
    }

    private void drawSlider(GuiGraphics g, int trackX, int trackY, int trackW, float pct, int thumbColor) {
        int clamped = Math.max(0, Math.min(trackW, Math.round(trackW * pct)));
        // Dark slim track
        g.fill(trackX, trackY, trackX + trackW, trackY + 3, 0xBB10141A);
        // Filled progress segment
        if (clamped > 0) {
            g.fill(trackX, trackY, trackX + clamped, trackY + 3, thumbColor);
        }
        // Crisp rounded knob centered on progress
        int kx = trackX + clamped;
        g.fill(kx - 4, trackY - 3, kx + 4, trackY + 6, thumbColor);
        g.fill(kx - 3, trackY - 4, kx + 3, trackY + 7, thumbColor);
        g.fill(kx - 2, trackY - 2, kx + 2, trackY + 5, 0xFFDCEAFE);
    }

    private void renderWaypointsTab(GuiGraphics g, double mouseX, double mouseY) {
        int sx = winX + 14;
        g.drawString(font, "Add Global Waypoint (visible from anywhere, even 10k+ blocks)", sx, winY + 52, TEXT, false);

        int cx = winX + 324;
        for (String hex : WP_COLORS) {
            int argb = 0xFF000000 | KriticConfig.parseHexRgb(hex, 0x4ADE80);
            boolean sel = hex.equalsIgnoreCase(wpColorHex);
            drawBox(g, cx, winY + 72, 16, 18, argb, sel ? 0xFFFFFFFF : BORDER_SUBTLE);
            cx += 19;
        }

        int saveX = winX + winW - 118;
        boolean saveHover = hit(mouseX, mouseY, saveX, winY + 71, 104, 20);
        drawBox(g, saveX, winY + 71, 104, 20, saveHover ? ACCENT_BRIGHT : ACCENT, ACCENT);
        String saveTxt = "Add Waypoint";
        g.drawString(font, saveTxt, saveX + (104 - font.width(saveTxt)) / 2, winY + 77, 0xFF07120A, false);

        int listTop = winY + 102;
        int listBottom = winY + winH - 14;
        int rowH = 26;
        g.fill(sx, listTop - 4, winX + winW - 14, listTop - 3, BORDER_SUBTLE);

        if (config.waypoints.isEmpty()) {
            String msg = "No waypoints saved yet. Add one above or press B in-game.";
            g.drawString(font, msg, winX + (winW - font.width(msg)) / 2, listTop + 36, MUTED, false);
            return;
        }

        BlockPos playerPos = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.blockPosition()
                : BlockPos.ZERO;

        int ry = listTop;
        for (int i = 0; i < config.waypoints.size() && ry + rowH <= listBottom; i++) {
            KriticConfig.Waypoint wp = config.waypoints.get(i);
            drawBox(g, sx, ry, winW - 28, rowH - 2, cardBg(), wp.enabled ? 0x554ADE80 : BORDER_SUBTLE);

            int dotCol = wp.argbColor();
            g.fill(sx + 8, ry + 8, sx + 16, ry + 16, dotCol);

            double dist = Math.sqrt(playerPos.distSqr(new BlockPos(wp.x, wp.y, wp.z)));
            String distStr = WorldProjection.formatDistance(dist, false);
            g.drawString(font, wp.name + " · " + distStr, sx + 22, ry + 8, dotCol, false);

            String coords = wp.x + ", " + wp.y + ", " + wp.z;
            g.drawString(font, coords, sx + 220, ry + 8, MUTED, false);

            int delX = winX + winW - 58;
            drawBox(g, delX, ry + 4, 38, 16, 0xCC3F1D21, 0x77F87171);
            g.drawString(font, "Del", delX + 11, ry + 8, 0xFFFCA5A5, false);

            int togX = delX - 54;
            drawBox(g, togX, ry + 4, 48, 16, wp.enabled ? ENABLED_BG : DISABLED_BG, wp.enabled ? ENABLED_BORDER : BORDER_SUBTLE);
            String tTxt = wp.enabled ? "Shown" : "Hidden";
            g.drawString(font, tTxt, togX + (48 - font.width(tTxt)) / 2, ry + 8, TEXT, false);

            ry += rowH;
        }
    }

    private void renderHudTab(GuiGraphics g, double mouseX, double mouseY) {
        int sx = winX + 16;
        int sy = winY + 54;
        g.drawString(font, "HUD Quick Toggles", sx, sy, TEXT, false);

        int btnW = 138;
        int btnX = winX + winW - 16 - btnW;
        boolean editHover = hit(mouseX, mouseY, btnX, sy - 4, btnW, 18);
        drawBox(g, btnX, sy - 4, btnW, 18, editHover ? ACCENT_BRIGHT : ACCENT, ACCENT);
        String editLbl = "Drag / Resize HUD";
        g.drawString(font, editLbl, btnX + (btnW - font.width(editLbl)) / 2, sy + 1, 0xFF07120A, false);

        sy += 20;

        String[] labels = {
                "Master HUD Overlay",
                "Global 3D Waypoints (10k+ blocks)",
                "FPS, Ping, CPS, Keystrokes & Coords",
                "Visual Armor Status (Spaced Cards)",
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
            drawBox(g, sx, sy, winW - 32, 26, cardBg(), BORDER_SUBTLE);
            g.drawString(font, labels[i], sx + 10, sy + 9, TEXT, false);
            drawPillSwitch(g, winX + winW - 16 - 46, sy + 5, states[i]);
            sy += 32;
        }
    }

    private void renderSettingsTab(GuiGraphics g, double mouseX, double mouseY) {
        int sx = winX + 16;
        int right = winX + winW - 16;
        int innerW = right - sx;
        int sy = winY + 50;

        g.drawString(font, "Appearance & ClickGUI", sx, sy, ACCENT, false);
        sy += 15;

        // Row 1: GUI Blur & Custom Pause Menu pill toggles side-by-side
        int halfW = (innerW - 10) / 2;
        drawBox(g, sx, sy, halfW, 26, cardBg(), BORDER_SUBTLE);
        g.drawString(font, "GUI Background Blur", sx + 10, sy + 9, TEXT, false);
        drawPillSwitch(g, sx + halfW - 44, sy + 5, config.guiBlur);

        drawBox(g, sx + halfW + 10, sy, halfW, 26, cardBg(), BORDER_SUBTLE);
        g.drawString(font, "Custom Pause Menu", sx + halfW + 20, sy + 9, TEXT, false);
        drawPillSwitch(g, right - 44, sy + 5, config.customPauseMenu);
        sy += 32;

        // Row 2: GUI Opacity slider (Blur -> Transparent)
        drawBox(g, sx, sy, innerW, 26, cardBg(), BORDER_SUBTLE);
        g.drawString(font, "GUI Opacity (Clear ↔ Frosted)", sx + 10, sy + 9, TEXT, false);
        String opPct = Math.round(config.guiOpacity * 100f) + "%";
        g.drawString(font, opPct, sx + 228 - font.width(opPct), sy + 9, ACCENT, false);
        int opTrackX = sx + 240;
        int opTrackW = right - opTrackX - 14;
        float opNorm = (config.guiOpacity - 0.20f) / (0.96f - 0.20f);
        drawSlider(g, opTrackX, sy + 11, opTrackW, opNorm, ACCENT);
        sy += 32;

        // Row 3: ClickGUI Scale slider
        drawBox(g, sx, sy, innerW, 26, cardBg(), BORDER_SUBTLE);
        g.drawString(font, "ClickGUI Scale", sx + 10, sy + 9, TEXT, false);
        String scPct = Math.round(config.guiScale * 100f) + "%";
        g.drawString(font, scPct, sx + 228 - font.width(scPct), sy + 9, ACCENT, false);
        int scTrackX = sx + 240;
        int scTrackW = right - scTrackX - 14;
        float scNorm = (config.guiScale - 0.70f) / (1.35f - 0.70f);
        drawSlider(g, scTrackX, sy + 11, scTrackW, scNorm, SLIDER_THUMB);
        sy += 34;

        // Keybinds in compact 2-column grid
        g.drawString(font, "Keybinds", sx, sy, ACCENT, false);
        sy += 13;

        String[][] binds = {
                {"R-Shift", "Open Mod Menu"},
                {"B", "Quick Waypoint"},
                {"N", "Toggle Waypoints"},
                {"M", "Waypoint Manager"},
                {"I", "Toggle Sprint"},
                {"G", "Toggle Fullbright"},
                {"C", "Precision Zoom"}
        };
        for (int i = 0; i < binds.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = sx + col * (halfW + 10);
            int by = sy + row * 21;
            drawBox(g, bx, by, halfW, 18, cardBg(), BORDER_SUBTLE);
            g.drawString(font, binds[i][0], bx + 8, by + 5, ACCENT, false);
            g.drawString(font, binds[i][1], bx + 62, by + 5, TEXT, false);
        }
        sy += 4 * 21 + 8;

        // Auto-Update row
        drawBox(g, sx, sy, innerW, 26, cardBg(), BORDER_SUBTLE);
        g.drawString(font, "Auto-Update: " + KriticAutoUpdater.getStatus(), sx + 10, sy + 9, TEXT, false);

        int chkX = right - 114;
        boolean chkHover = hit(mouseX, mouseY, chkX, sy + 4, 60, 18);
        drawBox(g, chkX, sy + 4, 60, 18, chkHover ? cardHoverBg() : DISABLED_BG, BORDER_GLASS);
        String chkLbl = "Check";
        g.drawString(font, chkLbl, chkX + (60 - font.width(chkLbl)) / 2, sy + 9, TEXT, false);
        drawPillSwitch(g, right - 44, sy + 5, config.autoUpdate);
        sy += 32;

        boolean rstHover = hit(mouseX, mouseY, sx, sy, 148, 22);
        drawBox(g, sx, sy, 148, 22, rstHover ? 0xCC7F1D1D : cardBg(), 0x77F87171);
        g.drawString(font, "Reset Module Defaults", sx + 14, sy + 7, 0xFFFCA5A5, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) return false;
        double mouseX = toGuiX(event.x());
        double mouseY = toGuiY(event.y());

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

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (activeSliderKey != null) {
            applySliderAt(toGuiX(event.x()));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (activeSliderKey != null) {
            if (activeSliderKey.startsWith("mod:")) {
                registry.saveToConfig(config);
            } else {
                config.save();
            }
            activeSliderKey = null;
            activeModSetting = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void applySliderAt(double guiX) {
        float pct = activeSliderTrackW <= 0
                ? 0f
                : (float) Math.max(0.0, Math.min(1.0, (guiX - activeSliderTrackX) / (double) activeSliderTrackW));

        if ("gui-opacity".equals(activeSliderKey)) {
            config.guiOpacity = Math.round((0.20f + pct * (0.96f - 0.20f)) * 100f) / 100f;
        } else if ("gui-scale".equals(activeSliderKey)) {
            config.guiScale = Math.round((0.70f + pct * (1.35f - 0.70f)) * 100f) / 100f;
            syncScaledWidgetBounds();
        } else if (activeModSetting != null) {
            int val = activeModSetting.min + Math.round(pct * (activeModSetting.max - activeModSetting.min));
            activeModSetting.value = Math.max(activeModSetting.min, Math.min(activeModSetting.max, val));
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
        int sx = winX + 18;
        int right = winX + winW - 18;
        int innerW = right - sx;
        int sy = winY + 50;

        if (hit(mouseX, mouseY, sx, sy, 24, 20)) {
            editingModule = null;
            return true;
        }

        // Header module state pill switch
        if (hit(mouseX, mouseY, right - 44, sy, 44, 20)) {
            editingModule.enabled = !editingModule.enabled;
            registry.saveToConfig(config);
            return true;
        }

        List<KriticModule.Setting> intSettings = new ArrayList<>();
        List<KriticModule.Setting> boolSettings = new ArrayList<>();
        List<KriticModule.Setting> strSettings = new ArrayList<>();
        for (KriticModule.Setting s : editingModule.settingList()) {
            if (s.type == KriticModule.SettingType.INT) intSettings.add(s);
            else if (s.type == KriticModule.SettingType.BOOLEAN) boolSettings.add(s);
            else strSettings.add(s);
        }

        int ry = sy + 52;

        // Slider click/drag hit detection
        for (KriticModule.Setting s : intSettings) {
            int trackX = sx + 162;
            int trackW = right - trackX - 6;
            if (hit(mouseX, mouseY, trackX - 6, ry, trackW + 12, 20)) {
                activeSliderKey = "mod:" + s.key;
                activeSliderTrackX = trackX;
                activeSliderTrackW = trackW;
                activeModSetting = s;
                applySliderAt(mouseX);
                return true;
            }
            ry += 28;
        }

        if (!intSettings.isEmpty() && (!boolSettings.isEmpty() || !strSettings.isEmpty())) {
            ry += 6;
        }

        // 2-column Boolean pill toggle hits
        int colW = (innerW - 20) / 2;
        for (int i = 0; i < boolSettings.size(); i++) {
            KriticModule.Setting s = boolSettings.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = sx + col * (colW + 20);
            int by = ry + row * 24;
            if (hit(mouseX, mouseY, bx, by - 2, colW, 20)) {
                s.value = !s.asBool();
                registry.saveToConfig(config);
                return true;
            }
        }
        int boolRows = (int) Math.ceil(boolSettings.size() / 2.0);
        ry += boolRows * 24 + (boolRows > 0 ? 8 : 0);

        // String preset hits
        for (KriticModule.Setting s : strSettings) {
            if (hit(mouseX, mouseY, right - 104, ry + 2, 96, 20)) {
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
            ry += 30;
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

        int sy = winY + 74;
        int bx = winX + winW - 16 - 48;
        for (int i = 0; i < 7; i++) {
            if (hit(mouseX, mouseY, bx, sy + 2, 42, 22)) {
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
        int right = winX + winW - 16;
        int innerW = right - sx;
        int halfW = (innerW - 10) / 2;
        int sy = winY + 65;

        // GUI Blur pill toggle
        if (hit(mouseX, mouseY, sx + halfW - 48, sy + 2, 42, 22)) {
            config.guiBlur = !config.guiBlur;
            config.save();
            return true;
        }
        // Custom Pause Menu pill toggle
        if (hit(mouseX, mouseY, right - 48, sy + 2, 42, 22)) {
            config.customPauseMenu = !config.customPauseMenu;
            config.save();
            return true;
        }
        sy += 32;

        // GUI Opacity slider
        int opTrackX = sx + 240;
        int opTrackW = right - opTrackX - 14;
        if (hit(mouseX, mouseY, opTrackX - 6, sy, opTrackW + 12, 26)) {
            activeSliderKey = "gui-opacity";
            activeSliderTrackX = opTrackX;
            activeSliderTrackW = opTrackW;
            applySliderAt(mouseX);
            return true;
        }
        sy += 32;

        // ClickGUI Scale slider
        int scTrackX = sx + 240;
        int scTrackW = right - scTrackX - 14;
        if (hit(mouseX, mouseY, scTrackX - 6, sy, scTrackW + 12, 26)) {
            activeSliderKey = "gui-scale";
            activeSliderTrackX = scTrackX;
            activeSliderTrackW = scTrackW;
            applySliderAt(mouseX);
            return true;
        }
        sy += 34 + 13 + 4 * 21 + 8;

        // Auto-Update Check button + pill toggle
        int chkX = right - 114;
        if (hit(mouseX, mouseY, chkX, sy + 4, 60, 18)) {
            KriticAutoUpdater.checkAsync(config, true);
            return true;
        }
        if (hit(mouseX, mouseY, right - 48, sy + 2, 42, 22)) {
            config.autoUpdate = !config.autoUpdate;
            config.save();
            return true;
        }
        sy += 32;

        if (hit(mouseX, mouseY, sx, sy, 148, 22)) {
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
            this.minecraft.setScreen(new KriticHudEditorScreen(config, registry, hudOverlay, this));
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

    private void drawBox(GuiGraphics g, int x, int y, int w, int h, int bg, int border) {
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

