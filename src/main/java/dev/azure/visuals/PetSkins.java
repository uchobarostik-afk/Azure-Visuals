package dev.azure.visuals;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Skins for the wolf pet: built-in "breeds" (recolored vanilla wolf texture) and PNG files the player puts into
 * config/azurevisuals/pets (64x32, same layout as the vanilla wolf texture).
 */
final class PetSkins {
    static final Identifier VANILLA = Identifier.ofVanilla("textures/entity/wolf/wolf.png");
    /** Built-in breeds: name, tint r/g/b (percent), spots (0 = none, otherwise chance in percent). */
    static final String[] BREEDS = {"Такса", "Мопс", "Корги", "Хаскі", "Далматин", "Лабрадор"};
    private static final int[][] TINT = {{150, 85, 55}, {215, 175, 120}, {230, 140, 55}, {120, 135, 160}, {235, 235, 235}, {225, 190, 95}};
    private static final int[] SPOTS = {0, 0, 0, 0, 16, 0};

    private static final Map<String, Identifier> CACHE = new ConcurrentHashMap<>();
    private static int[] base;

    private PetSkins() {
    }

    static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("azurevisuals").resolve("pets");
    }

    /** Keys of every skin: "" (vanilla), "breed:N" and "file:name.png". */
    static List<String> keys() {
        List<String> keys = new ArrayList<>();
        keys.add("");
        for (int i = 0; i < BREEDS.length; i++) keys.add("breed:" + i);
        try {
            Files.createDirectories(dir());
            try (Stream<Path> files = Files.list(dir())) {
                files.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".png")).sorted()
                        .forEach(p -> keys.add("file:" + p.getFileName()));
            }
        } catch (Exception ignored) {
        }
        return keys;
    }

    static String name(String key) {
        if (key.isEmpty()) return "Звичайний";
        if (key.startsWith("breed:")) {
            try {
                return BREEDS[Integer.parseInt(key.substring(6)) % BREEDS.length];
            } catch (Exception e) {
                return "Звичайний";
            }
        }
        return key.startsWith("file:") ? key.substring(5) : key;
    }

    /** Texture for the key, or null when the vanilla one should be used. */
    static Identifier get(String key) {
        if (key == null || key.isEmpty()) return null;
        Identifier cached = CACHE.get(key);
        if (cached != null) return cached;
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            int[] pixels = key.startsWith("breed:") ? breed(mc, Integer.parseInt(key.substring(6))) : file(key.substring(5));
            if (pixels == null) return null;
            NativeImageBackedTexture texture = new NativeImageBackedTexture("azurevisuals_pet", 64, 32, true);
            for (int i = 0; i < pixels.length; i++) texture.getImage().setColorArgb(i % 64, i / 64, pixels[i]);
            texture.upload();
            Identifier id = Identifier.of("azurevisuals", "textures/pets/" + Integer.toHexString(key.hashCode()) + ".png");
            mc.getTextureManager().registerTexture(id, texture);
            CACHE.put(key, id);
            return id;
        } catch (Exception e) {
            return null;
        }
    }

    /** Skin currently chosen in the settings (null means the vanilla wolf). */
    static Identifier current() {
        return get(AzureVisuals.config.petSkin);
    }

    /** Forget loaded skins, so files added or changed on disk are read again. */
    static void reload() {
        CACHE.clear();
    }

    private static int[] vanilla(MinecraftClient mc) throws Exception {
        if (base != null) return base;
        var resource = mc.getResourceManager().getResource(VANILLA);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().getInputStream()) {
            NativeImage image = NativeImage.read(in);
            if (image.getWidth() != 64 || image.getHeight() != 32) {
                image.close();
                return null;
            }
            int[] pixels = new int[64 * 32];
            for (int i = 0; i < pixels.length; i++) pixels[i] = image.getColorArgb(i % 64, i / 64);
            image.close();
            base = pixels;
        }
        return base;
    }

    private static int[] breed(MinecraftClient mc, int index) throws Exception {
        int[] src = vanilla(mc);
        if (src == null) return null;
        int b = Math.floorMod(index, BREEDS.length);
        int[] out = new int[src.length];
        for (int i = 0; i < src.length; i++) {
            int argb = src[i];
            int a = argb >>> 24;
            int r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
            r = Math.min(255, r * TINT[b][0] / 100);
            g = Math.min(255, g * TINT[b][1] / 100);
            bl = Math.min(255, bl * TINT[b][2] / 100);
            if (SPOTS[b] > 0 && a > 0) {
                int cell = ((i % 64) / 2) * 31 + ((i / 64) / 2) * 17;
                int h = (cell * 2654435761L) >>> 7 > 0 ? (int) (((cell * 2654435761L) >>> 7) % 100) : 0;
                if (h < SPOTS[b]) {
                    r = r / 5;
                    g = g / 5;
                    bl = bl / 5;
                }
            }
            out[i] = (a << 24) | (r << 16) | (g << 8) | bl;
        }
        return out;
    }

    private static int[] file(String name) throws Exception {
        Path path = dir().resolve(name).normalize();
        if (!path.startsWith(dir().normalize())) return null;
        try (InputStream in = Files.newInputStream(path)) {
            NativeImage image = NativeImage.read(in);
            try {
                if (image.getWidth() != 64 || image.getHeight() != 32) return null;
                int[] pixels = new int[64 * 32];
                for (int i = 0; i < pixels.length; i++) pixels[i] = image.getColorArgb(i % 64, i / 64);
                return pixels;
            } finally {
                image.close();
            }
        }
    }
}
