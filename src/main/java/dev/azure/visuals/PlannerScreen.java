package dev.azure.visuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Pick what to craft and how many; shows what is still missing. */
class PlannerScreen extends PanelScreen {
    private TextFieldWidget search;
    private int scroll;
    private static final int ROWS = 8;

    PlannerScreen(Screen parent) {
        super("Планувальник матеріалів", parent);
    }

    @Override
    protected void init() {
        search = new TextFieldWidget(textRenderer, px() + 10, py() + 30, 124, 16, Lang.lit("Пошук"));
        search.setPlaceholder(Lang.lit("§8Пошук предмета"));
        search.setChangedListener(s -> scroll = 0);
        addDrawableChild(search);
    }

    private List<Item> matches() {
        String q = search == null ? "" : search.getText().trim().toLowerCase();
        List<Item> list = new ArrayList<>();
        for (RecipeHints.Recipe r : RecipeHints.ALL) {
            if (q.isEmpty() || new ItemStack(r.result()).getName().getString().toLowerCase().contains(q)) list.add(r.result());
        }
        return list;
    }

    @Override
    void draw(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        List<Item> list = matches();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - ROWS)));
        Item chosen = Planner.selected();
        for (int i = 0; i < ROWS && scroll + i < list.size(); i++) {
            Item item = list.get(scroll + i);
            int y = py() + 52 + i * 20;
            boolean on = item == chosen;
            Theme.round(ctx, px() + 10, y, 124, 18, 4, on ? Theme.fade(Theme.accent(), 0.4f) : Theme.CARD);
            ctx.drawItem(new ItemStack(item), px() + 12, y + 1);
            label(ctx, textRenderer.trimToWidth(new ItemStack(item).getName().getString(), 98), px() + 31, y + 5, Theme.TEXT);
            String id = Registries.ITEM.getId(item).toString();
            area(px() + 10, y, 124, 18, () -> c.planItem = id);
        }
        label(ctx, "↕ коліщатко: гортати", px() + 10, py() + 214, Theme.MUTED);

        int rx = px() + 144;
        if (chosen == null) {
            label(ctx, "Обери предмет зліва", rx, py() + 36, Theme.MUTED);
        } else {
            label(ctx, "§l" + new ItemStack(chosen).getName().getString(), rx, py() + 32, Theme.accent());
            button(ctx, "−", rx, py() + 46, 22, mx, my, () -> c.planCount = Math.max(1, c.planCount - 1));
            label(ctx, "× " + c.planCount, rx + 28, py() + 51, Theme.TEXT);
            button(ctx, "+", rx + 66, py() + 46, 22, mx, my, () -> c.planCount = Math.min(2304, c.planCount + 1));
            button(ctx, "+16", rx + 92, py() + 46, 28, mx, my, () -> c.planCount = Math.min(2304, c.planCount + 16));
            button(ctx, "+64", rx + 124, py() + 46, 28, mx, my, () -> c.planCount = Math.min(2304, c.planCount + 64));
            int y = py() + 72;
            for (Planner.Row r : Planner.compute(client, chosen, c.planCount)) {
                boolean ok = r.have() >= r.need();
                ctx.drawItem(new ItemStack(r.item()), rx, y);
                label(ctx, Planner.name(r.item()), rx + 20, y + 1, Theme.TEXT);
                label(ctx, r.have() + "/" + r.need() + (ok ? "" : "  бракує " + (r.need() - r.have())), rx + 20, y + 10,
                        ok ? 0xFF4ADE80 : 0xFFFF8A8A);
                y += 22;
            }
        }
        button(ctx, c.planPin ? "Закріплено на екрані ✓" : "Закріпити на екрані", rx, py() + 196, 146, mx, my,
                () -> c.planPin = !c.planPin);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, scroll - (int) Math.signum(vertical));
        return true;
    }
}
