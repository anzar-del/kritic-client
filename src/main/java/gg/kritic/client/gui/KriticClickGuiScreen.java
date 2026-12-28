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

import java.util.ArrayList;
import java.util.List;

/**
 * Exact Lunar-inspired ClickGUI for Kritic Client 26.2:
 *  - Header #18191B (logo left, centered MODS / SETTINGS / WAYPOINTS tabs, X right)
 *  - Left profile sidebar #141517 (Default, PvP, Survival, Minimal, SAVE PROFILE, EDIT HUD LAYOUT)
 *  - Filter row: ALL, NEW (#4D7C0F), HUD, SERVER, MECHANIC + dark search bar
 *  - 3 BIG module cards per row with scaled white icons, OPTIONS split row,
 *    and emerald ENABLED (#29B06B) / crimson DISABLED (#BE2A52) bottom bars
 *  - Theme accent color picker, Shape Profile (Rounded / Rounded Square / Square),
 *    and per-server Waypoint saves.
 */
public class KriticClickGuiScreen extends Screen {
    public enum Tab {
        MODULES,
        SETTINGS,
        WAYPOINTS
    }

    private enum FilterTag {
        ALL,
        NEW,
        HUD,
        SERVER,
        MECHANIC
    }

    // Exact Lunar palette
    private static final int HDR_RGB = 0x18191B;
    private static final int SIDEBAR_RGB = 0x141517;
    private static final int BODY_RGB = 0x1C1D20;
    private static final int CARD_RGB = 0x25272B;
    private static final int CARD_HOVER_RGB = 0x2C2E33;
    private static final int CARD_BORDER = 0xFF34373D;
    private static final int TAB_BG = 0xFF2D2F33;
    private static final int TAB_BORDER = 0xFF3E4147;
    private static final int OPTIONS_BG = 0xFF3A3D42;
    private static final int OPTIONS_HOVER = 0xFF474B52;
    private static final int ENABLED_BAR = 0xFF29B06B;
    private static final int ENABLED_BAR_HOVER = 0xFF31C278;
    private static final int DISABLED_BAR = 0xFFBE2A52;
    private static final int DISABLED_BAR_HOVER = 0xFFD4325E;
    private static final int NEW_TAG_BG = 0xFF4D7C0F;
    private static final int SLATE_TAG_BG = 0xFF3B5272;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9CA3AF;

    private static final String[] PROFILES = {"Default", "PvP", "Survival", "Minimal"};

    private static final String[][] THEME_PRESETS = {
            {"Blue", "#3B82F6"},
            {"Emerald", "#29B06B"},
            {"Cyan", "#06B6D4"},
            {"Purple", "#8B5CF6"},
            {"Amber", "#F59E0B"},
            {"Crimson", "#E11D48"},
            {"Ice", "#E2E8F0"}
    };

    private static final String[][] BOX_STYLES = {
            {"Rounded", "rounded"},
            {"Rounded Sq", "rounded-square"},
            {"Square", "square"}
    };

    private static final String[] WP_COLORS = {"#29B06B", "#3B82F6", "#06B6D4", "#FACC15", "#E11D48", "#8B5CF6"};

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;

    private Tab activeTab;
    private FilterTag activeFilter = FilterTag.ALL;
    private boolean favoritesOnly = false;
    private KriticModule editingModule = null;
    private double scrollOffset = 0;

    private String saveFeedback = "";
    private long saveFeedbackUntilMs = 0L;

    // Draggable slider state
    private String activeSliderKey = null;
    private int activeSliderTrackX = 0;
    private int activeSliderTrackW = 100;
    private KriticModule.Setting activeModSetting = null;

    private EditBox searchBox;
    private EditBox wpNameBox;
    private EditBox wpXBox;
    private EditBox wpYBox;
    private EditBox wpZBox;
    private String wpColorHex = "#3B82F6";

    private int winX, winY, winW, winH;
    private int headerH = 38;
    private int sidebarW = 114;

    public KriticClickGuiScreen(KriticConfig config, ModuleRegistry registry, KriticHudOverlay hudOverlay, Tab initialTab) {
        super(Component.literal("Kritic Client"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
        this.activeTab = initialTab;
        if (config.themeColorHex != null && !config.themeColorHex.isBlank()) {
            this.wpColorHex = config.themeColorHex;
        }
    }

    @Override
    protected void init() {
        super.init();
        computeWindowBounds();

        searchBox = new EditBox(this.font, winX + winW - 140, winY + headerH + 8, 126, 18, Component.literal("search"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("search"));
        searchBox.setBordered(true);
        searchBox.setResponder(s -> scrollOffset = 0);
        addRenderableWidget(searchBox);

        BlockPos pos = Minecraft.getInstance().player != null
                ? Minecraft.getInstance().player.blockPosition()
                : BlockPos.ZERO;

        int mx = mainX();
        wpNameBox = new EditBox(this.font, mx + 10, winY + headerH + 34, 120, 18, Component.literal("Name"));
        wpNameBox.setHint(Component.literal("Waypoint name"));
        wpXBox = new EditBox(this.font, mx + 136, winY + headerH + 34, 48, 18, Component.literal("X"));
        wpXBox.setValue(String.valueOf(pos.getX()));
        wpYBox = new EditBox(this.font, mx + 190, winY + headerH + 34, 40, 18, Component.literal("Y"));
        wpYBox.setValue(String.valueOf(pos.getY()));
        wpZBox = new EditBox(this.font, mx + 236, winY + headerH + 34, 48, 18, Component.literal("Z"));
        wpZBox.setValue(String.valueOf(pos.getZ()));

        addRenderableWidget(wpNameBox);
        addRenderableWidget(wpXBox);
        addRenderableWidget(wpYBox);
        addRenderableWidget(wpZBox);

        syncWidgetVisibility();
        syncScaledWidgetBounds();
    }

    private void computeWindowBounds() {
        winW = Math.min(this.width - 28, 636);
        winH = Math.min(this.height - 28, 378);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;
    }

    private int mainX() {
        return winX + sidebarW;
    }

    private int mainW() {
        return winW - sidebarW;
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
        placeWidget(searchBox, winX + winW - 134, winY + headerH + 8, 122, 18, s);
        int mx = mainX();
        placeWidget(wpNameBox, mx + 10, winY + headerH + 34, 118, 18, s);
        placeWidget(wpXBox, mx + 132, winY + headerH + 34, 48, 18, s);
        placeWidget(wpYBox, mx + 184, winY + headerH + 34, 38, 18, s);
        placeWidget(wpZBox, mx + 226, winY + headerH + 34, 48, 18, s);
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

    private int alphaRgb(int rgb, float mult) {
        float a = Math.max(0.25f, Math.min(0.99f, config.guiOpacity * mult));
        return (Math.round(a * 255f) << 24) | (rgb & 0x00FFFFFF);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Blurred backdrop invoked strictly once inside extractRenderState to prevent 26.2 duplicate blur error.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int rawMouseX, int rawMouseY, float partialTick) {
        computeWindowBounds();
        syncWidgetVisibility();
        syncScaledWidgetBounds();

        if (config.guiBlur) {
            this.extractBlurredBackground(g);
        }

        // Soft ambient dim behind window
        int dimA = Math.max(0x20, Math.min(0xAA, Math.round(config.guiOpacity * 115f)));
        g.fill(0, 0, this.width, this.height, (dimA << 24) | 0x0007080A);

        double mouseX = toGuiX(rawMouseX);
        double mouseY = toGuiY(rawMouseY);

        float cx = this.width / 2f;
        float cy = this.height / 2f;
        float scale = guiScale();

        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        g.pose().translate(-cx, -cy);

        // Outer shell
        drawStyledBox(g, winX, winY, winW, winH, alphaRgb(BODY_RGB, 1.0f), 0xFF2C2E33);

        // Top Header (#18191B)
        g.fill(winX + 1, winY + 1, winX + winW - 1, winY + headerH, alphaRgb(HDR_RGB, 1.08f));
        g.fill(winX + 1, winY + headerH, winX + winW - 1, winY + headerH + 1, 0xFF2B2D32);

        // Left Sidebar (#141517)
        g.fill(winX + 1, winY + headerH + 1, winX + sidebarW, winY + winH - 1, alphaRgb(SIDEBAR_RGB, 1.05f));
        g.fill(winX + sidebarW, winY + headerH + 1, winX + sidebarW + 1, winY + winH - 1, 0xFF2B2D32);

        renderHeader(g, mouseX, mouseY);
        renderSidebar(g, mouseX, mouseY);

        if (activeTab == Tab.MODULES) {
            if (editingModule != null) {
                renderModuleSettingsView(g, mouseX, mouseY);
            } else {
                renderFilterRow(g, mouseX, mouseY);
                renderModuleGrid(g, mouseX, mouseY);
            }
        } else if (activeTab == Tab.SETTINGS) {
            renderSettingsTab(g, mouseX, mouseY);
        } else {
            renderWaypointsTab(g, mouseX, mouseY);
        }

        g.pose().popMatrix();

        // Render EditBoxes in screen coords (aligned to scaled bounds)
        super.extractRenderState(g, rawMouseX, rawMouseY, partialTick);
    }

    private void renderHeader(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        int hy = winY;
        int accent = config.accentArgb();

        // White hexagon Kritic crest + bold KRITIC CLIENT branding
        drawKriticCrest(g, winX + 20, hy + headerH / 2, accent);
        g.text(font, "KRITIC", winX + 34, hy + 15, TEXT, true);
        g.text(font, "CLIENT", winX + 34 + font.width("KRITIC "), hy + 15, MUTED, false);

        // Centered tabs: MODS | SETTINGS | WAYPOINTS
        Tab[] tabs = {Tab.MODULES, Tab.SETTINGS, Tab.WAYPOINTS};
        String[] labels = {"MODS", "SETTINGS", "WAYPOINTS"};
        int tabGap = 6;
        int totalTabW = 0;
        for (String l : labels) totalTabW += font.width(l) + 22;
        totalTabW += tabGap * (tabs.length - 1);

        int tx = winX + (winW - totalTabW) / 2 + 24;
        int ty = hy + 9;
        for (int i = 0; i < tabs.length; i++) {
            boolean active = activeTab == tabs[i];
            int tw = font.width(labels[i]) + 22;
            boolean hover = hit(mouseX, mouseY, tx, ty, tw, 20);
            int bg = active ? 0xFF393C42 : (hover ? 0xFF32353A : TAB_BG);
            int border = active ? accent : TAB_BORDER;
            drawStyledBox(g, tx, ty, tw, 20, bg, border);
            g.text(font, labels[i], tx + (tw - font.width(labels[i])) / 2, ty + 6, active ? TEXT : MUTED, false);
            tx += tw + tabGap;
        }

        // Far right X close button
        int closeX = winX + winW - 30;
        int closeY = hy + 9;
        boolean closeHover = hit(mouseX, mouseY, closeX, closeY, 20, 20);
        drawStyledBox(g, closeX, closeY, 20, 20, closeHover ? 0xFFBE2A52 : TAB_BG, closeHover ? 0xFFE11D48 : TAB_BORDER);
        g.text(font, "×", closeX + 7, closeY + 6, TEXT, false);
    }

    private void renderSidebar(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        int sx = winX + 8;
        int sw = sidebarW - 16;
        int py = winY + headerH + 10;

        for (String prof : PROFILES) {
            boolean active = prof.equalsIgnoreCase(config.activeProfile);
            boolean hover = hit(mouseX, mouseY, sx, py, sw, 22);
            int bg = active ? 0xFF282B30 : (hover ? 0xFF1E2024 : 0xFF18191C);
            int border = active ? config.accentArgb() : 0xFF2A2D32;
            drawStyledBox(g, sx, py, sw, 22, bg, border);
            if (active) {
                g.fill(sx + 1, py + 4, sx + 3, py + 18, config.accentArgb());
            }
            g.text(font, prof, sx + 8, py + 7, active ? TEXT : MUTED, active);
            g.text(font, "✎", sx + sw - 12, py + 7, active ? TEXT : 0xFF6B7280, false);
            py += 26;
        }

        // Bottom SAVE PROFILE + EDIT HUD LAYOUT buttons
        int editY = winY + winH - 30;
        int saveY = editY - 26;

        boolean saveHover = hit(mouseX, mouseY, sx, saveY, sw, 20);
        String saveLbl = System.currentTimeMillis() < saveFeedbackUntilMs ? saveFeedback : "SAVE PROFILE";
        drawStyledBox(g, sx, saveY, sw, 20, saveHover ? 0xFF25282D : 0xFF191B1E, 0xFF3E4147);
        g.text(font, saveLbl, sx + (sw - font.width(saveLbl)) / 2, saveY + 6, System.currentTimeMillis() < saveFeedbackUntilMs ? 0xFF29B06B : MUTED, false);

        boolean editHover = hit(mouseX, mouseY, sx, editY, sw, 22);
        int editBg = editHover ? config.accentHoverArgb() : config.accentArgb();
        drawStyledBox(g, sx, editY, sw, 22, editBg, editBg);
        String editLbl = "EDIT HUD";
        g.text(font, editLbl, sx + (sw - font.width(editLbl)) / 2, editY + 7, TEXT, true);
    }

    private void renderFilterRow(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        int ry = winY + headerH + 8;
        int x = mainX() + 10;

        FilterTag[] tags = {FilterTag.ALL, FilterTag.NEW, FilterTag.HUD, FilterTag.SERVER, FilterTag.MECHANIC};
        String[] labels = {"ALL", "NEW", "HUD", "SERVER", "MECHANIC"};

        for (int i = 0; i < tags.length; i++) {
            boolean active = activeFilter == tags[i];
            int tw = font.width(labels[i]) + 14;
            boolean hover = hit(mouseX, mouseY, x, ry, tw, 18);

            int baseBg;
            if (tags[i] == FilterTag.ALL) {
                baseBg = active ? config.accentArgb() : 0xFF2E3A4B;
            } else if (tags[i] == FilterTag.NEW) {
                baseBg = active ? 0xFF65A30D : NEW_TAG_BG;
            } else {
                baseBg = active ? config.accentArgb() : (hover ? 0xFF47638A : SLATE_TAG_BG);
            }
            int border = active ? 0xAAFFFFFF : 0x22FFFFFF;
            drawStyledBox(g, x, ry, tw, 18, baseBg, border);
            g.text(font, labels[i], x + 7, ry + 5, TEXT, true);
            x += tw + 5;
        }

        // Favorites toggle button next to tags
        boolean favHover = hit(mouseX, mouseY, x + 2, ry, 20, 18);
        drawStyledBox(g, x + 2, ry, 20, 18, favoritesOnly ? config.accentArgb() : (favHover ? OPTIONS_HOVER : TAB_BG), favoritesOnly ? 0xAAFFFFFF : TAB_BORDER);
        g.text(font, favoritesOnly ? "★" : "☆", x + 8, ry + 5, favoritesOnly ? TEXT : MUTED, false);
    }

    private List<KriticModule> filteredModules() {
        String query = searchBox != null ? searchBox.getValue() : "";
        Category cat = switch (activeFilter) {
            case HUD -> Category.HUD;
            case SERVER -> Category.MEMORY;
            case MECHANIC -> Category.RENDERING;
            default -> null;
        };
        if (activeFilter == FilterTag.MECHANIC) {
            List<KriticModule> out = new ArrayList<>();
            out.addAll(registry.filterByTag(Category.RENDERING, query, favoritesOnly, false));
            out.addAll(registry.filterByTag(Category.COMBAT, query, favoritesOnly, false));
            return out;
        }
        return registry.filterByTag(cat, query, favoritesOnly, activeFilter == FilterTag.NEW);
    }

    /**
     * Exact Lunar Client 3-BIG-cards-per-row grid!
     */
    private void renderModuleGrid(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        List<KriticModule> items = filteredModules();

        int gridLeft = mainX() + 10;
        int gridRight = winX + winW - 12;
        int gridTop = winY + headerH + 34;
        int gridBottom = winY + winH - 10;
        int gridWidth = gridRight - gridLeft;

        int cols = 3;
        int gap = 9;
        int cardW = (gridWidth - gap * (cols - 1)) / cols;
        int cardH = 114;

        int rows = (int) Math.ceil(items.size() / (double) cols);
        int contentH = Math.max(0, rows * (cardH + gap) - gap);
        int viewH = gridBottom - gridTop;
        double maxScroll = Math.max(0, contentH - viewH);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        // enableScissor transforms using active Matrix3x2fStack pose in 26.2 (pass local GUI coords)
        g.enableScissor(gridLeft, gridTop, gridRight, gridBottom);

        if (items.isEmpty()) {
            String msg = favoritesOnly ? "No favorites yet. Click ★ on a module card." : "No modules match your search.";
            g.text(font, msg, gridLeft + (gridWidth - font.width(msg)) / 2, gridTop + 44, MUTED, false);
        } else {
            for (int i = 0; i < items.size(); i++) {
                KriticModule mod = items.get(i);
                int col = i % cols;
                int row = i / cols;
                int cx = gridLeft + col * (cardW + gap);
                int cy = (int) Math.round(gridTop + row * (cardH + gap) - scrollOffset);

                if (cy + cardH < gridTop || cy > gridBottom) continue;

                boolean cardHover = hit(mouseX, mouseY, cx, cy, cardW, cardH) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                int bg = alphaRgb(cardHover ? CARD_HOVER_RGB : CARD_RGB, 1.0f);
                drawStyledBox(g, cx, cy, cardW, cardH, bg, CARD_BORDER);

                // Big crisp centered white custom icon!
                KriticModuleIcons.drawIconScaled(g, mod, cx + cardW / 2, cy + 32, 1.65f, true);

                // Centered modernized module name
                String title = font.plainSubstrByWidth(mod.name, cardW - 14);
                g.text(font, title, cx + (cardW - font.width(title)) / 2, cy + 56, TEXT, true);

                // Split row: OPTIONS left + small gear/fav square right
                int optY = cy + cardH - 42;
                int favBtnW = 24;
                int optW = cardW - 12 - favBtnW - 3;
                boolean optHover = hit(mouseX, mouseY, cx + 6, optY, optW, 17) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                drawStyledBox(g, cx + 6, optY, optW, 17, optHover ? OPTIONS_HOVER : OPTIONS_BG, 0xFF4B4F57);
                String optLbl = "OPTIONS";
                g.text(font, optLbl, cx + 6 + (optW - font.width(optLbl)) / 2, optY + 5, TEXT, false);

                int favX = cx + 6 + optW + 3;
                boolean favHover = hit(mouseX, mouseY, favX, optY, favBtnW, 17) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                drawStyledBox(g, favX, optY, favBtnW, 17, favHover ? OPTIONS_HOVER : OPTIONS_BG, 0xFF4B4F57);
                g.text(font, mod.favorite ? "★" : "⚙", favX + 8, optY + 5, mod.favorite ? 0xFFFACC15 : TEXT, false);

                // Full-width bottom ENABLED (#29B06B) / DISABLED (#BE2A52) bar
                int barY = cy + cardH - 22;
                int barW = cardW - 12;
                boolean barHover = hit(mouseX, mouseY, cx + 6, barY, barW, 16) && hit(mouseX, mouseY, gridLeft, gridTop, gridWidth, viewH);
                int barCol = mod.enabled
                        ? (barHover ? ENABLED_BAR_HOVER : ENABLED_BAR)
                        : (barHover ? DISABLED_BAR_HOVER : DISABLED_BAR);
                drawStyledBox(g, cx + 6, barY, barW, 16, barCol, barCol);
                String stateTxt = mod.enabled ? "ENABLED" : "DISABLED";
                g.text(font, stateTxt, cx + 6 + (barW - font.width(stateTxt)) / 2, barY + 4, TEXT, true);
            }
        }

        g.disableScissor();

        if (maxScroll > 0) {
            int barX = winX + winW - 6;
            int thumbH = Math.max(22, (int) ((viewH / (double) contentH) * viewH));
            int thumbY = gridTop + (int) ((scrollOffset / maxScroll) * (viewH - thumbH));
            g.fill(barX, gridTop, barX + 3, gridBottom, 0x22FFFFFF);
            g.fill(barX, thumbY, barX + 3, thumbY + thumbH, config.accentArgb());
        }
    }

    private void renderModuleSettingsView(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        int sx = mainX() + 14;
        int right = winX + winW - 14;
        int innerW = right - sx;
        int sy = winY + headerH + 12;

        boolean backHover = hit(mouseX, mouseY, sx, sy, 22, 20);
        drawStyledBox(g, sx, sy, 22, 20, backHover ? OPTIONS_HOVER : TAB_BG, TAB_BORDER);
        g.text(font, "←", sx + 8, sy + 6, TEXT, false);

        KriticModuleIcons.drawIconScaled(g, editingModule, sx + 40, sy + 10, 1.0f, true);
        g.text(font, editingModule.name.toUpperCase(), sx + 58, sy + 6, TEXT, true);

        drawPillSwitch(g, right - 38, sy + 2, editingModule.enabled);
        String stateLbl = editingModule.enabled ? "ENABLED" : "DISABLED";
        g.text(font, stateLbl, right - 44 - font.width(stateLbl), sy + 6, editingModule.enabled ? ENABLED_BAR : DISABLED_BAR, true);

        g.fill(sx, sy + 26, right, sy + 27, 0xFF2B2D32);
        g.text(font, font.plainSubstrByWidth(editingModule.description, innerW - 8), sx, sy + 32, MUTED, false);

        List<KriticModule.Setting> settings = editingModule.settingList();
        if (settings.isEmpty()) {
            String note = editingModule.isNative
                    ? "No extra options — toggle this module ON/OFF above."
                    : "Companion profile — pair with the matching Fabric mod.";
            g.text(font, note, sx, sy + 64, MUTED, false);
            return;
        }

        List<KriticModule.Setting> intSettings = new ArrayList<>();
        List<KriticModule.Setting> boolSettings = new ArrayList<>();
        List<KriticModule.Setting> strSettings = new ArrayList<>();
        for (KriticModule.Setting s : settings) {
            if (s.type == KriticModule.SettingType.INT) intSettings.add(s);
            else if (s.type == KriticModule.SettingType.BOOLEAN) boolSettings.add(s);
            else strSettings.add(s);
        }

        int ry = sy + 52;
        for (KriticModule.Setting s : intSettings) {
            if (ry > winY + winH - 36) break;
            g.text(font, s.label, sx, ry + 4, TEXT, false);
            int val = s.asInt();
            String numStr = String.valueOf(val);
            int numX = sx + 148;
            g.text(font, numStr, numX - font.width(numStr), ry + 4, config.accentArgb(), true);

            int trackX = sx + 160;
            int trackW = right - trackX - 6;
            float pct = s.max == s.min ? 0f : Math.max(0f, Math.min(1f, (val - s.min) / (float) (s.max - s.min)));
            drawSlider(g, trackX, ry + 7, trackW, pct, config.accentArgb());
            ry += 28;
        }

        if (!intSettings.isEmpty() && (!boolSettings.isEmpty() || !strSettings.isEmpty())) {
            ry += 6;
        }

        int colW = (innerW - 18) / 2;
        for (int i = 0; i < boolSettings.size(); i++) {
            KriticModule.Setting s = boolSettings.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = sx + col * (colW + 18);
            int by = ry + row * 24;
            if (by > winY + winH - 30) break;

            drawPillSwitch(g, bx, by, s.asBool());
            g.text(font, font.plainSubstrByWidth(s.label, colW - 44), bx + 42, by + 4, TEXT, false);
        }
        int boolRows = (int) Math.ceil(boolSettings.size() / 2.0);
        ry += boolRows * 24 + (boolRows > 0 ? 8 : 0);

        for (KriticModule.Setting s : strSettings) {
            if (ry > winY + winH - 32) break;
            drawStyledBox(g, sx, ry, innerW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
            g.text(font, s.label, sx + 10, ry + 8, TEXT, false);
            drawStyledBox(g, right - 104, ry + 3, 96, 18, 0xFF141517, TAB_BORDER);
            g.text(font, font.plainSubstrByWidth(s.asString(), 86), right - 98, ry + 8, config.accentArgb(), true);
            ry += 30;
        }
    }

    private void renderSettingsTab(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        int sx = mainX() + 12;
        int right = winX + winW - 12;
        int innerW = right - sx;
        int halfW = (innerW - 8) / 2;
        int sy = winY + headerH + 12;

        g.text(font, "THEME & LAUNCHER COLOR", sx, sy, config.accentArgb(), true);
        sy += 12;

        // Live theme accent color swatches
        drawStyledBox(g, sx, sy, innerW, 28, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        int swX = sx + 8;
        int swW = Math.max(40, (innerW - 16 - (THEME_PRESETS.length - 1) * 5) / THEME_PRESETS.length);
        for (String[] preset : THEME_PRESETS) {
            int argb = 0xFF000000 | KriticConfig.parseHexRgb(preset[1], 0x3B82F6);
            boolean active = preset[1].equalsIgnoreCase(config.themeColorHex);
            boolean hover = hit(mouseX, mouseY, swX, sy + 4, swW, 20);
            drawStyledBox(g, swX, sy + 4, swW, 20, argb, active ? 0xFFFFFFFF : (hover ? 0xAAFFFFFF : 0x22000000));
            int lblCol = "#E2E8F0".equalsIgnoreCase(preset[1]) ? 0xFF111419 : 0xFFFFFFFF;
            g.text(font, preset[0], swX + (swW - font.width(preset[0])) / 2, sy + 10, lblCol, !"#E2E8F0".equalsIgnoreCase(preset[1]));
            swX += swW + 5;
        }
        sy += 34;

        // Shape Profile Switcher: Rounded / Rounded Square / Square
        g.text(font, "MODULE & HUD SHAPE PROFILE", sx, sy, config.accentArgb(), true);
        sy += 12;
        int stW = (innerW - 12) / 3;
        for (int i = 0; i < BOX_STYLES.length; i++) {
            int bx = sx + i * (stW + 6);
            boolean active = BOX_STYLES[i][1].equalsIgnoreCase(config.boxStyle);
            boolean hover = hit(mouseX, mouseY, bx, sy, stW, 22);
            drawStyledBox(g, bx, sy, stW, 22, active ? config.accentArgb() : (hover ? CARD_HOVER_RGB | 0xFF000000 : alphaRgb(CARD_RGB, 1.0f)), active ? 0xFFFFFFFF : CARD_BORDER);
            g.text(font, BOX_STYLES[i][0], bx + (stW - font.width(BOX_STYLES[i][0])) / 2, sy + 7, TEXT, active);
        }
        sy += 30;

        // Sliders: GUI Opacity & ClickGUI Scale
        drawStyledBox(g, sx, sy, innerW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "GUI Opacity", sx + 10, sy + 8, TEXT, false);
        String opPct = Math.round(config.guiOpacity * 100f) + "%";
        g.text(font, opPct, sx + 132 - font.width(opPct), sy + 8, config.accentArgb(), true);
        int opTrackX = sx + 144;
        int opTrackW = right - opTrackX - 12;
        drawSlider(g, opTrackX, sy + 10, opTrackW, (config.guiOpacity - 0.20f) / (0.96f - 0.20f), config.accentArgb());
        sy += 28;

        drawStyledBox(g, sx, sy, innerW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "ClickGUI Scale", sx + 10, sy + 8, TEXT, false);
        String scPct = Math.round(config.guiScale * 100f) + "%";
        g.text(font, scPct, sx + 132 - font.width(scPct), sy + 8, config.accentArgb(), true);
        int scTrackX = sx + 144;
        int scTrackW = right - scTrackX - 12;
        drawSlider(g, scTrackX, sy + 10, scTrackW, (config.guiScale - 0.70f) / (1.35f - 0.70f), config.accentArgb());
        sy += 30;

        // 2x2 Toggles: Blur | Custom Title | Custom Pause | Auto-Update
        drawStyledBox(g, sx, sy, halfW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "GUI Blur", sx + 10, sy + 8, TEXT, false);
        drawPillSwitch(g, sx + halfW - 42, sy + 4, config.guiBlur);

        drawStyledBox(g, sx + halfW + 8, sy, halfW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "Custom Title", sx + halfW + 18, sy + 8, TEXT, false);
        drawPillSwitch(g, right - 42, sy + 4, config.customTitleScreen);
        sy += 28;

        drawStyledBox(g, sx, sy, halfW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "Custom Pause", sx + 10, sy + 8, TEXT, false);
        drawPillSwitch(g, sx + halfW - 42, sy + 4, config.customPauseMenu);

        drawStyledBox(g, sx + halfW + 8, sy, halfW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, "Auto-Update", sx + halfW + 18, sy + 8, TEXT, false);
        drawPillSwitch(g, right - 42, sy + 4, config.autoUpdate);
        sy += 30;

        // Keybinds compact row
        g.text(font, "KEYBINDS:  R-Shift Menu  ·  B Waypoint  ·  N Toggle  ·  C Zoom  ·  G Fullbright", sx, sy, MUTED, false);
        sy += 16;

        // Auto-Update status + Check + Reset Defaults
        drawStyledBox(g, sx, sy, innerW, 24, alphaRgb(CARD_RGB, 1.0f), CARD_BORDER);
        g.text(font, font.plainSubstrByWidth("Updater: " + KriticAutoUpdater.getStatus(), innerW - 76), sx + 10, sy + 8, MUTED, false);
        int chkX = right - 64;
        boolean chkHover = hit(mouseX, mouseY, chkX, sy + 3, 56, 18);
        drawStyledBox(g, chkX, sy + 3, 56, 18, chkHover ? OPTIONS_HOVER : OPTIONS_BG, TAB_BORDER);
        g.text(font, "Check", chkX + (56 - font.width("Check")) / 2, sy + 8, TEXT, false);
        sy += 30;

        boolean rstHover = hit(mouseX, mouseY, sx, sy, 142, 22);
        drawStyledBox(g, sx, sy, 142, 22, rstHover ? DISABLED_BAR_HOVER : DISABLED_BAR, DISABLED_BAR);
        g.text(font, "Reset Defaults", sx + (142 - font.width("Reset Defaults")) / 2, sy + 7, TEXT, true);
    }

    private void renderWaypointsTab(GuiGraphicsExtractor g, double mouseX, double mouseY) {
        Minecraft mc = Minecraft.getInstance();
        String serverKey = KriticConfig.currentServerKey(mc);
        String serverLabel = KriticConfig.currentServerLabel(mc);

        int sx = mainX() + 10;
        int right = winX + winW - 12;

        g.text(font, "PER-SERVER WAYPOINTS", sx, winY + headerH + 12, TEXT, true);
        int badgeW = font.width(serverLabel) + 12;
        drawStyledBox(g, right - badgeW, winY + headerH + 9, badgeW, 15, 0xFF282B30, config.accentArgb());
        g.text(font, serverLabel, right - badgeW + 6, winY + headerH + 13, config.accentArgb(), true);

        // Color swatches next to XYZ boxes
        int cx = sx + 280;
        for (String hex : WP_COLORS) {
            int argb = 0xFF000000 | KriticConfig.parseHexRgb(hex, 0x29B06B);
            boolean sel = hex.equalsIgnoreCase(wpColorHex);
            drawStyledBox(g, cx, winY + headerH + 34, 15, 18, argb, sel ? 0xFFFFFFFF : 0x22000000);
            cx += 18;
        }

        int saveX = right - 86;
        boolean saveHover = hit(mouseX, mouseY, saveX, winY + headerH + 34, 86, 18);
        drawStyledBox(g, saveX, winY + headerH + 34, 86, 18, saveHover ? ENABLED_BAR_HOVER : ENABLED_BAR, ENABLED_BAR);
        g.text(font, "SAVE POINT", saveX + (86 - font.width("SAVE POINT")) / 2, winY + headerH + 39, TEXT, true);

        int listTop = winY + headerH + 62;
        int listBottom = winY + winH - 12;
        g.fill(sx, listTop - 4, right, listTop - 3, 0xFF2B2D32);

        List<KriticConfig.Waypoint> serverPoints = new ArrayList<>();
        for (KriticConfig.Waypoint wp : config.waypoints) {
            if (wp.matchesServer(serverKey)) {
                serverPoints.add(wp);
            }
        }

        if (serverPoints.isEmpty()) {
            String msg = "No waypoints saved for " + serverLabel + ". Press B in-game or add above.";
            g.text(font, font.plainSubstrByWidth(msg, right - sx - 10), sx + 6, listTop + 34, MUTED, false);
            return;
        }

        BlockPos playerPos = mc.player != null ? mc.player.blockPosition() : BlockPos.ZERO;
        int rowH = 26;
        int ry = listTop;
        for (KriticConfig.Waypoint wp : serverPoints) {
            if (ry + rowH > listBottom) break;
            drawStyledBox(g, sx, ry, right - sx, rowH - 2, alphaRgb(CARD_RGB, 1.0f), wp.enabled ? wp.argbColor() : CARD_BORDER);
            g.fill(sx + 8, ry + 8, sx + 16, ry + 16, wp.argbColor());

            double dist = Math.sqrt(playerPos.distSqr(new BlockPos(wp.x, wp.y, wp.z)));
            String distStr = WorldProjection.formatDistance(dist, false);
            g.text(font, wp.name + " · " + distStr, sx + 22, ry + 8, wp.argbColor(), true);

            String coords = wp.x + ", " + wp.y + ", " + wp.z;
            g.text(font, coords, sx + 190, ry + 8, MUTED, false);

            int delX = right - 44;
            drawStyledBox(g, delX, ry + 4, 38, 16, DISABLED_BAR, DISABLED_BAR);
            g.text(font, "DEL", delX + 10, ry + 8, TEXT, true);

            int togX = delX - 54;
            drawStyledBox(g, togX, ry + 4, 48, 16, wp.enabled ? ENABLED_BAR : OPTIONS_BG, wp.enabled ? ENABLED_BAR : TAB_BORDER);
            String tTxt = wp.enabled ? "ON" : "OFF";
            g.text(font, tTxt, togX + (48 - font.width(tTxt)) / 2, ry + 8, TEXT, true);
            ry += rowH;
        }
    }

    private void drawPillSwitch(GuiGraphicsExtractor g, int x, int y, boolean on) {
        int w = 36;
        int h = 15;
        int bg = on ? ENABLED_BAR : DISABLED_BAR;
        g.fill(x + 1, y, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);
        String txt = on ? "ON" : "OFF";
        g.text(font, txt, on ? x + 15 : x + 4, y + 4, TEXT, false);
        int knobX = on ? x + 3 : x + w - 12;
        g.fill(knobX, y + 2, knobX + 9, y + h - 2, 0xFFF8FAFC);
    }

    private void drawSlider(GuiGraphicsExtractor g, int trackX, int trackY, int trackW, float pct, int thumbColor) {
        float p = Math.max(0f, Math.min(1f, pct));
        int clamped = Math.round(trackW * p);
        g.fill(trackX, trackY, trackX + trackW, trackY + 3, 0xFF101114);
        if (clamped > 0) {
            g.fill(trackX, trackY, trackX + clamped, trackY + 3, thumbColor);
        }
        int kx = trackX + clamped;
        g.fill(kx - 4, trackY - 3, kx + 4, trackY + 6, thumbColor);
        g.fill(kx - 2, trackY - 2, kx + 2, trackY + 5, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) return false;
        double mouseX = toGuiX(event.x());
        double mouseY = toGuiY(event.y());

        // Header tabs
        Tab[] tabs = {Tab.MODULES, Tab.SETTINGS, Tab.WAYPOINTS};
        String[] labels = {"MODS", "SETTINGS", "WAYPOINTS"};
        int tabGap = 6;
        int totalTabW = 0;
        for (String l : labels) totalTabW += font.width(l) + 22;
        totalTabW += tabGap * (tabs.length - 1);
        int tx = winX + (winW - totalTabW) / 2 + 24;
        int ty = winY + 9;
        for (int i = 0; i < tabs.length; i++) {
            int tw = font.width(labels[i]) + 22;
            if (hit(mouseX, mouseY, tx, ty, tw, 20)) {
                activeTab = tabs[i];
                editingModule = null;
                scrollOffset = 0;
                return true;
            }
            tx += tw + tabGap;
        }

        // Close button
        if (hit(mouseX, mouseY, winX + winW - 30, winY + 9, 20, 20)) {
            onClose();
            return true;
        }

        // Sidebar clicks
        int sx = winX + 8;
        int sw = sidebarW - 16;
        int py = winY + headerH + 10;
        for (String prof : PROFILES) {
            if (hit(mouseX, mouseY, sx, py, sw, 22)) {
                registry.applyProfile(prof, config);
                return true;
            }
            py += 26;
        }

        int editY = winY + winH - 30;
        int saveY = editY - 26;
        if (hit(mouseX, mouseY, sx, saveY, sw, 20)) {
            registry.saveToConfig(config);
            saveFeedback = "SAVED!";
            saveFeedbackUntilMs = System.currentTimeMillis() + 1800L;
            return true;
        }
        if (hit(mouseX, mouseY, sx, editY, sw, 22)) {
            openHudEditor();
            return true;
        }

        if (activeTab == Tab.MODULES) {
            return editingModule != null
                    ? clickModuleSettings(mouseX, mouseY)
                    : clickModuleGrid(mouseX, mouseY);
        } else if (activeTab == Tab.SETTINGS) {
            return clickSettingsTab(mouseX, mouseY);
        } else {
            return clickWaypoints(mouseX, mouseY);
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
            if (activeSliderKey.startsWith("mod:")) registry.saveToConfig(config);
            else config.save();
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
        int ry = winY + headerH + 8;
        int fx = mainX() + 10;
        FilterTag[] tags = {FilterTag.ALL, FilterTag.NEW, FilterTag.HUD, FilterTag.SERVER, FilterTag.MECHANIC};
        String[] labels = {"ALL", "NEW", "HUD", "SERVER", "MECHANIC"};
        for (int i = 0; i < tags.length; i++) {
            int tw = font.width(labels[i]) + 14;
            if (hit(mouseX, mouseY, fx, ry, tw, 18)) {
                activeFilter = tags[i];
                scrollOffset = 0;
                return true;
            }
            fx += tw + 5;
        }
        if (hit(mouseX, mouseY, fx + 2, ry, 20, 18)) {
            favoritesOnly = !favoritesOnly;
            scrollOffset = 0;
            return true;
        }

        List<KriticModule> items = filteredModules();
        int gridLeft = mainX() + 10;
        int gridRight = winX + winW - 12;
        int gridTop = winY + headerH + 34;
        int gridBottom = winY + winH - 10;
        if (!hit(mouseX, mouseY, gridLeft, gridTop, gridRight - gridLeft, gridBottom - gridTop)) {
            return false;
        }

        int cols = 3;
        int gap = 9;
        int cardW = (gridRight - gridLeft - gap * (cols - 1)) / cols;
        int cardH = 114;

        for (int i = 0; i < items.size(); i++) {
            KriticModule mod = items.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = gridLeft + col * (cardW + gap);
            int cy = (int) Math.round(gridTop + row * (cardH + gap) - scrollOffset);

            int optY = cy + cardH - 42;
            int favBtnW = 24;
            int optW = cardW - 12 - favBtnW - 3;
            int favX = cx + 6 + optW + 3;
            int barY = cy + cardH - 22;
            int barW = cardW - 12;

            if (hit(mouseX, mouseY, cx + 6, optY, optW, 17)) {
                editingModule = mod;
                return true;
            }
            if (hit(mouseX, mouseY, favX, optY, favBtnW, 17)) {
                mod.favorite = !mod.favorite;
                registry.saveToConfig(config);
                return true;
            }
            if (hit(mouseX, mouseY, cx + 6, barY, barW, 16)) {
                mod.enabled = !mod.enabled;
                registry.saveToConfig(config);
                return true;
            }
        }
        return false;
    }

    private boolean clickModuleSettings(double mouseX, double mouseY) {
        int sx = mainX() + 14;
        int right = winX + winW - 14;
        int innerW = right - sx;
        int sy = winY + headerH + 12;

        if (hit(mouseX, mouseY, sx, sy, 24, 20)) {
            editingModule = null;
            return true;
        }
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
        for (KriticModule.Setting s : intSettings) {
            int trackX = sx + 160;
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

        int colW = (innerW - 18) / 2;
        for (int i = 0; i < boolSettings.size(); i++) {
            KriticModule.Setting s = boolSettings.get(i);
            int col = i % 2;
            int row = i / 2;
            int bx = sx + col * (colW + 18);
            int by = ry + row * 24;
            if (hit(mouseX, mouseY, bx, by - 2, colW, 20)) {
                s.value = !s.asBool();
                registry.saveToConfig(config);
                return true;
            }
        }
        int boolRows = (int) Math.ceil(boolSettings.size() / 2.0);
        ry += boolRows * 24 + (boolRows > 0 ? 8 : 0);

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

    private boolean clickSettingsTab(double mouseX, double mouseY) {
        int sx = mainX() + 12;
        int right = winX + winW - 12;
        int innerW = right - sx;
        int halfW = (innerW - 8) / 2;
        int sy = winY + headerH + 24;

        // Theme accent color swatches
        int swX = sx + 8;
        int swW = Math.max(40, (innerW - 16 - (THEME_PRESETS.length - 1) * 5) / THEME_PRESETS.length);
        for (String[] preset : THEME_PRESETS) {
            if (hit(mouseX, mouseY, swX, sy + 4, swW, 20)) {
                config.themeColorHex = preset[1];
                wpColorHex = preset[1];
                config.save();
                return true;
            }
            swX += swW + 5;
        }
        sy += 34 + 12;

        // Box shape profile switcher
        int stW = (innerW - 12) / 3;
        for (int i = 0; i < BOX_STYLES.length; i++) {
            int bx = sx + i * (stW + 6);
            if (hit(mouseX, mouseY, bx, sy, stW, 22)) {
                config.boxStyle = BOX_STYLES[i][1];
                config.save();
                return true;
            }
        }
        sy += 30;

        // Opacity slider
        int opTrackX = sx + 144;
        int opTrackW = right - opTrackX - 12;
        if (hit(mouseX, mouseY, opTrackX - 6, sy, opTrackW + 12, 24)) {
            activeSliderKey = "gui-opacity";
            activeSliderTrackX = opTrackX;
            activeSliderTrackW = opTrackW;
            applySliderAt(mouseX);
            return true;
        }
        sy += 28;

        // Scale slider
        int scTrackX = sx + 144;
        int scTrackW = right - scTrackX - 12;
        if (hit(mouseX, mouseY, scTrackX - 6, sy, scTrackW + 12, 24)) {
            activeSliderKey = "gui-scale";
            activeSliderTrackX = scTrackX;
            activeSliderTrackW = scTrackW;
            applySliderAt(mouseX);
            return true;
        }
        sy += 30;

        // Blur | Custom Title
        if (hit(mouseX, mouseY, sx + halfW - 44, sy + 2, 42, 20)) {
            config.guiBlur = !config.guiBlur;
            config.save();
            return true;
        }
        if (hit(mouseX, mouseY, right - 44, sy + 2, 42, 20)) {
            config.customTitleScreen = !config.customTitleScreen;
            config.save();
            return true;
        }
        sy += 28;

        // Custom Pause | Auto-Update
        if (hit(mouseX, mouseY, sx + halfW - 44, sy + 2, 42, 20)) {
            config.customPauseMenu = !config.customPauseMenu;
            config.save();
            return true;
        }
        if (hit(mouseX, mouseY, right - 44, sy + 2, 42, 20)) {
            config.autoUpdate = !config.autoUpdate;
            config.save();
            return true;
        }
        sy += 30 + 16;

        // Check update button
        int chkX = right - 64;
        if (hit(mouseX, mouseY, chkX, sy + 3, 56, 18)) {
            KriticAutoUpdater.checkAsync(config, true);
            return true;
        }
        sy += 30;

        // Reset defaults
        if (hit(mouseX, mouseY, sx, sy, 142, 22)) {
            registry.resetDefaults(config);
            return true;
        }
        return false;
    }

    private boolean clickWaypoints(double mouseX, double mouseY) {
        Minecraft mc = Minecraft.getInstance();
        String serverKey = KriticConfig.currentServerKey(mc);
        int sx = mainX() + 10;
        int right = winX + winW - 12;

        int cx = sx + 280;
        for (String hex : WP_COLORS) {
            if (hit(mouseX, mouseY, cx, winY + headerH + 34, 15, 18)) {
                wpColorHex = hex;
                return true;
            }
            cx += 18;
        }

        int saveX = right - 86;
        if (hit(mouseX, mouseY, saveX, winY + headerH + 34, 86, 18)) {
            String dim = mc.level != null ? mc.level.dimension().identifier().toString() : "minecraft:overworld";
            String name = wpNameBox.getValue().trim();
            long count = config.waypoints.stream().filter(w -> w.matchesServer(serverKey)).count();
            if (name.isEmpty()) name = "Point " + (count + 1);
            int x = parseIntSafe(wpXBox.getValue(), 0);
            int y = parseIntSafe(wpYBox.getValue(), 64);
            int z = parseIntSafe(wpZBox.getValue(), 0);
            config.waypoints.add(new KriticConfig.Waypoint(name, dim, serverKey, x, y, z, wpColorHex));
            config.save();
            wpNameBox.setValue("");
            return true;
        }

        int listTop = winY + headerH + 62;
        int rowH = 26;
        int ry = listTop;
        for (int i = 0; i < config.waypoints.size(); i++) {
            KriticConfig.Waypoint wp = config.waypoints.get(i);
            if (!wp.matchesServer(serverKey)) continue;

            int delX = right - 44;
            int togX = delX - 54;
            if (hit(mouseX, mouseY, delX, ry + 4, 38, 16)) {
                config.waypoints.remove(i);
                config.save();
                return true;
            }
            if (hit(mouseX, mouseY, togX, ry + 4, 48, 16)) {
                wp.enabled = !wp.enabled;
                config.save();
                return true;
            }
            ry += rowH;
        }
        return false;
    }

    private void openHudEditor() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new KriticHudEditorScreen(config, registry, hudOverlay, this));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeTab == Tab.MODULES && editingModule == null) {
            scrollOffset -= verticalAmount * 26.0;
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
        registry.saveToConfig(config);
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void drawKriticCrest(GuiGraphicsExtractor g, int cx, int cy, int accent) {
        g.fill(cx - 1, cy - 8, cx + 1, cy + 8, accent);
        g.fill(cx - 4, cy - 6, cx + 4, cy + 6, accent);
        g.fill(cx - 6, cy - 3, cx + 6, cy + 3, accent);
        g.fill(cx - 4, cy - 4, cx + 4, cy + 4, 0xFF18191B);
        g.fill(cx - 2, cy - 3, cx - 1, cy + 3, TEXT);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, TEXT);
        g.fill(cx + 1, cy - 3, cx + 2, cy - 1, TEXT);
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
        } else if ("rounded-square".equals(style)) {
            g.fill(x + 1, y, x + w - 1, y + h, bg);
            g.fill(x, y + 1, x + 1, y + h - 1, bg);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, bg);
            g.fill(x + 1, y, x + w - 1, y + 1, border);
            g.fill(x + 1, y + h - 1, x + w - 1, y + h, border);
            g.fill(x, y + 1, x + 1, y + h - 1, border);
            g.fill(x + w - 1, y + 1, x + w, y + h - 1, border);
        } else {
            if (w >= 6 && h >= 6) {
                g.fill(x + 2, y, x + w - 2, y + h, bg);
                g.fill(x + 1, y + 1, x + 2, y + h - 1, bg);
                g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, bg);
                g.fill(x, y + 2, x + 1, y + h - 2, bg);
                g.fill(x + w - 1, y + 2, x + w, y + h - 2, bg);
                g.fill(x + 2, y, x + w - 2, y + 1, border);
                g.fill(x + 2, y + h - 1, x + w - 2, y + h, border);
                g.fill(x, y + 2, x + 1, y + h - 2, border);
                g.fill(x + w - 1, y + 2, x + w, y + h - 2, border);
            } else {
                g.fill(x, y, x + w, y + h, bg);
            }
        }
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private int parseIntSafe(String raw, int fallback) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
