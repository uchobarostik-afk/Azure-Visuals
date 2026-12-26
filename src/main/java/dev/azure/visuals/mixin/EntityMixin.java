package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Config;
import dev.azure.visuals.Hud;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$freelook(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        if (dev.azure.visuals.Freelook.active() && (Object) this == MinecraftClient.getInstance().player) {
            dev.azure.visuals.Freelook.turn(cursorDeltaX, cursorDeltaY);
            ci.cancel();
        }
    }

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
    private void azurevisuals$hideNick(CallbackInfoReturnable<Text> cir) {
        if (AzureVisuals.config == null || !AzureVisuals.config.nickHider) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.isOnThread() || (Object) this != mc.player) return;
        cir.setReturnValue(Text.literal(dev.azure.visuals.Comfort.FAKE_NICK));
    }

    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true, require = 0)
    private void azurevisuals$friendColor(CallbackInfoReturnable<Text> cir) {
        if (AzureVisuals.config == null || !AzureVisuals.config.nickMarks) return;
        // only on the client thread, so the integrated server's chat stays untouched
        if (!MinecraftClient.getInstance().isOnThread()) return;
        if (!((Object) this instanceof PlayerEntity player)) return;
        Config cfg = AzureVisuals.config;
        String name = player.getName().getString();
        int kind = cfg.nickKind(name);
        // the mod draws this nick with its background itself, leave the game's label empty
        if (Hud.platesRecent() && cfg.nickBgArgb(kind) != 0 && player != MinecraftClient.getInstance().player
                && !Hud.serverTag(player)) {
            cir.setReturnValue(Text.empty());
            return;
        }
        int rgb = cfg.nickRgb(name, kind);
        String icon = cfg.nickIcon(name, kind);
        if (rgb == -1 && icon.isEmpty()) return;
        Text base = cir.getReturnValue();
        Text inner = rgb == -1 ? base : base.copy().styled(style -> style.withColor(rgb));
        cir.setReturnValue(Text.empty().append(Text.literal(icon)).append(inner));
    }
}
