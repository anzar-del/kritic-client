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
 * Renders real YouTube Shorts strictly locked to crisp 9:16 portrait resolution
 * directly into Minecraft's GPU pipeline with zero borders, zero corners,
 * zero distortion, and direct Wi-Fi playback.
 */
public final class KriticShortsBrowser {
    public static final String DEFAULT_SHORTS_URL = "https://www.youtube.com/shorts/MP4If5K359A";
    public static final String INFINITE_SHORTS_URL = "https://www.youtube.com/shorts";

    // Always render Chromium at a true 9:16 portrait resolution so YouTube Shorts
    // never drops into wide/cropped desktop sizing regardless of Minecraft GUI Scale.
    public static final int BASE_CEF_W = 360;
    public static final int BASE_CEF_H = 640;
    public static final int HD_CEF_W = 450;
    public static final int HD_CEF_H = 800;

    private static final String CLEAN_VIEW_JS =
            "(function(){"
                    + "var sid='kritic-clean-shorts-v2';"
                    + "var s=document.getElementById(sid);"
                    + "if(!s){"
                    + "  s=document.createElement('style');"
                    + "  s.id=sid;"
                    + "  (document.head||document.documentElement).appendChild(s);"
                    + "}"
                    + "var css="
                    + "  '::-webkit-scrollbar{display:none!important;width:0!important;height:0!important;}'"
                    + "  +'html,body{margin:0!important;padding:0!important;width:100vw!important;height:100vh!important;overflow:hidden!important;background:#000!important;}'"
                    + "  +'ytd-masthead,#masthead-container,tp-yt-app-drawer,#guide,ytd-mini-guide-renderer,#header-container,#chips-wrapper,#scrim,ytd-consent-bump-v2-lightbox{display:none!important;}'"
                    + "  +'ytd-app,#content,#page-manager,ytd-page-manager,ytd-shorts{margin:0!important;padding:0!important;width:100vw!important;height:100vh!important;max-width:100vw!important;min-width:0!important;background:#000!important;}'"
                    + "  +'#shorts-container{width:100vw!important;height:100vh!important;padding:0!important;margin:0!important;overflow-y:auto!important;overflow-x:hidden!important;scroll-snap-type:y mandatory!important;background:#000!important;}'"
                    + "  +'#shorts-inner-container{width:100vw!important;margin:0!important;padding:0!important;}'"
                    + "  +'ytd-reel-video-renderer,.reel-video-in-sequence,.reel-video-in-sequence-new{width:100vw!important;height:100vh!important;min-height:100vh!important;max-height:100vh!important;margin:0!important;padding:0!important;scroll-snap-align:start!important;display:flex!important;align-items:center!important;justify-content:center!important;background:#000!important;}'"
                    + "  +'#player-container,.player-wrapper,#player-container-outer,#player-container-inner,#player,#shorts-player,.html5-video-player,.html5-video-container{position:relative!important;width:100vw!important;height:100vh!important;max-width:100vw!important;max-height:100vh!important;min-width:0!important;min-height:0!important;margin:0!important;padding:0!important;left:0!important;top:0!important;border-radius:0!important;box-shadow:none!important;background:#000!important;}'"
                    + "  +'video.html5-main-video,video.video-stream{position:absolute!important;inset:0!important;width:100%!important;height:100%!important;max-width:100%!important;max-height:100%!important;min-width:0!important;min-height:0!important;left:0!important;top:0!important;margin:0!important;transform:none!important;object-fit:contain!important;background:#000!important;}'"
                    + "  +'.ytp-chrome-top,.ytp-gradient-top,.ytp-watermark{display:none!important;}'"
                    + "  +'ytd-reel-player-overlay-renderer #actions{right:6px!important;bottom:14px!important;transform:scale(0.85)!important;transform-origin:bottom right!important;}'"
                    + "  +'ytd-reel-player-overlay-renderer #overlay{padding:0 54px 14px 10px!important;}'"
                    + "  +'.navigation-container.ytd-shorts{display:none!important;}';"
                    + "if(s.textContent!==css)s.textContent=css;"
                    + "var vids=document.querySelectorAll('video');"
                    + "for(var i=0;i<vids.length;i++){"
                    + "  var v=vids[i];"
                    + "  v.style.setProperty('width','100%','important');"
                    + "  v.style.setProperty('height','100%','important');"
                    + "  v.style.setProperty('left','0px','important');"
                    + "  v.style.setProperty('top','0px','important');"
                    + "  v.style.setProperty('object-fit','contain','important');"
                    + "  v.style.setProperty('transform','none','important');"
                    + "}"
                    + "})();";

    private static MCEFBrowser browser;
    private static int cefW = BASE_CEF_W;
    private static int cefH = BASE_CEF_H;
    private static String lastUrl = DEFAULT_SHORTS_URL;
    private static long lastCssInjectMs = 0L;
    private static boolean initRequested = false;

    private KriticShortsBrowser() {}

    /**
     * Clamps any requested box strictly to exact 9:16 portrait aspect ratio
     * that fits completely inside (maxW x maxH).
     */
    public static int[] fit9x16(int targetH, int minH, int maxW, int maxH) {
        int safeMaxH = Math.max(96, maxH);
        int safeMaxW = Math.max(54, maxW);
        int maxHFromWidth = Math.max(96, Math.round(safeMaxW * 16f / 9f));
        int effMaxH = Math.min(safeMaxH, maxHFromWidth);
        int effMinH = Math.min(minH, effMaxH);
        int h = Math.max(effMinH, Math.min(effMaxH, targetH));
        int w = Math.max(54, Math.round(h * 9f / 16f));
        if (w > safeMaxW) {
            w = safeMaxW;
            h = Math.max(96, Math.round(w * 16f / 9f));
        }
        return new int[]{w, h};
    }

    private static int[] chooseCefSize(int drawW) {
        return drawW >= 260 ? new int[]{HD_CEF_W, HD_CEF_H} : new int[]{BASE_CEF_W, BASE_CEF_H};
    }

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

    public static void ensureStarted(int drawW, int drawH) {
        int[] target = chooseCefSize(drawW);
        try {
            initRequested = true;
            CompletableFuture<MCEFApi> future = MCEFApi.getInstanceFuture();
            if (!future.isDone() || future.isCompletedExceptionally()) {
                return;
            }
            if (browser == null) {
                browser = future.join().createBrowser(lastUrl, false);
                cefW = target[0];
                cefH = target[1];
                browser.resize(cefW, cefH);
                browser.setFocus(true);
            } else if (target[0] != cefW || target[1] != cefH) {
                cefW = target[0];
                cefH = target[1];
                browser.resize(cefW, cefH);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void syncResolution(int drawW) {
        if (browser == null) return;
        int[] target = chooseCefSize(drawW);
        if (target[0] != cefW || target[1] != cefH) {
            try {
                cefW = target[0];
                cefH = target[1];
                browser.resize(cefW, cefH);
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
        lastCssInjectMs = 0L;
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
        lastCssInjectMs = 0L;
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

    public static void nextShort() {
        if (browser != null) {
            try {
                CefBrowser cef = browser.getCefBrowser();
                if (cef != null) {
                    cef.executeJavaScript(
                            "(function(){var b=document.querySelector('#navigation-button-down button, button[aria-label=\"Next video\"]');if(b){b.click();}else{var c=document.getElementById('shorts-container')||window;c.scrollBy({top:window.innerHeight,behavior:'smooth'});}})();",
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
                            "(function(){var b=document.querySelector('#navigation-button-up button, button[aria-label=\"Previous video\"]');if(b){b.click();}else{var c=document.getElementById('shorts-container')||window;c.scrollBy({top:-window.innerHeight,behavior:'smooth'});}})();",
                            "https://www.youtube.com/shorts",
                            0
                    );
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Draws ONLY the raw frameless 9:16 browser video texture edge-to-edge into
     * Minecraft's window. Zero borders, zero corners, zero distortion.
     */
    public static boolean renderTexture(GuiGraphicsExtractor guiGraphics, int x, int y, int width, int height) {
        if (browser == null) return false;
        try {
            long now = System.currentTimeMillis();
            if (now - lastCssInjectMs > 1200L) {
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

    private static int toCefX(double screenX, int offsetX, int drawW) {
        return (int) Math.round(((screenX - offsetX) * cefW) / Math.max(1, drawW));
    }

    private static int toCefY(double screenY, int offsetY, int drawH) {
        return (int) Math.round(((screenY - offsetY) * cefH) / Math.max(1, drawH));
    }

    public static void mouseClicked(MouseButtonEvent event, boolean doubled, int offsetX, int offsetY, int drawW, int drawH) {
        if (browser != null) {
            try {
                MouseButtonEvent local = new MouseButtonEvent(
                        toCefX(event.x(), offsetX, drawW),
                        toCefY(event.y(), offsetY, drawH),
                        event.buttonInfo()
                );
                browser.onMouseClicked(local, doubled);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseReleased(MouseButtonEvent event, int offsetX, int offsetY, int drawW, int drawH) {
        if (browser != null) {
            try {
                MouseButtonEvent local = new MouseButtonEvent(
                        toCefX(event.x(), offsetX, drawW),
                        toCefY(event.y(), offsetY, drawH),
                        event.buttonInfo()
                );
                browser.onMouseReleased(local);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseMoved(double x, double y, int offsetX, int offsetY, int drawW, int drawH) {
        if (browser != null) {
            try {
                browser.onMouseMoved(toCefX(x, offsetX, drawW), toCefY(y, offsetY, drawH));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void mouseScrolled(double x, double y, double verticalAmount, int offsetX, int offsetY, int drawW, int drawH) {
        if (browser != null) {
            try {
                browser.onMouseScrolled(toCefX(x, offsetX, drawW), toCefY(y, offsetY, drawH), verticalAmount);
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
            cefW = BASE_CEF_W;
            cefH = BASE_CEF_H;
        }
    }
}
