package dev.azure.visuals.mixin;

import dev.azure.visuals.Extras;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While zooming, the wheel changes the zoom instead of the hotbar slot. */
@Mixin(Mouse.class)
public class MouseMixin {
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (Extras.scrollZoom(vertical)) ci.cancel();
    }
}
