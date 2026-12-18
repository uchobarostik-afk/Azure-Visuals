package dev.azure.visuals.mixin;

import dev.azure.visuals.PetSkinHook;
import net.minecraft.client.render.entity.WolfEntityRenderer;
import net.minecraft.client.render.entity.state.WolfEntityRenderState;
import net.minecraft.entity.passive.WolfEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the wolf pet the skin chosen in the pet window. */
@Mixin(WolfEntityRenderer.class)
public class WolfSkinMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/passive/WolfEntity;Lnet/minecraft/client/render/entity/state/WolfEntityRenderState;F)V",
            at = @At("TAIL"), require = 0)
    private void azurevisuals$skin(WolfEntity wolf, WolfEntityRenderState state, float tickProgress, CallbackInfo ci) {
        net.minecraft.util.Identifier skin = PetSkinHook.skinFor(wolf);
        if (skin != null) state.texture = skin;
        PetSkinHook.mark(wolf, state);
    }
}
