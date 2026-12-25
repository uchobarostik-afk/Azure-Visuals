package dev.azure.visuals;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.util.Identifier;

import java.nio.file.Path;
import java.util.List;

/** Window to choose the wolf pet skin or an own pet model: list on the left, preview on the right. */
final class PetScreen extends PanelScreen {
    private List<String> keys = PetSkins.keys();
    private List<String> models = CustomPets.keys();
    private boolean modelView = AzureVisuals.config.petType == 4;
    private int scroll;
    private boolean accView;

    PetScreen(Screen parent) {
        super("Скіни улюбленця", parent);
    }

    @Override
    void draw(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        button(ctx, modelView ? "Скіни вовка" : "Власні моделі", px() + PW - 150, py() + 4, 120, mx, my, () -> {
            modelView = !modelView;
            scroll = 0;
        });
        button(ctx, accView ? "Улюбленці" : "Аксесуари", px() + 100, py() + 4, 90, mx, my, () -> {
            accView = !accView;
            modelView = accView || modelView;
            models = accView ? CustomPets.accKeys() : CustomPets.keys();
            scroll = 0;
        });
        if (accView) {
            drawAcc(ctx, mx, my);
            return;
        }
        if (modelView) {
            drawModels(ctx, mx, my);
            return;
        }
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

    private void drawAcc(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        int x = px() + 10, y = py() + 30;
        int rows = 5;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, models.size() - rows)));
        String current = c.accModel == null || c.accModel.isEmpty() ? "acc:0" : c.accModel;
        for (int i = 0; i < rows && i + scroll < models.size(); i++) {
            String key = models.get(i + scroll);
            boolean sel = key.equals(current);
            boolean hover = mx >= x && mx < x + 150 && my >= y + i * 20 && my < y + i * 20 + 18;
            Theme.round(ctx, x, y + i * 20, 150, 18, 5, sel ? Theme.fade(Theme.accent(), 0.45f) : Theme.CARD);
            if (hover) Theme.round(ctx, x, y + i * 20, 150, 18, 5, Theme.fade(Theme.accent(), 0.2f));
            String name = Lang.t(CustomPets.name(key));
            if (textRenderer.getWidth(name) > 140) name = textRenderer.trimToWidth(name, 134) + "…";
            ctx.drawText(textRenderer, name, x + 6, y + i * 20 + 5, Theme.TEXT, false);
            area(x, y + i * 20, 150, 18, () -> chooseAcc(key));
        }
        if (models.size() > rows) {
            button(ctx, "▲", x + 154, y, 18, mx, my, () -> scroll = Math.max(0, scroll - 1));
            button(ctx, "▼", x + 154, y + 20, 18, mx, my, () -> scroll = Math.min(models.size() - rows, scroll + 1));
        }
        int bx = px() + 200, by = py() + 40;
        Theme.round(ctx, bx - 4, by - 4, 76, 76, 6, Theme.CARD);
        CustomPets.Model model = CustomPets.accCurrent();
        if (model != null) {
            Identifier id = CustomPets.texture(model);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, bx, by, 0f, 0f, 68, 68, model.tw, model.th, model.tw, model.th);
        }
        int by2 = py() + 130;
        button(ctx, (c.accOn ? "● " : "") + "Аксесуар на мені", px() + 10, by2, 130, mx, my, () -> c.accOn = !c.accOn);
        button(ctx, "Місце: " + Lang.t(CustomPets.ACC_SLOTS[Math.floorMod(c.accSlot, CustomPets.ACC_SLOTS.length)]),
                px() + 146, by2, 130, mx, my, () -> c.accSlot = (c.accSlot + 1) % CustomPets.ACC_SLOTS.length);
        button(ctx, "Імпорт файлу…", px() + 10, by2 + 22, 130, mx, my, this::pick);
        button(ctx, "−", px() + 146, by2 + 22, 18, mx, my, () -> c.accScale = Math.max(30, c.accScale - 10));
        label(ctx, c.accScale + "%", px() + 170, by2 + 27, Theme.TEXT);
        button(ctx, "+", px() + 206, by2 + 22, 18, mx, my, () -> c.accScale = Math.min(300, c.accScale + 10));
        button(ctx, "Відкрити папку", px() + 10, by2 + 44, 130, mx, my, this::openFolder);
        button(ctx, "Оновити список", px() + 146, by2 + 44, 130, mx, my, () -> {
            CustomPets.reload();
            models = CustomPets.accKeys();
        });
        label(ctx, "Видно лише тобі, у вигляді від третьої особи (F5)", px() + 10, by2 + 68, Theme.MUTED);
    }

    private void chooseAcc(String key) {
        Config c = AzureVisuals.config;
        c.accModel = key;
        c.accSlot = CustomPets.accSuggestedSlot(key);
        c.accOn = true;
        c.save();
    }

    private void drawModels(DrawContext ctx, int mx, int my) {
        Config c = AzureVisuals.config;
        int x = px() + 10, y = py() + 30;
        int rows = 5;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, models.size() - rows)));
        for (int i = 0; i < rows && i + scroll < models.size(); i++) {
            String key = models.get(i + scroll);
            boolean sel = key.equals(c.petModel);
            boolean hover = mx >= x && mx < x + 150 && my >= y + i * 20 && my < y + i * 20 + 18;
            Theme.round(ctx, x, y + i * 20, 150, 18, 5, sel ? Theme.fade(Theme.accent(), 0.45f) : Theme.CARD);
            if (hover) Theme.round(ctx, x, y + i * 20, 150, 18, 5, Theme.fade(Theme.accent(), 0.2f));
            String name = Lang.t(CustomPets.name(key));
            if (textRenderer.getWidth(name) > 140) name = textRenderer.trimToWidth(name, 134) + "…";
            ctx.drawText(textRenderer, name, x + 6, y + i * 20 + 5, Theme.TEXT, false);
            area(x, y + i * 20, 150, 18, () -> choose(key));
        }
        if (models.size() > rows) {
            button(ctx, "▲", x + 154, y, 18, mx, my, () -> scroll = Math.max(0, scroll - 1));
            button(ctx, "▼", x + 154, y + 20, 18, mx, my, () -> scroll = Math.min(models.size() - rows, scroll + 1));
        }
        int bx = px() + 200, by = py() + 40;
        Theme.round(ctx, bx - 4, by - 4, 76, 76, 6, Theme.CARD);
        String error = CustomPets.error(c.petModel);
        CustomPets.Model model = error == null ? CustomPets.get(c.petModel) : null;
        if (model != null) {
            Identifier id = CustomPets.texture(model);
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, bx, by, 0f, 0f, 68, 68, model.tw, model.th, model.tw, model.th);
            label(ctx, model.cubes + " ▪", bx - 4, by + 76, Theme.MUTED);
        } else if (error != null) {
            label(ctx, "Не вдалося прочитати", bx - 4, by + 28, 0xFFE06060);
        }
        int by2 = py() + 130;
        button(ctx, "Імпорт файлу…", px() + 10, by2, 130, mx, my, this::pick);
        button(ctx, "Відкрити папку", px() + 146, by2, 130, mx, my, this::openFolder);
        button(ctx, "Поведінка: " + Lang.t(CustomPets.MODES[Math.floorMod(c.petMode, CustomPets.MODES.length)]), px() + 10,
                by2 + 22, 130, mx, my, () -> c.petMode = (c.petMode + 1) % CustomPets.MODES.length);
        button(ctx, "−", px() + 146, by2 + 22, 18, mx, my, () -> c.petScale = Math.max(25, c.petScale - 25));
        label(ctx, c.petScale + "%", px() + 170, by2 + 27, Theme.TEXT);
        button(ctx, "+", px() + 206, by2 + 22, 18, mx, my, () -> c.petScale = Math.min(300, c.petScale + 25));
        button(ctx, "Оновити список", px() + 10, by2 + 44, 130, mx, my, () -> {
            CustomPets.reload();
            models = CustomPets.keys();
        });
        label(ctx, "Перетягни .json, .bbmodel або .png у вікно", px() + 10, by2 + 68, Theme.MUTED);
        if (!c.petOn || c.petType != 4) label(ctx, "Вибір вмикає «Власна модель»; увімкни «Улюбленець»", px() + 10, by2 + 80, Theme.MUTED);
    }

    private void choose(String key) {
        Config c = AzureVisuals.config;
        c.petModel = key;
        c.petType = 4;
        c.petMode = CustomPets.suggestedMode(key);
        c.save();
    }

    private void pick() {
        CustomPets.pickFiles(this::imported);
    }

    private void imported(List<Path> paths) {
        if (paths == null || paths.isEmpty()) return;
        String key = CustomPets.importFiles(paths);
        models = accView ? CustomPets.accKeys() : CustomPets.keys();
        modelView = true;
        if (key != null) {
            if (accView) chooseAcc(key);
            else choose(key);
            Extras.notify(CustomPets.error(key) == null ? "Модель імпортовано" : "Модель імпортовано, але не прочиталась");
        } else {
            Extras.notify("Текстуру збережено");
        }
    }

    /** Files dropped on the window are imported like the ones picked with the button. */
    public void onFilesDropped(List<Path> paths) {
        imported(paths);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        scroll -= (int) Math.signum(v);
        if (scroll < 0) scroll = 0;
        return true;
    }

    private void openFolder() {
        try {
            java.nio.file.Path folder = modelView || accView ? CustomPets.dir() : PetSkins.dir();
            java.nio.file.Files.createDirectories(folder);
            String os = System.getProperty("os.name", "").toLowerCase();
            String path = folder.toAbsolutePath().toString();
            String[] cmd = os.contains("win") ? new String[]{"explorer", path}
                    : os.contains("mac") ? new String[]{"open", path} : new String[]{"xdg-open", path};
            new ProcessBuilder(cmd).start();
        } catch (Exception e) {
            Extras.notify("Папка: " + (modelView ? CustomPets.dir() : PetSkins.dir()));
        }
    }
}
