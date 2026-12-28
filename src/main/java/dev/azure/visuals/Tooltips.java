package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.List;

/** Extra lines in the item tooltip: exact durability, how many you have, item id. */
final class Tooltips {
    private Tooltips() {
    }

    static void add(ItemStack stack, List<Text> lines) {
        Config c = AzureVisuals.config;
        if (c == null || !c.tipExtras || stack.isEmpty()) return;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (stack.isDamageable()) {
                int max = stack.getMaxDamage();
                int left = max - stack.getDamage();
                lines.add(Text.literal(Lang.t("Міцність") + ": " + left + " / " + max + " (" + (left * 100 / Math.max(1, max)) + "%)")
                        .formatted(left * 4 < max ? Formatting.RED : Formatting.GRAY));
            }
            if (mc.player != null) {
                int total = 0;
                for (int i = 0; i < mc.player.getInventory().size(); i++) {
                    ItemStack s = mc.player.getInventory().getStack(i);
                    if (ItemStack.areItemsEqual(s, stack)) total += s.getCount();
                }
                if (total > stack.getCount()) {
                    lines.add(Text.literal(Lang.t("У тебе всього") + ": " + total).formatted(Formatting.DARK_AQUA));
                }
            }
            lines.add(Text.literal(Registries.ITEM.getId(stack.getItem()).toString()).formatted(Formatting.DARK_GRAY));
        } catch (Throwable ignored) {
        }
    }
}
