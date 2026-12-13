package dev.azure.visuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Own timers for furnaces, farms and so on. */
class TimerScreen extends PanelScreen {
    private TextFieldWidget name, minutes;

    TimerScreen(Screen parent) {
        super("Таймери", parent);
    }

    @Override
    protected void init() {
        name = new TextFieldWidget(textRenderer, px() + 12, py() + 34, 140, 18, Lang.lit("Назва"));
        name.setMaxLength(20);
        name.setPlaceholder(Lang.lit("§8Назва (піч, ферма)"));
        addDrawableChild(name);
        minutes = new TextFieldWidget(textRenderer, px() + 158, py() + 34, 50, 18, Lang.lit("Хвилини"));
        minutes.setMaxLength(4);
        minutes.setPlaceholder(Lang.lit("§8хв"));
        addDrawableChild(minutes);
    }

    private void start() {
        try {
            double min = Double.parseDouble(minutes.getText().trim().replace(',', '.'));
            if (min <= 0 || min > 600 || More.TIMERS.size() >= 8) return;
            String label = name.getText().trim().isEmpty() ? "Таймер" : name.getText().trim();
            More.TIMERS.add(new More.Timer(label, System.currentTimeMillis() + (long) (min * 60_000)));
            AzureVisuals.config.userTimers = true;
            name.setText("");
            minutes.setText("");
        } catch (NumberFormatException e) {
            Extras.notify("Впиши хвилини числом, напр. 5");
        }
    }

    @Override
    void draw(DrawContext ctx, int mx, int my) {
        button(ctx, "Старт", px() + 214, py() + 34, 74, mx, my, this::start);
        long now = System.currentTimeMillis();
        for (int i = 0; i < More.TIMERS.size(); i++) {
            More.Timer t = More.TIMERS.get(i);
            int y = py() + 62 + i * 20;
            Theme.round(ctx, px() + 12, y, 276, 18, 5, Theme.CARD);
            long left = Math.max(0, (t.end() - now) / 1000);
            label(ctx, t.name() + "  §7" + left / 60 + ":" + String.format("%02d", left % 60), px() + 18, y + 5, Theme.TEXT);
            int index = i;
            button(ctx, "✕", px() + 266, y, 22, mx, my, () -> {
                if (index < More.TIMERS.size()) More.TIMERS.remove(index);
            });
        }
        if (More.TIMERS.isEmpty()) label(ctx, "Активних таймерів немає", px() + 12, py() + 66, Theme.MUTED);
        label(ctx, "Таймери показуються на екрані й гаснуть, коли час вийде.", px() + 12, py() + 210, Theme.MUTED);
    }
}
