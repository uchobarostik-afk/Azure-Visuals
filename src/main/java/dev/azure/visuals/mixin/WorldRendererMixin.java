package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Visuals3d;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Colour and thickness of the outline of the block you look at. */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
    private static final String DRAW = "Lnet/minecraft/client/render/WorldRenderer;drawBlockOutline(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;DDDLnet/minecraft/client/render/state/OutlineRenderState;IF)V";

    @ModifyArg(method = "renderTargetBlockOutline", at = @At(value = "INVOKE", target = DRAW, ordinal = 1), index = 6, require = 0)
    private int azurevisuals$outlineColor(int color) {
        if (AzureVisuals.config == null || !AzureVisuals.config.outlineOn) return color;
        return Visuals3d.outlineColor();
    }

    @ModifyArg(method = "renderTargetBlockOutline", at = @At(value = "INVOKE", target = DRAW, ordinal = 1), index = 7, require = 0)
    private float azurevisuals$outlineWidth(float width) {
        if (AzureVisuals.config == null || !AzureVisuals.config.outlineOn) return width;
        return Math.max(width, AzureVisuals.config.outlineWidth);
    }
}
