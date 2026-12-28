package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Config;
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
    /** Fog thickness and water clarity. All distances are scaled together. */
    @org.spongepowered.asm.mixin.injection.ModifyArgs(method = "applyFog(Lnet/minecraft/client/render/Camera;ILnet/minecraft/client/render/RenderTickCounter;FLnet/minecraft/client/world/ClientWorld;)Lorg/joml/Vector4f;",
            at = @org.spongepowered.asm.mixin.injection.At(value = "INVOKE", target = "Lnet/minecraft/client/render/fog/FogRenderer;applyFog(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"),
            require = 0)
    private void azurevisuals$fogDistance(org.spongepowered.asm.mixin.injection.invoke.arg.Args args) {
        Config c = AzureVisuals.config;
        if (c == null || !c.fogOn) return;
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        boolean water = mc.player != null && mc.player.isSubmergedInWater();
        float percent = water ? c.waterClarity : c.fogDensity;
        // percent: 100 = normal; higher clarity = farther; for the air higher density = nearer
        float factor = water ? percent / 100f : 100f / Math.max(5f, percent);
        if (!water && percent <= 0) factor = 1000f;
        for (int i = 3; i <= 8; i++) {
            float v = args.get(i);
            if (v > 1.0e9f) continue;
            args.set(i, v * factor);
        }
    }

    @Inject(method = "getFogColor", at = @At("RETURN"), require = 0)
    private void azurevisuals$fog(CallbackInfoReturnable<Object> cir) {
        int rgb = Tweaks.skyRgb();
        if (rgb == -1 || AzureVisuals.config == null || !AzureVisuals.config.fogMatch) return;
        Object value = cir.getReturnValue();
        if (value instanceof Vector4f v) v.set(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, v.w);
    }
}
