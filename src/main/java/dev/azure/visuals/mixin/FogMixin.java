package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Tweaks;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the distance fog take the color of the player's own sky, so the horizon has no seam.
 * Both class names of different game versions are listed; the handler takes no arguments and checks the value type,
 * so when the game changes this method nothing happens instead of a crash.
 */
@Mixin(targets = {"net.minecraft.client.render.fog.FogRenderer", "net.minecraft.client.render.BackgroundRenderer"})
public class FogMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"), require = 0)
    private void azurevisuals$fog(CallbackInfoReturnable<Object> cir) {
        int rgb = Tweaks.skyRgb();
        if (rgb == -1 || AzureVisuals.config == null || !AzureVisuals.config.fogMatch) return;
        Object value = cir.getReturnValue();
        if (value instanceof Vector4f v) v.set(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, v.w);
    }
}
