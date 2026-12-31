package dev.azure.visuals.mixin;

import dev.azure.visuals.Fx;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.debug.DebugRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game collects its debug shapes here every frame, so our world effects are added in the same place. */
@Mixin(DebugRenderer.class)
public class DebugRendererMixin {
    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void azurevisuals$fx(Frustum frustum, double cameraX, double cameraY, double cameraZ, float tickProgress,
                                 CallbackInfo ci) {
        Fx.render(tickProgress);
    }
}
