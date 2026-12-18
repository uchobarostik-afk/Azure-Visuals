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
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * A companion that exists only in the player's own game: it is never sent to a server and other players do not see it.
 * It follows the player on the ground or, for the parrot, sits on the right shoulder.
 */
final class Pets {
    static final String[] NAMES = {"Вовк", "Кіт", "Лис", "Папуга на плечі", "Власна модель"};
    private static final int ID = 0x7ffffff0;

    private static MobEntity pet;
    private static int petType = -1;
    private static ClientWorld lastWorld;
    private static double vy;
    private static int ticks;

    static boolean isPet(Entity entity) {
        return pet != null && entity == pet;
    }

    /** True when the pet is drawn from an own model (the helper entity is an invisible wolf). */
    static boolean isCustomPet(Entity entity) {
        return pet != null && entity == pet && petType == 4;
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
        ticks++;
        try {
            if (pet == null) {
                spawn(mc, wanted);
                if (pet == null) return;
            }
            if (wanted == 3) shoulder(mc, 1.4);
            else if (wanted == 4) custom(mc);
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
            default -> new WolfEntity(EntityType.WOLF, mc.world); // also the helper of own models (type 4)
        };
        e.setId(ID);
        e.setSilent(true);
        e.setInvulnerable(true);
        e.setPosition(mc.player.getX() + 1.0, mc.player.getY(), mc.player.getZ());
        if (type == 3) {
            ((ParrotEntity) e).setInSittingPose(true);
            e.setNoGravity(true);
        }
        if (type == 4) e.setNoGravity(Math.floorMod(AzureVisuals.config.petMode, 4) != 0);
        mc.world.addEntity(e);
        pet = e;
        petType = type;
        vy = 0;
    }

    /** The parrot leaves the shoulder and flutters in front of the player. */
    private static void parrotDance(MinecraftClient mc) {
        ((ParrotEntity) pet).setInSittingPose(false);
        double yaw = Math.toRadians(mc.player.getYaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double sway = Math.sin(ticks * 0.2) * 0.7;
        double x = mc.player.getX() + fx * 1.9 - fz * sway;
        double z = mc.player.getZ() + fz * 1.9 + fx * sway;
        double y = mc.player.getY() + 1.5 + Math.sin(ticks * 0.45) * 0.3;
        pet.setPosition(x, y, z);
        pet.setVelocity(Vec3d.ZERO);
        pet.setOnGround(false);
        float spin = (ticks * 22) % 360;
        pet.setYaw(spin);
        pet.setBodyYaw(spin);
        pet.setHeadYaw(spin);
    }

    private static void shoulder(MinecraftClient mc, double baseHeight) {
        boolean parrot = pet instanceof ParrotEntity;
        if (parrot && AzureVisuals.config.petDance) {
            parrotDance(mc);
            return;
        }
        if (parrot) ((ParrotEntity) pet).setInSittingPose(true);
        double yaw = Math.toRadians(mc.player.getBodyYaw());
        double height = mc.player.isSneaking() ? baseHeight - 0.2 : baseHeight;
        pet.setPosition(mc.player.getX() - Math.cos(yaw) * 0.38, mc.player.getY() + height,
                mc.player.getZ() - Math.sin(yaw) * 0.38);
        pet.setVelocity(Vec3d.ZERO);
        pet.setYaw(mc.player.getBodyYaw());
        pet.setBodyYaw(mc.player.getBodyYaw());
        pet.setHeadYaw(mc.player.getBodyYaw());
    }

    /** Own model: walks, flies around the player, or sits on the shoulder or the head. */
    private static void custom(MinecraftClient mc) {
        int mode = Math.floorMod(AzureVisuals.config.petMode, 4);
        pet.setNoGravity(mode != 0);
        if (pet instanceof TameableEntity t) t.setInSittingPose(false);
        if (mode == 2) {
            shoulder(mc, 1.4);
        } else if (mode == 3) {
            double yaw = Math.toRadians(mc.player.getBodyYaw());
            pet.setPosition(mc.player.getX(), mc.player.getY() + (mc.player.isSneaking() ? 1.65 : 1.85), mc.player.getZ());
            pet.setVelocity(Vec3d.ZERO);
            pet.setYaw(mc.player.getBodyYaw());
            pet.setBodyYaw(mc.player.getBodyYaw());
            pet.setHeadYaw(mc.player.getBodyYaw());
        } else if (mode == 1) {
            fly(mc);
        } else {
            follow(mc);
        }
    }

    /** Flies in a lazy circle beside the player; when dancing it loops in front of the player. */
    private static void fly(MinecraftClient mc) {
        double a = ticks * (AzureVisuals.config.petDance ? 0.12 : 0.03);
        double r = AzureVisuals.config.petDance ? 1.6 : 1.3;
        double yaw = Math.toRadians(mc.player.getYaw());
        double cx = mc.player.getX() + (AzureVisuals.config.petDance ? -Math.sin(yaw) * 1.9 : 0);
        double cz = mc.player.getZ() + (AzureVisuals.config.petDance ? Math.cos(yaw) * 1.9 : 0);
        double tx = cx + Math.cos(a) * r, tz = cz + Math.sin(a) * r;
        double ty = mc.player.getY() + 1.7 + Math.sin(ticks * 0.1) * 0.25;
        double nx = pet.getX() + (tx - pet.getX()) * 0.18;
        double ny = pet.getY() + (ty - pet.getY()) * 0.18;
        double nz = pet.getZ() + (tz - pet.getZ()) * 0.18;
        double mx = nx - pet.getX(), mz = nz - pet.getZ();
        pet.setPosition(nx, ny, nz);
        pet.setVelocity(Vec3d.ZERO);
        pet.setOnGround(false);
        float yawOut;
        if (AzureVisuals.config.petDance) {
            yawOut = (ticks * 14) % 360;
        } else if (mx * mx + mz * mz > 1.0e-5) {
            yawOut = (float) (Math.toDegrees(Math.atan2(mz, mx)) - 90.0);
        } else {
            yawOut = pet.getYaw();
        }
        pet.setYaw(yawOut);
        pet.setBodyYaw(yawOut);
        pet.setHeadYaw(yawOut);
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
        boolean dancing = AzureVisuals.config.petDance && !moving;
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
        if (dancing && pet.isOnGround() && ticks % 14 == 0) vy = 0.32;
        if (pet instanceof TameableEntity t) t.setInSittingPose(dancing && (ticks / 7) % 2 == 0);
        pet.move(MovementType.SELF, new Vec3d(mx, vy, mz));
        if (dancing) {
            float spin = (ticks * 18) % 360;
            pet.setYaw(spin);
            pet.setBodyYaw(spin);
            pet.setHeadYaw(spin);
            return;
        }
        double ax = mc.player.getX() - pet.getX(), az = mc.player.getZ() - pet.getZ();
        float target = (float) (Math.toDegrees(Math.atan2(az, ax)) - 90.0);
        float yaw = pet.getYaw() + MathHelper.wrapDegrees(target - pet.getYaw()) * 0.3f;
        pet.setYaw(yaw);
        pet.setBodyYaw(yaw);
        pet.setHeadYaw(yaw);
    }
}
