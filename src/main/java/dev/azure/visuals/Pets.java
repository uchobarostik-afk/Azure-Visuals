package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.FoxEntity;
import net.minecraft.entity.passive.ParrotEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * A companion that exists only in the player's own game: it is never sent to a server and other players do not see it.
 * It follows the player on the ground or, for the parrot, sits on the right shoulder.
 */
final class Pets {
    static final String[] NAMES = {"Вовк", "Кіт", "Лис", "Папуга на плечі"};
    private static final int ID = 0x7ffffff0;

    private static MobEntity pet;
    private static int petType = -1;
    private static ClientWorld lastWorld;
    private static double vy;

    static boolean isPet(Entity entity) {
        return pet != null && entity == pet;
    }

    private static void remove() {
        if (pet != null) {
            try {
                pet.discard();
            } catch (Throwable ignored) {
            }
        }
        pet = null;
        petType = -1;
        vy = 0;
    }

    private static void fail(MinecraftClient mc) {
        remove();
        AzureVisuals.config.petOn = false;
        Extras.notify("Улюбленця вимкнено: у цій версії гри він не запустився");
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (mc.world == null || mc.player == null) {
            pet = null;
            petType = -1;
            lastWorld = null;
            return;
        }
        if (mc.world != lastWorld) {
            // the old world is gone together with its entities
            pet = null;
            petType = -1;
            lastWorld = mc.world;
        }
        int wanted = Math.floorMod(c.petType, NAMES.length);
        boolean want = c.petOn && !mc.player.isSpectator();
        if (pet != null && (!want || petType != wanted || pet.isRemoved())) remove();
        if (!want) return;
        try {
            if (pet == null) {
                spawn(mc, wanted);
                if (pet == null) return;
            }
            if (wanted == 3) shoulder(mc);
            else follow(mc);
        } catch (Throwable t) {
            fail(mc);
        }
    }

    private static void spawn(MinecraftClient mc, int type) {
        MobEntity e = switch (type) {
            case 1 -> new CatEntity(EntityType.CAT, mc.world);
            case 2 -> new FoxEntity(EntityType.FOX, mc.world);
            case 3 -> new ParrotEntity(EntityType.PARROT, mc.world);
            default -> new WolfEntity(EntityType.WOLF, mc.world);
        };
        e.setId(ID);
        e.setSilent(true);
        e.setInvulnerable(true);
        e.setPosition(mc.player.getX() + 1.0, mc.player.getY(), mc.player.getZ());
        if (type == 3) {
            ((ParrotEntity) e).setInSittingPose(true);
            e.setNoGravity(true);
        }
        mc.world.addEntity(e);
        pet = e;
        petType = type;
        vy = 0;
    }

    private static void shoulder(MinecraftClient mc) {
        double yaw = Math.toRadians(mc.player.getBodyYaw());
        double height = mc.player.isSneaking() ? 1.2 : 1.4;
        pet.setPosition(mc.player.getX() - Math.cos(yaw) * 0.38, mc.player.getY() + height,
                mc.player.getZ() - Math.sin(yaw) * 0.38);
        pet.setVelocity(Vec3d.ZERO);
        pet.setYaw(mc.player.getBodyYaw());
        pet.setBodyYaw(mc.player.getBodyYaw());
        pet.setHeadYaw(mc.player.getBodyYaw());
    }

    private static void follow(MinecraftClient mc) {
        double dx = mc.player.getX() - pet.getX();
        double dz = mc.player.getZ() - pet.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 14 || Math.abs(mc.player.getY() - pet.getY()) > 12) {
            pet.setPosition(mc.player.getX(), mc.player.getY(), mc.player.getZ());
            vy = 0;
            return;
        }
        double mx = 0, mz = 0;
        boolean moving = dist > 3.2;
        if (moving) {
            double speed = dist > 7 ? 0.32 : 0.2;
            mx = dx / dist * speed;
            mz = dz / dist * speed;
        }
        if (pet.isTouchingWater()) {
            vy = 0.08;
        } else if (pet.isOnGround()) {
            vy = pet.horizontalCollision && moving ? 0.42 : -0.05;
        } else {
            vy = (vy - 0.08) * 0.98;
        }
        pet.move(MovementType.SELF, new Vec3d(mx, vy, mz));
        double ax = mc.player.getX() - pet.getX(), az = mc.player.getZ() - pet.getZ();
        float target = (float) (Math.toDegrees(Math.atan2(az, ax)) - 90.0);
        float yaw = pet.getYaw() + MathHelper.wrapDegrees(target - pet.getYaw()) * 0.3f;
        pet.setYaw(yaw);
        pet.setBodyYaw(yaw);
        pet.setHeadYaw(yaw);
    }
}
