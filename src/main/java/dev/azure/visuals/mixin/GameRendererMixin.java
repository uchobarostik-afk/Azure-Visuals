package dev.azure.visuals.mixin;

import dev.azure.visuals.Extras;
import dev.azure.visuals.More;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    /** Removes the camera shake when you get hit (the death tilt stays). */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$noHurtCam(net.minecraft.client.util.math.MatrixStack matrices, float tickProgress,
                                        org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (dev.azure.visuals.AzureVisuals.config != null && dev.azure.visuals.AzureVisuals.config.noHurtCam
                && mc.player != null && !mc.player.isDead()) ci.cancel();
    }

    /** Smooth Fullbright: only our own hidden night vision is scaled, potions stay as they are. */
    @Inject(method = "getNightVisionStrength", at = @At("RETURN"), cancellable = true, require = 0)
    private static void azurevisuals$fullbright(net.minecraft.entity.LivingEntity entity, float tickProgress,
                                                CallbackInfoReturnable<Float> cir) {
        if (entity != net.minecraft.client.MinecraftClient.getInstance().player) return;
        float level = dev.azure.visuals.Tweaks.nightVisionStrength(tickProgress);
        if (level >= 0f) cir.setReturnValue(level);
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void azurevisuals$zoom(Camera camera, float tickProgress, boolean changingFov,
                                   CallbackInfoReturnable<Float> cir) {
        if (changingFov) cir.setReturnValue(cir.getReturnValueF() * Extras.zoomFactor() * More.sprintFactor(net.minecraft.client.MinecraftClient.getInstance()));
    }
}
