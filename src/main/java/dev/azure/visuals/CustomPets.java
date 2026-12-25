package dev.azure.visuals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Own pet models: Minecraft block models (.json) and Blockbench models (.bbmodel), plus a few built-in characters.
 * Nothing is registered in the game: the model is turned into quads and drawn with submitCustom on top of the
 * invisible helper entity from {@link Pets}. Everything is client-side.
 */
final class CustomPets {
    static final String[] MODES = {"Ходить", "Літає", "На плечі", "На голові"};
    static final String[] BUILTIN = {"Желейко", "Пінгвін", "Дракончик", "Робо-цуцик", "Привид"};
    private static final int MAX_CUBES = 600;
    private static final int MAX_TEX = 1024;

    // face order: north, east, south, west, up, down
    private static final String[] FACES = {"north", "east", "south", "west", "up", "down"};
    private static final float[][] NORMAL = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    static final class Cube {
        float[] from = new float[3], to = new float[3];
        float[] origin = new float[3], rot = new float[3];
        float[][] uv = new float[6][];
        int[] uvRot = new int[6];
    }

    static final class Node {
        String name = "";
        float[] origin = new float[3], rot = new float[3];
        final List<Node> kids = new ArrayList<>();
        final List<Cube> cubes = new ArrayList<>();
        int kind;
        float sign = 1f;
    }

    static final class Model {
        String name;
        Node root = new Node();
        float uvW = 16, uvH = 16;
        int[] px;
        int tw = 16, th = 16;
        int mode;
        boolean fit = true;
        boolean grouped;
        float cx, cz, minY, size = 12f;
        Identifier texture;
        int cubes;
    }

    private static final int HEAD = 1, LEG = 2, ARM = 3, WING = 4, TAIL = 5, EAR = 6;
    private static final Map<String, Model> CACHE = new HashMap<>();
    private static final Map<String, String> ERRORS = new HashMap<>();

    private CustomPets() {
    }

    static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("azurevisuals").resolve("pet_models");
    }

    // ---------------------------------------------------------------- list of models

    /** Keys: "builtin:N" and "file:name.json" / "file:name.bbmodel". */
    static List<String> keys() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < BUILTIN.length; i++) keys.add("builtin:" + i);
        try {
            Files.createDirectories(dir());
            try (Stream<Path> files = Files.list(dir())) {
                files.filter(p -> {
                    String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
                    return n.endsWith(".json") || n.endsWith(".bbmodel");
                }).sorted().forEach(p -> keys.add("file:" + p.getFileName()));
            }
        } catch (Exception ignored) {
        }
        return keys;
    }

    static String name(String key) {
        if (key != null && key.startsWith("acc:")) {
            try {
                return ACC[Integer.parseInt(key.substring(4)) % ACC.length];
            } catch (Exception e) {
                return ACC[0];
            }
        }
        if (key == null || key.isEmpty()) return BUILTIN[0];
        if (key.startsWith("builtin:")) {
            try {
                return BUILTIN[Integer.parseInt(key.substring(8)) % BUILTIN.length];
            } catch (Exception e) {
                return BUILTIN[0];
            }
        }
        return key.startsWith("file:") ? key.substring(5) : key;
    }

    static String error(String key) {
        return ERRORS.get(key);
    }

    static void reload() {
        CACHE.clear();
        ERRORS.clear();
    }

    static Model get(String key) {
        if (key == null || key.isEmpty()) key = "builtin:0";
        Model m = CACHE.get(key);
        if (m != null) return m;
        if (ERRORS.containsKey(key)) return null;
        try {
            if (key.startsWith("acc:")) m = accBuiltin(Integer.parseInt(key.substring(4)));
            else if (key.startsWith("builtin:")) m = builtin(Integer.parseInt(key.substring(8)));
            else if (key.startsWith("file:")) m = load(key.substring(5));
        } catch (Throwable t) {
            ERRORS.put(key, String.valueOf(t.getMessage()));
            return null;
        }
        if (m == null) {
            ERRORS.putIfAbsent(key, "?");
            return null;
        }
        CACHE.put(key, m);
        return m;
    }

    static Model current() {
        Model m = get(AzureVisuals.config.petModel);
        return m != null ? m : get("builtin:0");
    }

    // ---------------------------------------------------------------- import

    /** Copies chosen files into the models folder. Returns the key of the model that should be selected (or null). */
    static String importFiles(List<Path> paths) {
        String chosen = null;
        String selected = AzureVisuals.config.petModel;
        List<Path> pictures = new ArrayList<>();
        try {
            Files.createDirectories(dir());
        } catch (Exception ignored) {
        }
        for (Path p : paths) {
            try {
                String file = p.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
                String low = file.toLowerCase(Locale.ROOT);
                if (low.endsWith(".png")) {
                    pictures.add(p);
                    continue;
                }
                if (!low.endsWith(".json") && !low.endsWith(".bbmodel")) continue;
                if (Files.size(p) > 8 * 1024 * 1024) continue;
                Files.copy(p, dir().resolve(file), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                // a picture lying next to a model goes with it
                Path side = p.resolveSibling(baseName(p.getFileName().toString()) + ".png");
                if (Files.exists(side) && Files.size(side) < 4 * 1024 * 1024) {
                    Files.copy(side, dir().resolve(baseName(file) + ".png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                chosen = "file:" + file;
            } catch (Exception ignored) {
            }
        }
        for (Path p : pictures) {
            try {
                if (Files.size(p) > 4 * 1024 * 1024) continue;
                // a picture alone becomes the texture of the model that was just imported or is chosen now
                String base;
                if (chosen != null) base = baseName(chosen.substring(5));
                else if (selected != null && selected.startsWith("file:")) base = baseName(selected.substring(5));
                else base = baseName(p.getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_"));
                Files.copy(p, dir().resolve(base + ".png"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
            }
        }
        reload();
        return chosen;
    }

    private static String baseName(String file) {
        int dot = file.lastIndexOf('.');
        return dot > 0 ? file.substring(0, dot) : file;
    }

    /** Opens the system file dialog (several files allowed). Never blocks the game thread except on macOS. */
    static void pickFiles(java.util.function.Consumer<List<Path>> done) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Runnable job = () -> {
            List<Path> result = new ArrayList<>();
            try {
                Class<?> tiny = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs");
                Class<?> pb = Class.forName("org.lwjgl.PointerBuffer");
                java.lang.reflect.Method m = tiny.getMethod("tinyfd_openFileDialog", CharSequence.class, CharSequence.class,
                        pb, CharSequence.class, boolean.class);
                Object r = m.invoke(null, "Azure Visuals", dir().toAbsolutePath() + java.io.File.separator, null,
                        "Models and textures", Boolean.TRUE);
                if (r instanceof String s && !s.isEmpty()) {
                    for (String part : s.split("\\|")) if (!part.isBlank()) result.add(Path.of(part));
                }
            } catch (Throwable t) {
                mc.execute(() -> Extras.notify("Вікно вибору файлу недоступне: перетягни файл у це вікно"));
            }
            mc.execute(() -> done.accept(result));
        };
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
            job.run();
        } else {
            Thread t = new Thread(job, "azurevisuals-filedialog");
            t.setDaemon(true);
            t.start();
        }
    }

    // ---------------------------------------------------------------- loading

    private static Model load(String file) throws Exception {
        Path path = dir().resolve(file).normalize();
        if (!path.startsWith(dir().normalize()) || !Files.exists(path)) return null;
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        Model m = new Model();
        m.name = file;
        if (file.toLowerCase(Locale.ROOT).endsWith(".bbmodel")) parseBb(m, root);
        else parseJson(m, root);
        // a picture with the same name overrides the one inside the model
        Path png = dir().resolve(baseName(file) + ".png");
        if (Files.exists(png) && Files.size(png) < 4 * 1024 * 1024) readImage(m, Files.readAllBytes(png));
        if (m.px == null) fallbackTexture(m);
        finish(m);
        return m;
    }

    private static float[] arr(JsonObject o, String key, float... def) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return def;
        JsonArray a = o.getAsJsonArray(key);
        float[] r = new float[def.length];
        for (int i = 0; i < r.length; i++) r[i] = i < a.size() ? a.get(i).getAsFloat() : def[i];
        return r;
    }

    private static void parseJson(Model m, JsonObject root) {
        m.uvW = 16;
        m.uvH = 16;
        JsonArray elements = root.has("elements") ? root.getAsJsonArray("elements") : new JsonArray();
        List<Cube> cubes = new ArrayList<>();
        for (JsonElement e : elements) {
            if (cubes.size() >= MAX_CUBES) break;
            JsonObject o = e.getAsJsonObject();
            Cube c = new Cube();
            c.from = arr(o, "from", 0, 0, 0);
            c.to = arr(o, "to", 1, 1, 1);
            if (o.has("rotation") && o.get("rotation").isJsonObject()) {
                JsonObject r = o.getAsJsonObject("rotation");
                c.origin = arr(r, "origin", 8, 8, 8);
                String axis = r.has("axis") ? r.get("axis").getAsString() : "y";
                float angle = r.has("angle") ? r.get("angle").getAsFloat() : 0;
                c.rot[axis.equals("x") ? 0 : axis.equals("y") ? 1 : 2] = angle;
            }
            JsonObject faces = o.has("faces") && o.get("faces").isJsonObject() ? o.getAsJsonObject("faces") : new JsonObject();
            for (int i = 0; i < 6; i++) {
                if (!faces.has(FACES[i])) continue;
                JsonObject f = faces.getAsJsonObject(FACES[i]);
                c.uv[i] = f.has("uv") ? arr(f, "uv", 0, 0, 16, 16) : defaultUv(c, i);
                c.uvRot[i] = f.has("rotation") ? f.get("rotation").getAsInt() : 0;
            }
            cubes.add(c);
        }
        // groups (Blockbench exports them for Java models)
        boolean[] used = new boolean[cubes.size()];
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            for (JsonElement g : root.getAsJsonArray("groups")) {
                if (g.isJsonObject()) {
                    m.root.kids.add(jsonGroup(g.getAsJsonObject(), cubes, used));
                    m.grouped = true;
                }
            }
        }
        for (int i = 0; i < cubes.size(); i++) if (!used[i]) m.root.cubes.add(cubes.get(i));
        m.cubes = cubes.size();
        JsonObject res = root.has("texture_size") ? root : null;
        if (res != null) {
            float[] ts = arr(root, "texture_size", 16, 16);
            m.tw = Math.max(1, (int) ts[0]);
            m.th = Math.max(1, (int) ts[1]);
        }
    }

    private static Node jsonGroup(JsonObject g, List<Cube> cubes, boolean[] used) {
        Node n = new Node();
        n.name = g.has("name") ? g.get("name").getAsString() : "";
        n.origin = arr(g, "origin", 0, 0, 0);
        n.rot = arr(g, "rotation", 0, 0, 0);
        if (g.has("children") && g.get("children").isJsonArray()) {
            for (JsonElement ch : g.getAsJsonArray("children")) {
                if (ch.isJsonPrimitive()) {
                    int idx = ch.getAsInt();
                    if (idx >= 0 && idx < cubes.size() && !used[idx]) {
                        used[idx] = true;
                        n.cubes.add(cubes.get(idx));
                    }
                } else if (ch.isJsonObject()) {
                    n.kids.add(jsonGroup(ch.getAsJsonObject(), cubes, used));
                }
            }
        }
        return n;
    }

    private static float[] defaultUv(Cube c, int face) {
        float x0 = c.from[0], y0 = c.from[1], z0 = c.from[2], x1 = c.to[0], y1 = c.to[1], z1 = c.to[2];
        return switch (face) {
            case 0, 2 -> new float[]{x0, 16 - y1, x1, 16 - y0};
            case 1, 3 -> new float[]{z0, 16 - y1, z1, 16 - y0};
            default -> new float[]{x0, z0, x1, z1};
        };
    }

    private static void parseBb(Model m, JsonObject root) throws Exception {
        if (root.has("resolution") && root.get("resolution").isJsonObject()) {
            JsonObject r = root.getAsJsonObject("resolution");
            m.uvW = r.has("width") ? r.get("width").getAsFloat() : 16;
            m.uvH = r.has("height") ? r.get("height").getAsFloat() : 16;
        }
        // embedded picture
        if (root.has("textures") && root.get("textures").isJsonArray() && root.getAsJsonArray("textures").size() > 0) {
            JsonObject t = root.getAsJsonArray("textures").get(0).getAsJsonObject();
            if (t.has("source")) {
                String src = t.get("source").getAsString();
                int comma = src.indexOf(',');
                if (src.startsWith("data:") && comma > 0) {
                    readImage(m, Base64.getMimeDecoder().decode(src.substring(comma + 1)));
                }
            }
            if (!root.has("resolution") && t.has("uv_width")) {
                m.uvW = t.get("uv_width").getAsFloat();
                m.uvH = t.has("uv_height") ? t.get("uv_height").getAsFloat() : m.uvW;
            }
        }
        Map<String, Cube> byId = new HashMap<>();
        if (root.has("elements") && root.get("elements").isJsonArray()) {
            for (JsonElement e : root.getAsJsonArray("elements")) {
                if (byId.size() >= MAX_CUBES) break;
                JsonObject o = e.getAsJsonObject();
                String type = o.has("type") ? o.get("type").getAsString() : "cube";
                if (!type.equals("cube")) continue;
                Cube c = new Cube();
                c.from = arr(o, "from", 0, 0, 0);
                c.to = arr(o, "to", 1, 1, 1);
                float inflate = o.has("inflate") ? o.get("inflate").getAsFloat() : 0f;
                for (int i = 0; i < 3; i++) {
                    c.from[i] -= inflate;
                    c.to[i] += inflate;
                }
                c.origin = arr(o, "origin", 0, 0, 0);
                c.rot = arr(o, "rotation", 0, 0, 0);
                boolean box = o.has("box_uv") && o.get("box_uv").getAsBoolean();
                if (box) {
                    float[] off = arr(o, "uv_offset", 0, 0);
                    float w = c.to[0] - c.from[0] - 2 * inflate, h = c.to[1] - c.from[1] - 2 * inflate,
                            d = c.to[2] - c.from[2] - 2 * inflate;
                    float u = off[0], v = off[1];
                    c.uv[0] = new float[]{u + d, v + d, u + d + w, v + d + h};
                    c.uv[1] = new float[]{u, v + d, u + d, v + d + h};
                    c.uv[2] = new float[]{u + d + w + d, v + d, u + 2 * d + 2 * w, v + d + h};
                    c.uv[3] = new float[]{u + d + w, v + d, u + d + w + d, v + d + h};
                    c.uv[4] = new float[]{u + d, v, u + d + w, v + d};
                    c.uv[5] = new float[]{u + d + w, v + d, u + d + 2 * w, v};
                } else if (o.has("faces") && o.get("faces").isJsonObject()) {
                    JsonObject faces = o.getAsJsonObject("faces");
                    for (int i = 0; i < 6; i++) {
                        if (!faces.has(FACES[i]) || !faces.get(FACES[i]).isJsonObject()) continue;
                        JsonObject f = faces.getAsJsonObject(FACES[i]);
                        if (f.has("texture") && f.get("texture").isJsonNull()) continue; // hidden face
                        if (!f.has("uv")) continue;
                        c.uv[i] = arr(f, "uv", 0, 0, 0, 0);
                        c.uvRot[i] = f.has("rotation") ? f.get("rotation").getAsInt() : 0;
                    }
                }
                if (o.has("uuid")) byId.put(o.get("uuid").getAsString(), c);
            }
        }
        List<Cube> used = new ArrayList<>();
        if (root.has("outliner") && root.get("outliner").isJsonArray()) {
            for (JsonElement n : root.getAsJsonArray("outliner")) {
                if (n.isJsonPrimitive()) {
                    Cube c = byId.get(n.getAsString());
                    if (c != null && !used.contains(c)) {
                        used.add(c);
                        m.root.cubes.add(c);
                    }
                } else if (n.isJsonObject()) {
                    m.root.kids.add(bbGroup(n.getAsJsonObject(), byId, used));
                    m.grouped = true;
                }
            }
        }
        for (Cube c : byId.values()) if (!used.contains(c)) m.root.cubes.add(c);
        m.cubes = byId.size();
    }

    private static Node bbGroup(JsonObject g, Map<String, Cube> byId, List<Cube> used) {
        Node n = new Node();
        n.name = g.has("name") ? g.get("name").getAsString() : "";
        n.origin = arr(g, "origin", 0, 0, 0);
        n.rot = arr(g, "rotation", 0, 0, 0);
        if (g.has("children") && g.get("children").isJsonArray()) {
            for (JsonElement ch : g.getAsJsonArray("children")) {
                if (ch.isJsonPrimitive()) {
                    Cube c = byId.get(ch.getAsString());
                    if (c != null && !used.contains(c)) {
                        used.add(c);
                        n.cubes.add(c);
                    }
                } else if (ch.isJsonObject()) {
                    n.kids.add(bbGroup(ch.getAsJsonObject(), byId, used));
                }
            }
        }
        return n;
    }

    private static void readImage(Model m, byte[] data) throws Exception {
        NativeImage image = NativeImage.read(new ByteArrayInputStream(data));
        try {
            int w = image.getWidth(), h = image.getHeight();
            if (w < 1 || h < 1 || w > MAX_TEX || h > MAX_TEX) return;
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = image.getColorArgb(x, y);
            m.px = px;
            m.tw = w;
            m.th = h;
        } finally {
            image.close();
        }
    }

    private static void fallbackTexture(Model m) {
        m.tw = 16;
        m.th = 16;
        m.px = new int[256];
        for (int i = 0; i < 256; i++) m.px[i] = (((i % 16) / 4 + (i / 16) / 4) % 2 == 0) ? 0xFFD6D6D6 : 0xFFB4B4B4;
        if (m.uvW <= 0) m.uvW = 16;
    }

    /** Names of the parts decide how they move; also finds the size and the centre of the model. */
    private static void finish(Model m) {
        int[] counter = new int[8];
        classify(m.root, counter);
        Buf b = new Buf();
        build(m, b, new Ctx(), new Matrix4f());
        float minX = 1e9f, maxX = -1e9f, minY = 1e9f, maxY = -1e9f, minZ = 1e9f, maxZ = -1e9f;
        for (int i = 0; i < b.n; i += 8) {
            minX = Math.min(minX, b.a[i]);
            maxX = Math.max(maxX, b.a[i]);
            minY = Math.min(minY, b.a[i + 1]);
            maxY = Math.max(maxY, b.a[i + 1]);
            minZ = Math.min(minZ, b.a[i + 2]);
            maxZ = Math.max(maxZ, b.a[i + 2]);
        }
        if (b.n == 0) throw new IllegalStateException("empty");
        m.cx = (minX + maxX) / 2f;
        m.cz = (minZ + maxZ) / 2f;
        m.minY = minY;
        float ext = Math.max(maxY - minY, Math.max(maxX - minX, maxZ - minZ));
        m.size = ext <= 0 ? 12f : ext;
        if (hasKind(m.root, WING)) m.mode = 1;
        m.cubes = countCubes(m.root);
    }

    private static int countCubes(Node n) {
        int total = n.cubes.size();
        for (Node k : n.kids) total += countCubes(k);
        return total;
    }

    private static boolean hasKind(Node n, int kind) {
        if (n.kind == kind) return true;
        for (Node k : n.kids) if (hasKind(k, kind)) return true;
        return false;
    }

    private static void classify(Node n, int[] counter) {
        String s = n.name.toLowerCase(Locale.ROOT);
        int kind = 0;
        if (s.contains("head")) kind = HEAD;
        else if (s.contains("wing")) kind = WING;
        else if (s.contains("tail")) kind = TAIL;
        else if (s.contains("leg") || s.contains("foot") || s.contains("paw") || s.contains("feet")) kind = LEG;
        else if (s.contains("arm") || s.contains("hand") || s.contains("flipper")) kind = ARM;
        else if (s.contains("ear")) kind = EAR;
        n.kind = kind;
        if (kind != 0) {
            boolean left = s.contains("left") || s.startsWith("l_") || s.endsWith("_l");
            boolean right = s.contains("right") || s.startsWith("r_") || s.endsWith("_r");
            float sign = left ? 1f : right ? -1f : (counter[kind]++ % 2 == 0 ? 1f : -1f);
            if (s.contains("back") || s.contains("hind") || s.contains("rear")) sign = -sign;
            n.sign = sign;
        }
        for (Node k : n.kids) classify(k, counter);
    }

    // ---------------------------------------------------------------- geometry

    static final class Ctx {
        float t, phase, amp;
        boolean dance;
        int mode;
    }

    /** Flat list of vertices: x, y, z, nx, ny, nz, u, v. */
    static final class Buf {
        float[] a = new float[8 * 4 * 64];
        int n;

        void add(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if (n + 8 > a.length) a = java.util.Arrays.copyOf(a, a.length * 2);
            a[n++] = x;
            a[n++] = y;
            a[n++] = z;
            a[n++] = nx;
            a[n++] = ny;
            a[n++] = nz;
            a[n++] = u;
            a[n++] = v;
        }
    }

    private static void build(Model m, Buf out, Ctx ctx, Matrix4f base) {
        walk(m, m.root, base, ctx, out);
    }

    private static void walk(Model m, Node n, Matrix4f parent, Ctx ctx, Buf out) {
        Matrix4f mat = new Matrix4f(parent);
        boolean isRoot = n == m.root;
        if (!isRoot) {
            float[] anim = animation(n, ctx);
            mat.translate(n.origin[0], n.origin[1], n.origin[2]);
            mat.rotateZYX((float) Math.toRadians(n.rot[2]) + anim[2], (float) Math.toRadians(n.rot[1]) + anim[1],
                    (float) Math.toRadians(n.rot[0]) + anim[0]);
            mat.translate(-n.origin[0], -n.origin[1], -n.origin[2]);
        }
        for (Cube c : n.cubes) cube(m, c, mat, out);
        for (Node k : n.kids) walk(m, k, mat, ctx, out);
    }

    /** Extra rotation (radians, around x, y, z) of a named part: walking, flapping, dancing. */
    private static float[] animation(Node n, Ctx c) {
        float rx = 0, ry = 0, rz = 0;
        float swing = (float) Math.sin(c.phase * 0.6662f) * c.amp;
        switch (n.kind) {
            case LEG -> rx = c.dance ? n.sign * (float) Math.sin(c.t * 0.6f) * 0.7f : n.sign * swing * 1.1f;
            case ARM -> {
                rx = c.dance ? 0 : -n.sign * swing * 0.9f;
                if (c.dance) rz = n.sign * (1.1f + 0.5f * (float) Math.sin(c.t * 0.5f));
            }
            case WING -> {
                float k = c.mode == 1 ? 0.9f : c.dance ? 0.7f : 0.12f;
                rz = n.sign * (float) Math.sin(c.t * (c.mode == 1 ? 0.55f : 0.4f)) * k;
            }
            case TAIL -> ry = (float) Math.sin(c.t * (c.dance ? 0.7f : 0.25f)) * 0.45f;
            case HEAD -> {
                rx = (float) Math.sin(c.t * 0.1f) * 0.05f;
                if (c.dance) ry = (float) Math.sin(c.t * 0.5f) * 0.4f;
            }
            case EAR -> rz = n.sign * (float) Math.sin(c.t * 0.2f) * 0.1f;
            default -> {
            }
        }
        return new float[]{rx, ry, rz};
    }

    private static void cube(Model m, Cube c, Matrix4f parent, Buf out) {
        Matrix4f mat = new Matrix4f(parent);
        if (c.rot[0] != 0 || c.rot[1] != 0 || c.rot[2] != 0) {
            mat.translate(c.origin[0], c.origin[1], c.origin[2]);
            mat.rotateZYX((float) Math.toRadians(c.rot[2]), (float) Math.toRadians(c.rot[1]), (float) Math.toRadians(c.rot[0]));
            mat.translate(-c.origin[0], -c.origin[1], -c.origin[2]);
        }
        float x0 = Math.min(c.from[0], c.to[0]), x1 = Math.max(c.from[0], c.to[0]);
        float y0 = Math.min(c.from[1], c.to[1]), y1 = Math.max(c.from[1], c.to[1]);
        float z0 = Math.min(c.from[2], c.to[2]), z1 = Math.max(c.from[2], c.to[2]);
        // corners seen from outside: top-left, top-right, bottom-right, bottom-left
        float[][][] corner = {
                {{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}},
                {{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}},
                {{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}},
                {{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}},
                {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}},
                {{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}}};
        Vector3f p = new Vector3f();
        Vector3f nrm = new Vector3f();
        for (int f = 0; f < 6; f++) {
            float[] uv = c.uv[f];
            if (uv == null) continue;
            float[][] t = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[2], uv[3]}, {uv[0], uv[3]}};
            int shift = Math.floorMod(c.uvRot[f] / 90, 4);
            mat.transformDirection(nrm.set(NORMAL[f][0], NORMAL[f][1], NORMAL[f][2])).normalize();
            float nx = nrm.x, ny = nrm.y, nz = nrm.z;
            for (int i = 0; i < 4; i++) {
                float[] pos = corner[f][i];
                mat.transformPosition(p.set(pos[0], pos[1], pos[2]));
                float[] tc = t[(i + shift) % 4];
                out.add(p.x, p.y, p.z, nx, ny, nz, tc[0] / m.uvW, tc[1] / m.uvH);
            }
        }
    }

    // ---------------------------------------------------------------- drawing

    static Identifier texture(Model m) {
        if (m.texture != null) return m.texture;
        MinecraftClient mc = MinecraftClient.getInstance();
        NativeImageBackedTexture texture = new NativeImageBackedTexture("azurevisuals_pet_model", m.tw, m.th, true);
        for (int i = 0; i < m.px.length; i++) texture.getImage().setColorArgb(i % m.tw, i / m.tw, m.px[i]);
        texture.upload();
        Identifier id = Identifier.of("azurevisuals", "textures/petmodel/" + Integer.toHexString(System.identityHashCode(m)) + ".png");
        mc.getTextureManager().registerTexture(id, texture);
        m.texture = id;
        return id;
    }

    /** Called instead of the wolf renderer for the custom pet. */
    static void render(LivingEntityRenderState st, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        Config c = AzureVisuals.config;
        Model m = current();
        if (m == null) return;
        Identifier id = texture(m);
        Ctx ctx = new Ctx();
        ctx.t = st.age;
        ctx.phase = st.limbSwingAnimationProgress;
        ctx.amp = Math.min(1f, st.limbSwingAmplitude * 1.6f);
        ctx.mode = Math.floorMod(c.petMode, MODES.length);
        ctx.dance = c.petDance && (ctx.mode != 0 || st.limbSwingAmplitude < 0.05f);
        float bob;
        if (ctx.dance) bob = Math.abs((float) Math.sin(ctx.t * 0.4f)) * 1.6f;
        else if (ctx.mode == 1) bob = (float) Math.sin(ctx.t * 0.12f) * 0.8f;
        else bob = ctx.amp * Math.abs((float) Math.sin(ctx.phase * 0.6662f)) * (m.grouped ? 0.4f : 1.4f);
        Matrix4f base = new Matrix4f().translate(-m.cx, -m.minY + bob, -m.cz);
        if (!m.grouped && ctx.amp > 0.05f) {
            base.translate(m.cx, 0, m.cz).rotateZ((float) Math.sin(ctx.phase * 0.6662f) * 0.08f * ctx.amp)
                    .translate(-m.cx, 0, -m.cz);
        }
        Buf buf = new Buf();
        build(m, buf, ctx, base);
        float scale = Math.max(0.2f, Math.min(3f, c.petScale / 100f));
        if (ctx.mode >= 2) scale *= 0.5f;
        float unit = m.fit ? 12.8f / m.size : 1f;
        float k = unit * scale / 16f;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - st.bodyYaw));
        matrices.scale(k, k, k);
        int light = st.light;
        float[] data = buf.a;
        int count = buf.n;
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(id), (entry, vc) -> {
            for (int i = 0; i < count; i += 8) {
                vc.vertex(entry, data[i], data[i + 1], data[i + 2])
                        .color(255, 255, 255, 255)
                        .texture(data[i + 6], data[i + 7])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(light)
                        .normal(entry, data[i + 3], data[i + 4], data[i + 5]);
            }
        });
        matrices.pop();
    }

    // ---------------------------------------------------------------- built-in characters

    private static final int[] PALETTE = {0xF4F4F4, 0x202020, 0x5BC25B, 0x2F7F3F, 0xF59A23, 0xD84040, 0x4A7BD8, 0x8FC8F0,
            0x9AA0A6, 0x555B61, 0xF5DA4A, 0x8E5BD0, 0xF29AC2, 0x8B5A2B, 0x3FBFAF, 0xF6E7C8};

    private static Cube box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        Cube c = new Cube();
        c.from = new float[]{x0, y0, z0};
        c.to = new float[]{x1, y1, z1};
        float u = (color % 4) * 4 + 1, v = (color / 4) * 4 + 1;
        for (int i = 0; i < 6; i++) c.uv[i] = new float[]{u, v, u + 2, v + 2};
        return c;
    }

    private static Node part(Node parent, String name, float ox, float oy, float oz, Cube... cubes) {
        Node n = new Node();
        n.name = name;
        n.origin = new float[]{ox, oy, oz};
        for (Cube c : cubes) n.cubes.add(c);
        parent.kids.add(n);
        return n;
    }

    private static Model builtin(int index) {
        Model m = new Model();
        m.fit = false;
        m.grouped = true;
        m.uvW = 16;
        m.uvH = 16;
        m.tw = 16;
        m.th = 16;
        m.px = new int[256];
        for (int i = 0; i < 256; i++) m.px[i] = 0xFF000000 | PALETTE[((i % 16) / 4) + ((i / 16) / 4) * 4];
        Node r = m.root;
        switch (Math.floorMod(index, BUILTIN.length)) {
            case 0 -> { // jelly
                m.name = BUILTIN[0];
                m.grouped = false;
                r.cubes.add(box(-4, 0, -4, 4, 7, 4, 2));
                r.cubes.add(box(-3, 4, -4.3f, -1, 6, -4, 1));
                r.cubes.add(box(1, 4, -4.3f, 3, 6, -4, 1));
                r.cubes.add(box(-1, 2, -4.3f, 1, 3, -4, 3));
            }
            case 1 -> { // penguin
                m.name = BUILTIN[1];
                r.cubes.add(box(-3, 3, -2.5f, 3, 11, 2.5f, 1));
                r.cubes.add(box(-2, 4, -2.7f, 2, 9.5f, -2.5f, 0));
                part(r, "head", 0, 11, 0, box(-2.5f, 11, -2.5f, 2.5f, 15, 2.5f, 1), box(-1, 12, -3.6f, 1, 13, -2.5f, 4),
                        box(-1.8f, 13, -2.7f, -0.8f, 14, -2.5f, 0), box(0.8f, 13, -2.7f, 1.8f, 14, -2.5f, 0));
                part(r, "arm_left", 3, 10, 0, box(3, 5, -1, 4, 10, 1, 1));
                part(r, "arm_right", -3, 10, 0, box(-4, 5, -1, -3, 10, 1, 1));
                part(r, "leg_left", 1.5f, 3, 0, box(0.3f, 0, -2.5f, 2.7f, 1.5f, 0.5f, 4));
                part(r, "leg_right", -1.5f, 3, 0, box(-2.7f, 0, -2.5f, -0.3f, 1.5f, 0.5f, 4));
                m.mode = 0;
            }
            case 2 -> { // dragon
                m.name = BUILTIN[2];
                r.cubes.add(box(-2.5f, 4, -4, 2.5f, 9, 4, 2));
                part(r, "head", 0, 8, -4, box(-2, 7, -8, 2, 11, -4, 2), box(-1, 7, -10, 1, 9, -8, 3),
                        box(-2.1f, 9.5f, -7, -1.2f, 10.5f, -6, 10), box(1.2f, 9.5f, -7, 2.1f, 10.5f, -6, 10),
                        box(-1.5f, 11, -6, -0.5f, 13, -5, 0), box(0.5f, 11, -6, 1.5f, 13, -5, 0));
                part(r, "wing_left", 2.5f, 8, -1, box(2.5f, 8, -3, 10, 8.6f, 4, 14));
                part(r, "wing_right", -2.5f, 8, -1, box(-10, 8, -3, -2.5f, 8.6f, 4, 14));
                part(r, "tail", 0, 6, 4, box(-1, 5, 4, 1, 7, 9, 2), box(-0.5f, 5.5f, 9, 0.5f, 6.5f, 12, 3));
                part(r, "leg_front_left", 1.5f, 4, -2.5f, box(0.8f, 0, -3.5f, 2.4f, 4, -1.8f, 3));
                part(r, "leg_front_right", -1.5f, 4, -2.5f, box(-2.4f, 0, -3.5f, -0.8f, 4, -1.8f, 3));
                part(r, "leg_back_left", 1.5f, 4, 2.5f, box(0.8f, 0, 1.8f, 2.4f, 4, 3.5f, 3));
                part(r, "leg_back_right", -1.5f, 4, 2.5f, box(-2.4f, 0, 1.8f, -0.8f, 4, 3.5f, 3));
                m.mode = 1;
            }
            case 3 -> { // robot
                m.name = BUILTIN[3];
                r.cubes.add(box(-3, 5, -5, 3, 10, 5, 8));
                part(r, "head", 0, 9, -5, box(-2.5f, 8, -9, 2.5f, 13, -4, 9), box(-1.8f, 10.5f, -9.2f, -0.8f, 11.5f, -9, 6),
                        box(0.8f, 10.5f, -9.2f, 1.8f, 11.5f, -9, 6), box(-0.3f, 13, -7, 0.3f, 15.5f, -6.4f, 5));
                part(r, "leg_front_left", 2, 5, -3.5f, box(1, 0, -4.5f, 3, 5, -2.5f, 9));
                part(r, "leg_front_right", -2, 5, -3.5f, box(-3, 0, -4.5f, -1, 5, -2.5f, 9));
                part(r, "leg_back_left", 2, 5, 3.5f, box(1, 0, 2.5f, 3, 5, 4.5f, 9));
                part(r, "leg_back_right", -2, 5, 3.5f, box(-3, 0, 2.5f, -1, 5, 4.5f, 9));
                part(r, "tail", 0, 9, 5, box(-0.4f, 9, 5, 0.4f, 12, 5.8f, 5));
                m.mode = 0;
            }
            default -> { // ghost
                m.name = BUILTIN[4];
                r.cubes.add(box(-3, 2, -3, 3, 10, 3, 0));
                r.cubes.add(box(-3, 0, -3, 3, 2, 3, 15));
                r.cubes.add(box(-2, 6, -3.2f, -0.8f, 8, -3, 1));
                r.cubes.add(box(0.8f, 6, -3.2f, 2, 8, -3, 1));
                r.cubes.add(box(-1, 3.5f, -3.2f, 1, 5, -3, 1));
                part(r, "arm_left", 3, 7, 0, box(3, 5, -1, 6, 7, 1, 0));
                part(r, "arm_right", -3, 7, 0, box(-6, 5, -1, -3, 7, 1, 0));
                m.mode = 1;
            }
        }
        finish(m);
        return m;
    }

    // ---------------------------------------------------------------- accessories on the player

    static final String[] ACC = {"Німб", "Циліндр", "Крила", "Рюкзак", "Корона"};
    static final String[] ACC_SLOTS = {"На голові", "Над головою", "На спині"};

    /** Built-in accessories first, then the files of the model folder. */
    static List<String> accKeys() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < ACC.length; i++) keys.add("acc:" + i);
        for (String k : keys()) if (k.startsWith("file:")) keys.add(k);
        return keys;
    }

    static int accSuggestedSlot(String key) {
        if (key == null || !key.startsWith("acc:")) return 0;
        return switch (key) {
            case "acc:0" -> 1;
            case "acc:2", "acc:3" -> 2;
            default -> 0;
        };
    }

    static Model accCurrent() {
        String key = AzureVisuals.config.accModel;
        Model m = get(key == null || key.isEmpty() ? "acc:0" : key);
        return m != null ? m : get("acc:0");
    }

    private static Model accBuiltin(int index) {
        Model m = new Model();
        m.grouped = true;
        m.uvW = 16;
        m.uvH = 16;
        m.tw = 16;
        m.th = 16;
        m.px = new int[256];
        for (int i = 0; i < 256; i++) m.px[i] = 0xFF000000 | PALETTE[((i % 16) / 4) + ((i / 16) / 4) * 4];
        Node r = m.root;
        switch (Math.floorMod(index, ACC.length)) {
            case 0 -> { // halo
                m.name = ACC[0];
                r.cubes.add(box(-5, 0, -5, 5, 1, -3.5f, 10));
                r.cubes.add(box(-5, 0, 3.5f, 5, 1, 5, 10));
                r.cubes.add(box(-5, 0, -3.5f, -3.5f, 1, 3.5f, 10));
                r.cubes.add(box(3.5f, 0, -3.5f, 5, 1, 3.5f, 10));
            }
            case 1 -> { // top hat
                m.name = ACC[1];
                r.cubes.add(box(-6, 0, -6, 6, 1, 6, 1));
                r.cubes.add(box(-4, 1, -4, 4, 10, 4, 1));
                r.cubes.add(box(-4.2f, 1, -4.2f, 4.2f, 3, 4.2f, 5));
            }
            case 2 -> { // wings
                m.name = ACC[2];
                part(r, "wing_left", 1, 6, 0, box(1, 0, 0, 10, 12, 0.8f, 0), box(8, 9, 0, 14, 14, 0.8f, 0),
                        box(1, 0, 0.8f, 6, 5, 1.2f, 15));
                part(r, "wing_right", -1, 6, 0, box(-10, 0, 0, -1, 12, 0.8f, 0), box(-14, 9, 0, -8, 14, 0.8f, 0),
                        box(-6, 0, 0.8f, -1, 5, 1.2f, 15));
            }
            case 3 -> { // backpack
                m.name = ACC[3];
                r.cubes.add(box(-4, 0, 0, 4, 10, 4, 13));
                r.cubes.add(box(-4.2f, 6, 3.8f, 4.2f, 10.2f, 5, 4));
                r.cubes.add(box(-1, 6.5f, 5, 1, 8, 5.6f, 10));
                r.cubes.add(box(-4.4f, 1, 0.5f, -4, 7, 3.5f, 8));
                r.cubes.add(box(4, 1, 0.5f, 4.4f, 7, 3.5f, 8));
            }
            default -> { // crown
                m.name = ACC[4];
                r.cubes.add(box(-5, 0, -5, 5, 3, 5, 10));
                for (int i = -1; i <= 1; i++) {
                    r.cubes.add(box(i * 3.2f - 1, 3, -5, i * 3.2f + 1, 6, -3, 10));
                    r.cubes.add(box(i * 3.2f - 1, 3, 3, i * 3.2f + 1, 6, 5, 10));
                }
                r.cubes.add(box(-1, 1, -5.3f, 1, 2.2f, -5, 5));
            }
        }
        finish(m);
        return m;
    }

    /** Draws the chosen accessory on the player (only the own player, only in the third person view). */
    static void renderAccessory(LivingEntityRenderState st, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        Config c = AzureVisuals.config;
        Model m = accCurrent();
        if (m == null || st.invisible) return;
        if (!(st.pose == net.minecraft.entity.EntityPose.STANDING || st.pose == net.minecraft.entity.EntityPose.CROUCHING)) return;
        Identifier id = texture(m);
        int slot = Math.floorMod(c.accSlot, ACC_SLOTS.length);
        Ctx ctx = new Ctx();
        ctx.t = st.age;
        ctx.phase = st.limbSwingAnimationProgress;
        ctx.amp = 0;
        ctx.mode = 0;
        ctx.dance = false;
        Matrix4f base = new Matrix4f().translate(-m.cx, -m.minY, -m.cz);
        Buf buf = new Buf();
        build(m, buf, ctx, base);
        float scale = Math.max(0.3f, Math.min(3f, c.accScale / 100f));
        float k = 0.5f * scale / m.size;
        float crouch = st.sneaking ? 0.2f : 0f;
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0F - st.bodyYaw));
        switch (slot) {
            case 0 -> {
                matrices.translate(0, 1.406f - crouch, st.sneaking ? -0.1f : 0f);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-st.relativeHeadYaw));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-st.pitch));
                matrices.translate(0, 0.44f, 0);
            }
            case 1 -> {
                matrices.translate(0, 1.95f - crouch + (float) Math.sin(st.age * 0.08f) * 0.03f, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(st.age * 2f));
            }
            default -> matrices.translate(0, 0.72f - crouch, 0.12f + 0.5f * scale * 0.2f);
        }
        matrices.scale(k, k, k);
        int light = st.light;
        float[] data = buf.a;
        int count = buf.n;
        queue.submitCustom(matrices, RenderLayers.entityCutoutNoCull(id), (entry, vc) -> {
            for (int i = 0; i < count; i += 8) {
                vc.vertex(entry, data[i], data[i + 1], data[i + 2])
                        .color(255, 255, 255, 255)
                        .texture(data[i + 6], data[i + 7])
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(light)
                        .normal(entry, data[i + 3], data[i + 4], data[i + 5]);
            }
        });
        matrices.pop();
    }

    /** Behaviour suggested by the model, used when it is chosen in the list. */
    static int suggestedMode(String key) {
        Model m = get(key);
        return m == null ? 0 : m.mode;
    }
}
