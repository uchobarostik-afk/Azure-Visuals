package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.DustParticleEffect;

public final class Effects {
    private static boolean wasOnGround = true;
    private static boolean wasDead;
    private static int age;

    private static DustParticleEffect dust(int rgb, float size) {
        return new DustParticleEffect(rgb, size);
    }

    static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null) {
            Fx.clear();
            return;
        }
        if (mc.isPaused()) return;
        Config c = AzureVisuals.config;
        age++;

        boolean dead = p.getHealth() <= 0;
        if (c.deathPoint && dead && !wasDead) {
            c.waypoints.removeIf(w -> "Смерть".equals(w.name) && Waypoints.world(mc).equals(w.world));
            Waypoints.add(mc, "Смерть", p.getBlockX(), p.getBlockY(), p.getBlockZ());
        }
        wasDead = dead;

        boolean onGround = p.isOnGround();
        if (!c.economy && c.jumpCircle && wasOnGround && !onGround && p.getVelocity().y > 0) {
            Fx.jump(p.getX(), p.lastY, p.getZ());
        }
        wasOnGround = onGround;

        double dx = p.getX() - p.lastX;
        double dz = p.getZ() - p.lastZ;
        if (!c.economy && c.trail && dx * dx + dz * dz > 0.001) Fx.trailPoint(p.getX(), p.getY(), p.getZ());
        if (c.waypointBeam && age % 10 == 0) {
            for (Config.Waypoint w : Waypoints.here(mc)) {
                double wx = w.x + 0.5 - p.getX();
                double wz = w.z + 0.5 - p.getZ();
                if (!w.pinned || wx * wx + wz * wz > 64 * 64) continue;
                for (double h = 0; h < 8; h += 0.8) {
                    mc.world.addParticleClient(dust(Theme.rgb(), 1.0f), w.x + 0.5, w.y + h, w.z + 0.5, 0, 0, 0);
                }
            }
        }
    }
}
