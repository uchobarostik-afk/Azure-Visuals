package dev.azure.visuals;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Six lines of notes that can be shown on the screen. */
class NotesScreen extends PanelScreen {
    private final List<TextFieldWidget> lines = new ArrayList<>();

    NotesScreen(Screen parent) {
        super("Нотатки на екрані", parent);
    }

    @Override
    protected void init() {
        lines.clear();
        String[] saved = AzureVisuals.config.noteLines;
        for (int i = 0; i < 6; i++) {
            TextFieldWidget f = new TextFieldWidget(textRenderer, px() + 12, py() + 34 + i * 22, PW - 24, 18, Lang.lit("Рядок"));
            f.setMaxLength(60);
            f.setPlaceholder(Lang.lit("§8Рядок " + (i + 1)));
            if (saved != null && i < saved.length && saved[i] != null) f.setText(saved[i]);
            int index = i;
            f.setChangedListener(s -> {
                String[] now = AzureVisuals.config.noteLines;
                if (now == null || now.length < 6) now = new String[6];
                now[index] = s;
                AzureVisuals.config.noteLines = now;
            });
            lines.add(f);
            addDrawableChild(f);
        }
    }

    @Override
    void draw(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        button(ctx, c.notesOn ? "Показ на екрані: УВІМК." : "Показ на екрані: ВИМК.", px() + 12, py() + 172, 150, mx, my,
                () -> c.notesOn = !c.notesOn);
        label(ctx, "Нотатки зберігаються самі.", px() + 12, py() + 198, Theme.MUTED);
        label(ctx, "Перемістити на екрані: меню → HUD → Перемістити.", px() + 12, py() + 210, Theme.MUTED);
    }
}
