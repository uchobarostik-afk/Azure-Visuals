package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;

/** The contents of a shulker box (or another filled container item) next to the mouse. */
public final class ShulkerPreview {
    private ShulkerPreview() {
    }

    public static void render(DrawContext ctx, ItemStack stack, int mouseX, int mouseY, int screenW, int screenH) {
        if (AzureVisuals.config == null || !AzureVisuals.config.shulkerView) return;
        ContainerComponent content = stack.get(DataComponentTypes.CONTAINER);
        if (content == null) return;
        DefaultedList<ItemStack> items = DefaultedList.ofSize(27, ItemStack.EMPTY);
        content.copyTo(items);
        if (items.stream().allMatch(ItemStack::isEmpty)) return;
        int w = 9 * 18 + 8, h = 3 * 18 + 8;
        // the game's own tooltip is to the right of the mouse, so this goes to the left, or below when there is no room
        int x = mouseX - w - 8;
        int y = mouseY - h / 2;
        if (x < 2) {
            x = Math.max(2, Math.min(mouseX - w / 2, screenW - w - 2));
            y = mouseY + 24;
        }
        y = Math.max(2, Math.min(y, screenH - h - 2));
        Theme.round(ctx, x, y, w, h, 5, Theme.BG | 0xFF000000);
        for (int i = 0; i < items.size(); i++) {
            int sx = x + 4 + (i % 9) * 18, sy = y + 4 + (i / 9) * 18;
            ctx.fill(sx, sy, sx + 17, sy + 17, 0x30FFFFFF);
            ctx.drawItem(items.get(i), sx, sy);
            ctx.drawStackOverlay(MinecraftClient.getInstance().textRenderer, items.get(i), sx, sy);
        }
    }
}
