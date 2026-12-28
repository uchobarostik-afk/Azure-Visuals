package dev.azure.visuals.mixin;

import dev.azure.visuals.AzureVisuals;
import dev.azure.visuals.ChatFx;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.ChatHudLine;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Every chat line (also signed player messages) passes through ChatFx; equal lines in a row can be merged into one with a counter. */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Shadow
    @Final
    private List<ChatHudLine> messages;
    @Shadow
    @Final
    private List<ChatHudLine.Visible> visibleMessages;

    @Shadow
    public abstract void addMessage(Text message, MessageSignatureData signatureData, MessageIndicator indicator);

    private boolean azurevisuals$guard;
    private String azurevisuals$last = "";
    private int azurevisuals$count = 1;

    @Inject(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void azurevisuals$addMessage(Text message, MessageSignatureData signature, MessageIndicator indicator, CallbackInfo ci) {
        if (azurevisuals$guard || AzureVisuals.config == null) return;
        Text result = ChatFx.modify(message);
        String plain = message.getString();
        boolean merge = AzureVisuals.config.chatCollapse && plain.equals(azurevisuals$last) && !messages.isEmpty();
        if (merge) {
            azurevisuals$count++;
            messages.remove(0);
            if (!visibleMessages.isEmpty()) {
                visibleMessages.remove(0);
                while (!visibleMessages.isEmpty() && !visibleMessages.get(0).endOfEntry()) visibleMessages.remove(0);
            }
            result = Text.empty().append(result).append(Text.literal(" (x" + azurevisuals$count + ")").formatted(Formatting.GRAY));
        } else {
            azurevisuals$last = plain;
            azurevisuals$count = 1;
        }
        azurevisuals$guard = true;
        try {
            addMessage(result, signature, indicator);
        } finally {
            azurevisuals$guard = false;
        }
        ci.cancel();
    }
}
