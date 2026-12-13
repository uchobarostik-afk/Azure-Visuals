package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Particles that fly away from whatever the player hits. */
final class HitParticles {
    /** Index of the player's own drawing. New entries go after it so saved settings keep their meaning. */
    static final int CUSTOM = 12;
    /** From this index on the particles are drawn shapes made by the mod (they support opacity). */
    static final int SHAPE_FIRST = 20;
    static final String[] NAMES = {"Кольорові", "Сердечка", "Крити", "Магія", "Полум'я", "Синє полум'я",
            "Іскри Краю", "Зелені", "Ноти", "Тотем", "Сакура", "Сніг", "Свій малюнок",
            "Електро", "Сяйво", "Душі", "Відьомські", "Гнів", "Феєрверк", "Лава",
            "Зірка", "Ромб", "Коло", "Хрестик", "Іскра", "Кільце", "Серце (форма)"};
    static final String[] AMOUNTS = {"Мало", "Середньо", "Багато"};
    static final String[] COLOR_NAMES = {"Як акцент", "Білий", "Червоний", "Помаранчевий", "Жовтий", "Зелений", "Блакитний",
            "Синій", "Фіолетовий", "Рожевий"};
    private static final int[] COLORS = {0, 0xFFFFFF, 0xFF4D4D, 0xFB923C, 0xFFD84A, 0x4ADE80, 0x38BDF8, 0x3B6CF6, 0xA78BFA,
            0xF472B6};
    private static final Identifier ID = Identifier.of("azurevisuals", "custom_particle");
    private static final Identifier SHAPE_ID = Identifier.of("azurevisuals", "shape_particle");
    private static final int SHAPE_SIZE = 16;

    private record Sprite(double x, double y, double z, double vx, double vy, double vz, long born) {
    }

    private static final List<Sprite> SPRITES = new ArrayList<>();
    private static NativeImageBackedTexture texture, shapeTexture;
    private static int textureSize;
    private static boolean dirty = true;
    private static long shapeKey = -1;

    /** Color chosen for the particles, as RGB. */
    static int rgb() {
        int index = Math.floorMod(AzureVisuals.config.particleColor, COLORS.length);
        return index == 0 ? Theme.rgb() : COLORS[index];
    }

    /** Color from the shared palette by index (0 is the accent color), as RGB. */
    static int paletteRgb(int index) {
        int i = Math.floorMod(index, COLORS.length);
        return i == 0 ? Theme.rgb() : COLORS[i];
    }

    /** Rotates the hue of an RGB color by the given degrees. */
    static int hueShift(int rgb, int degrees) {
        if (degrees % 360 == 0) return rgb & 0xFFFFFF;
        double rad = Math.toRadians(degrees);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        double r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        double y = 0.299 * r + 0.587 * g + 0.114 * b;
        double i = 0.596 * r - 0.274 * g - 0.322 * b;
        double q = 0.211 * r - 0.523 * g + 0.312 * b;
        double i2 = i * cos - q * sin, q2 = i * sin + q * cos;
        int nr = clamp(y + 0.956 * i2 + 0.621 * q2);
        int ng = clamp(y - 0.272 * i2 - 0.647 * q2);
        int nb = clamp(y - 1.106 * i2 + 1.703 * q2);
        return (nr << 16) | (ng << 8) | nb;
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    private static int hueStep(long now) {
        return AzureVisuals.config.particleAnim ? (int) ((now / 80) % 12) * 30 : 0;
    }

    private static int alphaPercent() {
        return Math.max(10, Math.min(100, AzureVisuals.config.particleAlpha));
    }

    static boolean isSprite(int type) {
        return type == CUSTOM || type >= SHAPE_FIRST;
    }

    /** Makes sure the drawing matches the chosen grid size. */
    static int[] pixels() {
        Config c = AzureVisuals.config;
        if (c.drawSize != 8 && c.drawSize != 16 && c.drawSize != 32) c.drawSize = 8;
        if (c.drawing == null || c.drawing.length != c.drawSize * c.drawSize) c.drawing = new int[c.drawSize * c.drawSize];
        return c.drawing;
    }

    static void markDirty() {
        dirty = true;
        shapeKey = -1;
    }

    private static ParticleEffect effect(int type) {
        return switch (type) {
            case 1 -> ParticleTypes.HEART;
            case 2 -> ParticleTypes.CRIT;
            case 3 -> ParticleTypes.ENCHANTED_HIT;
            case 4 -> ParticleTypes.FLAME;
            case 5 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 6 -> ParticleTypes.END_ROD;
            case 7 -> ParticleTypes.HAPPY_VILLAGER;
            case 8 -> ParticleTypes.NOTE;
            case 9 -> ParticleTypes.TOTEM_OF_UNDYING;
            case 10 -> ParticleTypes.CHERRY_LEAVES;
            case 11 -> ParticleTypes.SNOWFLAKE;
            case 13 -> ParticleTypes.ELECTRIC_SPARK;
            case 14 -> ParticleTypes.GLOW;
            case 15 -> ParticleTypes.SOUL;
            case 16 -> ParticleTypes.WITCH;
            case 17 -> ParticleTypes.ANGRY_VILLAGER;
            case 18 -> ParticleTypes.FIREWORK;
            case 19 -> ParticleTypes.LAVA;
            default -> new DustParticleEffect(rgb(), 0.8f);
        };
    }

    static void spawn(LivingEntity e) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        Config c = AzureVisuals.config;
        int type = Math.floorMod(c.particleType, NAMES.length);
        int amount = c.economy ? 4 : new int[]{5, 12, 24}[Math.floorMod(c.particleAmount, 3)];
        double y = e.getY() + e.getHeight() * 0.6;
        if (isSprite(type)) {
            int count = type == CUSTOM ? Math.max(3, amount / 3) : Math.max(4, amount / 2);
            int limit = type == CUSTOM ? 12 : 28;
            for (int i = 0; i < count; i++) {
                SPRITES.add(new Sprite(e.getX(), y, e.getZ(), random(3), Math.random() * 3 + 0.5, random(3),
                        System.currentTimeMillis()));
            }
            while (SPRITES.size() > limit) SPRITES.remove(0);
            return;
        }
        ParticleEffect particle = effect(type);
        for (int i = 0; i < amount; i++) {
            mc.world.addParticleClient(particle,
                    e.getX() + random(0.6), y + random(0.8), e.getZ() + random(0.6),
                    random(0.4), Math.random() * 0.25, random(0.4));
        }
    }

    private static double random(double spread) {
        return (Math.random() - 0.5) * spread;
    }

    private static int bakedHue = -1;

    private static void bake(MinecraftClient mc, int hue) {
        int[] pixels = pixels();
        int size = AzureVisuals.config.drawSize;
        int alpha = alphaPercent();
        if (texture == null || textureSize != size) {
            if (texture != null) texture.close();
            texture = new NativeImageBackedTexture("azurevisuals_custom", size, size, true);
            mc.getTextureManager().registerTexture(ID, texture);
            textureSize = size;
        }
        for (int i = 0; i < pixels.length; i++) {
            int a = (pixels[i] >>> 24) * alpha / 100;
            texture.getImage().setColorArgb(i % size, i / size, (a << 24) | hueShift(pixels[i] & 0xFFFFFF, hue));
        }
        texture.upload();
        dirty = false;
        bakedHue = hue;
    }

    /** Draws the chosen shape into a small texture in the chosen color and opacity. */
    private static void bakeShape(MinecraftClient mc, int shape, int rgb, int alpha) {
        long key = ((long) shape << 40) ^ ((long) rgb << 8) ^ alpha;
        if (key == shapeKey && shapeTexture != null) return;
        if (shapeTexture == null) {
            shapeTexture = new NativeImageBackedTexture("azurevisuals_shape", SHAPE_SIZE, SHAPE_SIZE, true);
            mc.getTextureManager().registerTexture(SHAPE_ID, shapeTexture);
        }
        int a = alpha * 255 / 100;
        for (int y = 0; y < SHAPE_SIZE; y++) {
            for (int x = 0; x < SHAPE_SIZE; x++) {
                double nx = (x + 0.5 - SHAPE_SIZE / 2.0) / (SHAPE_SIZE / 2.0);
                double ny = (y + 0.5 - SHAPE_SIZE / 2.0) / (SHAPE_SIZE / 2.0);
                int argb = inside(shape, nx, ny) ? (a << 24) | (rgb & 0xFFFFFF) : 0;
                shapeTexture.getImage().setColorArgb(x, y, argb);
            }
        }
        shapeTexture.upload();
        shapeKey = key;
    }

    /** Whether the point (-1..1, -1..1) is inside the shape. Shape 0 is the first of the drawn shapes. */
    private static boolean inside(int shape, double nx, double ny) {
        double r = Math.sqrt(nx * nx + ny * ny);
        switch (shape) {
            case 0: { // star
                double sector = Math.PI * 2 / 5;
                double angle = Math.atan2(ny, nx) + Math.PI / 2;
                double phase = ((angle % sector) + sector) % sector;
                double edge = 0.95 - (0.95 - 0.42) * (Math.min(phase, sector - phase) / (sector / 2));
                return r <= edge;
            }
            case 1: // diamond
                return Math.abs(nx) + Math.abs(ny) <= 0.9;
            case 2: // circle
                return r <= 0.85;
            case 3: // cross
                return (Math.abs(nx) < 0.24 && Math.abs(ny) < 0.9) || (Math.abs(ny) < 0.24 && Math.abs(nx) < 0.9);
            case 4: // four-point spark
                return Math.sqrt(Math.abs(nx)) + Math.sqrt(Math.abs(ny)) <= 1.0;
            case 5: // ring
                return r >= 0.55 && r <= 0.9;
            default: { // heart
                double x = nx * 1.25;
                double y = -ny * 1.25 + 0.25;
                double v = x * x + y * y - 1;
                return v * v * v - x * x * y * y * y <= 0;
            }
        }
    }

    // ---- trail and target glow after a hit

    private record Trail(double sx, double sy, double sz, double ex, double ey, double ez, long born) {
    }

    private record Glow(LivingEntity target, long born) {
    }

    private static final List<Trail> TRAILS = new ArrayList<>();
    private static final List<Glow> GLOWS = new ArrayList<>();

    /** Everything that happens when the player hits something. */
    static void hit(LivingEntity e) {
        Config c = AzureVisuals.config;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (c.hitParticles) spawn(e);
        long now = System.currentTimeMillis();
        if (c.hitTrail && mc.player != null) {
            double yaw = Math.toRadians(mc.player.getYaw()), pitch = Math.toRadians(mc.player.getPitch());
            double fx = -Math.sin(yaw) * Math.cos(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
            TRAILS.add(new Trail(mc.player.getX() + fx * 0.6, mc.player.getEyeY() - 0.25, mc.player.getZ() + fz * 0.6,
                    e.getX(), e.getY() + e.getHeight() * 0.6, e.getZ(), now));
            while (TRAILS.size() > 6) TRAILS.remove(0);
        }
        if (c.hitGlow) {
            GLOWS.removeIf(g -> g.target() == e);
            GLOWS.add(new Glow(e, now));
            while (GLOWS.size() > 6) GLOWS.remove(0);
        }
    }

    private static void renderTrails(DrawContext ctx, MinecraftClient mc, long now) {
        TRAILS.removeIf(t -> now - t.born() > 450);
        int color = 0xFF000000 | Theme.rgb();
        for (Trail t : TRAILS) {
            double age = (now - t.born()) / 450.0;
            double head = Math.min(1.0, (now - t.born()) / 150.0);
            double tail = Math.max(0.0, (now - t.born() - 100) / 350.0);
            for (int i = 0; i <= 14; i++) {
                double f = tail + (head - tail) * (i / 14.0);
                if (head <= tail) break;
                float[] p = Projection.project(mc, t.sx() + (t.ex() - t.sx()) * f, t.sy() + (t.ey() - t.sy()) * f,
                        t.sz() + (t.ez() - t.sz()) * f, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
                if (p == null) continue;
                int r = Math.max(1, Math.round(p[2] * 0.04f * (0.5f + i / 14f)));
                float fade = (float) ((1.0 - age) * (0.35 + 0.65 * i / 14.0));
                ctx.fill((int) p[0] - r, (int) p[1] - r, (int) p[0] + r, (int) p[1] + r, Theme.fade(color, Math.max(0f, fade)));
            }
        }
    }

    private static void renderGlow(DrawContext ctx, MinecraftClient mc, long now) {
        GLOWS.removeIf(g -> now - g.born() > 1000);
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int color = 0xFF000000 | Theme.rgb();
        for (Glow g : GLOWS) {
            net.minecraft.util.math.Box b = g.target().getBoundingBox();
            double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
            float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
            boolean ok = true;
            for (double x : xs) for (double y : ys) for (double z : zs) {
                float[] p = Projection.project(mc, x, y, z, sw, sh);
                if (p == null) {
                    ok = false;
                    continue;
                }
                x0 = Math.min(x0, p[0]);
                y0 = Math.min(y0, p[1]);
                x1 = Math.max(x1, p[0]);
                y1 = Math.max(y1, p[1]);
            }
            if (!ok || x1 <= x0 || y1 <= y0) continue;
            float age = (now - g.born()) / 1000f;
            int col = Theme.fade(color, 1f - age);
            int a = (int) x0, b2 = (int) y0, c2 = (int) x1, d = (int) y1;
            int len = Math.max(4, Math.min(c2 - a, d - b2) / 3);
            int edge = Theme.fade(color, 0.45f * (1f - age));
            ctx.fill(a, b2, c2, b2 + 1, edge);
            ctx.fill(a, d - 1, c2, d, edge);
            ctx.fill(a, b2, a + 1, d, edge);
            ctx.fill(c2 - 1, b2, c2, d, edge);
            ctx.fill(a - 1, b2 - 1, a + len, b2 + 1, col);
            ctx.fill(a - 1, b2 - 1, a + 1, b2 + len, col);
            ctx.fill(c2 - len, b2 - 1, c2 + 1, b2 + 1, col);
            ctx.fill(c2 - 1, b2 - 1, c2 + 1, b2 + len, col);
            ctx.fill(a - 1, d - 1, a + len, d + 1, col);
            ctx.fill(a - 1, d - len, a + 1, d + 1, col);
            ctx.fill(c2 - len, d - 1, c2 + 1, d + 1, col);
            ctx.fill(c2 - 1, d - len, c2 + 1, d + 1, col);
        }
    }

    static void render(DrawContext ctx, MinecraftClient mc) {
        long now = System.currentTimeMillis();
        if (!TRAILS.isEmpty()) renderTrails(ctx, mc, now);
        if (!GLOWS.isEmpty()) renderGlow(ctx, mc, now);
        renderSprites(ctx, mc, now);
    }

    private static void renderSprites(DrawContext ctx, MinecraftClient mc, long now) {
        SPRITES.removeIf(s -> now - s.born() > 1000);
        if (SPRITES.isEmpty()) return;
        Config c = AzureVisuals.config;
        int type = Math.floorMod(c.particleType, NAMES.length);
        if (!isSprite(type)) return;
        int hue = hueStep(now);
        Identifier id;
        int size;
        if (type == CUSTOM) {
            if (dirty || texture == null || textureSize != c.drawSize || bakedHue != hue) bake(mc, hue);
            id = ID;
            size = textureSize;
        } else {
            bakeShape(mc, type - SHAPE_FIRST, hueShift(rgb(), hue), alphaPercent());
            id = SHAPE_ID;
            size = SHAPE_SIZE;
        }
        for (Sprite s : SPRITES) {
            double t = (now - s.born()) / 1000.0;
            float[] p = Projection.project(mc, s.x() + s.vx() * t, s.y() + s.vy() * t - 4 * t * t,
                    s.z() + s.vz() * t, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight());
            if (p == null) continue;
            double pulse = c.particleAnim ? 0.7 + 0.5 * Math.sin(t * 9 + s.vx() * 3) : 1.0;
            int span = (int) (Math.max(8, Math.min(48, Math.round(p[2] * 0.36f))) * (1.0 - t * 0.6) * pulse);
            if (span < 2) continue;
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, (int) p[0] - span / 2, (int) p[1] - span / 2, 0f, 0f,
                    span, span, size, size, size, size);
        }
    }
}
