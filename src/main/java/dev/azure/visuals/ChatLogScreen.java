package dev.azure.visuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class ChatLogScreen extends Screen {
    private TextFieldWidget search;
    private int scroll;

    public ChatLogScreen() {
        super(Lang.lit("Журнал чату"));
    }

    @Override
    protected void init() {
        search = new TextFieldWidget(textRenderer, width / 2 - 150, 14, 300, 18, Lang.lit("Пошук"));
        search.setPlaceholder(Lang.lit("§8Пошук по чату"));
        search.setChangedListener(s -> scroll = 0);
        addDrawableChild(search);
        setInitialFocus(search);
    }

    private List<String> matches() {
        String q = search == null ? "" : search.getText().trim().toLowerCase();
        List<String> list = new ArrayList<>();
        for (String line : ChatLog.LINES) {
            if (q.isEmpty() || line.toLowerCase().contains(q)) list.add(line);
        }
        return list;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        List<String> list = matches();
        int rows = Math.max(1, (height - 60) / 11);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, list.size() - rows)));
        int end = list.size() - scroll;
        int start = Math.max(0, end - rows);
        Theme.round(ctx, width / 2 - 160, 40, 320, height - 52, 5, Theme.BG);
        int y = 46;
        for (int i = start; i < end; i++) {
            ctx.drawText(textRenderer, textRenderer.trimToWidth(list.get(i), 304), width / 2 - 154, y, Theme.TEXT, false);
            y += 11;
        }
        if (list.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, "Нічого не знайдено", width / 2, 60, Theme.MUTED);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, scroll + (int) Math.signum(vertical) * 3);
        return true;
    }
}
