package dev.azure.visuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class AccountScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget field;
    private String message = "";

    public AccountScreen(Screen parent) {
        super(Lang.lit("Акаунт"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = height / 2 - 70;
        field = new TextFieldWidget(textRenderer, cx - 100, y + 30, 200, 20, Lang.lit("Нік"));
        field.setMaxLength(16);
        field.setPlaceholder(Lang.lit("§8Новий нік (3-16: a-z, 0-9, _)"));
        addDrawableChild(field);
        setInitialFocus(field);
        addDrawableChild(ButtonWidget.builder(Lang.lit("Застосувати"), b -> apply(field.getText()))
                .dimensions(cx - 100, y + 54, 98, 20).build());
        addDrawableChild(ButtonWidget.builder(Lang.lit("Випадковий"), b -> field.setText(Accounts.random()))
                .dimensions(cx + 2, y + 54, 98, 20).build());
        int row = y + 82;
        for (String nick : AzureVisuals.config.nicks) {
            if (row > y + 82 + 4 * 22) break;
            addDrawableChild(ButtonWidget.builder(Lang.lit(nick), b -> apply(nick))
                    .dimensions(cx - 100, row, 176, 20).build());
            addDrawableChild(ButtonWidget.builder(Lang.lit("✕"), b -> {
                AzureVisuals.config.nicks.remove(nick);
                AzureVisuals.config.save();
                clearAndInit();
            }).dimensions(cx + 80, row, 20, 20).build());
            row += 22;
        }
        addDrawableChild(ButtonWidget.builder(Lang.lit("Повернути свій нік"), b -> {
            message = Accounts.restore() ? "Повернуто: " + Accounts.current() : "Нік не змінювали";
        }).dimensions(cx - 100, height / 2 + 100, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Lang.lit("Назад"), b -> close())
                .dimensions(cx - 100, height / 2 + 124, 200, 20).build());
    }

    private void apply(String name) {
        if (Accounts.change(name.trim())) {
            message = "Тепер ти: " + Accounts.current() + " (діє при наступному вході)";
            clearAndInit();
        } else {
            message = "Нік має бути 3-16 символів: a-z, 0-9, _";
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = width / 2;
        int y = height / 2 - 70;
        ctx.drawCenteredTextWithShadow(textRenderer, "Акаунт", cx, y - 8, Theme.accent());
        ctx.drawCenteredTextWithShadow(textRenderer, "Зараз: " + Accounts.current(), cx, y + 8, Theme.TEXT);
        if (!message.isEmpty()) ctx.drawCenteredTextWithShadow(textRenderer, message, cx, height / 2 + 88, Theme.MUTED);
        ctx.drawCenteredTextWithShadow(textRenderer, "Працює в одиночній грі та на серверах без ліцензії",
                cx, height / 2 + 150, Theme.MUTED);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
