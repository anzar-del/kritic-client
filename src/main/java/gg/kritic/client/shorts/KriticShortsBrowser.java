package gg.kritic.client.shorts;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import org.cef.browser.CefBrowser;
import org.joml.Matrix3x2f;

import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Embedded Chromium manager backed by MCEF Modern for Minecraft 26.2.
 * Renders real YouTube Shorts directly into Minecraft's GPU pipeline with zero
 * borders, zero corners, zero external browser windows, and direct Wi-Fi playback.
 */
public final class KriticShortsBrowser {
    public static final String DEFAULT_SHORTS_URL = "https://www.youtube.com/shorts/MP4If5K359A";
    public static final String INFINITE_SHORTS_URL = "https://www.youtube.com/shorts";

    private static final String CLEAN_VIEW_JS =
            "(function(){"
                    + "if(document.getElementById('kritic-clean-shorts'))return;"
                    + "var s=document.createElement('style');"
                    + "s.id='kritic-clean-shorts';"
                    + "s.textContent='"
                    + "::-webkit-scrollbar{display:none!important;width:0!important;height:0!important;}"
                    + "html,body{overflow-x:hidden!important;background:#000!important;}"
                    + "ytd-masthead,#masthead-container,tp-yt-app-drawer,#guide,ytd-mini-guide-renderer,"
                    + "#header-container,#chips-wrapper,#dismissible>#details{display:none!important;}"
                    + "#page-manager,ytd-page-manager{margin-top:0!important;margin-left:0!important;}"
                    + "ytd-shorts{padding:0!important;margin:0!important;}"
                    + "';"
                    + "(document.head||document.documentElement).appendChild(s);"
                    + "})();";

    private static MCEFBrowser browser;
    private static int lastW = 0;
    private static int lastH = 0;
    private static String lastUrl = DEFAULT_SHORTS_URL;
    private static long lastCssInjectMs = 0L;
    private static boolean initRequested = false;

    private KriticShortsBrowser() {}

    public static boolean isReady() {
        return browser != null;
    }

    public static boolean hasFailed() {
        if (!initRequested) return false;
        try {
            return MCEFApi.initialize().getFuture().isCompletedExceptionally();
        } catch (Throwable t) {
            return true;
        }
    }

    public static String getStatusText() {
        try {
            initRequested = true;
            MCEFApi.Initialization init = MCEFApi.initialize();
            if (init.getFuture().isCompletedExceptionally()) {
                return "Player engine failed to start — check Wi-Fi & restart";
            }
            float pct = init.getPercentage();
            MCEFApi.Initialization.Stage stage = init.getStage();
            String label = switch (stage) {
                case NOT_STARTED -> "Starting player engine...";
                case DOWNLOADING -> "Downloading player engine";
                case EXTRACTING -> "Preparing player engine";
                case INSTALL -> "Installing player engine";
                case INITIALIZING -> "Launching Shorts...";
                case DONE -> "Loading YouTube Shorts...";
            };
            if (pct >= 0.0f && stage != MCEFApi.Initialization.Stage.DONE) {
                return String.format(Locale.ROOT, "%s %.0f%%", label, pct);
            }
            return label;
        } catch (Throwable t) {
            return "Player engine unavailable: " + t.getMessage();
        }
    }

    public static float getProgress() {
        try {
            MCEFApi.Initialization init = MCEFApi.initialize();
            float p = init.getPercentage();
            if (p >= 0f) return Math.max(0f, Math.min(1f, p / 100f));
            return init.isDone() ? 1f : -1f;
        } catch (Throwable t) {
            return -1f;
        }
    }

    public static void ensureStarted(int width, int height) {
        int safeW = Math.max(120, width);
        int safeH = Math.max(180, height);
        try {
            initRequested = true;
            CompletableFuture<MCEFApi> future = MCEFApi.getInstanceFuture();
            if (!future.isDone() || future.isCompletedExceptionally()) {
                return;
            }
            if (browser == null) {
                browser = future.join().createBrowser(lastUrl, false);
                browser.resize(safeW, safeH);
                browser.setFocus(true);
                lastW = safeW;
                lastH = safeH;
            } else if (safeW != lastW || safeH != lastH) {
                resize(safeW, safeH);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void resize(int width, int height) {
        int safeW = Math.max(120, width);
        int safeH = Math.max(180, height);
        if (browser != null && (safeW != lastW || safeH != lastH)) {
            try {
                browser.resize(safeW, safeH);
                lastW = safeW;
                lastH = safeH;
            } catch (Throwable ignored) {
            }
        }
    }

    public static void setFocus(boolean focused) {
        if (browser != null) {
            try {
                browser.setFocus(focused);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void loadUrl(String url) {
        if (url == null || url.isBlank()) return;
        lastUrl = url;
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.loadURL(url);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void reload() {
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.reload();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void goBack() {
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.goBack();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void nextShort() {
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.executeJavaScript(
                            "(function(){var b=document.querySelector('#navigation-button-down button, button[aria-label=\"Next video\"]');if(b){b.click();}else{window.scrollBy({top:window.innerHeight,behavior:'smooth'});}})();",
                            "https://www.youtube.com/shorts",
                            0
                    );
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static void prevShort() {
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.executeJavaScript(
                            "(function(){var b=document.querySelector('#navigation-button-up button, button[aria-label=\"Previous video\"]');if(b){b.click();}else{window.scrollBy({top:-window.innerHeight,behavior:'smooth'});}})();",
                            "https://www.youtube.com/shorts",
                            0
                    );
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Draws ONLY the raw frameless browser video texture edge-to-edge into Minecraft's window.
     * Zero borders, zero corners, zero chrome.
     */
    public static boolean renderTexture(GuiGraphicsExtractor guiGraphics, int x, int y, int width, int height) {
        if (browser == null) return false;
        try {
            long now = System.currentTimeMillis();
            if (now - lastCssInjectMs > 2500L) {
                lastCssInjectMs = now;
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.executeJavaScript(CLEAN_VIEW_JS, "https://www.youtube.com", 0);
                }
            }

            GpuTextureView view = browser.getTextureView();
            if (view == null) return false;

            guiGraphics.guiRenderState.addGuiElement(new BlitRenderState(
                    RenderPipelines.GUI_TEXTURED,
                    TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                    new Matrix3x2f(guiGraphics.pose()),
                    x,
                    y,
                    x + width,
                    y + height,
                    0.0F,
                    1.0F,
                    0.0F,
                    1.0F,
                    0xFFFFFFFF,
                    guiGraphics.scissorStack.peek()
            ));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void applyCursor(GuiGraphicsExtractor guiGraphics) {
        if (browser != null) {
            try {
                guiGraphics.requestCursor(browser.getCursorType());
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseClicked(MouseButtonEvent event, boolean doubled, int offsetX, int offsetY) {
        if (browser != null) {
            try {
                MouseButtonEvent local = new MouseButtonEvent(
                        event.x() - offsetX,
                        event.y() - offsetY,
                        event.buttonInfo()
                );
                browser.onMouseClicked(local, doubled);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseReleased(MouseButtonEvent event, int offsetX, int offsetY) {
        if (browser != null) {
            try {
                MouseButtonEvent local = new MouseButtonEvent(
                        event.x() - offsetX,
                        event.y() - offsetY,
                        event.buttonInfo()
                );
                browser.onMouseReleased(local);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseMoved(double x, double y, int offsetX, int offsetY) {
        if (browser != null) {
            try {
                browser.onMouseMoved((int) (x - offsetX), (int) (y - offsetY));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseScrolled(double x, double y, double verticalAmount, int offsetX, int offsetY) {
        if (browser != null) {
            try {
                browser.onMouseScrolled((int) (x - offsetX), (int) (y - offsetY), verticalAmount);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void keyPressed(KeyEvent event) {
        if (browser != null) {
            try {
                browser.onKeyPressed(event);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void keyReleased(KeyEvent event) {
        if (browser != null) {
            try {
                browser.onKeyReleased(event);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void charTyped(CharacterEvent event) {
        if (browser != null) {
            try {
                browser.onCharTyped(event);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void close() {
        if (browser != null) {
            try {
                browser.close();
            } catch (Throwable ignored) {
            }
            browser = null;
            lastW = 0;
            lastH = 0;
        }
    }
}
