package dev.azure.visuals;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

import java.util.Optional;

/** Small comfort features: toggle sneak, lower FPS in the background, hiding your own nick. */
public final class Comfort {
    public static final String FAKE_NICK = "Player";
    private static boolean sneakOn, sneakHeld, sneakForced;
    private static int savedFps = -1;

    private Comfort() {
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (c == null) return;
        Freelook.tick(mc);
        toggleSneak(mc, c);
        dynamicFps(mc, c);
    }

    private static void toggleSneak(MinecraftClient mc, Config c) {
        KeyBinding key = mc.options.sneakKey;
        if (!c.toggleSneak || mc.player == null) {
            if (sneakForced) {
                key.setPressed(false);
                sneakForced = false;
            }
            sneakOn = false;
            return;
        }
        if (mc.currentScreen != null) return;
        boolean physical = InputUtil.isKeyPressed(mc.getWindow(), KeyBindingHelper.getBoundKeyOf(key).getCode());
        if (physical && !sneakHeld) sneakOn = !sneakOn;
        sneakHeld = physical;
        if (sneakOn) {
            key.setPressed(true);
            sneakForced = true;
        } else if (sneakForced) {
            key.setPressed(physical);
            sneakForced = false;
        }
    }

    private static void dynamicFps(MinecraftClient mc, Config c) {
        boolean slow = c.dynFps && !mc.isWindowFocused();
        if (slow && savedFps < 0) {
            savedFps = mc.options.getMaxFps().getValue();
            mc.options.getMaxFps().setValue(10);
        } else if (!slow && savedFps >= 0) {
            restore(mc);
        }
    }

    /** Puts the frame limit back, also when the game closes while the window is in the background. */
    static void restore(MinecraftClient mc) {
        if (savedFps >= 0) {
            mc.options.getMaxFps().setValue(savedFps);
            savedFps = -1;
        }
    }

    /** Replaces your own nick in a chat line. */
    static Text hideNick(Text message) {
        String me = Accounts.current();
        if (me == null || me.isEmpty()) return message;
        try {
            MutableText out = Text.empty();
            message.visit((style, str) -> {
                out.append(Text.literal(str.replace(me, FAKE_NICK)).setStyle(style));
                return Optional.empty();
            }, Style.EMPTY);
            return out;
        } catch (Exception e) {
            return message;
        }
    }
}
