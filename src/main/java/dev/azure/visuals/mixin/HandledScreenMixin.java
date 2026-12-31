package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.RecipeBrowser;
import dev.azure.visuals.Tweaks;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Shadow
    protected Slot focusedSlot;

    /** Puts the close off so the closing animation can play; Tweaks closes the window when it ends. */
    @Inject(method = "close", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$closeAnimation(CallbackInfo ci) {
        if (Tweaks.delayClose((Screen) (Object) this)) ci.cancel();
    }

    /** Recipe panel on the right side of every inventory-like window. */
    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void azurevisuals$recipePanel(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        RecipeBrowser.render(context, screen.width, screen.height, mouseX, mouseY);
        if (focusedSlot != null && focusedSlot.hasStack()) {
            dev.azure.visuals.ShulkerPreview.render(context, focusedSlot.getStack(), mouseX, mouseY, screen.width, screen.height);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$recipeClick(Click click, boolean doubled, CallbackInfoReturnable<Boolean> cir) {
        Screen screen = (Screen) (Object) this;
        if (RecipeBrowser.click(click.x(), click.y(), click.button(), screen.width, screen.height)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$recipeScroll(double mouseX, double mouseY, double horizontal, double vertical,
                                           CallbackInfoReturnable<Boolean> cir) {
        Screen screen = (Screen) (Object) this;
        if (RecipeBrowser.scroll(mouseX, mouseY, vertical, screen.width, screen.height)) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$recipeKey(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
        if (RecipeBrowser.key(input.key(), input.modifiers())) {
            cir.setReturnValue(true);
            return;
        }
        if (AzureVisuals.recipeKeyBinding != null && AzureVisuals.recipeKeyBinding.matchesKey(input)
                && focusedSlot != null && focusedSlot.hasStack()) {
            RecipeBrowser.show(focusedSlot.getStack(), (input.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0);
            cir.setReturnValue(true);
        }
    }
}
