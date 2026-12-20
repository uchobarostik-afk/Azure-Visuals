package dev.azure.visuals.mixin;

import dev.azure.visuals.ItemFlatHook;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.entity.state.ItemEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets dropped items lie flat on the ground (option "Предмети лежать"). */
@Mixin(ItemEntityRenderer.class)
public class ItemFlatMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/ItemEntity;Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void azurevisuals$track(ItemEntity item, ItemEntityRenderState state, float tickProgress, CallbackInfo ci) {
        ItemFlatHook.update(item, state);
    }

    @Inject(method = "render(Lnet/minecraft/client/render/entity/state/ItemEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$flat(ItemEntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                   CameraRenderState camera, CallbackInfo ci) {
        if (ItemFlatHook.render(state, matrices, queue)) ci.cancel();
    }
}
