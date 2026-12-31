package dev.azure.visuals;

import com.google.gson.Gson;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Small extras: totem reminder, notes, durability counter, settings export and import. */
final class Features {
    private static long lastRemind;

    private static final Set<String> ONLINE = new HashSet<>();
    private static Object lastHandler;
    private static int friendTicks, warmup;

    /** Tells when a friend appears in the player list. Friends already there on joining are not announced. */
    private static void friendOnline(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (mc.player == null || mc.getNetworkHandler() == null) {
            ONLINE.clear();
            lastHandler = null;
            return;
        }
        if (mc.getNetworkHandler() != lastHandler) {
            lastHandler = mc.getNetworkHandler();
            ONLINE.clear();
            warmup = 100;
        }
        if (++friendTicks % 20 != 0) return;
        boolean announce = warmup <= 0;
        if (warmup > 0) warmup -= 20;
        String me = Accounts.current();
        for (String friend : c.friends) {
            String key = friend.toLowerCase();
            if (mc.getNetworkHandler().getPlayerListEntry(friend) != null) {
                if (ONLINE.add(key) && announce && c.friendOnline && !friend.equalsIgnoreCase(me)) {
                    String mark = c.friendMark(friend);
                    Extras.notify((mark.isEmpty() ? "★" : mark) + " Друг онлайн: " + friend, c.friendSound(friend));
                }
            } else if (ONLINE.remove(key) && announce && c.friendLeave && !friend.equalsIgnoreCase(me)) {
                String mark = c.friendMark(friend);
                Extras.notify((mark.isEmpty() ? "★" : mark) + " Друг вийшов: " + friend, c.friendSound(friend));
            }
        }
    }

    static void tick(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        Comfort.tick(mc);
        friendOnline(mc);
        Pets.tick(mc);
        Weather.tick(mc);
        Tweaks.nightVisionTick(mc);
        if (!c.totemRemind || mc.player == null || mc.currentScreen != null || mc.player.isCreative()
                || mc.player.isSpectator()) return;
        long now = System.currentTimeMillis();
        if (now - lastRemind < 20_000) return;
        if (mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
        boolean has = false;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            if (mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) has = true;
        }
        lastRemind = now;
        Extras.notify(has ? "Тотем не в лівій руці!" : "У тебе немає тотема");
    }

    static void render(DrawContext ctx, MinecraftClient mc, boolean editing) {
        Config c = AzureVisuals.config;
        TextRenderer font = mc.textRenderer;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        if (c.notesOn && c.noteLines != null) {
            List<String> lines = new ArrayList<>();
            for (String s : c.noteLines) if (s != null && !s.isBlank()) lines.add(s);
            if (lines.isEmpty() && editing) lines.add("Нотатки");
            if (!lines.isEmpty()) {
                int w = 0;
                for (String s : lines) w = Math.max(w, font.getWidth(s));
                int[] b = Hud.placeBox(ctx, "notes", 6, sh / 2 - 70, w + 14, lines.size() * 11 + 6);
                Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
                ctx.fill(b[0], b[1] + 3, b[0] + 2, b[1] + b[3] - 3, 0xFFFFD84A);
                int y = b[1] + 4;
                for (String s : lines) {
                    ctx.drawText(font, Lang.t(s), b[0] + 8, y, Theme.TEXT, true);
                    y += 11;
                }
            }
        }
        if (c.durabilityHud && !(c.onePanel && c.armor)) {
            ItemStack held = mc.player.getMainHandStack();
            if (editing && !held.isDamageable()) held = new ItemStack(Items.DIAMOND_PICKAXE);
            if (held.isDamageable()) {
                int left = held.getMaxDamage() - held.getDamage();
                float part = left / (float) held.getMaxDamage();
                int color = part <= 0.1f ? 0xFFFF5555 : part <= 0.3f ? 0xFFFFD84A : Theme.accent();
                String text = left + " / " + held.getMaxDamage() + "  (" + (int) (part * 100) + "%)";
                int w = Math.max(110, font.getWidth(text) + 28);
                int[] b = Hud.placeBox(ctx, "durability", sw / 2 - w / 2, sh - 74, w, 22);
                Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
                ctx.drawItem(held, b[0] + 3, b[1] + 3);
                ctx.drawText(font, Lang.t(text), b[0] + 24, b[1] + 3, Theme.TEXT, true);
                ctx.fill(b[0] + 24, b[1] + 15, b[0] + b[2] - 6, b[1] + 18, 0xFF273244);
                ctx.fill(b[0] + 24, b[1] + 15, b[0] + 24 + (int) ((b[2] - 30) * part), b[1] + 18, color);
            }
        }
    }

    /** Copies all settings as JSON to the clipboard and to a file. */
    static void export(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        c.save();
        String json = new Gson().toJson(c);
        mc.keyboard.setClipboard(json);
        Extras.notify("Налаштування скопійовано в буфер");
    }

    /** Downloads settings JSON from an https address, for example a raw GitHub or gist link. */
    static void importFromUrl(MinecraftClient mc, String url) {
        if (url == null || !url.startsWith("https://")) {
            Extras.notify("Потрібне посилання https://…");
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
                        .connectTimeout(java.time.Duration.ofSeconds(8)).build();
                java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                        .timeout(java.time.Duration.ofSeconds(10)).GET().build();
                java.net.http.HttpResponse<java.io.InputStream> response =
                        http.send(request, java.net.http.HttpResponse.BodyHandlers.ofInputStream());
                String text;
                try (java.io.InputStream in = response.body()) {
                    if (response.statusCode() != 200) throw new Exception("status");
                    byte[] data = in.readNBytes(200 * 1024 + 1);
                    if (data.length > 200 * 1024) throw new Exception("too big");
                    text = new String(data, java.nio.charset.StandardCharsets.UTF_8);
                }
                String json = text;
                mc.execute(() -> apply(json));
            } catch (Exception e) {
                mc.execute(() -> Extras.notify("Не вдалося завантажити налаштування"));
            }
        }, "azurevisuals-import");
        thread.setDaemon(true);
        thread.start();
    }

    private static void apply(String text) {
        try {
            if (text == null || !text.trim().startsWith("{")) {
                Extras.notify("За посиланням немає налаштувань");
                return;
            }
            Config loaded = new Gson().fromJson(text, Config.class);
            if (loaded == null) {
                Extras.notify("Не вдалося прочитати налаштування");
                return;
            }
            Config c = AzureVisuals.config;
            for (Field f : Config.class.getFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
                f.set(c, f.get(loaded));
            }
            c.save();
            Extras.notify("Налаштування імпортовано");
        } catch (Exception e) {
            Extras.notify("Помилка імпорту");
        }
    }

    /** Reads settings from the clipboard (JSON produced by export). */
    static void importFromClipboard(MinecraftClient mc) {
        try {
            String text = mc.keyboard.getClipboard();
            if (text == null || !text.trim().startsWith("{")) {
                Extras.notify("У буфері немає налаштувань");
                return;
            }
            Config loaded = new Gson().fromJson(text, Config.class);
            if (loaded == null) {
                Extras.notify("Не вдалося прочитати налаштування");
                return;
            }
            Config c = AzureVisuals.config;
            for (Field f : Config.class.getFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
                f.set(c, f.get(loaded));
            }
            c.save();
            Extras.notify("Налаштування імпортовано");
        } catch (Exception e) {
            Extras.notify("Помилка імпорту");
        }
    }
}
