package gg.kritic.client.mixin;

import gg.kritic.client.KriticClient;
import gg.kritic.client.config.KriticConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the Mojang loading screen with Kritic Client's sleek dark obsidian loading screen
 * tinted dynamically with the user's selected theme accent color.
 */
@Mixin(LoadingOverlay.class)
public class LoadingOverlayMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private ReloadInstance reload;

    @Shadow
    private float currentProgress;

    @Inject(
            method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At("TAIL")
    )
    private void kritic$drawCustomLoadingScreen(
            GuiGraphicsExtractor g,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo ci
    ) {
        if (this.reload.isDone() && this.currentProgress >= 0.999f) {
            return;
        }

        int accentRgb = 0x3B82F6;
        try {
            KriticConfig cfg = KriticClient.getConfig();
            if (cfg != null) {
                accentRgb = cfg.accentRgb();
            }
        } catch (Throwable ignored) {
        }
        int accent = 0xFF000000 | accentRgb;

        int w = g.guiWidth();
        int h = g.guiHeight();
        int cx = w / 2;
        int cy = h / 2;

        // Deep obsidian background
        g.fill(0, 0, w, h, 0xFF07090C);

        // Soft glowing radial band at top center tinted by theme accent
        int bands = 14;
        for (int i = 0; i < bands; i++) {
            int bandH = Math.max(8, h / 28);
            int y0 = i * bandH;
            int alpha = Math.max(0, 26 - i * 2);
            int tint = (alpha << 24) | accentRgb;
            g.fill(0, y0, w, y0 + bandH, tint);
        }
        g.fill(cx - 140, 0, cx + 140, h / 3, (0x10 << 24) | accentRgb);
        g.fill(cx - 80, 0, cx + 80, h / 4, (0x16 << 24) | accentRgb);

        // Centered Kritic Client diamond-K emblem
        drawKriticLogo(g, cx - 54, cy - 2, accent);

        Font font = this.minecraft.font;
        String brand = "KRITIC CLIENT";
        g.text(font, brand, cx - 34, cy - 5, 0xFFF2F4F7, false);

        String sub = Math.round(Math.max(0f, Math.min(1f, this.currentProgress)) * 100f) + "%";
        g.text(font, sub, cx - font.width(sub) / 2, h - 34, 0xFF6B7685, false);

        // Minimal rounded slim progress bar near the bottom
        int barW = Math.min(200, Math.max(120, w / 3));
        int barH = 4;
        int barX = cx - barW / 2;
        int barY = h - 22;

        g.fill(barX + 1, barY, barX + barW - 1, barY + barH, 0xFF1A2029);
        g.fill(barX, barY + 1, barX + barW, barY + barH - 1, 0xFF1A2029);

        float pct = Math.max(0.02f, Math.min(1f, this.currentProgress));
        int fillW = Math.max(4, Math.round(barW * pct));
        g.fill(barX, barY + 1, barX + fillW, barY + barH - 1, accent);
        g.fill(barX + 1, barY, barX + Math.max(2, fillW - 1), barY + barH, accent);
    }

    private static void drawKriticLogo(GuiGraphicsExtractor g, int cx, int cy, int accent) {
        g.fill(cx - 1, cy - 10, cx + 1, cy + 10, accent);
        g.fill(cx - 3, cy - 8, cx + 3, cy + 8, accent);
        g.fill(cx - 6, cy - 5, cx + 6, cy + 5, accent);
        g.fill(cx - 9, cy - 2, cx + 9, cy + 2, accent);
        g.fill(cx - 5, cy - 4, cx + 5, cy + 4, 0xFF07090C);
        g.fill(cx - 3, cy - 3, cx - 1, cy + 4, 0xFFF2F4F7);
        g.fill(cx - 1, cy, cx + 1, cy + 1, 0xFFF2F4F7);
        g.fill(cx + 1, cy - 3, cx + 3, cy, 0xFFF2F4F7);
        g.fill(cx + 1, cy + 1, cx + 3, cy + 4, 0xFFF2F4F7);
    }
}
