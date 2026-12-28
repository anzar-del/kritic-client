package gg.kritic.client.mixin;

import gg.kritic.client.KriticClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses the thin vanilla black block outline when Kritic's custom
 * 3D Block Outline module is enabled, so the custom-colored/thickness
 * outline renders cleanly without double borders.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
    @Inject(
            method = "extractBlockOutline(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/state/level/LevelRenderState;)V",
            at = @At("RETURN")
    )
    private void kritic$hideVanillaBlockOutline(Camera camera, LevelRenderState state, CallbackInfo ci) {
        if (state != null && KriticClient.getRegistry() != null && KriticClient.getRegistry().isEnabled("block-outline")) {
            state.blockOutlineRenderState = null;
        }
    }
}
