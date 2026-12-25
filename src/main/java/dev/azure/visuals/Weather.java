package dev.azure.visuals;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ground and weather visuals that exist only in the player's own game: rain that splashes on the ground,
 * snow, footprints and drops on the screen. Everything is made of normal client particles or HUD drawing.
 */
final class Weather {
    static final String[] POWER = {"Слабка", "Середня", "Сильна"};

    private static final class Drop {
        float x, y, size, life, speed;
    }

    private static final List<Drop> DROPS = new ArrayList<>();
    private static double lastX = Double.NaN, lastZ = Double.NaN;
    private static boolean rightFoot;
    private static int age;

    private Weather() {
    }

    private static int power(int value) {
        return Math.max(0, Math.min(2, value));
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (mc.world == null || mc.player == null) {
            DROPS.clear();
            lastX = Double.NaN;
            return;
        }
        if (mc.isPaused()) return;
        age++;
        try {
            if (c.rainSplash) rain(mc, c);
            if (c.snowFx) snow(mc, c);
            if (c.footprints) prints(mc, c);
            if (c.fireflies) fireflies(mc, c);
            if (c.leavesFx) leaves(mc, c);
            if (c.bubbles) bubbles(mc, c);
            if (c.wakes) wakes(mc, c);
            drops(mc, c);
        } catch (Throwable ignored) {
        }
    }

    private static boolean snowy(BlockState state) {
        return state.isOf(Blocks.SNOW) || state.isOf(Blocks.SNOW_BLOCK) || state.isOf(Blocks.POWDER_SNOW);
    }

    /** Drops break on the ground around the player. Wider and denser when "Економ FPS" is off. */
    private static void rain(MinecraftClient mc, Config c) {
        float gradient = mc.world.getRainGradient(1f);
        if (gradient < 0.2f) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ClientPlayerEntity p = mc.player;
        double radius = c.economy ? 6 : 12;
        int count = (int) ((new int[]{5, 10, 18}[power(c.rainPower)]) * (c.economy ? 1 : 2) * gradient);
        for (int i = 0; i < count; i++) {
            double x = p.getX() + (rnd.nextDouble() * 2 - 1) * radius;
            double z = p.getZ() + (rnd.nextDouble() * 2 - 1) * radius;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
            if (top <= mc.world.getBottomY()) continue;
            if (snowy(mc.world.getBlockState(new BlockPos(bx, top - 1, bz)))) continue;
            net.minecraft.fluid.FluidState fluid = mc.world.getFluidState(new BlockPos(bx, top - 1, bz));
            if (c.wakes && fluid.isIn(net.minecraft.registry.tag.FluidTags.WATER)) {
                mc.world.addParticleClient(ParticleTypes.RAIN, x, top - 1 + fluid.getHeight() + 0.02, z, 0, 0, 0);
                continue;
            }
            mc.world.addParticleClient(ParticleTypes.SPLASH, x, top + 0.05, z,
                    (rnd.nextDouble() - 0.5) * 0.06, 0.1 + rnd.nextDouble() * 0.1, (rnd.nextDouble() - 0.5) * 0.06);
        }
    }

    private static int perTick(Config c, int a, int b, int d) {
        return new int[]{a, b, d}[power(c.atmoPower)];
    }

    /** Fireflies float above grass at night when it is not raining. */
    private static void fireflies(MinecraftClient mc, Config c) {
        long t = mc.world.getTimeOfDay() % 24000;
        if (t < 13000 || t > 23000 || mc.world.isRaining()) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ClientPlayerEntity p = mc.player;
        if (age % 6 != 0) return;
        int count = perTick(c, 1, 2, 4);
        for (int i = 0; i < count; i++) {
            double x = p.getX() + (rnd.nextDouble() * 2 - 1) * 12;
            double z = p.getZ() + (rnd.nextDouble() * 2 - 1) * 12;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
            if (!mc.world.getBlockState(new BlockPos(bx, top - 1, bz)).isOf(Blocks.GRASS_BLOCK)) continue;
            mc.world.addParticleClient(ParticleTypes.FIREFLY, x, top + 0.4 + rnd.nextDouble() * 1.6, z,
                    (rnd.nextDouble() - 0.5) * 0.02, (rnd.nextDouble() - 0.5) * 0.01, (rnd.nextDouble() - 0.5) * 0.02);
        }
    }

    /** Leaves slowly fall from tree crowns near the player. */
    private static void leaves(MinecraftClient mc, Config c) {
        if (age % 4 != 0) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ClientPlayerEntity p = mc.player;
        int[] colors = {0x5E9B3A, 0x7DB33F, 0xC9A227, 0xD9822B, 0x8B5A2B};
        int count = perTick(c, 1, 2, 4);
        for (int i = 0; i < count; i++) {
            double x = p.getX() + (rnd.nextDouble() * 2 - 1) * 10;
            double z = p.getZ() + (rnd.nextDouble() * 2 - 1) * 10;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            int top = mc.world.getTopY(Heightmap.Type.MOTION_BLOCKING, bx, bz);
            if (top <= mc.world.getBottomY()) continue;
            BlockState state = mc.world.getBlockState(new BlockPos(bx, top - 1, bz));
            if (!state.isIn(net.minecraft.registry.tag.BlockTags.LEAVES)) continue;
            if (!mc.world.getBlockState(new BlockPos(bx, top - 2, bz)).isAir()) continue;
            mc.world.addParticleClient(new DustParticleEffect(colors[rnd.nextInt(colors.length)], 0.6f),
                    x, top - 1.1, z, (rnd.nextDouble() - 0.5) * 0.03, -0.02, (rnd.nextDouble() - 0.5) * 0.03);
        }
    }

    /** Bubbles rise around the player under water. */
    private static void bubbles(MinecraftClient mc, Config c) {
        ClientPlayerEntity p = mc.player;
        if (!p.isSubmergedInWater()) return;
        if (age % 3 != 0) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int count = perTick(c, 1, 2, 4);
        for (int i = 0; i < count; i++) {
            mc.world.addParticleClient(ParticleTypes.BUBBLE, p.getX() + (rnd.nextDouble() - 0.5) * 3,
                    p.getY() + rnd.nextDouble() * 2, p.getZ() + (rnd.nextDouble() - 0.5) * 3,
                    0, 0.05 + rnd.nextDouble() * 0.05, 0);
        }
    }

    /** A small wake behind the player (and rings from rain on water, see rain()) on the water surface. */
    private static void wakes(MinecraftClient mc, Config c) {
        ClientPlayerEntity p = mc.player;
        if (!p.isTouchingWater() || p.isSubmergedInWater() || p.isSpectator()) return;
        double speed = p.getVelocity().horizontalLength();
        if (speed < 0.04) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int count = perTick(c, 1, 2, 3);
        BlockPos pos = BlockPos.ofFloored(p.getX(), p.getY() + 0.4, p.getZ());
        net.minecraft.fluid.FluidState f = mc.world.getFluidState(pos);
        if (!f.isIn(net.minecraft.registry.tag.FluidTags.WATER)) return;
        double y = pos.getY() + f.getHeight() + 0.02;
        for (int i = 0; i < count; i++) {
            mc.world.addParticleClient(ParticleTypes.RAIN, p.getX() + (rnd.nextDouble() - 0.5) * 0.8, y,
                    p.getZ() + (rnd.nextDouble() - 0.5) * 0.8, 0, 0, 0);
        }
    }

    /** Soft snowflakes drift down around the player, only where the sky is open. */
    private static void snow(MinecraftClient mc, Config c) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        ClientPlayerEntity p = mc.player;
        double radius = c.economy ? 5 : 9;
        int count = new int[]{3, 6, 10}[power(c.snowPower)] * (c.economy ? 1 : 2) / 2 + 1;
        for (int i = 0; i < count; i++) {
            double x = p.getX() + (rnd.nextDouble() * 2 - 1) * radius;
            double z = p.getZ() + (rnd.nextDouble() * 2 - 1) * radius;
            double y = p.getY() + 2 + rnd.nextDouble() * 6;
            if (!mc.world.isSkyVisible(BlockPos.ofFloored(x, y, z))) continue;
            mc.world.addParticleClient(ParticleTypes.SNOWFLAKE, x, y, z,
                    (rnd.nextDouble() - 0.5) * 0.04, -0.03, (rnd.nextDouble() - 0.5) * 0.04);
        }
    }

    /** Two small marks (heel and toe) every step, in a darker shade of the ground colour. They fade quickly. */
    private static void prints(MinecraftClient mc, Config c) {
        ClientPlayerEntity p = mc.player;
        if (Double.isNaN(lastX)) {
            lastX = p.getX();
            lastZ = p.getZ();
        }
        if (!p.isOnGround() || p.isTouchingWater() || p.isSpectator() || p.hasVehicle() || p.isInvisible()) return;
        double dx = p.getX() - lastX, dz = p.getZ() - lastZ;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 0.8) return;
        if (dist > 3) {
            lastX = p.getX();
            lastZ = p.getZ();
            return;
        }
        double fx = dx / dist, fz = dz / dist;
        double rx = -fz, rz = fx;
        rightFoot = !rightFoot;
        double side = rightFoot ? 0.13 : -0.13;
        BlockPos below = BlockPos.ofFloored(p.getX(), p.getY() - 0.1, p.getZ());
        BlockState state = mc.world.getBlockState(below);
        lastX = p.getX();
        lastZ = p.getZ();
        if (state.isAir()) return;
        int rgb;
        if (snowy(state)) {
            rgb = 0x93A3BC;
        } else {
            int base = state.getMapColor(mc.world, below).color;
            int r = ((base >> 16) & 255) * 55 / 100, g = ((base >> 8) & 255) * 55 / 100, b = (base & 255) * 55 / 100;
            rgb = r << 16 | g << 8 | b;
        }
        float size = new float[]{0.35f, 0.5f, 0.7f}[power(c.printPower)];
        double cx = p.getX() + rx * side, cz = p.getZ() + rz * side;
        double y = p.getY() + 0.02;
        mc.world.addParticleClient(new DustParticleEffect(rgb, size), cx - fx * 0.1, y, cz - fz * 0.1, 0, 0, 0);
        mc.world.addParticleClient(new DustParticleEffect(rgb, size * 0.8f), cx + fx * 0.1, y, cz + fz * 0.1, 0, 0, 0);
    }

    /** Raindrops on the "glass" when looking up into the rain. */
    private static void drops(MinecraftClient mc, Config c) {
        ClientPlayerEntity p = mc.player;
        float gradient = mc.world.getRainGradient(1f);
        boolean wet = c.screenDrops && gradient > 0.3f && p.getPitch() < -15f
                && mc.world.isSkyVisible(BlockPos.ofFloored(p.getEyePos()));
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int max = new int[]{14, 26, 40}[power(c.dropPower)];
        double rate = new double[]{0.35, 0.7, 1.2}[power(c.dropPower)] * gradient;
        if (wet && DROPS.size() < max && rnd.nextDouble() < rate) {
            Drop d = new Drop();
            d.x = 0.05f + rnd.nextFloat() * 0.9f;
            d.y = 0.05f + rnd.nextFloat() * 0.8f;
            d.size = 2 + rnd.nextFloat() * 3;
            d.life = 1.5f + rnd.nextFloat() * 1.5f;
            d.speed = 0.0004f + rnd.nextFloat() * 0.0012f;
            DROPS.add(d);
        }
        for (int i = DROPS.size() - 1; i >= 0; i--) {
            Drop d = DROPS.get(i);
            d.life -= wet ? 0.02f : 0.06f;
            d.y += d.speed * (d.size / 3f);
            if (d.life <= 0 || d.y > 1f) DROPS.remove(i);
        }
    }

    /** Called from the HUD. */
    static void render(DrawContext ctx) {
        if (DROPS.isEmpty() || MinecraftClient.getInstance().currentScreen != null) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        for (Drop d : DROPS) {
            float a = Math.min(1f, d.life);
            int x = (int) (d.x * w), y = (int) (d.y * h);
            int r = Math.max(2, (int) d.size);
            ctx.fill(x, y - r * 3, x + 1, y - r, Theme.fade(0xFFBFD9F0, 0.18f * a));
            Theme.round(ctx, x - r, y - (int) (r * 1.3f), r * 2, (int) (r * 2.6f), r, Theme.fade(0xFFAFCDEB, 0.32f * a));
            Theme.round(ctx, x - r + 1, y - (int) (r * 1.3f) + 1, Math.max(1, r - 1), Math.max(1, r - 1), 1,
                    Theme.fade(0xFFFFFFFF, 0.55f * a));
        }
    }
}
