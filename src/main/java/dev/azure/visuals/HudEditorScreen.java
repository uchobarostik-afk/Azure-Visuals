package dev.azure.visuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Drag HUD elements with the mouse. They snap to a grid, to the screen edges and to each other; the corner handle
 * (or the mouse wheel) changes the size of the selected element.
 */
public class HudEditorScreen extends Screen {
    private static final int[] GRIDS = {0, 4, 8, 16};
    private static final int SNAP = 4, HANDLE = 9, BUTTON_W = 112, BUTTON_GAP = 4;

    private String selected, dragging, resizing;
    private int offsetX, offsetY, startW;
    private float startScale;
    private int guideX = -1, guideY = -1;

    public HudEditorScreen() {
        super(Lang.lit("HUD editor"));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    private String[] buttonLabels() {
        Config c = AzureVisuals.config;
        int grid = Math.max(0, c.hudGrid);
        return new String[]{"Сітка: " + (grid == 0 ? "вимк" : grid + " px"), "Прилипання: " + (c.hudSnap ? "так" : "ні"),
                "Скинути все"};
    }

    private int buttonX(int index) {
        int total = 3 * BUTTON_W + 2 * BUTTON_GAP;
        return width / 2 - total / 2 + index * (BUTTON_W + BUTTON_GAP);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Config c = AzureVisuals.config;
        int accent = Theme.accent();
        if (c.hudGrid > 0) {
            int g = c.hudGrid;
            int line = Theme.fade(0xFFFFFFFF, c.hudSnap ? 0.10f : 0.04f);
            for (int x = 0; x < width; x += g) ctx.fill(x, 0, x + 1, height, line);
            for (int y = 0; y < height; y += g) ctx.fill(0, y, width, y + 1, line);
        }
        for (Map.Entry<String, int[]> e : Hud.BOUNDS.entrySet()) {
            int[] b = e.getValue();
            int color = e.getKey().equals(selected) ? 0xFFFFFFFF : accent;
            int x2 = b[0] + b[2];
            int y2 = b[1] + b[3];
            ctx.fill(b[0] - 1, b[1] - 1, x2 + 1, b[1], color);
            ctx.fill(b[0] - 1, y2, x2 + 1, y2 + 1, color);
            ctx.fill(b[0] - 1, b[1], b[0], y2, color);
            ctx.fill(x2, b[1], x2 + 1, y2, color);
        }
        int[] sel = selected == null ? null : Hud.BOUNDS.get(selected);
        if (sel != null) {
            int hx = sel[0] + sel[2] - HANDLE / 2;
            int hy = sel[1] + sel[3] - HANDLE / 2;
            ctx.fill(hx, hy, hx + HANDLE, hy + HANDLE, 0xFFFFFFFF);
            ctx.fill(hx + 1, hy + 1, hx + HANDLE - 1, hy + HANDLE - 1, accent);
            String info = selected + "  ×" + String.format("%.2f", c.scaleOf(selected));
            ctx.drawText(textRenderer, Lang.t(info), sel[0], Math.max(2, sel[1] - 11), Theme.TEXT, true);
        }
        if (guideX >= 0) ctx.fill(guideX, 0, guideX + 1, height, accent);
        if (guideY >= 0) ctx.fill(0, guideY, width, guideY + 1, accent);

        String[] labels = buttonLabels();
        for (int i = 0; i < labels.length; i++) {
            int x = buttonX(i);
            boolean hover = mouseX >= x && mouseX < x + BUTTON_W && mouseY >= 6 && mouseY < 24;
            Theme.round(ctx, x, 6, BUTTON_W, 18, 5, Theme.CARD);
            if (hover) Theme.round(ctx, x, 6, BUTTON_W, 18, 5, Theme.fade(accent, 0.3f));
            ctx.drawText(textRenderer, Lang.t(labels[i]), x + (BUTTON_W - textRenderer.getWidth(Lang.t(labels[i]))) / 2, 11, Theme.TEXT, false);
        }
        ctx.drawCenteredTextWithShadow(textRenderer, "Тягни елемент мишкою. Куточок або колесо — розмір.", width / 2, 30, Theme.TEXT);
        ctx.drawCenteredTextWithShadow(textRenderer, "ПКМ по елементу — скинути його, по порожньому — скинути все. Esc — зберегти.",
                width / 2, 41, Theme.MUTED);
        super.render(ctx, mouseX, mouseY, delta);
    }

    /** Topmost element under the pointer, or null. */
    private String elementAt(double mx, double my) {
        List<Map.Entry<String, int[]>> all = new ArrayList<>(Hud.BOUNDS.entrySet());
        for (int i = all.size() - 1; i >= 0; i--) {
            int[] b = all.get(i).getValue();
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) return all.get(i).getKey();
        }
        return null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        Config c = AzureVisuals.config;
        double mx = click.x();
        double my = click.y();
        if (click.button() == 0 && my >= 6 && my < 24) {
            for (int i = 0; i < 3; i++) {
                if (mx < buttonX(i) || mx >= buttonX(i) + BUTTON_W) continue;
                if (i == 0) {
                    int at = 0;
                    for (int k = 0; k < GRIDS.length; k++) if (GRIDS[k] == c.hudGrid) at = k;
                    c.hudGrid = GRIDS[(at + 1) % GRIDS.length];
                } else if (i == 1) {
                    c.hudSnap = !c.hudSnap;
                } else {
                    c.positions.clear();
                    c.hudScale.clear();
                    selected = null;
                }
                return true;
            }
        }
        if (click.button() == 1) {
            String hit = elementAt(mx, my);
            if (hit == null) {
                c.positions.clear();
                c.hudScale.clear();
                selected = null;
            } else {
                c.positions.remove(hit);
                c.hudScale.remove(hit);
            }
            return true;
        }
        int[] sel = selected == null ? null : Hud.BOUNDS.get(selected);
        if (sel != null && Math.abs(mx - (sel[0] + sel[2])) <= HANDLE && Math.abs(my - (sel[1] + sel[3])) <= HANDLE) {
            resizing = selected;
            startScale = c.scaleOf(selected);
            startW = Math.max(1, sel[2]);
            return true;
        }
        String hit = elementAt(mx, my);
        if (hit != null) {
            int[] b = Hud.BOUNDS.get(hit);
            selected = hit;
            dragging = hit;
            offsetX = (int) mx - b[0];
            offsetY = (int) my - b[1];
            return true;
        }
        selected = null;
        return super.mouseClicked(click, doubled);
    }

    /** Pulls a position to the closest target (edge or center of another element) within a few pixels. */
    private int snapAxis(int pos, int size, List<Integer> targets, boolean horizontal) {
        int[] mine = {pos, pos + size / 2, pos + size};
        int best = SNAP + 1;
        int result = pos;
        int guide = -1;
        for (int target : targets) {
            for (int m : mine) {
                int d = Math.abs(target - m);
                if (d < best) {
                    best = d;
                    result = pos + (target - m);
                    guide = target;
                }
            }
        }
        if (best > SNAP) return pos;
        if (horizontal) guideX = guide;
        else guideY = guide;
        return result;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        Config c = AzureVisuals.config;
        if (resizing != null) {
            int[] b = Hud.BOUNDS.get(resizing);
            if (b == null) return true;
            double newW = Math.max(8, click.x() - b[0]);
            if (c.hudSnap && c.hudGrid > 0) {
                double right = Math.round((b[0] + newW) / c.hudGrid) * (double) c.hudGrid;
                newW = Math.max(c.hudGrid, right - b[0]);
            }
            float scale = startScale * (float) (newW / startW);
            scale = Math.round(scale * 20f) / 20f;
            scale = Math.max(0.5f, Math.min(3f, scale));
            if (Math.abs(scale - 1f) < 0.04f) scale = 1f;
            if (scale == 1f) c.hudScale.remove(resizing);
            else c.hudScale.put(resizing, scale);
            return true;
        }
        if (dragging == null) return super.mouseDragged(click, dx, dy);
        int[] b = Hud.BOUNDS.get(dragging);
        if (b == null) return true;
        int w = b[2];
        int h = b[3];
        int nx = (int) click.x() - offsetX;
        int ny = (int) click.y() - offsetY;
        guideX = -1;
        guideY = -1;
        if (c.hudSnap) {
            int g = c.hudGrid;
            if (g > 0) {
                nx = Math.round(nx / (float) g) * g;
                ny = Math.round(ny / (float) g) * g;
            }
            List<Integer> xs = new ArrayList<>(List.of(0, width / 2, width));
            List<Integer> ys = new ArrayList<>(List.of(0, height / 2, height));
            for (Map.Entry<String, int[]> e : Hud.BOUNDS.entrySet()) {
                if (e.getKey().equals(dragging)) continue;
                int[] o = e.getValue();
                xs.add(o[0]);
                xs.add(o[0] + o[2] / 2);
                xs.add(o[0] + o[2]);
                ys.add(o[1]);
                ys.add(o[1] + o[3] / 2);
                ys.add(o[1] + o[3]);
            }
            nx = snapAxis(nx, w, xs, true);
            ny = snapAxis(ny, h, ys, false);
        }
        nx = Math.max(0, Math.min(nx, width - w));
        ny = Math.max(0, Math.min(ny, height - h));
        c.positions.put(dragging, new int[]{nx, ny});
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        resizing = null;
        guideX = -1;
        guideY = -1;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        String hit = elementAt(mouseX, mouseY);
        if (hit == null) return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        Config c = AzureVisuals.config;
        float scale = Math.round((c.scaleOf(hit) + (vertical > 0 ? 0.05f : -0.05f)) * 20f) / 20f;
        scale = Math.max(0.5f, Math.min(3f, scale));
        if (Math.abs(scale - 1f) < 0.01f) c.hudScale.remove(hit);
        else c.hudScale.put(hit, scale);
        selected = hit;
        return true;
    }

    @Override
    public void close() {
        AzureVisuals.config.save();
        super.close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
