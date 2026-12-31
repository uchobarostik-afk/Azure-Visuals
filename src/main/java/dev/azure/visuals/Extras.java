package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class Extras {
    static final String[] SOUNDS = {"Вимкнено", "Досвід", "Аметист", "Стріла"};

    private record Note(String text, long start) {
    }

    private static final List<Note> NOTES = new ArrayList<>();
    private static final Set<String> WARNED = new HashSet<>();
    private static final Deque<Long> LEFT = new ArrayDeque<>();
    private static final Deque<Long> RIGHT = new ArrayDeque<>();
    private static boolean leftDown, rightDown;
    private static int combo;
    private static long lastHit;

    static boolean zooming;
    private static float zoom = 1f;
    private static float zoomLevel = 0.25f;

    public static float zoomTarget() {
        return zooming ? zoomLevel : 1f;
    }

    public static boolean scrollZoom(double amount) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!zooming || mc.currentScreen != null || amount == 0) return false;
        zoomLevel = Math.max(0.05f, Math.min(0.6f, zoomLevel * (amount > 0 ? 0.8f : 1.25f)));
        return true;
    }
    private static long zoomTime = System.nanoTime();

    static final String[] NOTIFY_SOUNDS = {"Вимкнено", "Тік", "Дзвіночок", "Досвід", "Рівень"};

    static void notifySound(MinecraftClient mc) {
        playNotify(mc, AzureVisuals.config.notifySound);
    }

    /** Plays one of the notice sounds by number, 0 is silent. */
    static void playNotify(MinecraftClient mc, int index) {
        Config c = AzureVisuals.config;
        if (mc.player == null || index <= 0) return;
        SoundEvent sound = switch (index) {
            case 1 -> SoundEvents.ENTITY_ARROW_HIT_PLAYER;
            case 2 -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case 3 -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            default -> SoundEvents.ENTITY_PLAYER_LEVELUP;
        };
        mc.player.playSound(sound, Math.max(0f, Math.min(1f, c.notifyVolume / 100f)), 1.1f);
    }

    static void notify(String text) {
        notify(text, -1);
    }

    /** Shows a notice. The sound is a number from NOTIFY_SOUNDS, -1 follows the common setting. */
    static void notify(String text, int sound) {
        text = Lang.t(text);
        MinecraftClient mc = MinecraftClient.getInstance();
        playNotify(mc, sound < 0 ? AzureVisuals.config.notifySound : sound);
        if (!AzureVisuals.config.notifications) {
            if (mc.player != null) mc.player.sendMessage(Lang.lit(text), true);
            return;
        }
        NOTES.add(new Note(text, System.currentTimeMillis()));
        if (NOTES.size() > 4) NOTES.remove(0);
    }

    static void renderNotes(DrawContext ctx) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        long now = System.currentTimeMillis();
        NOTES.removeIf(n -> now - n.start() > 3000);
        int y = ctx.getScaledWindowHeight() - 60;
        for (int i = NOTES.size() - 1; i >= 0; i--) {
            Note n = NOTES.get(i);
            long age = now - n.start();
            float t = Theme.ease(Math.min(age / 250f, (3000 - age) / 250f));
            int w = font.getWidth(n.text()) + 18;
            int x = ctx.getScaledWindowWidth() - (int) ((w + 6) * t);
            Theme.round(ctx, x, y, w, 20, 5, Theme.BG);
            ctx.fill(x + 5, y + 18, x + 5 + (int) ((w - 10) * (1f - age / 3000f)), y + 19, Theme.accent());
            ctx.drawText(font, n.text(), x + 9, y + 6, Theme.TEXT, true);
            y -= 24;
        }
    }

    static void tick(MinecraftClient mc) {
        if (mc.player == null) {
            WARNED.clear();
            combo = 0;
            return;
        }
        if (mc.player.hurtTime > 0 || System.currentTimeMillis() - lastHit > 3000) combo = 0;
        Set<String> expiring = new HashSet<>();
        for (StatusEffectInstance e : mc.player.getStatusEffects()) {
                if (!e.shouldShowIcon()) continue;
            if (e.isInfinite() || e.getDuration() > 200) continue;
            String name = e.getEffectType().value().getName().getString();
            expiring.add(name);
            if (WARNED.add(name)) notify(name + " закінчується");
        }
        WARNED.retainAll(expiring);
    }

    static void hit() {
        MinecraftClient mc = MinecraftClient.getInstance();
        combo++;
        lastHit = System.currentTimeMillis();
        playHitSound(mc);
    }

    static void playHitSound(MinecraftClient mc) {
        SoundEvent sound = switch (AzureVisuals.config.hitSound) {
            case 1 -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            case 2 -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case 3 -> SoundEvents.ENTITY_ARROW_HIT_PLAYER;
            default -> null;
        };
        if (sound != null && mc.player != null) mc.player.playSound(sound, 0.8f, 1.2f);
    }

    /** Called every frame, only counts clicks the player makes. */
    private static void countClicks(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        boolean left = mc.options.attackKey.isPressed();
        boolean right = mc.options.useKey.isPressed();
        if (left && !leftDown) LEFT.add(now);
        if (right && !rightDown) RIGHT.add(now);
        leftDown = left;
        rightDown = right;
        while (!LEFT.isEmpty() && now - LEFT.peek() > 1000) LEFT.poll();
        while (!RIGHT.isEmpty() && now - RIGHT.peek() > 1000) RIGHT.poll();
    }

    /** Clicks in the last second: left, then right. */
    static int[] cps(MinecraftClient mc) {
        countClicks(mc);
        return new int[]{LEFT.size(), RIGHT.size()};
    }

    static String combatLine(MinecraftClient mc) {
        countClicks(mc);
        return "CPS " + LEFT.size() + " | " + RIGHT.size() + "   Комбо " + combo;
    }

    public static float zoomFactor() {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - zoomTime) / 1_000_000_000f);
        zoomTime = now;
        if (!zooming) zoomLevel = 0.25f;
        float goal = zoomTarget();
        zoom += (goal - zoom) * Math.min(1f, dt * 12f);
        return zoom;
    }
}
