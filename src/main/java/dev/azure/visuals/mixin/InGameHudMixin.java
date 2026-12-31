package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.Config;
import dev.azure.visuals.Tweaks;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(InGameHud.class)
public class InGameHudMixin {
    // the second sprite drawn by renderHotbar is the selection frame, argument 2 is its x
    @ModifyArg(method = "renderHotbar", require = 0, index = 2, at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private int azurevisuals$smoothSelection(int x) {
        return x + Tweaks.hotbarOffset();
    }

    private static final String SIDEBAR = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/scoreboard/ScoreboardObjective;)V";
    private boolean azurevisuals$sidebarPushed;

    /** The score table on the right: smaller, higher or lower, or hidden. */
    @Inject(method = SIDEBAR, at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$sidebarStart(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        Config c = AzureVisuals.config;
        if (c == null) return;
        int size = Math.floorMod(c.sbSize, 4);
        if (size == 3) {
            ci.cancel();
            return;
        }
        if (size == 0 && c.sbPos == 0) return;
        float scale = size == 1 ? 0.8f : size == 2 ? 0.65f : 1f;
        float anchorX = ctx.getScaledWindowWidth(), anchorY = ctx.getScaledWindowHeight() / 2f;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(anchorX, anchorY + Math.floorMod(c.sbPos + 2, 5) * ctx.getScaledWindowHeight() / 8f
                - ctx.getScaledWindowHeight() / 4f);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-anchorX, -anchorY);
        azurevisuals$sidebarPushed = true;
    }

    @Inject(method = SIDEBAR, at = @At("RETURN"), require = 0)
    private void azurevisuals$sidebarEnd(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        if (azurevisuals$sidebarPushed) ctx.getMatrices().popMatrix();
        azurevisuals$sidebarPushed = false;
    }
}
