package dev.azure.visuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The minimap drawn large. The wheel changes the zoom, a click on a waypoint pins it. */
public class FullMapScreen extends Screen {
    private static final int[] STEPS = {40, 64, 88, 112};

    public FullMapScreen() {
        super(Lang.lit("Карта"));
    }

    private int size() {
        return Math.max(120, Math.min(height - 40, width - 40));
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, 0xA0000000);
        int size = size();
        int x = (width - size) / 2;
        int y = (height - size) / 2;
        if (client == null || client.player == null) return;
        Minimap.render(ctx, client, x, y, size);
        ctx.drawCenteredTextWithShadow(textRenderer, "Колесо: масштаб (" + Minimap.blocks() + " бл.)   ЛКМ по мітці: йти   Esc: закрити",
                width / 2, y + size + 6, Theme.MUTED);
        super.render(ctx, mx, my, delta);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int index = 0;
        for (int i = 0; i < STEPS.length; i++) if (STEPS[i] == Minimap.blocks()) index = i;
        index = Math.max(0, Math.min(STEPS.length - 1, index - (int) Math.signum(vertical)));
        AzureVisuals.config.mapBlocks = STEPS[index];
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0 && client != null && client.player != null) {
            int size = size();
            float cx = width / 2f;
            float cy = height / 2f;
            boolean rotate = AzureVisuals.config.mapRotate && AzureVisuals.config.mapShape == 0;
            double angle = rotate ? Math.toRadians(180f - client.player.getYaw()) : 0.0;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            float perBlock = size / (float) Minimap.blocks();
            Config.Waypoint best = null;
            double bestDistance = 8;
            for (Config.Waypoint w : Waypoints.here(client)) {
                double dx = (w.x + 0.5 - client.player.getX()) * perBlock;
                double dz = (w.z + 0.5 - client.player.getZ()) * perBlock;
                double sx = cx + dx * cos - dz * sin;
                double sy = cy + dx * sin + dz * cos;
                double d = Math.hypot(click.x() - sx, click.y() - sy);
                if (d < bestDistance) {
                    bestDistance = d;
                    best = w;
                }
            }
            if (best != null) {
                if (best.pinned) best.pinned = false;
                else Waypoints.pin(best);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE || input.key() == GLFW.GLFW_KEY_M) {
            AzureVisuals.config.save();
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
