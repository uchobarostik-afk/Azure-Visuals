package dev.azure.visuals.mixin;

import dev.azure.visuals.PetSkinHook;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the pet from an own model (.json / .bbmodel) instead of the vanilla wolf model. */
@Mixin(LivingEntityRenderer.class)
public class CustomPetRenderMixin {
    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$custom(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                     CameraRenderState camera, CallbackInfo ci) {
        if (PetSkinHook.renderCustom(state, matrices, queue)) ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("TAIL"), require = 0)
    private void azurevisuals$accessory(LivingEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                        CameraRenderState camera, CallbackInfo ci) {
        PetSkinHook.afterRender(state, matrices, queue);
    }

    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void azurevisuals$markPlayer(net.minecraft.entity.LivingEntity entity, LivingEntityRenderState state, float tickProgress,
                                         CallbackInfo ci) {
        PetSkinHook.markPlayer(entity, state);
    }
}
