package dev.azure.visuals;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Identifier;

import java.util.List;

/** Window to choose the wolf pet skin: list on the left, preview on the right. */
final class PetScreen extends PanelScreen {
    private List<String> keys = PetSkins.keys();
    private int scroll;

    PetScreen(Screen parent) {
        super("Скіни улюбленця", parent);
    }

    @Override
    void draw(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        int x = px() + 10, y = py() + 30;
        int rows = 7;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, keys.size() - rows)));
        for (int i = 0; i < rows && i + scroll < keys.size(); i++) {
            String key = keys.get(i + scroll);
            boolean sel = key.equals(c.petSkin);
            boolean hover = mx >= x && mx < x + 150 && my >= y + i * 20 && my < y + i * 20 + 18;
            Theme.round(ctx, x, y + i * 20, 150, 18, 5, sel ? Theme.fade(Theme.accent(), 0.45f) : Theme.CARD);
            if (hover) Theme.round(ctx, x, y + i * 20, 150, 18, 5, Theme.fade(Theme.accent(), 0.2f));
            String name = Lang.t(PetSkins.name(key));
            if (textRenderer.getWidth(name) > 140) name = textRenderer.trimToWidth(name, 134) + "…";
            ctx.drawText(textRenderer, name, x + 6, y + i * 20 + 5, Theme.TEXT, false);
            area(x, y + i * 20, 150, 18, () -> {
                c.petSkin = key;
                c.save();
            });
        }
        if (keys.size() > rows) {
            button(ctx, "▲", x + 154, y, 18, mx, my, () -> scroll = Math.max(0, scroll - 1));
            button(ctx, "▼", x + 154, y + 20, 18, mx, my, () -> scroll = Math.min(keys.size() - rows, scroll + 1));
        }
        int bx = px() + 190, by = py() + 60;
        Theme.round(ctx, bx - 4, by - 4, 108, 62, 6, Theme.CARD);
        Identifier id = PetSkins.get(c.petSkin);
        if (id == null) id = PetSkins.VANILLA;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, bx, by, 0f, 0f, 100, 54, 64, 32, 64, 32);
        label(ctx, PetSkins.name(c.petSkin), bx - 4, by + 62, Theme.MUTED);
        int fy = py() + 30 + rows * 20 + 4;
        button(ctx, "Відкрити папку", px() + 10, fy, 130, mx, my, this::openFolder);
        button(ctx, "Оновити список", px() + 146, fy, 130, mx, my, () -> {
            PetSkins.reload();
            keys = PetSkins.keys();
        });
        label(ctx, "Імпорт: поклади PNG 64x32 у папку", px() + 10, fy + 24, Theme.MUTED);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll -= (int) Math.signum(v);
        return true;
    }

    private void openFolder() {
        try {
            java.nio.file.Files.createDirectories(PetSkins.dir());
            String os = System.getProperty("os.name", "").toLowerCase();
            String path = PetSkins.dir().toAbsolutePath().toString();
            String[] cmd = os.contains("win") ? new String[]{"explorer", path}
                    : os.contains("mac") ? new String[]{"open", path} : new String[]{"xdg-open", path};
            new ProcessBuilder(cmd).start();
        } catch (Exception e) {
            Extras.notify("Папка: " + PetSkins.dir());
        }
    }
}
