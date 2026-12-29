package gg.kritic.client.gui;

import gg.kritic.client.config.KriticConfig;
import gg.kritic.client.hud.KriticHudOverlay;
import gg.kritic.client.module.ModuleRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Built-in Installed Mods browser (Mod Menu style) powered directly by Fabric Loader.
 * Works out of the box with zero extra mods required:
 *  - Shows every installed mod, version, ID, environment, authors, and description
 *  - Instant search bar + optional toggle to show/hide Fabric API library sub-mods
 *  - One-click "Open mods Folder" button + direct "Open Kritic Mods" shortcut
 */
public class KriticInstalledModsScreen extends Screen {
    private static final int TEXT = 0xFFF2F4F7;
    private static final int MUTED = 0xFF9AA4B2;
    private static final int SUBTLE = 0xFF6B7685;
    private static final int PANEL_BG = 0xE611161F;
    private static final int CARD_BG = 0xCC171E2A;
    private static final int CARD_HOVER = 0xDD1F293A;
    private static final int BORDER = 0x30FFFFFF;

    private record ModEntry(
            String id,
            String name,
            String version,
            String description,
            String authors,
            String environment,
            String homepage,
            boolean isLibrary
    ) {}

    private final KriticConfig config;
    private final ModuleRegistry registry;
    private final KriticHudOverlay hudOverlay;
    private final Screen parent;

    private final List<ModEntry> allMods = new ArrayList<>();
    private final List<ModEntry> filteredMods = new ArrayList<>();
    private ModEntry selectedMod = null;
    private boolean showLibraries = false;
    private double scrollOffset = 0;

    private EditBox searchBox;
    private String lastQuery = "";
    private String feedbackText = "";
    private long feedbackUntilMs = 0L;

    private int winX, winY, winW, winH;
    private int listX, listY, listW, listH;
    private int detX, detY, detW, detH;

    public KriticInstalledModsScreen(
            KriticConfig config,
            ModuleRegistry registry,
            KriticHudOverlay hudOverlay,
            Screen parent
    ) {
        super(Component.literal("Installed Mods"));
        this.config = config;
        this.registry = registry;
        this.hudOverlay = hudOverlay;
        this.parent = parent;
        loadMods();
    }

    private void loadMods() {
        allMods.clear();
        for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
            ModMetadata meta = container.getMetadata();
            String id = meta.getId() == null ? "unknown" : meta.getId();
            String name = meta.getName() == null || meta.getName().isBlank() ? id : meta.getName();
            String ver = meta.getVersion() != null ? meta.getVersion().getFriendlyString() : "?";
            String desc = meta.getDescription() == null ? "" : meta.getDescription().trim();
            String authors = meta.getAuthors().stream()
                    .map(Person::getName)
                    .filter(s -> s != null && !s.isBlank())
                    .collect(Collectors.joining(", "));
            String env = meta.getEnvironment() != null ? meta.getEnvironment().name() : "UNIVERSAL";
            Optional<String> hp = meta.getContact().get("homepage");
            String homepage = hp.orElse("");
            boolean isLib = id.startsWith("fabric-")
                    || id.equals("java")
                    || id.equals("minecraft")
                    || id.equals("mixinextras")
                    || id.startsWith("org_")
                    || id.startsWith("com_")
                    || id.startsWith("io_")
                    || id.startsWith("net_")
                    || id.startsWith("me_");
            allMods.add(new ModEntry(id, name, ver, desc, authors, env, homepage, isLib));
        }

        allMods.sort(Comparator
                .comparing((ModEntry m) -> !"kritic".equals(m.id))
                .thenComparing(m -> m.isLibrary)
                .thenComparing(m -> m.name.toLowerCase(Locale.ROOT)));

        applyFilter("");
        if (!filteredMods.isEmpty()) {
            selectedMod = filteredMods.get(0);
        }
    }

    private void applyFilter(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        lastQuery = q;
        filteredMods.clear();
        for (ModEntry m : allMods) {
            if (!showLibraries && m.isLibrary && q.isEmpty()) continue;
            if (!q.isEmpty()) {
                boolean match = m.name.toLowerCase(Locale.ROOT).contains(q)
                        || m.id.toLowerCase(Locale.ROOT).contains(q)
                        || m.description.toLowerCase(Locale.ROOT).contains(q);
                if (!match) continue;
            }
            filteredMods.add(m);
        }
        if (selectedMod != null && filteredMods.stream().noneMatch(m -> m.id.equals(selectedMod.id))) {
            selectedMod = filteredMods.isEmpty() ? null : filteredMods.get(0);
        }
        scrollOffset = 0;
    }

    @Override
    protected void init() {
        super.init();
        computeLayout();
        searchBox = new EditBox(this.font, listX, listY - 22, listW, 18, Component.literal("Search mods"));
        searchBox.setMaxLength(40);
        searchBox.setHint(Component.literal("Search installed mods..."));
        searchBox.setValue(lastQuery);
        addRenderableWidget(searchBox);
    }

    private void computeLayout() {
        winW = Math.min(this.width - 28, 560);
        winH = Math.min(this.height - 28, 340);
        winX = (this.width - winW) / 2;
        winY = (this.height - winH) / 2;

        listX = winX + 10;
        listY = winY + 62;
        listW = Math.round((winW - 30) * 0.48f);
        listH = winH - 96;

        detX = listX + listW + 10;
        detY = winY + 40;
        detW = winW - (detX - winX) - 10;
        detH = winH - 74;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (config.guiBlur) {
            this.extractBlurredBackground(g);
        }
        g.fill(0, 0, this.width, this.height, 0xAA090C12);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        computeLayout();

        String curQ = searchBox.getValue() == null ? "" : searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (!curQ.equals(lastQuery)) {
            applyFilter(curQ);
        }
        searchBox.setX(listX);
        searchBox.setY(listY - 22);
        searchBox.setWidth(listW);

        int accent = config.accentArgb();

        // Main container shell
        drawBox(g, winX, winY, winW, winH, PANEL_BG, 0x44FFFFFF);

        // Header bar
        g.fill(winX + 1, winY + 1, winX + winW - 1, winY + 32, 0xFF161C26);
        g.fill(winX + 1, winY + 32, winX + winW - 1, winY + 33, 0x26FFFFFF);
        g.text(font, "INSTALLED MODS", winX + 12, winY + 13, TEXT, true);
        String countTxt = filteredMods.size() + " / " + allMods.size() + " mods";
        g.text(font, countTxt, winX + 12 + font.width("INSTALLED MODS") + 10, winY + 13, accent, false);

        // Library toggle chip
        String libLabel = showLibraries ? "Libs: ON" : "Libs: OFF";
        int libW = font.width(libLabel) + 12;
        int libX = winX + winW - 36 - libW;
        boolean libHover = hit(mouseX, mouseY, libX, winY + 8, libW, 18);
        drawBox(g, libX, winY + 8, libW, 18,
                showLibraries ? accent : (libHover ? CARD_HOVER : CARD_BG),
                showLibraries ? accent : BORDER);
        g.text(font, libLabel, libX + 6, winY + 13, TEXT, false);

        // Close button
        int closeX = winX + winW - 28;
        drawBox(g, closeX, winY + 8, 20, 18,
                hit(mouseX, mouseY, closeX, winY + 8, 20, 18) ? 0xFFBE2A52 : CARD_BG, BORDER);
        g.text(font, "×", closeX + 7, winY + 13, TEXT, false);

        // Scrollable mod list on left
        int rowH = 30;
        int totalH = filteredMods.size() * rowH;
        double maxScroll = Math.max(0, totalH - listH);
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset));

        drawBox(g, listX - 1, listY - 1, listW + 2, listH + 2, 0xFF0D1118, 0x22FFFFFF);
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        int ry = listY - (int) Math.round(scrollOffset);
        for (ModEntry m : filteredMods) {
            if (ry + rowH >= listY && ry <= listY + listH) {
                boolean selected = selectedMod != null && selectedMod.id.equals(m.id);
                boolean hover = hit(mouseX, mouseY, listX, ry, listW, rowH - 2);
                int bg = selected ? 0xFF213047 : (hover ? CARD_HOVER : CARD_BG);
                int bd = selected ? accent : 0x1EFFFFFF;
                drawBox(g, listX + 2, ry + 1, listW - 4, rowH - 3, bg, bd);

                // Tiny square mod icon badge
                int badgeCol = "kritic".equals(m.id) ? accent : (m.isLibrary ? 0xFF475569 : 0xFF2E4360);
                g.fill(listX + 6, ry + 5, listX + 22, ry + 21, badgeCol);
                String initial = m.name.isEmpty() ? "?" : m.name.substring(0, 1).toUpperCase(Locale.ROOT);
                g.text(font, initial, listX + 14 - font.width(initial) / 2, ry + 9, TEXT, true);

                int textMaxW = listW - 34;
                g.text(font, font.plainSubstrByWidth(m.name, textMaxW), listX + 27, ry + 6,
                        selected ? 0xFFFFFFFF : TEXT, selected);
                String sub = "v" + m.version + (m.isLibrary ? " · lib" : "");
                g.text(font, font.plainSubstrByWidth(sub, textMaxW), listX + 27, ry + 16, MUTED, false);
            }
            ry += rowH;
        }
        g.disableScissor();

        if (filteredMods.isEmpty()) {
            String empty = "No matching mods";
            g.text(font, empty, listX + (listW - font.width(empty)) / 2, listY + 24, MUTED, false);
        }

        // Right details panel
        drawBox(g, detX, detY, detW, detH, 0xFF0E131B, 0x22FFFFFF);
        if (selectedMod != null) {
            int dx = detX + 10;
            int dw = detW - 20;
            int dy = detY + 10;

            g.text(font, font.plainSubstrByWidth(selectedMod.name, dw), dx, dy, TEXT, true);
            dy += 13;
            g.text(font, "ID: " + selectedMod.id + "  ·  v" + selectedMod.version, dx, dy, accent, false);
            dy += 12;
            String metaLine = "Env: " + selectedMod.environment
                    + (selectedMod.authors.isEmpty() ? "" : "  ·  By: " + selectedMod.authors);
            g.text(font, font.plainSubstrByWidth(metaLine, dw), dx, dy, MUTED, false);
            dy += 16;

            g.fill(dx, dy, dx + dw, dy + 1, 0x22FFFFFF);
            dy += 8;

            // Word-wrapped description
            String desc = selectedMod.description.isEmpty() ? "No description provided." : selectedMod.description;
            List<String> lines = wrapText(desc, dw, 8);
            for (String line : lines) {
                g.text(font, line, dx, dy, 0xFFD2D9E3, false);
                dy += 10;
            }

            // Action button inside details card
            int btnY = detY + detH - 28;
            if ("kritic".equals(selectedMod.id)) {
                drawBox(g, dx, btnY, dw, 20,
                        hit(mouseX, mouseY, dx, btnY, dw, 20) ? config.accentHoverArgb() : accent, accent);
                String lbl = "Open Kritic Mods";
                g.text(font, lbl, dx + (dw - font.width(lbl)) / 2, btnY + 6, 0xFFFFFFFF, true);
            } else if (!selectedMod.homepage.isEmpty() && selectedMod.homepage.startsWith("https://")) {
                drawBox(g, dx, btnY, dw, 20,
                        hit(mouseX, mouseY, dx, btnY, dw, 20) ? CARD_HOVER : CARD_BG, BORDER);
                String lbl = "Copy Homepage Link";
                g.text(font, lbl, dx + (dw - font.width(lbl)) / 2, btnY + 6, TEXT, false);
            }
        } else {
            String hint = "Select a mod to view details";
            g.text(font, hint, detX + (detW - font.width(hint)) / 2, detY + detH / 2 - 4, MUTED, false);
        }

        // Bottom bar: Open mods folder + Back + feedback
        int botY = winY + winH - 28;
        int folderW = 114;
        drawBox(g, winX + 10, botY, folderW, 20,
                hit(mouseX, mouseY, winX + 10, botY, folderW, 20) ? CARD_HOVER : CARD_BG, BORDER);
        g.text(font, "Open mods Folder", winX + 10 + (folderW - font.width("Open mods Folder")) / 2, botY + 6, TEXT, false);

        int backW = 68;
        int backX = winX + winW - backW - 10;
        drawBox(g, backX, botY, backW, 20,
                hit(mouseX, mouseY, backX, botY, backW, 20) ? CARD_HOVER : CARD_BG, BORDER);
        g.text(font, "← Back", backX + (backW - font.width("← Back")) / 2, botY + 6, TEXT, false);

        if (System.currentTimeMillis() < feedbackUntilMs && !feedbackText.isEmpty()) {
            g.text(font, feedbackText, winX + 132, botY + 6, accent, false);
        } else {
            g.text(font, "Built-in Fabric Mod Browser", winX + 132, botY + 6, SUBTLE, false);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != 0 || this.minecraft == null) return false;
        double mx = event.x();
        double my = event.y();

        // Close X
        int closeX = winX + winW - 28;
        if (hit(mx, my, closeX, winY + 8, 20, 18)) {
            onClose();
            return true;
        }

        // Libs toggle
        String libLabel = showLibraries ? "Libs: ON" : "Libs: OFF";
        int libW = font.width(libLabel) + 12;
        int libX = winX + winW - 36 - libW;
        if (hit(mx, my, libX, winY + 8, libW, 18)) {
            showLibraries = !showLibraries;
            applyFilter(searchBox.getValue());
            return true;
        }

        // Bottom buttons
        int botY = winY + winH - 28;
        if (hit(mx, my, winX + 10, botY, 114, 20)) {
            openModsFolder();
            return true;
        }
        int backW = 68;
        int backX = winX + winW - backW - 10;
        if (hit(mx, my, backX, botY, backW, 20)) {
            onClose();
            return true;
        }

        // Details button
        if (selectedMod != null) {
            int dx = detX + 10;
            int dw = detW - 20;
            int btnY = detY + detH - 28;
            if (hit(mx, my, dx, btnY, dw, 20)) {
                if ("kritic".equals(selectedMod.id)) {
                    this.minecraft.gui.setScreen(
                            new KriticClickGuiScreen(config, registry, hudOverlay, KriticClickGuiScreen.Tab.MODULES));
                    return true;
                } else if (!selectedMod.homepage.isEmpty() && selectedMod.homepage.startsWith("https://")) {
                    this.minecraft.keyboardHandler.setClipboard(selectedMod.homepage);
                    showFeedback("Copied homepage link!");
                    return true;
                }
            }
        }

        // Mod list selection
        if (hit(mx, my, listX, listY, listW, listH)) {
            int rowH = 30;
            int idx = (int) ((my - listY + scrollOffset) / rowH);
            if (idx >= 0 && idx < filteredMods.size()) {
                selectedMod = filteredMods.get(idx);
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (hit(mx, my, listX, listY, listW, listH)) {
            scrollOffset -= vAmount * 22.0;
            return true;
        }
        return super.mouseScrolled(mx, my, hAmount, vAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void openModsFolder() {
        try {
            Path modsDir = FabricLoader.getInstance().getGameDir().resolve("mods").toAbsolutePath().normalize();
            Files.createDirectories(modsDir);
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", modsDir.toString()).start();
            } else if (os.contains("mac")) {
                new ProcessBuilder("open", modsDir.toString()).start();
            } else {
                new ProcessBuilder("xdg-open", modsDir.toString()).start();
            }
            showFeedback("Opened mods folder!");
        } catch (Exception ignored) {
            showFeedback("Could not open mods folder");
        }
    }

    private List<String> wrapText(String text, int maxW, int maxLines) {
        List<String> lines = new ArrayList<>();
        String[] words = text.replace("\r", " ").replace("\n", " ").split("\\s+");
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            String next = cur.isEmpty() ? w : cur + " " + w;
            if (font.width(next) <= maxW) {
                cur.setLength(0);
                cur.append(next);
            } else {
                if (!cur.isEmpty()) {
                    lines.add(cur.toString());
                    if (lines.size() >= maxLines) {
                        return lines;
                    }
                }
                cur.setLength(0);
                cur.append(font.plainSubstrByWidth(w, maxW));
            }
        }
        if (!cur.isEmpty() && lines.size() < maxLines) {
            lines.add(cur.toString());
        }
        return lines;
    }

    private void showFeedback(String msg) {
        feedbackText = msg;
        feedbackUntilMs = System.currentTimeMillis() + 2600L;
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

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
