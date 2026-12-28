package dev.azure.visuals;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

/**
 * Round smooth minimap. Terrain colors are scanned a few rows per tick and the picture is
 * rebuilt only when the player has moved. Rotation is done by the GPU while drawing.
 */
public final class Minimap {
    static final int VIEW = 100;
    private static final int AREA = 144;          // scanned blocks per side
    private static final int ROWS_PER_TICK = 4;
    private static final int OUT = 192;           // texture resolution
    private static int lastBlocks;

    /** Blocks across the circle, chosen in the menu. */
    static int blocks() {
        int b = AzureVisuals.config.mapBlocks;
        return b < 24 ? 64 : Math.min(b, 112);
    }
    private static final int DARK = 0xFF11151C;

    private static final Identifier MAP = Identifier.of("azurevisuals", "minimap");
    private static final Identifier ME = Identifier.of("azurevisuals", "dot_me");
    private static final Identifier PIN = Identifier.of("azurevisuals", "dot_pin");
    private static final Identifier DOT = Identifier.of("azurevisuals", "dot_point");
    private static final Identifier[] CAT_DOTS = new Identifier[Waypoints.CAT_NAMES.length];
    private static final java.util.List<net.minecraft.entity.mob.MobEntity> MOBS = new java.util.ArrayList<>();
    private static long mobsAt = -100;
    private static final java.util.Map<String, Identifier> FACES = new java.util.HashMap<>();
    private static final String[] FACE_NAMES = {"zombie", "husk", "drowned", "zombie_villager", "skeleton", "stray",
            "wither_skeleton", "creeper", "spider", "cave_spider", "enderman", "pig", "cow", "mooshroom", "sheep",
            "chicken", "villager", "slime", "magma_cube", "witch", "blaze", "wolf", "piglin", "zombified_piglin"};

    private static void scanMobs(MinecraftClient mc, double radius) {
        long t = mc.world.getTime();
        if (t - mobsAt < 5 && t >= mobsAt) return;
        mobsAt = t;
        MOBS.clear();
        net.minecraft.util.math.Box box = mc.player.getBoundingBox().expand(radius, 24, radius);
        for (net.minecraft.entity.mob.MobEntity e : mc.world.getEntitiesByClass(net.minecraft.entity.mob.MobEntity.class,
                box, m -> m.isAlive() && !m.isInvisible())) {
            MOBS.add(e);
            if (MOBS.size() >= 64) break;
        }
    }

    private static void drawMobs(DrawContext ctx, MinecraftClient mc, float cx, float cy, float pixelsPerBlock,
                                 double cos, double sin, float limit, int shape) {
        Config c = AzureVisuals.config;
        scanMobs(mc, blocks() * 0.6);
        for (net.minecraft.entity.mob.MobEntity e : MOBS) {
            double dx = (e.getX() - mc.player.getX()) * pixelsPerBlock;
            double dz = (e.getZ() - mc.player.getZ()) * pixelsPerBlock;
            double sx = dx * cos - dz * sin;
            double sy = dx * sin + dz * cos;
            if (!insideShape(sx, sy, limit, shape)) continue;
            int px = Math.round((float) (cx + sx));
            int py = Math.round((float) (cy + sy));
            Identifier face = null;
            if (c.mapHeads) {
                String path = net.minecraft.registry.Registries.ENTITY_TYPE.getId(e.getType()).getPath();
                face = FACES.get(path);
            }
            if (face != null) {
                ctx.fill(px - 5, py - 5, px + 5, py + 5, 0xB0000000);
                ctx.drawTexture(RenderPipelines.GUI_TEXTURED, face, px - 4, py - 4, 0f, 0f, 8, 8, 8, 8, 8, 8);
            } else {
                boolean hostile = e instanceof net.minecraft.entity.mob.HostileEntity;
                int color = hostile ? 0xFFEF4444 : 0xFF4ADE80;
                ctx.fill(px - 3, py - 3, px + 3, py + 3, 0xFF000000);
                ctx.fill(px - 2, py - 2, px + 2, py + 2, color);
            }
        }
    }

    private static int[] front = new int[AREA * AREA];
    private static int[] back = new int[AREA * AREA];
    private static final int[] HEIGHTS = new int[AREA * AREA];
    private static final float[] OFF_X = new float[OUT * OUT];
    private static final float[] OFF_Y = new float[OUT * OUT];
    private static final int[] ALPHA = new int[OUT * OUT];
    private static NativeImageBackedTexture map;
    private static boolean dots, masked, dirty;
    private static int maskShape;
    private static int row, scanX, scanZ, frontX, frontZ, ticks;
    private static double composedX = 1e9, composedZ = 1e9;
    private static World scanned;
    private static boolean ready;

    static void tick(MinecraftClient mc) {
        if (!AzureVisuals.config.minimap || mc.world == null || mc.player == null) return;
        if (scanned != mc.world) {
            scanned = mc.world;
            ready = false;
            row = 0;
        }
        scan(mc);
        if (!ready || ++ticks % 3 != 0) return;
        double moved = Math.abs(mc.player.getX() - composedX) + Math.abs(mc.player.getZ() - composedZ);
        if (blocks() != lastBlocks || maskShape != AzureVisuals.config.mapShape) dirty = true;
        if (dirty || moved >= 0.3) compose(mc);
    }

    private static void scan(MinecraftClient mc) {
        if (row == 0) {
            scanX = mc.player.getBlockX();
            scanZ = mc.player.getBlockZ();
        }
        BlockPos.Mutable pos = new BlockPos.Mutable();
        BlockPos.Mutable below = new BlockPos.Mutable();
        boolean nether = mc.world.getRegistryKey() == World.NETHER
                || (AzureVisuals.config.mapCave && !mc.world.isSkyVisible(mc.player.getBlockPos()));
        for (int n = 0; n < ROWS_PER_TICK && row < AREA; n++, row++) {
            int z = scanZ - AREA / 2 + row;
            for (int col = 0; col < AREA; col++) {
                int x = scanX - AREA / 2 + col;
                int color = DARK;
                int y = 0;
                if (mc.world.getChunkManager().isChunkLoaded(x >> 4, z >> 4)) {
                    y = surface(mc, pos, x, z, nether);
                    pos.set(x, y, z);
                    BlockState state = mc.world.getBlockState(pos);
                    int rgb;
                    boolean fluid = false;
                    if (state.isOf(Blocks.LAVA)) {
                        rgb = 0xE8721C;
                        fluid = true;
                    } else if (state.isOf(Blocks.WATER)) {
                        int depth = 0;
                        for (int d = 1; d <= 12; d++) {
                            below.set(x, y - d, z);
                            if (!mc.world.getBlockState(below).isOf(Blocks.WATER)) break;
                            depth = d;
                        }
                        float k = 1f - depth / 12f * 0.6f;
                        rgb = (int) (0x3F * k) << 16 | (int) (0x76 * k) << 8 | (int) (0xE4 * k);
                        fluid = true;
                    } else {
                        rgb = state.getMapColor(mc.world, pos).color;
                    }
                    if (rgb != 0) {
                        float shade = 1f;
                        if (!fluid) {
                            float diff = 0f;
                            if (row > 0) diff += y - HEIGHTS[(row - 1) * AREA + col];
                            if (col > 0) diff += y - HEIGHTS[row * AREA + col - 1];
                            shade = Math.max(0.65f, Math.min(1.15f, 0.9f + diff * 0.05f));
                        }
                        int r = Math.min(255, (int) ((rgb >> 16 & 255) * shade));
                        int g = Math.min(255, (int) ((rgb >> 8 & 255) * shade));
                        int bl = Math.min(255, (int) ((rgb & 255) * shade));
                        color = 0xFF000000 | r << 16 | g << 8 | bl;
                    }
                }
                HEIGHTS[row * AREA + col] = y;
                back[row * AREA + col] = color;
            }
        }
        if (row >= AREA) {
            int[] swap = front;
            front = back;
            back = swap;
            frontX = scanX;
            frontZ = scanZ;
            ready = true;
            dirty = true;
            row = 0;
        }
    }

    private static int surface(MinecraftClient mc, BlockPos.Mutable pos, int x, int z, boolean nether) {
        if (!nether) return mc.world.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
        // the nether has a roof, so look for the floor near the player
        int start = mc.player.getBlockY() + 2;
        for (int y = start; y > start - 32; y--) {
            pos.set(x, y, z);
            if (!mc.world.getBlockState(pos).isAir()) return y;
        }
        return start - 32;
    }

    private static int cell(int x, int z) {
        if (x < 0 || z < 0 || x >= AREA || z >= AREA) return DARK;
        return front[z * AREA + x];
    }

    /** Blends the four nearest blocks so edges are not blocky. */
    private static int sample(float x, float z, float sharp) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        float fx = Math.max(0f, Math.min(1f, (x - x0 - 0.5f) * sharp + 0.5f));
        float fz = Math.max(0f, Math.min(1f, (z - z0 - 0.5f) * sharp + 0.5f));
        int a = cell(x0, z0), b = cell(x0 + 1, z0), c = cell(x0, z0 + 1), d = cell(x0 + 1, z0 + 1);
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            float top = (a >> shift & 255) * (1 - fx) + (b >> shift & 255) * fx;
            float bottom = (c >> shift & 255) * (1 - fx) + (d >> shift & 255) * fx;
            result |= (int) (top * (1 - fz) + bottom * fz) << shift;
        }
        return result;
    }

    private static void buildMask() {
        float radius = OUT / 2f;
        for (int py = 0; py < OUT; py++) {
            for (int px = 0; px < OUT; px++) {
                float dx = px + 0.5f - radius;
                float dy = py + 0.5f - radius;
                float distance = (float) Math.sqrt(dx * dx + dy * dy);
                int i = py * OUT + px;
                OFF_X[i] = dx;
                OFF_Y[i] = dy;
                int shape = AzureVisuals.config.mapShape;
                if (shape == 1) ALPHA[i] = 255;
                else if (shape == 2) {
                    float edge = radius - (Math.abs(dx) + Math.abs(dy));
                    ALPHA[i] = edge > 0 ? (int) (255 * Math.min(1f, edge / 1.5f)) : 0;
                } else ALPHA[i] = distance < radius ? (int) (255 * Math.min(1f, (radius - distance) / 1.5f)) : 0;
            }
        }
        maskShape = AzureVisuals.config.mapShape;
        masked = true;
    }

    private static void compose(MinecraftClient mc) {
        if (!masked || maskShape != AzureVisuals.config.mapShape) buildMask();
        if (map == null) {
            map = new NativeImageBackedTexture("azurevisuals_minimap", OUT, OUT, true);
            mc.getTextureManager().registerTexture(MAP, map);
        }
        composedX = mc.player.getX();
        composedZ = mc.player.getZ();
        dirty = false;
        lastBlocks = blocks();
        float scale = lastBlocks / (float) OUT;
        // the closer the zoom, the crisper the block edges
        float sharp = Math.max(1.8f, OUT / (float) lastBlocks * 0.9f);
        float centerX = (float) (composedX - frontX) + AREA / 2f - 0.5f;
        float centerZ = (float) (composedZ - frontZ) + AREA / 2f - 0.5f;
        for (int i = 0; i < OUT * OUT; i++) {
            int alpha = ALPHA[i];
            int argb = alpha == 0 ? 0 : alpha << 24 | sample(centerX + OFF_X[i] * scale, centerZ + OFF_Y[i] * scale, sharp);
            map.getImage().setColorArgb(i % OUT, i / OUT, argb);
        }
        map.upload();
    }

    private static float smooth(float edge) {
        return Math.max(0f, Math.min(1f, edge + 0.5f));
    }

    /** Anti-aliased dot with a white border, optionally with a view cone pointing up. */
    private static void createDot(MinecraftClient mc, Identifier id, int rgb, boolean cone) {
        int size = 64;
        NativeImageBackedTexture texture = new NativeImageBackedTexture(id.getPath(), size, size, true);
        float center = size / 2f;
        float outer = cone ? 11f : 28f;
        float inner = outer * 0.7f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = x + 0.5f - center;
                float dy = y + 0.5f - center;
                float distance = (float) Math.sqrt(dx * dx + dy * dy);
                int argb = 0;
                if (distance < outer + 0.5f) {
                    float mix = smooth(distance - inner);
                    int result = 0;
                    for (int shift = 0; shift <= 16; shift += 8) {
                        result |= (int) ((rgb >> shift & 255) * (1 - mix) + 255 * mix) << shift;
                    }
                    argb = (int) (255 * smooth(outer - distance)) << 24 | result;
                } else if (cone && dy < 0 && Math.abs(dx) < -dy * 0.65f && distance < center) {
                    int alpha = (int) (170 * (1f - (distance - outer) / (center - outer)));
                    argb = Math.max(0, alpha) << 24 | rgb;
                }
                texture.getImage().setColorArgb(x, y, argb);
            }
        }
        texture.upload();
        mc.getTextureManager().registerTexture(id, texture);
    }

    private static void image(DrawContext ctx, Identifier id, float x, float y, float angle, int size, int resolution) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().rotate(angle);
        ctx.getMatrices().translate(-size / 2f, -size / 2f);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, size, size,
                resolution, resolution, resolution, resolution);
        ctx.getMatrices().popMatrix();
    }

    static final int[] FRAME_COLORS = {0, 0xFFFFFFFF, 0xFF000000, 0xFFFFC400, 0xFFEF4444};
    static final String[] SHAPE_NAMES = {"Коло", "Квадрат", "Ромб"};
    static final String[] FRAME_NAMES = {"Акцент", "Білий", "Чорний", "Золотий", "Червоний"};

    static void render(DrawContext ctx, MinecraftClient mc, int x, int y) {
        render(ctx, mc, x, y, VIEW);
    }

    private static boolean insideShape(double sx, double sy, float r, int shape) {
        if (shape == 1) return Math.abs(sx) <= r && Math.abs(sy) <= r;
        if (shape == 2) return Math.abs(sx) + Math.abs(sy) <= r;
        return sx * sx + sy * sy <= r * r;
    }

    static void render(DrawContext ctx, MinecraftClient mc, int x, int y, int VIEW) {
        if (!ready) return;
        int shape = AzureVisuals.config.mapShape;
        if (!dots) {
            createDot(mc, ME, 0x2F80FF, true);
            createDot(mc, PIN, 0xFFC400, false);
            createDot(mc, DOT, 0x8B5CF6, false);
            for (int i = 0; i < CAT_DOTS.length; i++) {
                CAT_DOTS[i] = Identifier.of("azurevisuals", "dot_cat" + i);
                createDot(mc, CAT_DOTS[i], Waypoints.CAT_COLORS[i], false);
            }
            for (String name : FACE_NAMES) FACES.put(name, Identifier.of("azurevisuals", "textures/mobs/" + name + ".png"));
            dots = true;
        }
        float cx = x + VIEW / 2f;
        float cy = y + VIEW / 2f;
        boolean rotate = AzureVisuals.config.mapRotate && shape == 0;
        float yaw = mc.player.getYaw();
        // turns the north-up picture so that the view direction points up
        float angle = rotate ? (float) Math.toRadians(180f - yaw) : 0f;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);

        if (ready && map != null) image(ctx, MAP, cx, cy, angle, VIEW, OUT);
        else Theme.round(ctx, x, y, VIEW, VIEW, VIEW / 2, DARK);

        int frame = Math.floorMod(AzureVisuals.config.mapFrame, FRAME_COLORS.length);
        int ring = frame == 0 ? Theme.accent() : FRAME_COLORS[frame];
        float half = VIEW / 2f;
        if (shape == 1) {
            ctx.fill(x, y, x + VIEW, y + 2, ring);
            ctx.fill(x, y + VIEW - 2, x + VIEW, y + VIEW, ring);
            ctx.fill(x, y, x + 2, y + VIEW, ring);
            ctx.fill(x + VIEW - 2, y, x + VIEW, y + VIEW, ring);
        } else if (shape == 2) {
            for (int i = 0; i < VIEW; i++) {
                float t = i / (float) VIEW * 2f - 1f;
                int off = Math.round((1f - Math.abs(t)) * half);
                int px = Math.round(cx - half + i);
                ctx.fill(px, Math.round(cy) - off - 1, px + 1, Math.round(cy) - off + 1, ring);
                ctx.fill(px, Math.round(cy) + off - 1, px + 1, Math.round(cy) + off + 1, ring);
            }
        } else {
            for (int i = 0; i < 96; i++) {
                double a = Math.PI * 2 * i / 96;
                int px = Math.round((float) (cx + Math.cos(a) * (VIEW / 2f - 1)));
                int py = Math.round((float) (cy + Math.sin(a) * (VIEW / 2f - 1)));
                ctx.fill(px - 1, py - 1, px + 1, py + 1, ring);
            }
        }

        float pixelsPerBlock = VIEW / (float) blocks();
        float limit = VIEW / 2f - 6;
        if (AzureVisuals.config.mapMobs) drawMobs(ctx, mc, cx, cy, pixelsPerBlock, cos, sin, VIEW / 2f - 8, shape);
        for (Config.Waypoint w : Waypoints.here(mc)) {
            double dx = (w.x + 0.5 - mc.player.getX()) * pixelsPerBlock;
            double dz = (w.z + 0.5 - mc.player.getZ()) * pixelsPerBlock;
            double sx = dx * cos - dz * sin;
            double sy = dx * sin + dz * cos;
            if (!insideShape(sx, sy, limit, shape)) {
                double scale = 1.0;
                for (int k = 0; k < 12 && !insideShape(sx * scale, sy * scale, limit, shape); k++) scale *= 0.93;
                sx *= scale;
                sy *= scale;
            }
            image(ctx, w.pinned ? PIN : CAT_DOTS[Waypoints.cat(w)], (float) (cx + sx), (float) (cy + sy), 0f, w.pinned ? 8 : 6, 64);
        }

        image(ctx, ME, cx, cy, rotate ? 0f : (float) Math.toRadians(yaw - 180f), 28, 64);

        String[] labels = {"Пн", "Сх", "Пд", "Зх"};
        double[][] directions = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        float rim = VIEW / 2f - 7;
        for (int i = 0; i < 4; i++) {
            double sx = directions[i][0] * cos - directions[i][1] * sin;
            double sy = directions[i][0] * sin + directions[i][1] * cos;
            ctx.drawCenteredTextWithShadow(mc.textRenderer, labels[i], Math.round((float) (cx + sx * rim)),
                    Math.round((float) (cy + sy * rim)) - 4, i == 0 ? 0xFFFF6B6B : 0xFFFFFFFF);
        }
    }
}
