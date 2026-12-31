package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.DrawStyle;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.debug.gizmo.GizmoDrawing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/** Smooth world effects drawn with the game's own gizmo shapes: jump circle, trail, hat, target and kill effects. */
public final class Fx {
    private record Mark(Vec3d pos, long born) {
    }

    private static final List<Mark> JUMPS = new ArrayList<>();
    private static final List<Mark> KILLS = new ArrayList<>();
    private static final Deque<Mark> TRAIL = new ArrayDeque<>();
    private static final long JUMP_LIFE = 800, KILL_LIFE = 1100;
    private static final long[] TRAIL_LIFE = {350, 700, 1400};
    static final String[] CIRCLE_NAMES = {"Мале", "Середнє", "Велике"};
    static final String[] TRAIL_NAMES = {"Короткий", "Середній", "Довгий"};
    private static final float[] CIRCLE_SIZE = {0.8f, 1.3f, 2f};

    private Fx() {
    }

    static void clear() {
        JUMPS.clear();
        KILLS.clear();
        TRAIL.clear();
    }

    static void jump(double x, double y, double z) {
        JUMPS.add(new Mark(new Vec3d(x, y + 0.03, z), System.currentTimeMillis()));
    }

    static void trailPoint(double x, double y, double z) {
        TRAIL.addLast(new Mark(new Vec3d(x, y, z), System.currentTimeMillis()));
        while (TRAIL.size() > 60) TRAIL.removeFirst();
    }

    static void kill(Entity e) {
        if (AzureVisuals.config.killFx) KILLS.add(new Mark(new Vec3d(e.getX(), e.getY(), e.getZ()), System.currentTimeMillis()));
    }

    static String colorName(int index) {
        int i = Math.floorMod(index, HitParticles.COLOR_NAMES.length + 1);
        return i == HitParticles.COLOR_NAMES.length ? "Веселка" : HitParticles.COLOR_NAMES[i];
    }

    /** ARGB of the chosen effect color; the shift moves the hue for gradients. */
    private static int color(float shift, float alpha) {
        int i = Math.floorMod(AzureVisuals.config.fxColor, HitParticles.COLOR_NAMES.length + 1);
        int rgb;
        if (i == HitParticles.COLOR_NAMES.length) {
            float hue = (System.currentTimeMillis() % 3000L) / 3000f + shift;
            rgb = java.awt.Color.HSBtoRGB(hue, 0.75f, 1f) & 0xFFFFFF;
        } else {
            rgb = HitParticles.paletteRgb(i);
            float white = Math.max(0f, Math.min(1f, shift)) * 0.6f;
            int r = (int) ((rgb >> 16 & 255) + (255 - (rgb >> 16 & 255)) * white);
            int g = (int) ((rgb >> 8 & 255) + (255 - (rgb >> 8 & 255)) * white);
            int b = (int) ((rgb & 255) + (255 - (rgb & 255)) * white);
            rgb = r << 16 | g << 8 | b;
        }
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        return a << 24 | rgb;
    }

    /** Both windings, so the shape is visible from either side. */
    private static void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int argb) {
        if (argb >>> 24 < 4) return;
        DrawStyle style = DrawStyle.filled(argb);
        GizmoDrawing.quad(a, b, c, d, style);
        GizmoDrawing.quad(d, c, b, a, style);
    }

    private static Vec3d around(Vec3d c, double radius, double angle, double dy) {
        return new Vec3d(c.x + Math.cos(angle) * radius, c.y + dy, c.z + Math.sin(angle) * radius);
    }

    private static void ring(Vec3d center, double inner, double outer, double height, float alpha) {
        int parts = 40;
        for (int i = 0; i < parts; i++) {
            double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
            float shift = 0.5f - 0.5f * (float) Math.cos(a);
            quad(around(center, inner, a, 0), around(center, outer, a, height), around(center, outer, b, height),
                    around(center, inner, b, 0), color(shift * 0.5f, alpha));
        }
    }

    /** Called every frame while the game collects its debug shapes. */
    public static void render(float tickProgress) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Config c = AzureVisuals.config;
        if (c == null || mc.player == null || mc.world == null) return;
        long now = System.currentTimeMillis();

        for (Iterator<Mark> it = JUMPS.iterator(); it.hasNext(); ) {
            Mark m = it.next();
            float t = (now - m.born()) / (float) JUMP_LIFE;
            if (t >= 1f || c.economy) {
                it.remove();
                continue;
            }
            double r = CIRCLE_SIZE[Math.floorMod(c.circleSize, 3)] * (0.2 + 0.8 * (1 - (1 - t) * (1 - t)));
            ring(m.pos(), r * 0.78, r, 0, 0.7f * (1f - t));
            ring(m.pos(), r * 0.55, r * 0.78, 0, 0.25f * (1f - t));
        }

        for (Iterator<Mark> it = KILLS.iterator(); it.hasNext(); ) {
            Mark m = it.next();
            float t = (now - m.born()) / (float) KILL_LIFE;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            double r = 0.3 + 1.2 * t;
            ring(m.pos().add(0, 0.05, 0), r * 0.8, r, 0, 0.7f * (1f - t));
            ring(m.pos(), 0.28 * (1 - t), 0.28 * (1 - t), 4.0, 0.6f * (1f - t));
        }

        if (c.economy) return;
        boolean third = !mc.options.getPerspective().isFirstPerson();
        Vec3d me = mc.player.getLerpedPos(tickProgress);
        long life = TRAIL_LIFE[Math.floorMod(c.trailLen, 3)];
        while (!TRAIL.isEmpty() && now - TRAIL.peekFirst().born() > life) TRAIL.removeFirst();
        if (c.trail && third && !mc.player.isInvisible()) trail(me, now, life);
        if (c.chinaHat && third && !mc.player.isInvisible()) hat(me.add(0, mc.player.getHeight() + 0.02, 0));
        if (c.targetEsp) target(mc, tickProgress, now);
    }

    private static void trail(Vec3d me, long now, long life) {
        List<Mark> points = new ArrayList<>(TRAIL);
        if (points.isEmpty()) return;
        // the newest sample is ahead of the drawn player, so the ribbon ends at the player instead
        points.set(points.size() - 1, new Mark(me, now));
        for (int i = 1; i < points.size(); i++) {
            Vec3d a = points.get(i - 1).pos(), b = points.get(i).pos();
            if (a.squaredDistanceTo(b) > 16) continue; // teleport
            float fa = Math.max(0f, 1f - (now - points.get(i - 1).born()) / (float) life);
            float fb = Math.max(0f, 1f - (now - points.get(i).born()) / (float) life);
            quad(a.add(0, 0.1, 0), a.add(0, 0.1 + 0.7 * fa, 0), b.add(0, 0.1 + 0.7 * fb, 0), b.add(0, 0.1, 0),
                    color((1f - fb) * 0.4f, 0.55f * fb));
        }
    }

    private static void hat(Vec3d base) {
        int parts = 32;
        Vec3d tip = base.add(0, 0.3, 0);
        for (int i = 0; i < parts; i++) {
            double a = Math.PI * 2 * i / parts, b = Math.PI * 2 * (i + 1) / parts;
            float shift = 0.5f - 0.5f * (float) Math.cos(a);
            Vec3d p = around(base, 0.6, a, 0), q = around(base, 0.6, b, 0);
            quad(p, tip, tip, q, color(shift * 0.6f, 0.55f));
            GizmoDrawing.line(p, q, color(shift * 0.6f, 1f), 2f);
        }
    }

    /** A ring that glides up and down around the mob or player you look at or fight. Never through walls. */
    private static void target(MinecraftClient mc, float tickProgress, long now) {
        LivingEntity e = Hud.target();
        if (mc.targetedEntity instanceof LivingEntity looked) e = looked;
        if (e == null || e == mc.player || e.isRemoved() || e.isDead() || e.isInvisible() || !mc.player.canSee(e)) return;
        Vec3d pos = e.getLerpedPos(tickProgress);
        double phase = now % 2000L / 2000.0 * Math.PI * 2;
        double y = (0.5 - 0.5 * Math.cos(phase)) * e.getHeight();
        double radius = e.getWidth() * 0.8 + 0.15;
        // the soft tail hangs behind the ring, opposite to where it moves
        ring(pos.add(0, y, 0), radius, radius, -0.3 * Math.sin(phase), 0.3f);
        ring(pos.add(0, y, 0), radius, radius, 0.05, 0.9f);
    }
}
