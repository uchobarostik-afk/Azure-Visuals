package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lowers the fire on the screen so it does not cover the view. */
@Mixin(InGameOverlayRenderer.class)
public class OverlayMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"), require = 0)
    private static void azurevisuals$lowFireStart(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Sprite sprite,
                                                  CallbackInfo ci) {
        if (AzureVisuals.config != null && AzureVisuals.config.lowFire) matrices.translate(0.0F, -0.35F, 0.0F);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"), require = 0)
    private static void azurevisuals$lowFireEnd(MatrixStack matrices, VertexConsumerProvider vertexConsumers, Sprite sprite,
                                                CallbackInfo ci) {
        if (AzureVisuals.config != null && AzureVisuals.config.lowFire) matrices.translate(0.0F, 0.35F, 0.0F);
    }
}
