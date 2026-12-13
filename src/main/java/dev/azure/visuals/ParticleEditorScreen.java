package dev.azure.visuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.Arrays;

/** Pixel editor for the custom hit particle (8x8, 16x16 or 32x32). */
public class ParticleEditorScreen extends Screen {
    private static final int[] SIZES = {8, 16, 32};
    private static final int[] PALETTE = {0xFFFF4D6D, 0xFFFB923C, 0xFFFFD84A, 0xFF4ADE80,
            0xFF38BDF8, 0xFFA78BFA, 0xFFFFFFFF, 0xFF111111,
            0xFF7F1D1D, 0xFF9A3412, 0xFF14532D, 0xFF0E7490,
            0xFF1E3A8A, 0xFF6D28D9, 0xFFF472B6, 0xFF9CA3AF};
    private static final int SWATCH = 16;
    private int color = PALETTE[0];

    public ParticleEditorScreen() {
        super(Lang.lit("Particle editor"));
    }

    private int size() {
        HitParticles.pixels();
        return AzureVisuals.config.drawSize;
    }

    private int cell() {
        return Math.max(2, Math.min(18, (height - 130) / size()));
    }

    private int left() {
        return width / 2 - cell() * size() / 2;
    }

    private int top() {
        return 42;
    }

    private int paletteY() {
        return top() + cell() * size() + 6;
    }

    private int buttonsY() {
        return paletteY() + SWATCH * 2 + 6;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int[] pixels = HitParticles.pixels();
        int n = size();
        int cell = cell();
        for (int i = 0; i < SIZES.length; i++) {
            int x = width / 2 - 93 + i * 64;
            boolean on = SIZES[i] == n;
            Theme.round(ctx, x, 8, 58, 16, 4, on ? Theme.accent() : Theme.CARD);
            ctx.drawCenteredTextWithShadow(textRenderer, SIZES[i] + "×" + SIZES[i], x + 29, 12, on ? 0xFF000000 : Theme.TEXT);
        }
        ctx.drawCenteredTextWithShadow(textRenderer, "ЛКМ: малювати   ПКМ: стерти", width / 2, 28, Theme.MUTED);
        int left = left();
        ctx.fill(left - 1, top() - 1, left + cell * n + 1, top() + cell * n + 1, 0xFF3A4557);
        for (int i = 0; i < pixels.length; i++) {
            int x = left + (i % n) * cell;
            int y = top() + (i / n) * cell;
            int gap = cell > 4 ? 1 : 0;
            ctx.fill(x, y, x + cell - gap, y + cell - gap, pixels[i] == 0 ? ((i % n + i / n) % 2 == 0 ? 0xFF1E2633 : 0xFF273244) : pixels[i]);
        }
        int py = paletteY();
        int px = width / 2 - SWATCH * 4;
        for (int i = 0; i < PALETTE.length; i++) {
            int x = px + (i % 8) * SWATCH;
            int y = py + (i / 8) * SWATCH;
            if (PALETTE[i] == color) ctx.fill(x - 1, y - 1, x + SWATCH, y + SWATCH, 0xFFFFFFFF);
            ctx.fill(x, y, x + SWATCH - 1, y + SWATCH - 1, PALETTE[i]);
        }
        int by = buttonsY();
        ctx.drawCenteredTextWithShadow(textRenderer, "[ Очистити ]", width / 2 - 45, by + 4, Theme.TEXT);
        ctx.drawCenteredTextWithShadow(textRenderer, "[ Готово ]", width / 2 + 45, by + 4, Theme.accent());
        super.render(ctx, mouseX, mouseY, delta);
    }

    private boolean paint(Click click) {
        int n = size();
        int col = (int) Math.floor((click.x() - left()) / cell());
        int row = (int) Math.floor((click.y() - top()) / cell());
        if (col < 0 || col >= n || row < 0 || row >= n) return false;
        HitParticles.pixels()[row * n + col] = click.button() == 1 ? 0 : color;
        HitParticles.markDirty();
        return true;
    }

    private void resize(int newSize) {
        int[] old = HitParticles.pixels();
        int oldSize = AzureVisuals.config.drawSize;
        if (oldSize == newSize) return;
        int[] next = new int[newSize * newSize];
        for (int y = 0; y < newSize; y++) {
            for (int x = 0; x < newSize; x++) next[y * newSize + x] = old[(y * oldSize / newSize) * oldSize + x * oldSize / newSize];
        }
        AzureVisuals.config.drawSize = newSize;
        AzureVisuals.config.drawing = next;
        HitParticles.markDirty();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        if (my >= 8 && my < 24) {
            for (int i = 0; i < SIZES.length; i++) {
                int x = width / 2 - 93 + i * 64;
                if (mx >= x && mx < x + 58) {
                    resize(SIZES[i]);
                    return true;
                }
            }
        }
        if (paint(click)) return true;
        int py = paletteY();
        int px = width / 2 - SWATCH * 4;
        if (my >= py && my < py + SWATCH * 2 && mx >= px && mx < px + SWATCH * 8) {
            int i = (int) ((my - py) / SWATCH) * 8 + (int) ((mx - px) / SWATCH);
            if (i >= 0 && i < PALETTE.length) color = PALETTE[i];
            return true;
        }
        int by = buttonsY();
        if (my >= by && my < by + 16) {
            if (mx < width / 2.0) {
                Arrays.fill(HitParticles.pixels(), 0);
                HitParticles.markDirty();
            } else close();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        return paint(click) || super.mouseDragged(click, dx, dy);
    }

    @Override
    public void close() {
        AzureVisuals.config.particleType = HitParticles.CUSTOM;
        AzureVisuals.config.save();
        client.setScreen(new MenuScreen());
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
