package dev.azure.visuals.mixin;

import dev.azure.visuals.SwingStyles;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
    /** Smaller hand: only the size of the held item, before everything else. */
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), require = 0)
    private void azurevisuals$size(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                   float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                   @Coerce Object queue, int light, CallbackInfo ci) {
        matrices.push();
        SwingStyles.size(matrices, item, hand == Hand.MAIN_HAND);
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"), require = 0)
    private void azurevisuals$sizeEnd(AbstractClientPlayerEntity player, float tickProgress, float pitch, Hand hand,
                                      float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
                                      @Coerce Object queue, int light, CallbackInfo ci) {
        matrices.pop();
    }

    /** The place where the game itself applies the swing, so the style is added right there. */
    @Inject(method = "applySwingOffset", at = @At("HEAD"), require = 0)
    private void azurevisuals$swing(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        SwingStyles.apply(matrices, swingProgress);
    }
}
