package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

/** Floating damage numbers for the mobs and players the user hit. */
final class DamageNumbers {
    private static final class Tracked {
        final LivingEntity entity;
        float last;
        long until;

        Tracked(LivingEntity entity) {
            this.entity = entity;
            this.last = entity.getHealth();
            this.until = System.currentTimeMillis() + 8000;
        }
    }

    private record Number(double x, double y, double z, float amount, long born) {
    }

    private static final List<Tracked> TRACKED = new ArrayList<>();
    private static final List<Number> NUMBERS = new ArrayList<>();

    static void track(LivingEntity entity) {
        for (Tracked t : TRACKED) {
            if (t.entity == entity) {
                t.until = System.currentTimeMillis() + 8000;
                return;
            }
        }
        TRACKED.add(new Tracked(entity));
        if (TRACKED.size() > 6) TRACKED.remove(0);
    }

    static void tick() {
        long now = System.currentTimeMillis();
        TRACKED.removeIf(t -> t.entity.isRemoved() || now > t.until);
        for (Tracked t : TRACKED) {
            float health = t.entity.getHealth();
            if (health < t.last - 0.01f && AzureVisuals.config.damageNumbers) {
                NUMBERS.add(new Number(t.entity.getX(), t.entity.getY() + t.entity.getHeight() + 0.2,
                        t.entity.getZ(), t.last - health, now));
            }
            t.last = health;
        }
        NUMBERS.removeIf(n -> now - n.born() > 1000);
    }

    private static int color(float amount) {
        if (!AzureVisuals.config.damageColor) return 0xFF5555;
        if (amount < 3f) return 0xFFFFFF;
        if (amount < 6f) return 0xFFE14A;
        if (amount < 10f) return 0xFB923C;
        return 0xFF3B3B;
    }

    static void render(DrawContext ctx, MinecraftClient mc) {
        long now = System.currentTimeMillis();
        for (Number n : NUMBERS) {
            double t = (now - n.born()) / 1000.0;
            float[] p = Projection.project(mc, n.x(), n.y() + t * 0.9, n.z(), ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
            if (p == null) continue;
            int alpha = (int) (255 * Math.min(1.0, (1.0 - t) * 2.5));
            if (alpha < 8) continue;
            ctx.drawCenteredTextWithShadow(mc.textRenderer, String.format("-%.1f", n.amount()), (int) p[0], (int) p[1],
                    alpha << 24 | color(n.amount()));
        }
    }
}
