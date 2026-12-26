package dev.azure.visuals;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;

/** Colours for the block outline and the hitboxes. */
public final class Visuals3d {
    private Visuals3d() {
    }

    /** ARGB colour of the outline of the targeted block. */
    public static int outlineColor() {
        Config c = AzureVisuals.config;
        if (c.outlineRainbow) {
            float hue = (System.currentTimeMillis() % 4000L) / 4000f;
            return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.85f, 1f) & 0xFFFFFF);
        }
        return 0xFF000000 | HitParticles.paletteRgb(c.outlineColor);
    }

    public static int hitboxColor(Entity e) {
        if (e instanceof PlayerEntity) return 0xFF55CCFF;
        if (e instanceof Monster) return 0xFFFF4444;
        if (e instanceof LivingEntity) return 0xFF55FF55;
        if (e instanceof ItemEntity) return 0xFFFFDD33;
        return 0xFFFFFFFF;
    }
}
