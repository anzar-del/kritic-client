package gg.kritic.client.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import gg.kritic.client.config.KriticConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Infinite, optimized YouTube Shorts Doomscroller for Kritic Client.
 *  - Endless real YouTube Shorts feed via Kritic's lightweight backend proxy (/api/kritic-shorts/feed)
 *  - Topic tabs: For You | DrDonut | PvP | Clutches | Memes + custom search
 *  - Automatic background prefetching when near the end of the loaded stack (true infinite scroll)
 *  - LRU-capped DynamicTexture thumbnail cache (max 10 decoded frames in VRAM, zero leaks)
 *  - Fast one-click playback: launches the real HD Short in a borderless compact app window
 *    (Edge/Chrome --app mode on Windows) or falls back cleanly to the default browser.
 */
public class KriticDoomscrollScreen extends Screen {
    private record ShortEntry(String id, String title, String views, String topic) {}

    private static final String[] TOPICS = {"For You", "DrDonut", "PvP", "Clutches", "Memes"};
    private static final int MAX_THUMB_CACHE = 10;
    private static final int THUMB_W = 192;
    private static final int THUMB_H = 108;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final KriticConfig config;
    private final Screen parent;

    private final List<ShortEntry> feed = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> seenIds = ConcurrentHashMap.newKeySet();
    private final Set<String> loadingThumbs = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, int[]> decodedPixelQueue = new ConcurrentHashMap<>();
    private final LinkedHashMap<String, DynamicTexture> thumbTextures = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<String, Identifier> thumbIds = new LinkedHashMap<>();

    private final AtomicBoolean fetchingFeed = new AtomicBoolean(false);

    private String activeTopic = "For You";
    private String activeQuery = "";
    private int nextPage = 0;
    private int currentIndex = 0;
    private volatile String statusText = "Loading real YouTube Shorts...";
    private String feedbackText = "";
    private long feedbackUntilMs = 0L;

    private EditBox searchBox;

    public KriticDoomscrollScreen(KriticConfig config, Screen parent) {
        super(Component.literal("Shorts Scroller"));
        this.config = config;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        int searchW = Math.min(180, this.width - 140);
        searchBox = new EditBox(this.font, (this.width - searchW) / 2, 30, searchW - 36, 16, Component.literal("Search Shorts"));
        searchBox.setMaxLength(50);
        searchBox.setHint(Component.literal("Search any Shorts topic..."));
        searchBox.setValue(activeQuery);
        addRenderableWidget(searchBox);

        if (feed.isEmpty()) {
            // Seed requested Short first, then instantly stream infinite live YouTube Shorts behind it
            seedRequestedShort();
            fetchMoreAsync();
        }
    }

    private void seedRequestedShort() {
        String id = "MP4If5K359A";
        if (seenIds.add(id)) {
            feed.add(new ShortEntry(id, "Requested DrDonut Short", "", "DrDonut"));
            requestThumbAsync(id);
        }
    }

    private String baseUrl() {
        String u = config.chatServerUrl == null ? "" : config.chatServerUrl.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u;
    }

    private static boolean validBase(String url) {
        return url.startsWith("https://") || url.startsWith("http://localhost") || url.startsWith("http://127.0.0.1");
    }

    private static boolean isValidYoutubeId(String id) {
        if (id == null || id.length() != 11) return false;
        for (int i = 0; i < 11; i++) {
            char c = id.charAt(i);
            boolean ok = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (!ok) return false;
        }
        return true;
    }

    private void switchTopic(String topic, String query) {
        activeTopic = topic;
        activeQuery = query == null ? "" : query.trim();
        nextPage = 0;
        currentIndex = 0;
        synchronized (feed) {
            feed.clear();
        }
        seenIds.clear();
        decodedPixelQueue.clear();
        statusText = "Loading " + (activeQuery.isEmpty() ? topic : activeQuery) + " Shorts...";
        fetchMoreAsync();
    }

    private void fetchMoreAsync() {
        if (!fetchingFeed.compareAndSet(false, true)) return;
        String base = baseUrl();
        if (!validBase(base)) {
            statusText = "Shorts backend URL not set in config";
            fetchingFeed.set(false);
            return;
        }
        int page = nextPage;
        String topicParam = activeTopic.toLowerCase(Locale.ROOT);
        String qParam = activeQuery;

        // Pass recent IDs so the backend never repeats Shorts on infinite scroll
        StringBuilder excludeBuf = new StringBuilder();
        int count = 0;
        for (String id : seenIds) {
            if (count++ >= 110) break;
            if (!excludeBuf.isEmpty()) excludeBuf.append(',');
            excludeBuf.append(id);
        }

        String url = base + "/api/kritic-shorts/feed?topic=" + enc(topicParam)
                + "&q=" + enc(qParam)
                + "&page=" + page
                + "&exclude=" + enc(excludeBuf.toString());

        Thread t = new Thread(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();
                HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
                    JsonArray arr = root.has("items") ? root.getAsJsonArray("items") : null;
                    int added = 0;
                    if (arr != null) {
                        for (JsonElement el : arr) {
                            JsonObject o = el.getAsJsonObject();
                            String id = o.has("id") ? o.get("id").getAsString() : "";
                            String title = o.has("title") ? o.get("title").getAsString() : "YouTube Short";
                            String views = o.has("views") ? o.get("views").getAsString() : "";
                            String tp = o.has("topic") ? o.get("topic").getAsString() : activeTopic;
                            if (isValidYoutubeId(id) && seenIds.add(id)) {
                                feed.add(new ShortEntry(id, title, views, tp));
                                added++;
                            }
                        }
                    }
                    nextPage = page + 1;
                    statusText = added > 0 ? "" : "Refreshing feed...";
                    preloadNearbyThumbs();
                } else {
                    statusText = "Feed HTTP " + resp.statusCode() + " — scroll to retry";
                }
            } catch (Exception ignored) {
                statusText = "Could not reach Shorts feed — check connection";
            } finally {
                fetchingFeed.set(false);
            }
        }, "kritic-shorts-feed");
        t.setDaemon(true);
        t.start();
    }

    private void preloadNearbyThumbs() {
        int size;
        synchronized (feed) {
            size = feed.size();
            for (int offset = 0; offset <= 2; offset++) {
                int idx = currentIndex + offset;
                if (idx >= 0 && idx < size) {
                    requestThumbAsync(feed.get(idx).id());
                }
            }
        }
    }

    private void requestThumbAsync(String id) {
        if (!isValidYoutubeId(id)) return;
        if (thumbTextures.containsKey(id) || decodedPixelQueue.containsKey(id)) return;
        if (!loadingThumbs.add(id)) return;
        String base = baseUrl();
        if (!validBase(base)) {
            loadingThumbs.remove(id);
            return;
        }
        String url = base + "/api/kritic-shorts/thumb?id=" + id;

        Thread t = new Thread(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(6))
                        .GET()
                        .build();
                HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (resp.statusCode() == 200 && resp.body().length > 200) {
                    BufferedImage src = ImageIO.read(new ByteArrayInputStream(resp.body()));
                    if (src != null) {
                        int sw = src.getWidth();
                        int sh = src.getHeight();
                        int[] scaled = new int[THUMB_W * THUMB_H];
                        for (int y = 0; y < THUMB_H; y++) {
                            int sy = Math.min(sh - 1, (y * sh) / THUMB_H);
                            for (int x = 0; x < THUMB_W; x++) {
                                int sx = Math.min(sw - 1, (x * sw) / THUMB_W);
                                scaled[y * THUMB_W + x] = src.getRGB(sx, sy) | 0xFF000000;
                            }
                        }
                        decodedPixelQueue.put(id, scaled);
                    }
                }
            } catch (Exception ignored) {
                // Skip failed thumbnail silently
            } finally {
                loadingThumbs.remove(id);
            }
        }, "kritic-short-thumb");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Uploads at most 1 decoded thumbnail per frame on the render thread so scrolling
     * never causes a single lag spike. Evicts oldest entries beyond MAX_THUMB_CACHE.
     */
    private void flushOneDecodedThumb() {
        if (decodedPixelQueue.isEmpty() || this.minecraft == null) return;
        Iterator<Map.Entry<String, int[]>> it = decodedPixelQueue.entrySet().iterator();
        if (!it.hasNext()) return;
        Map.Entry<String, int[]> entry = it.next();
        String id = entry.getKey();
        int[] pixels = entry.getValue();
        it.remove();

        try {
            NativeImage img = new NativeImage(THUMB_W, THUMB_H, true);
            for (int y = 0; y < THUMB_H; y++) {
                int row = y * THUMB_W;
                for (int x = 0; x < THUMB_W; x++) {
                    img.setPixel(x, y, pixels[row + x]);
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "kritic_short_" + id, img);
            Identifier texId = Identifier.fromNamespaceAndPath("kritic", "dynamic/short_" + id.toLowerCase(Locale.ROOT));
            this.minecraft.getTextureManager().register(texId, tex);
            tex.upload();

            thumbTextures.put(id, tex);
            thumbIds.put(id, texId);

            // Enforce strict LRU VRAM cap
            while (thumbTextures.size() > MAX_THUMB_CACHE) {
                Iterator<Map.Entry<String, DynamicTexture>> ev = thumbTextures.entrySet().iterator();
                if (!ev.hasNext()) break;
                Map.Entry<String, DynamicTexture> old = ev.next();
                String oldKey = old.getKey();
                DynamicTexture oldTex = old.getValue();
                ev.remove();
                thumbIds.remove(oldKey);
                try {
                    oldTex.close();
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
            // Safe fallback to dark placeholder
        }
    }

    private void closeAllTextures() {
        for (DynamicTexture tex : thumbTextures.values()) {
            try {
                tex.close();
            } catch (Exception ignored) {}
        }
        thumbTextures.clear();
        thumbIds.clear();
        decodedPixelQueue.clear();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xD8090B10);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        flushOneDecodedThumb();

        // Keep search bar centered cleanly
        int searchW = Math.min(180, this.width - 140);
        int sx = (this.width - searchW) / 2;
        searchBox.setX(sx);
        searchBox.setY(30);
        searchBox.setWidth(searchW - 36);

        // Top Back button
        g.fill(12, 8, 60, 25, hit(mouseX, mouseY, 12, 8, 48, 17) ? 0xFF334155 : 0xFF1A1D24);
        drawOutline(g, 12, 8, 48, 17, 0xFF3A4150);
        g.text(font, "← Back", 17, 13, 0xFFFFFFFF, false);

        // Topic chips row
        int totalChipW = 0;
        for (String tp : TOPICS) totalChipW += font.width(tp) + 14;
        totalChipW += (TOPICS.length - 1) * 4;
        int chipX = (this.width - totalChipW) / 2;
        for (String tp : TOPICS) {
            int cw = font.width(tp) + 14;
            boolean active = activeQuery.isEmpty() && activeTopic.equalsIgnoreCase(tp);
            boolean hover = hit(mouseX, mouseY, chipX, 8, cw, 17);
            g.fill(chipX, 8, chipX + cw, 25, active ? 0xFFEF4444 : (hover ? 0xFF2B313E : 0xFF1A1D24));
            drawOutline(g, chipX, 8, cw, 17, active ? 0xFFFCA5A5 : 0xFF3A4150);
            g.text(font, tp, chipX + 7, 13, 0xFFFFFFFF, active);
            chipX += cw + 4;
        }

        // Go button next to search
        int goX = sx + searchW - 32;
        g.fill(goX, 30, goX + 32, 46, hit(mouseX, mouseY, goX, 30, 32, 16) ? 0xFFF87171 : 0xFFEF4444);
        g.text(font, "GO", goX + 10, 34, 0xFFFFFFFF, true);

        // Main Shorts card layout
        int cardW = Math.min(238, this.width - 88);
        int cardH = Math.min(this.height - 76, 268);
        int x = (this.width - cardW) / 2;
        int y = 52;

        g.fill(x, y, x + cardW, y + cardH, 0xFF12151C);
        drawOutline(g, x, y, cardW, cardH, 0xFFEF4444);

        ShortEntry cur = null;
        int feedSize;
        synchronized (feed) {
            feedSize = feed.size();
            if (feedSize > 0) {
                currentIndex = Math.max(0, Math.min(feedSize - 1, currentIndex));
                cur = feed.get(currentIndex);
            }
        }

        if (cur == null) {
            String msg = statusText.isEmpty() ? "Loading infinite YouTube Shorts..." : statusText;
            String trim = font.plainSubstrByWidth(msg, cardW - 20);
            g.text(font, trim, x + (cardW - font.width(trim)) / 2, y + cardH / 2 - 4, 0xFFCBD5E1, true);
        } else {
            // Prefetch next batch automatically when approaching the end
            if (currentIndex >= feedSize - 4) {
                fetchMoreAsync();
            }
            requestThumbAsync(cur.id());

            // Top badge row inside card
            g.fill(x + 8, y + 7, x + 64, y + 20, 0xFFEF4444);
            g.text(font, "▶ SHORTS", x + 13, y + 10, 0xFFFFFFFF, true);
            String posTxt = "#" + (currentIndex + 1) + " · ∞";
            g.text(font, posTxt, x + cardW - font.width(posTxt) - 8, y + 10, 0xFF94A3B8, false);

            // Real video thumbnail preview (crisp 16:9 inside vertical frame)
            int tw = cardW - 16;
            int th = Math.round(tw * 9f / 16f);
            int tx = x + 8;
            int ty = y + 26;
            g.fill(tx, ty, tx + tw, ty + th, 0xFF1C2029);
            Identifier tid = thumbIds.get(cur.id());
            if (tid != null) {
                g.blit(RenderPipelines.GUI_TEXTURED, tid, tx, ty, 0f, 0f, tw, th, THUMB_W, THUMB_H, THUMB_W, THUMB_H);
            } else {
                String ld = "Loading thumbnail...";
                g.text(font, ld, tx + (tw - font.width(ld)) / 2, ty + th / 2 - 4, 0xFF64748B, false);
            }
            drawOutline(g, tx, ty, tw, th, 0x44FFFFFF);

            // Subtle centered play pill on thumbnail
            int pmx = tx + tw / 2;
            int pmy = ty + th / 2;
            g.fill(pmx - 14, pmy - 10, pmx + 14, pmy + 10, 0xCC0F1116);
            drawOutline(g, pmx - 14, pmy - 10, 28, 20, 0xFFEF4444);
            g.text(font, "▶", pmx - 2, pmy - 4, 0xFFFFFFFF, true);

            // Title (up to 2 wrapped lines)
            int titleY = ty + th + 9;
            String line1 = font.plainSubstrByWidth(cur.title(), cardW - 18);
            g.text(font, line1, x + 9, titleY, 0xFFFFFFFF, true);
            if (line1.length() < cur.title().length()) {
                String rest = cur.title().substring(line1.length()).trim();
                String line2 = font.plainSubstrByWidth(rest, cardW - 18);
                g.text(font, line2, x + 9, titleY + 11, 0xFFE2E8F0, false);
            }

            // Topic & views meta line
            String meta = cur.topic() + (cur.views().isEmpty() ? "" : "  ·  " + cur.views());
            g.text(font, font.plainSubstrByWidth(meta, cardW - 18), x + 9, titleY + 25, 0xFF94A3B8, false);

            // Action row: PLAY APP | LIKE | BROWSER
            int btnY = y + cardH - 32;
            int playW = cardW - 96;
            boolean playHover = hit(mouseX, mouseY, x + 8, btnY, playW, 24);
            g.fill(x + 8, btnY, x + 8 + playW, btnY + 24, playHover ? 0xFFF87171 : 0xFFEF4444);
            String pLbl = "▶ WATCH";
            g.text(font, pLbl, x + 8 + (playW - font.width(pLbl)) / 2, btnY + 8, 0xFFFFFFFF, true);

            boolean liked = isLiked(cur.id());
            int likeX = x + 12 + playW;
            g.fill(likeX, btnY, likeX + 34, btnY + 24, liked ? 0xFFBE2A52 : 0xFF232833);
            drawOutline(g, likeX, btnY, 34, 24, liked ? 0xFFFDA4AF : 0xFF3E4656);
            g.text(font, liked ? "♥" : "♡", likeX + 13, btnY + 8, liked ? 0xFFFFFFFF : 0xFFCBD5E1, true);

            int webX = likeX + 38;
            g.fill(webX, btnY, webX + 38, btnY + 24, hit(mouseX, mouseY, webX, btnY, 38, 24) ? 0xFF334155 : 0xFF232833);
            drawOutline(g, webX, btnY, 38, 24, 0xFF3E4656);
            g.text(font, "WEB", webX + 10, btnY + 8, 0xFFE2E8F0, false);
        }

        // Side vertical scroll controls (Prev / Next)
        int navX = x + cardW + 10;
        int navMid = y + cardH / 2;
        g.fill(navX, navMid - 30, navX + 28, navMid - 4, hit(mouseX, mouseY, navX, navMid - 30, 28, 26) ? 0xFF334155 : 0xFF1B1F29);
        drawOutline(g, navX, navMid - 30, 28, 26, 0xFF3E4656);
        g.text(font, "▲", navX + 11, navMid - 21, 0xFFFFFFFF, true);

        g.fill(navX, navMid + 4, navX + 28, navMid + 30, hit(mouseX, mouseY, navX, navMid + 4, 28, 26) ? 0xFF334155 : 0xFF1B1F29);
        drawOutline(g, navX, navMid + 4, 28, 26, 0xFF3E4656);
        g.text(font, "▼", navX + 11, navMid + 13, 0xFFFFFFFF, true);

        // Footer hint / status
        String foot = System.currentTimeMillis() < feedbackUntilMs
                ? feedbackText
                : (fetchingFeed.get() ? "Loading next Shorts batch..." : "Scroll wheel / ↑ ↓ to browse endless Shorts · Zero lag cache");
        g.text(font, foot, (this.width - font.width(foot)) / 2, this.height - 15, 0xFF94A3B8, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void stepShort(int delta) {
        int size;
        synchronized (feed) {
            size = feed.size();
        }
        if (size == 0) {
            fetchMoreAsync();
            return;
        }
        currentIndex = Math.max(0, Math.min(size - 1, currentIndex + delta));
        if (currentIndex >= size - 4) {
            fetchMoreAsync();
        }
        preloadNearbyThumbs();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() != 0) return false;
        double mx = event.x();
        double my = event.y();

        if (hit(mx, my, 12, 8, 48, 17)) {
            onClose();
            return true;
        }

        // Topic chips
        int totalChipW = 0;
        for (String tp : TOPICS) totalChipW += font.width(tp) + 14;
        totalChipW += (TOPICS.length - 1) * 4;
        int chipX = (this.width - totalChipW) / 2;
        for (String tp : TOPICS) {
            int cw = font.width(tp) + 14;
            if (hit(mx, my, chipX, 8, cw, 17)) {
                searchBox.setValue("");
                switchTopic(tp, "");
                return true;
            }
            chipX += cw + 4;
        }

        // Search GO button
        int searchW = Math.min(180, this.width - 140);
        int sx = (this.width - searchW) / 2;
        int goX = sx + searchW - 32;
        if (hit(mx, my, goX, 30, 32, 16)) {
            switchTopic(activeTopic, searchBox.getValue());
            return true;
        }

        int cardW = Math.min(238, this.width - 88);
        int cardH = Math.min(this.height - 76, 268);
        int x = (this.width - cardW) / 2;
        int y = 52;

        // Side ▲ / ▼ buttons
        int navX = x + cardW + 10;
        int navMid = y + cardH / 2;
        if (hit(mx, my, navX, navMid - 30, 28, 26)) {
            stepShort(-1);
            return true;
        }
        if (hit(mx, my, navX, navMid + 4, 28, 26)) {
            stepShort(1);
            return true;
        }

        ShortEntry cur;
        synchronized (feed) {
            if (feed.isEmpty() || currentIndex < 0 || currentIndex >= feed.size()) return false;
            cur = feed.get(currentIndex);
        }

        int tw = cardW - 16;
        int th = Math.round(tw * 9f / 16f);
        int btnY = y + cardH - 32;
        int playW = cardW - 96;
        int likeX = x + 12 + playW;
        int webX = likeX + 38;

        // Click thumbnail or WATCH button -> compact floating player window
        if (hit(mx, my, x + 8, y + 26, tw, th) || hit(mx, my, x + 8, btnY, playW, 24)) {
            launchFloatingPlayer(cur.id());
            return true;
        }
        // Like button -> persists to config.doomscrollLinks
        if (hit(mx, my, likeX, btnY, 34, 24)) {
            toggleLike(cur.id());
            return true;
        }
        // Open directly in default browser
        if (hit(mx, my, webX, btnY, 38, 24)) {
            openBrowserShort(cur.id());
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (vAmount > 0) stepShort(-1);
        else if (vAmount < 0) stepShort(1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (searchBox.isFocused()) {
            if (event.key() == GLFW.GLFW_KEY_ENTER) {
                switchTopic(activeTopic, searchBox.getValue());
                searchBox.setFocused(false);
                return true;
            }
            return super.keyPressed(event);
        }
        if (event.key() == GLFW.GLFW_KEY_DOWN || event.key() == GLFW.GLFW_KEY_J) {
            stepShort(1);
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_UP || event.key() == GLFW.GLFW_KEY_K) {
            stepShort(-1);
            return true;
        }
        return super.keyPressed(event);
    }

    private void launchFloatingPlayer(String videoId) {
        if (!isValidYoutubeId(videoId)) return;
        String embedUrl = "https://www.youtube.com/embed/" + videoId + "?autoplay=1&loop=1&playlist=" + videoId + "&rel=0";
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            // Try sleek borderless compact Microsoft Edge app window (built into Windows 10/11)
            try {
                new ProcessBuilder("cmd.exe", "/d", "/c", "start", "", "msedge",
                        "--app=" + embedUrl, "--window-size=400,720").start();
                showFeedback("Playing Short in compact floating window!");
                return;
            } catch (Exception ignored) {
                // Fall back to default browser
            }
        }
        openBrowserShort(videoId);
    }

    private void openBrowserShort(String videoId) {
        if (!isValidYoutubeId(videoId)) return;
        try {
            Util.getPlatform().openUri(URI.create("https://www.youtube.com/shorts/" + videoId));
            showFeedback("Opened Short in browser!");
        } catch (Exception ignored) {
            showFeedback("Could not open browser");
        }
    }

    private boolean isLiked(String id) {
        if (config.doomscrollLinks == null) return false;
        String url = "https://www.youtube.com/shorts/" + id;
        return config.doomscrollLinks.contains(url);
    }

    private void toggleLike(String id) {
        if (!isValidYoutubeId(id)) return;
        if (config.doomscrollLinks == null) config.doomscrollLinks = new ArrayList<>();
        String url = "https://www.youtube.com/shorts/" + id;
        if (config.doomscrollLinks.remove(url)) {
            showFeedback("Removed from Liked Shorts");
        } else {
            config.doomscrollLinks.add(url);
            showFeedback("Saved to Liked Shorts!");
        }
        config.save();
    }

    private void showFeedback(String msg) {
        feedbackText = msg;
        feedbackUntilMs = System.currentTimeMillis() + 2600L;
    }

    private void drawOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int col) {
        g.fill(x, y, x + w, y + 1, col);
        g.fill(x, y + h - 1, x + w, y + h, col);
        g.fill(x, y, x + 1, y + h, col);
        g.fill(x + w - 1, y, x + w, y + h, col);
    }

    private boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    @Override
    public void onClose() {
        closeAllTextures();
        if (this.minecraft != null) this.minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
