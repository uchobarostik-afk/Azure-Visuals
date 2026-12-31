package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Timers, pickup log, kill counter and ping graph. */
public final class More {
    record Timer(String name, long end) {
    }

    record Pickup(Item item, int count, long time) {
    }

    static final List<Timer> TIMERS = new ArrayList<>();
    private static final List<Pickup> PICKUPS = new ArrayList<>();
    private static final Map<Item, Integer> LAST = new HashMap<>();
    private static final int[] PING = new int[60];
    private static int pingIndex, ticks;
    static int pickupKey = org.lwjgl.glfw.GLFW.GLFW_KEY_P;

    static int kills, deaths, streak, bestStreak;
    private static LivingEntity attacked;
    private static int attackedAge;
    private static boolean wasDead;
    private static float sprint = 1f;
    private static String[] portalLines;
    private static long portalUntil;
    private static final boolean[] WARNED = new boolean[9];
    private static final boolean[] LOW = new boolean[9];

    static void portal(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        int x = mc.player.getBlockX();
        int y = mc.player.getBlockY();
        int z = mc.player.getBlockZ();
        var key = mc.world.getRegistryKey();
        if (key == net.minecraft.world.World.OVERWORLD) {
            portalLines = new String[]{"Верхній світ → Незер", "Портал там: " + Math.floorDiv(x, 8) + " " + y + " " + Math.floorDiv(z, 8),
                    "Шукай у радіусі 16 блоків"};
        } else if (key == net.minecraft.world.World.NETHER) {
            portalLines = new String[]{"Незер → Верхній світ", "Портал там: " + x * 8 + " " + y + " " + z * 8,
                    "Шукай у радіусі 128 блоків"};
        } else {
            portalLines = new String[]{"Тут немає порталів між світами"};
        }
        portalUntil = System.currentTimeMillis() + 8000;
    }

    static void attacked(LivingEntity entity) {
        attacked = entity;
        attackedAge = 0;
    }

    public static float sprintFactor(MinecraftClient mc) {
        boolean on = AzureVisuals.config != null && AzureVisuals.config.sprintFov && mc.player != null && mc.player.isSprinting();
        sprint += ((on ? 1.06f : 1f) - sprint) * 0.08f;
        return sprint;
    }

    static void tick(MinecraftClient mc) {
        Updater.tick();
        Config c = AzureVisuals.config;
        if (mc.player == null || mc.world == null) return;
        ticks++;
        long now = System.currentTimeMillis();

        for (int i = TIMERS.size() - 1; i >= 0; i--) {
            if (now >= TIMERS.get(i).end()) {
                Extras.notify("Таймер: " + TIMERS.get(i).name());
                if (c.notifySound <= 0) mc.player.playSound(net.minecraft.sound.SoundEvents.ENTITY_PLAYER_LEVELUP, 0.7f, 1f);
                TIMERS.remove(i);
            }
        }

        if (c.killStats || c.killSound > 0 || c.killFx) {
            if (attacked != null) {
                attackedAge++;
                if (attacked.isDead() || attacked.getHealth() <= 0f) {
                    kills++;
                    KillSound.play(mc);
                    Fx.kill(attacked);
                    streak++;
                    bestStreak = Math.max(bestStreak, streak);
                    attacked = null;
                } else if (attackedAge > 100 || attacked.isRemoved()) {
                    attacked = null;
                }
            }
            boolean dead = mc.player.isDead() || mc.player.getHealth() <= 0f;
            if (dead && !wasDead) {
                deaths++;
                streak = 0;
            }
            wasDead = dead;
        }

        if (ticks % 20 == 0 && c.hotbarWarn) {
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = mc.player.getInventory().getStack(slot);
                boolean low = stack.isDamageable() && stack.getMaxDamage() > 0
                        && (stack.getMaxDamage() - stack.getDamage()) / (float) stack.getMaxDamage() <= 0.1f;
                LOW[slot] = low;
                if (low && !WARNED[slot]) {
                    WARNED[slot] = true;
                    Extras.notify(stack.getName().getString() + ": мало міцності");
                } else if (!low) {
                    WARNED[slot] = false;
                }
            }
        }
        if (ticks % 10 == 0) {
            if (c.speedGraph) {
                PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                        : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
                PING[pingIndex++ % PING.length] = entry == null ? 0 : entry.getLatency();
            }
            if (c.pickupLog) trackPickups(mc, now);
        }
    }

    private static void trackPickups(MinecraftClient mc, long now) {
        Map<Item, Integer> current = new HashMap<>();
        for (int i = 0; i < 36; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty()) current.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        if (!LAST.isEmpty() && mc.currentScreen == null) {
            for (Map.Entry<Item, Integer> e : current.entrySet()) {
                int gained = e.getValue() - LAST.getOrDefault(e.getKey(), 0);
                if (gained > 0) PICKUPS.add(new Pickup(e.getKey(), gained, now));
            }
        }
        LAST.clear();
        LAST.putAll(current);
        PICKUPS.removeIf(p -> now - p.time() > 5 * 60_000L);
    }

    static void render(DrawContext ctx, MinecraftClient mc, boolean editing) {
        Config c = AzureVisuals.config;
        TextRenderer font = mc.textRenderer;
        int sh = ctx.getScaledWindowHeight();
        long now = System.currentTimeMillis();

        if (c.userTimers && (!TIMERS.isEmpty() || editing)) {
            List<String> lines = new ArrayList<>();
            for (Timer t : TIMERS) {
                long left = Math.max(0, (t.end() - now) / 1000);
                lines.add(t.name() + "  " + left / 60 + ":" + String.format("%02d", left % 60));
            }
            if (lines.isEmpty()) lines.add("Таймери");
            box(ctx, font, "usertimers", 6, sh / 2 + 30, lines, 0xFFFFD84A);
        }

        if (portalLines != null && System.currentTimeMillis() < portalUntil) {
            java.util.List<String> lines = java.util.Arrays.asList(portalLines);
            box(ctx, font, "portal", ctx.getScaledWindowWidth() / 2 - 70, 40, lines, 0xFFC084FC);
        }

        Hud.closeScaled(ctx);
        if (c.hotbarWarn && mc.player != null && (System.currentTimeMillis() / 400) % 2 == 0) {
            int left = ctx.getScaledWindowWidth() / 2 - 90;
            for (int slot = 0; slot < 9; slot++) {
                if (LOW[slot]) ctx.drawText(font, "!", left + slot * 20 + 8, sh - 38, 0xFFFF5555, true);
            }
        }

        if (c.killStats) {
            String kd = deaths == 0 ? String.valueOf(kills) : String.format("%.2f", kills / (float) deaths);
            box(ctx, font, "kills", 6, sh / 2 + 70, List.of("Вбивств " + kills + "   Смертей " + deaths,
                    "K/D " + kd + "   Серія " + streak + " (макс " + bestStreak + ")"), Theme.accent());
        }

        if (c.pickupLog && (editing || (AzureVisuals.pickupKeyBinding != null && AzureVisuals.pickupKeyBinding.isPressed()))) {
            Map<Item, Integer> sum = new LinkedHashMap<>();
            for (int i = PICKUPS.size() - 1; i >= 0 && sum.size() < 8; i--) sum.merge(PICKUPS.get(i).item(), PICKUPS.get(i).count(), Integer::sum);
            List<String> lines = new ArrayList<>();
            for (Map.Entry<Item, Integer> e : sum.entrySet()) {
                lines.add("+" + e.getValue() + " " + new ItemStack(e.getKey()).getName().getString());
            }
            if (lines.isEmpty()) lines.add(editing ? "Лог підбору" : "Нічого не підібрано");
            box(ctx, font, "pickups", ctx.getScaledWindowWidth() / 2 + 60, sh / 2 - 60, lines, 0xFF4ADE80);
        }

        if (c.speedGraph) {
            int[] b = Hud.placeBox(ctx, "graph", ctx.getScaledWindowWidth() - 130, ctx.getScaledWindowHeight() - 60, 120, 50);
            Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
            int max = 50;
            for (int v : PING) max = Math.max(max, v);
            int current = PING[Math.floorMod(pingIndex - 1, PING.length)];
            for (int i = 0; i < PING.length; i++) {
                int v = PING[Math.floorMod(pingIndex + i, PING.length)];
                int h = (int) ((b[3] - 16) * (v / (float) max));
                int color = v > 200 ? 0xFFFF5555 : v > 100 ? 0xFFFFD84A : Theme.accent();
                ctx.fill(b[0] + 4 + i * 2, b[1] + b[3] - 4 - h, b[0] + 6 + i * 2, b[1] + b[3] - 4, color);
            }
            ctx.drawText(font, Lang.t("Пінг ") + current + Lang.t(" мс") + "  FPS " + mc.getCurrentFps(), b[0] + 4, b[1] + 3, Theme.TEXT, true);
        }
    }

    private static void box(DrawContext ctx, TextRenderer font, String id, int x, int y, List<String> lines, int stripe) {
        int w = 0;
        for (String s : lines) w = Math.max(w, font.getWidth(s));
        int[] b = Hud.placeBox(ctx, id, x, y, w + 14, lines.size() * 11 + 6);
        Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
        ctx.fill(b[0], b[1] + 3, b[0] + 2, b[1] + b[3] - 3, stripe);
        int ty = b[1] + 4;
        for (String s : lines) {
            ctx.drawText(font, Lang.t(s), b[0] + 8, ty, Theme.TEXT, true);
            ty += 11;
        }
    }
}
