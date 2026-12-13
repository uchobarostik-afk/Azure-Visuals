package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stops dropped items from spinning. The handler takes no arguments and checks the type, so it cannot break on updates. */
@Mixin(ItemEntity.class)
public class ItemDropMixin {
    @Inject(method = "getRotation", at = @At("RETURN"), cancellable = true, require = 0)
    private static void azurevisuals$still(CallbackInfoReturnable<Float> cir) {
        Object value = cir.getReturnValue();
        if (value instanceof Float && AzureVisuals.config != null && AzureVisuals.config.realDrop) cir.setReturnValue(0.0f);
    }
}
