package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Visuals3d;
import net.minecraft.client.render.debug.EntityHitboxDebugRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Coloured hitboxes (F3+B): the colour depends on the kind of entity. */
@Mixin(EntityHitboxDebugRenderer.class)
public class HitboxMixin {
    @ModifyVariable(method = "drawHitbox", at = @At("STORE"), ordinal = 0, require = 0)
    private int azurevisuals$color(int color, Entity entity, float tickProgress, boolean inLocalServer) {
        if (AzureVisuals.config == null || !AzureVisuals.config.hitColors || inLocalServer) return color;
        return Visuals3d.hitboxColor(entity);
    }
}
