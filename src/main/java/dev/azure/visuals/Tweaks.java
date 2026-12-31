package dev.azure.visuals;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.world.LightType;

import java.util.Map;
import java.util.WeakHashMap;

/** Client-only world look, smooth animations and auto sprint. */
public final class Tweaks {
    static final String[] TIMES = {"Як на сервері", "Світанок", "День", "Захід сонця", "Ніч", "Свій"};
    private static final long[] TIME_VALUES = {0, 0, 6000, 12500, 18000};
    static final String[] WEATHER = {"Як на сервері", "Ясно", "Дощ / сніг", "Гроза"};
    static final String[] SKY_NAMES = {"Стандартне", "Блакитне", "Рожеве", "Фіолетове", "Помаранчеве", "Зелене", "Червоне",
            "Темно-синє", "Чорне", "Білий туман"};
    private static final int[] SKY_COLORS = {-1, 0x7EC8FF, 0xFF9EC8, 0xB28DFF, 0xFFB066, 0x8DE3A1, 0xFF6B6B, 0x0B1E4A,
            0x000000, 0xE8EEF5};
    static final String[] CLOUD_NAMES = {"Стандартні", "Білі", "Рожеві", "Фіолетові", "Золоті", "Зелені", "Червоні", "Сині",
            "Темні"};
    private static final int[] CLOUD_COLORS = {-1, 0xFFFFFF, 0xFFC0DD, 0xC8A8FF, 0xFFD98A, 0xB5F2C4, 0xFF8E8E, 0x8EB8FF,
            0x4A4A55};
    static final String[] STAR_NAMES = {"Як є", "Яскраві", "Завжди видно", "Сховані"};

    /** Own sky color as RGB, or -1 to keep the game's. Read by the world mixin, client side only. */
    public static int skyRgb() {
        Config c = AzureVisuals.config;
        return c == null ? -1 : SKY_COLORS[Math.floorMod(c.skyColor, SKY_COLORS.length)];
    }

    public static int cloudRgb() {
        Config c = AzureVisuals.config;
        return c == null ? -1 : CLOUD_COLORS[Math.floorMod(c.cloudColor, CLOUD_COLORS.length)];
    }

    /** New star brightness (0 to 1) for the chosen mode, or -1 to keep the game's value. */
    public static float starBrightness(float original) {
        Config c = AzureVisuals.config;
        if (c == null) return -1f;
        return switch (Math.floorMod(c.starMode, STAR_NAMES.length)) {
            case 1 -> Math.min(1f, original * 1.6f + (original > 0.02f ? 0.2f : 0f));
            case 2 -> 1f;
            case 3 -> 0f;
            default -> -1f;
        };
    }

    private static boolean weatherChanged, sprinting;
    private static float oldRain, oldThunder;
    private static float slot = -1;
    private static long slotTime = System.nanoTime();
    private static final Map<Screen, Long> OPENED = new WeakHashMap<>();

    private static int nvTicks;
    private static float nvLevel, nvPrev;
    private static boolean nvOurs;

    /** How bright our own night vision is right now (0 to 1), or -1 when the effect is not ours. */
    public static float nightVisionStrength(float tickProgress) {
        return nvOurs ? nvPrev + (nvLevel - nvPrev) * tickProgress : -1f;
    }

    /** Fullbright without a potion: a hidden effect that only exists on this client, faded in and out. */
    static void nightVisionTick(MinecraftClient mc) {
        if (mc.world == null || mc.player == null) {
            nvLevel = nvPrev = 0f;
            nvOurs = false;
            return;
        }
        int mode = Math.floorMod(AzureVisuals.config.nightVision, 3);
        StatusEffectInstance current = mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (current != null && current.shouldShowIcon()) { // a real potion or beacon
            nvLevel = nvPrev = 0f;
            nvOurs = false;
            return;
        }
        if (current == null) nvLevel = nvPrev = 0f; // gone after death or a world change
        boolean want = mode == 2;
        if (mode == 1) {
            net.minecraft.util.math.BlockPos pos = mc.player.getBlockPos();
            int block = mc.world.getLightLevel(LightType.BLOCK, pos);
            int sky = mc.world.getLightLevel(LightType.SKY, pos);
            long day = Math.floorMod(mc.world.getTimeOfDay(), 24000L);
            boolean night = day > 13000 && day < 23000;
            want = block < 8 && (sky < 8 || night);
        }
        float goal = want ? Math.max(10, Math.min(100, AzureVisuals.config.nvPower)) / 100f : 0f;
        nvPrev = nvLevel;
        nvLevel += Math.max(-0.06f, Math.min(0.06f, goal - nvLevel));
        if (want || (nvOurs && nvLevel > 0.001f)) {
            if (current == null || current.getDuration() < 400 || ++nvTicks >= 20) {
                nvTicks = 0;
                mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 1200, 0, false, false, false));
            }
            nvOurs = true;
        } else if (nvOurs) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            nvOurs = false;
        }
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (mc.world == null || mc.player == null) {
            weatherChanged = false;
            return;
        }
        int time = Math.floorMod(c.timeMode, TIMES.length);
        if (time != 0) mc.world.setTime(mc.world.getTime(), time == TIMES.length - 1 ? c.customTime : TIME_VALUES[time], false);

        int weather = Math.floorMod(c.weatherMode, WEATHER.length);
        if (weather != 0) {
            if (!weatherChanged) {
                oldRain = mc.world.getRainGradient(1f);
                oldThunder = mc.world.getThunderGradient(1f);
                weatherChanged = true;
            }
            mc.world.setRainGradient(weather >= 2 ? 1f : 0f);
            mc.world.setThunderGradient(weather == 3 ? 1f : 0f);
        } else if (weatherChanged) {
            mc.world.setRainGradient(oldRain);
            mc.world.setThunderGradient(oldThunder);
            weatherChanged = false;
        }

        // same effect as holding the sprint key while walking forward
        boolean sprint = c.autoSprint && mc.currentScreen == null && mc.options.forwardKey.isPressed();
        if (sprint) {
            mc.options.sprintKey.setPressed(true);
            sprinting = true;
        } else if (sprinting) {
            mc.options.sprintKey.setPressed(false);
            sprinting = false;
        }
    }

    static String clock(int ticks) {
        int minutes = (int) Math.round(((ticks + 6000) % 24000) * 60 / 1000.0) % 1440;
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    /** Accepts "18", "18:30" or "18.30". Returns false when the text is not a time. */
    static boolean setClock(String text) {
        String[] parts = text.trim().split("[:. ]");
        try {
            if (parts.length < 1 || parts.length > 2) return false;
            int hours = Integer.parseInt(parts[0]);
            int minutes = parts.length == 2 ? Integer.parseInt(parts[1]) : 0;
            if (hours < 0 || hours > 23 || minutes < 0 || minutes > 59) return false;
            Config c = AzureVisuals.config;
            c.customTime = (int) Math.round(((hours * 60 + minutes + 1440 - 360) % 1440) * 1000 / 60.0);
            c.timeMode = TIMES.length - 1;
            c.save();
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Pixels to move the hotbar selection frame from its real position. */
    public static int hotbarOffset() {
        MinecraftClient mc = MinecraftClient.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - slotTime) / 1_000_000_000f);
        slotTime = now;
        if (mc.player == null) return 0;
        int selected = mc.player.getInventory().getSelectedSlot();
        if (slot < 0 || !AzureVisuals.config.smoothHotbar) slot = selected;
        slot += (selected - slot) * Math.min(1f, dt * 18f);
        return Math.round((slot - selected) * 20f);
    }

    private static final Map<Screen, Long> CLOSING = new WeakHashMap<>();
    private static final Map<Screen, Boolean> CLOSE_DONE = new WeakHashMap<>();
    private static final float OPEN_TIME = 220_000_000f, CLOSE_TIME = 150_000_000f;

    /**
     * Called when a window is about to close. Returns true when the close is put off so the closing animation can play;
     * the window is then closed for real when the animation ends.
     */
    public static boolean delayClose(Screen screen) {
        if (!AzureVisuals.config.smoothInventory || CLOSE_DONE.containsKey(screen)) return false;
        CLOSING.putIfAbsent(screen, System.nanoTime());
        return true;
    }

    static void registerInventoryAnimation() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof HandledScreen<?>)) return;
            OPENED.putIfAbsent(screen, System.nanoTime());
            boolean[] pushed = {false};
            ScreenEvents.beforeRender(screen).register((s, ctx, mouseX, mouseY, delta) -> {
                long now = System.nanoTime();
                Long closeStart = CLOSING.get(s);
                float ease;
                float scale;
                float shift;
                if (closeStart != null) {
                    float u = (now - closeStart) / CLOSE_TIME;
                    if (u >= 1f) {
                        CLOSING.remove(s);
                        CLOSE_DONE.put(s, true);
                        s.close();
                        return;
                    }
                    ease = Theme.ease(u);
                    scale = 1f - 0.1f * ease;
                    shift = ease * 24f;
                } else {
                    float t = (now - OPENED.getOrDefault(s, 0L)) / OPEN_TIME;
                    if (!AzureVisuals.config.smoothInventory || t >= 1f) return;
                    ease = Theme.ease(t);
                    scale = 0.9f + 0.1f * ease;
                    shift = (1f - ease) * 24f;
                }
                if (!AzureVisuals.config.smoothInventory) return;
                pushed[0] = true;
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(s.width / 2f, s.height / 2f + shift);
                ctx.getMatrices().scale(scale, scale);
                ctx.getMatrices().translate(-s.width / 2f, -s.height / 2f);
            });
            ScreenEvents.afterRender(screen).register((s, ctx, mouseX, mouseY, delta) -> {
                if (pushed[0]) ctx.getMatrices().popMatrix();
                pushed[0] = false;
            });
        });
    }
}
