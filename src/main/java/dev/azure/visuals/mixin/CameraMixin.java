package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Freelook;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Free look and a better third person camera. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void moveBy(float surge, float heave, float sway);

    /** Free look always looks at the player from the outside. */
    @ModifyVariable(method = "update", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private boolean azurevisuals$thirdPerson(boolean thirdPerson) {
        return thirdPerson || Freelook.active();
    }

    @ModifyArgs(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V", ordinal = 0), require = 0)
    private void azurevisuals$freeA(Args args) {
        if (Freelook.active()) {
            args.set(0, Freelook.yaw());
            args.set(1, Freelook.pitch());
        }
    }

    @ModifyArgs(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V", ordinal = 1), require = 0)
    private void azurevisuals$freeB(Args args) {
        if (Freelook.active()) {
            args.set(0, Freelook.yaw());
            args.set(1, Freelook.pitch());
        }
    }

    @ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(F)F"), index = 0, require = 0)
    private float azurevisuals$distance(float distance) {
        if (AzureVisuals.config != null && AzureVisuals.config.betterCam) return distance * AzureVisuals.config.camDist / 100f;
        return distance;
    }

    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void azurevisuals$shoulder(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickProgress,
                                       CallbackInfo ci) {
        if (AzureVisuals.config == null || !AzureVisuals.config.betterCam) return;
        if (!thirdPerson && !Freelook.active()) return;
        int side = AzureVisuals.config.camSide, up = AzureVisuals.config.camUp;
        if (side != 0 || up != 0) moveBy(0f, up / 10f, side / 10f);
    }
}
