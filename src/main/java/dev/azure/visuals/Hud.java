package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Hud {
    /** x, y, width, height of every element drawn last frame (used by the editor). */
    static final Map<String, int[]> BOUNDS = new LinkedHashMap<>();

    private static LivingEntity target;
    private static int targetTicks;
    private static float shownHealth;
    private static double speed;
    private static final ItemStack[] ICONS = {new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.GOLDEN_APPLE),
            new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.SPLASH_POTION), new ItemStack(Items.POTION)};
    private static final int[] COUNTS = new int[5];
    private static final List<String> FRIENDS = new ArrayList<>();
    private static int ticks;
    private static final ItemStack[] TIMER_ICONS = {new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.GOLDEN_APPLE),
            new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.CHORUS_FRUIT), new ItemStack(Items.SHIELD)};
    static boolean hidden;

    /** Heavier lookups run twice a second instead of every frame. */
    private static void refresh(MinecraftClient mc) {
        Config c = AzureVisuals.config;
        FRIENDS.clear();
        java.util.Arrays.fill(COUNTS, 0);
        if (mc.player == null || mc.world == null) return;
        if (c.itemCounter) {
            for (int i = 0; i < mc.player.getInventory().size(); i++) {
                ItemStack stack = mc.player.getInventory().getStack(i);
                for (int k = 0; k < ICONS.length; k++) {
                    if (stack.isOf(ICONS[k].getItem())) COUNTS[k] += stack.getCount();
                }
            }
        }
        if (c.friendHud) {
            for (PlayerEntity other : mc.world.getPlayers()) {
                if (other == mc.player || other.isInvisible() || !c.isFriend(other.getName().getString())
                        || !mc.player.canSee(other)) continue;
                String friendName = other.getName().getString();
                String mark = c.friendMark(friendName);
                float part = other.getHealth() / Math.max(1f, other.getMaxHealth());
                String hpText = (c.hpColor ? Theme.hpCode(part) : "") + (int) other.getHealth() + " HP";
                FRIENDS.add((mark.isEmpty() ? "§a● §r" : "§a" + mark + " §r") + friendName + "  " + hpText);
            }
        }
    }
    private static final Map<String, Float> APPEAR = new HashMap<>();
    private static final Set<String> SHOWN = new HashSet<>();
    private static long lastFrame = System.nanoTime();
    private static float frameTime;
    private static float targetAnim;
    private static String targetName = "";
    private static float targetHp, targetMax = 20f;
    private static LivingEntity lastShown;
    private static boolean targetGear;
    private static String targetExtra = "";
    private static final ItemStack[] gear = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
            ItemStack.EMPTY, ItemStack.EMPTY};

    /** Horizontal slide for an element that has just appeared. */
    private static int slide(DrawContext ctx, String id, int x) {
        SHOWN.add(id);
        if (!AzureVisuals.config.animations) return 0;
        float t = Math.min(1f, APPEAR.getOrDefault(id, 0f) + frameTime * 4f);
        APPEAR.put(id, t);
        int distance = (int) ((1f - Theme.ease(t)) * 60);
        return x < ctx.getScaledWindowWidth() / 2 ? -distance : distance;
    }

    static LivingEntity target() {
        return target;
    }

    static void setTarget(LivingEntity entity) {
        if (target != entity) shownHealth = entity.getHealth() / entity.getMaxHealth();
        target = entity;
        targetTicks = 80;
    }

    static void tick(MinecraftClient mc) {
        if (++ticks % 10 == 0) refresh(mc);
        if (mc.player != null) {
            double dx = mc.player.getX() - mc.player.lastX;
            double dz = mc.player.getZ() - mc.player.lastZ;
            speed = Math.sqrt(dx * dx + dz * dz) * 20;
        }
        if (target == null) return;
        if (mc.world == null || target.isRemoved() || target.isInvisible() || --targetTicks <= 0) target = null;
    }

    static int[] placeBox(DrawContext ctx, String id, int defX, int defY, int w, int h) {
        return place(ctx, id, defX, defY, w, h);
    }

    /** True while a matrix for a resized element is pushed. */
    private static boolean scaleOpen;

    /** Ends the resize of the element drawn last. Called by place() and wherever unplaced things are drawn. */
    static void closeScaled(DrawContext ctx) {
        if (scaleOpen) {
            ctx.getMatrices().popMatrix();
            scaleOpen = false;
        }
    }

    /**
     * Position of an element. The returned box has the normal size; when the element is resized, everything drawn
     * after this call (until the next element) is scaled around the top-left corner. BOUNDS keeps the shown size.
     */
    private static int[] place(DrawContext ctx, String id, int defX, int defY, int w, int h) {
        closeScaled(ctx);
        float scale = AzureVisuals.config.scaleOf(id);
        int shownW = Math.round(w * scale);
        int shownH = Math.round(h * scale);
        int[] saved = AzureVisuals.config.positions.get(id);
        int x = saved != null ? saved[0] : defX;
        int y = saved != null ? saved[1] : defY;
        x = Math.max(0, Math.min(x, ctx.getScaledWindowWidth() - shownW));
        y = Math.max(0, Math.min(y, ctx.getScaledWindowHeight() - shownH));
        BOUNDS.put(id, new int[]{x, y, shownW, shownH});
        if (scale != 1f) {
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate((float) x, (float) y);
            ctx.getMatrices().scale(scale, scale);
            ctx.getMatrices().translate((float) -x, (float) -y);
            scaleOpen = true;
        }
        return new int[]{x, y, w, h};
    }

    private static void panel(DrawContext ctx, int x, int y, int w, int h) {
        Theme.round(ctx, x, y, w, h, 4, Theme.BG);
        ctx.fill(x, y + 3, x + 2, y + h - 3, Theme.accent());
    }

    private static final Set<String> MERGE = Set.of("watermark", "fps", "coords", "misc", "combat", "info");
    private static final List<String> MERGED = new ArrayList<>();

    private static void list(DrawContext ctx, String id, int defX, int defY, List<String> lines) {
        if (lines.isEmpty()) return;
        if (AzureVisuals.config.onePanel && MERGE.contains(id)) {
            if (id.equals("watermark")) return;
            if (id.equals("coords") && AzureVisuals.config.minimap) return; // the map already shows them
            MERGED.addAll(lines);
            return;
        }
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int w = 0;
        for (String s : lines) w = Math.max(w, font.getWidth(s));
        int[] b = place(ctx, id, defX, defY, w + 12, lines.size() * 11 + 4);
        int x = b[0] + slide(ctx, id, b[0]);
        panel(ctx, x, b[1], b[2], b[3]);
        int y = b[1] + 3;
        for (String s : lines) {
            ctx.drawText(font, Lang.t(s), x + 7, y, Theme.TEXT, true);
            y += 11;
        }
    }

    static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        BOUNDS.clear();
        MERGED.clear();
        scaleOpen = false;
        if (mc.player == null || mc.world == null || mc.options.hudHidden || hidden) return;
        Config c = AzureVisuals.config;
        Weather.render(ctx);
        TextRenderer font = mc.textRenderer;
        boolean editing = mc.currentScreen instanceof HudEditorScreen;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        long now = System.nanoTime();
        frameTime = Math.min(0.05f, (now - lastFrame) / 1_000_000_000f);
        lastFrame = now;
        APPEAR.keySet().retainAll(SHOWN);
        SHOWN.clear();

        if (c.watermark) list(ctx, "watermark", 6, 6, List.of("Azure Visuals | " + mc.player.getName().getString()));
        if (c.fps) {
            PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                    : mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            int ping = entry == null ? 0 : entry.getLatency();
            list(ctx, "fps", 6, 24, List.of("FPS " + mc.getCurrentFps() + " | Ping " + ping + " ms"));
        }
        if (c.coords) {
            list(ctx, "coords", 6, 42, List.of("XYZ " + mc.player.getBlockX() + " " + mc.player.getBlockY()
                    + " " + mc.player.getBlockZ()));
        }
        List<String> misc = new ArrayList<>();
        if (c.clock) misc.add("Час " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        if (c.speed) misc.add(String.format("Швидкість %.1f б/с", speed));
        list(ctx, "misc", 6, 60, misc);

        if (c.effects) effects(ctx, mc, font, editing);
        if (c.waypointHud) {
            List<String> lines = new ArrayList<>();
            String[] arrows = {"↑", "→", "↓", "←"};
            for (Config.Waypoint w : Waypoints.here(mc)) {
                double dx = w.x + 0.5 - mc.player.getX();
                double dz = w.z + 0.5 - mc.player.getZ();
                double angle = Math.toDegrees(Math.atan2(-dx, dz)) - mc.player.getYaw();
                int arrow = Math.floorMod((int) Math.round(angle / 90.0), 4);
                lines.add(Waypoints.CAT_CODES[Waypoints.cat(w)] + arrows[arrow] + " " + w.name + "§r  " + (int) Math.sqrt(dx * dx + dz * dz) + " м");
                if (lines.size() == 6) break;
            }
            if (lines.isEmpty() && editing) lines.add("Мітки");
            list(ctx, "waypoints", sw - 130, 118, lines);
        }
        if (c.friendHud) {
            List<String> lines = FRIENDS.isEmpty() && editing ? List.of("Друзі поруч") : FRIENDS;
            list(ctx, "friends", sw - 130, 196, lines);
        }
        if (c.minimap) {
            int[] box = place(ctx, "minimap", sw - Minimap.VIEW - 8, 8, Minimap.VIEW, Minimap.VIEW + 14);
            Minimap.render(ctx, mc, box[0], box[1]);
            ctx.drawCenteredTextWithShadow(font, mc.player.getBlockX() + " " + mc.player.getBlockY() + " "
                    + mc.player.getBlockZ(), box[0] + Minimap.VIEW / 2, box[1] + Minimap.VIEW + 5, Theme.TEXT);
        }
        closeScaled(ctx);
        Navigation.render(ctx, mc);
        if (c.keystrokes) {
            int[] b = place(ctx, "keys", 6, sh - 92, 62, 83);
            keyBox(ctx, font, "W", b[0] + 21, b[1], 20, mc.options.forwardKey.isPressed());
            keyBox(ctx, font, "A", b[0], b[1] + 21, 20, mc.options.leftKey.isPressed());
            keyBox(ctx, font, "S", b[0] + 21, b[1] + 21, 20, mc.options.backKey.isPressed());
            keyBox(ctx, font, "D", b[0] + 42, b[1] + 21, 20, mc.options.rightKey.isPressed());
            keyBox(ctx, font, "___", b[0], b[1] + 42, 40, mc.options.jumpKey.isPressed());
            keyBox(ctx, font, "⇧", b[0] + 42, b[1] + 42, 20, mc.options.sneakKey.isPressed());
            int[] cps = Extras.cps(mc);
            keyBox(ctx, font, "L " + cps[0], b[0], b[1] + 63, 30, mc.options.attackKey.isPressed());
            keyBox(ctx, font, "R " + cps[1], b[0] + 32, b[1] + 63, 30, mc.options.useKey.isPressed());
        }
        if (c.armor) {
            EquipmentSlot[] slots = c.onePanel && c.durabilityHud
                    ? new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}
                    : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
            int[] b = place(ctx, "armor", sw / 2 + 96, sh - 30, slots.length * 22, 28);
            int x = b[0];
            for (EquipmentSlot slot : slots) {
                ItemStack stack = mc.player.getEquippedStack(slot);
                ctx.fill(x, b[1], x + 20, b[1] + 28, Theme.BG);
                ctx.drawItem(stack, x + 2, b[1] + 2);
                if (stack.isDamageable()) {
                    int pct = 100 * (stack.getMaxDamage() - stack.getDamage()) / stack.getMaxDamage();
                    int color = c.armorWarning && pct <= 15 ? 0xFFFF5555 : Theme.TEXT;
                    ctx.drawCenteredTextWithShadow(font, pct + "%", x + 10, b[1] + 19, color);
                }
                x += 22;
            }
        }
        if (c.combat) list(ctx, "combat", 6, 122, List.of(Extras.combatLine(mc)));
        if (c.itemCounter) {
            boolean any = false;
            for (int count : COUNTS) any |= count > 0;
            if (any || editing) {
                int[] box = place(ctx, "items", sw / 2 - 190, sh - 30, 90, 28);
                int x = box[0];
                for (int k = 0; k < ICONS.length; k++) {
                    if (COUNTS[k] == 0 && !editing) continue;
                    Theme.round(ctx, x, box[1], 18, 28, 3, Theme.BG);
                    ctx.drawItem(ICONS[k], x + 1, box[1] + 2);
                    ctx.drawCenteredTextWithShadow(font, String.valueOf(COUNTS[k]), x + 9, box[1] + 19, Theme.TEXT);
                    x += 18;
                }
            }
        }
        if (c.targetInfo && mc.currentScreen == null) lookInfo(ctx, mc, font, sw);
        if (c.targetHud) {
            LivingEntity shown = target;
            if (shown == null && c.inspect && mc.targetedEntity instanceof PlayerEntity p && !p.isInvisible()) shown = p;
            if (shown == null && editing) shown = mc.player;
            boolean visible = shown != null;
            if (shown != null) {
                targetName = shown.getName().getString();
                targetHp = shown.getHealth();
                targetMax = shown.getMaxHealth();
                targetExtra = String.format(java.util.Locale.ROOT, "%.1f м  |  %d", mc.player.distanceTo(shown), shown.getArmor())
                        + (shown.getAbsorptionAmount() > 0 ? String.format(java.util.Locale.ROOT, "  |  +%.1f", shown.getAbsorptionAmount()) : "");
                EquipmentSlot[] order = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                        EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
                targetGear = false;
                for (int i = 0; i < order.length; i++) {
                    gear[i] = shown.getEquippedStack(order[i]).copy();
                    targetGear |= !gear[i].isEmpty();
                }
                if (editing) targetGear = true;
                if (shown != lastShown) shownHealth = targetHp / Math.max(1f, targetMax);
                lastShown = shown;
            }
            float goal = visible ? 1f : 0f;
            targetAnim = c.animations ? targetAnim + (goal - targetAnim) * Math.min(1f, frameTime * 12f) : goal;
            if (targetAnim > 0.05f) {
                int ey = c.targetExtra ? 12 : 0;
                int boxH = (c.inspect && targetGear ? 58 : 36) + ey;
                int[] b = place(ctx, "target", sw / 2 + 20, sh / 2 + 20, 140, boxH);
                float health = Math.max(0f, Math.min(1f, targetHp / targetMax));
                shownHealth += (health - shownHealth) * Math.min(1f, frameTime * 8f);
                float al = targetAnim;
                int x = b[0];
                int y = b[1] + (int) ((1f - al) * 12);
                Theme.round(ctx, x, y, 140, boxH, 5, Theme.fade(Theme.BG, al));
                String hp = String.format("%.1f HP", targetHp);
                int hpColor = c.hpColor ? Theme.hp(shownHealth) : Theme.accent();
                String mark = c.isFriend(targetName) ? c.friendMark(targetName) : "";
                float ts = Math.max(0.5f, Math.min(1.6f, c.hudTextScale / 100f));
                int nameX = x + 8;
                int friendRgb = c.isFriend(targetName) ? c.friendRgb(targetName) : c.friendRgb();
                ctx.getMatrices().pushMatrix();
                ctx.getMatrices().translate(nameX, y + 6);
                ctx.getMatrices().scale(ts, ts);
                int tx = 0;
                if (!mark.isEmpty()) {
                    ctx.drawText(font, mark, 0, 0, Theme.fade(0xFF000000 | friendRgb, al), true);
                    tx += font.getWidth(mark) + 4;
                }
                float room = (124 - tx * ts - font.getWidth(hp) * ts - 4) / ts;
                ctx.drawText(font, font.trimToWidth(targetName, Math.max(8, (int) room)), tx, 0,
                        Theme.fade(Theme.TEXT, al), true);
                ctx.drawText(font, hp, (int) (124 / ts) - font.getWidth(hp), 0, Theme.fade(hpColor, al), true);
                ctx.getMatrices().popMatrix();
                ctx.fill(x + 8, y + 19, x + 132, y + 23, Theme.fade(0xFF273244, al));
                ctx.fill(x + 8, y + 19, x + 8 + (int) (124 * shownHealth), y + 23, Theme.fade(hpColor, al));
                if (c.targetExtra) {
                    ctx.drawText(font, targetExtra, x + 8, y + 27, Theme.fade(Theme.MUTED, al), false);
                }
                if (c.inspect && targetGear) {
                    for (int i = 0; i < gear.length; i++) {
                        int gx = x + 6 + i * 22;
                        ctx.fill(gx - 1, y + 29 + ey, gx + 17, y + 47 + ey, Theme.fade(0x30FFFFFF, al));
                        ctx.drawItem(gear[i], gx, y + 30 + ey);
                        if (i < 4 && !gear[i].isEmpty() && c.friendTint && c.isFriend(targetName)) {
                            ctx.fill(gx, y + 30 + ey, gx + 16, y + 46 + ey, Theme.fade(0xFF000000 | c.friendRgb(targetName), 0.55f * al));
                        }
                    }
                }
            }
        }
        if (c.timers) {
            List<Integer> active = new ArrayList<>();
            float[] progress = new float[TIMER_ICONS.length];
            for (int k = 0; k < TIMER_ICONS.length; k++) {
                progress[k] = mc.player.getItemCooldownManager().getCooldownProgress(TIMER_ICONS[k], 0f);
                if (progress[k] > 0f || editing) active.add(k);
            }
            if (!active.isEmpty()) {
                int[] b = place(ctx, "timers", 6, sh - 150, 70, active.size() * 18 + 2);
                Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
                int row = 0;
                for (int k : active) {
                    int y = b[1] + 2 + row * 18;
                    ctx.drawItem(TIMER_ICONS[k], b[0] + 2, y);
                    ctx.fill(b[0] + 22, y + 6, b[0] + 66, y + 10, 0xFF273244);
                    ctx.fill(b[0] + 22, y + 6, b[0] + 22 + (int) (44 * progress[k]), y + 10, Theme.accent());
                    row++;
                }
            }
        }
        if (c.overlay && Overlay.ready()) {
            int[] size = Overlay.size();
            int[] b = place(ctx, "overlay", sw - size[0] - 8, sh - size[1] - 40, size[0], size[1]);
            Overlay.draw(ctx, b[0], b[1]);
        }
        closeScaled(ctx);
        Features.render(ctx, mc, editing);
        More.render(ctx, mc, editing);
        Planner.render(ctx, mc, editing);
        closeScaled(ctx);
        nickPlates(ctx, mc);
        DamageNumbers.render(ctx, mc);
        HitParticles.render(ctx, mc);
        Info.bars(ctx, mc);
        list(ctx, "info", 6, 140, editing && Info.LINES.isEmpty() ? List.of("Інформація") : Info.LINES);
        if (c.onePanel) list(ctx, "panel", 6, 6, MERGED);
        closeScaled(ctx);
        Extras.renderNotes(ctx);
        if (c.lowHpWarning && mc.player.getHealth() > 0 && mc.player.getHealth() <= 6) {
            ctx.drawCenteredTextWithShadow(font, "Мало здоров'я!", sw / 2, sh / 2 - 30, 0xFFFF5555);
        }
    }

    private static final Map<Object, Integer> EFFECT_FULL = new HashMap<>();

    /** Active potion effects: icon, name, time left and a bar that runs out. */
    private static void effects(DrawContext ctx, MinecraftClient mc, TextRenderer font, boolean editing) {
        List<StatusEffectInstance> shown = new ArrayList<>();
        for (StatusEffectInstance e : mc.player.getStatusEffects()) if (e.shouldShowIcon()) shown.add(e);
        EFFECT_FULL.keySet().removeIf(type -> shown.stream().noneMatch(e -> e.getEffectType().equals(type)));
        if (shown.isEmpty()) {
            if (editing) list(ctx, "effects", 6, 90, List.of("Ефекти зілль"));
            return;
        }
        List<String> names = new ArrayList<>();
        int w = 80;
        for (StatusEffectInstance e : shown) {
            String name = e.getEffectType().value().getName().getString() + (e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "");
            names.add(name);
            w = Math.max(w, font.getWidth(name) + 30);
        }
        int[] b = place(ctx, "effects", 6, 90, w, shown.size() * 22 + 2);
        Theme.round(ctx, b[0], b[1], b[2], b[3], 4, Theme.BG);
        for (int i = 0; i < shown.size(); i++) {
            StatusEffectInstance e = shown.get(i);
            int y = b[1] + 2 + i * 22;
            ctx.drawGuiTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                    net.minecraft.client.gui.hud.InGameHud.getEffectTexture(e.getEffectType()), b[0] + 3, y + 1, 18, 18);
            ctx.drawText(font, names.get(i), b[0] + 25, y + 1, Theme.TEXT, true);
            String time = e.isInfinite() ? "∞" : String.format("%d:%02d", e.getDuration() / 1200, e.getDuration() / 20 % 60);
            ctx.drawText(font, time, b[0] + 25, y + 11, Theme.MUTED, false);
            if (e.isInfinite()) continue;
            int full = EFFECT_FULL.merge(e.getEffectType(), e.getDuration(), Math::max);
            int from = b[0] + 27 + font.getWidth(time), to = b[0] + b[2] - 4;
            ctx.fill(from, y + 13, to, y + 16, 0xFF273244);
            ctx.fill(from, y + 13, from + (to - from) * e.getDuration() / Math.max(1, full), y + 16, Theme.accent());
        }
    }

    /** Name of the block or mob under the crosshair (like WAILA). Players are shown by the target panel. */
    private static void lookInfo(DrawContext ctx, MinecraftClient mc, TextRenderer font, int sw) {
        if (mc.world == null || mc.crosshairTarget == null) return;
        String line = null;
        String sub = "";
        net.minecraft.item.ItemStack icon = net.minecraft.item.ItemStack.EMPTY;
        if (mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult bh
                && bh.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
            net.minecraft.block.BlockState st = mc.world.getBlockState(bh.getBlockPos());
            if (st.isAir()) return;
            line = st.getBlock().getName().getString();
            icon = new net.minecraft.item.ItemStack(st.getBlock().asItem());
            sub = net.minecraft.registry.Registries.BLOCK.getId(st.getBlock()).toString();
        } else if (mc.targetedEntity instanceof LivingEntity le && !(le instanceof PlayerEntity)
                && !(AzureVisuals.config.targetHud && le == lastShown && targetAnim > 0.05f)) {
            line = le.getName().getString();
            sub = String.format(java.util.Locale.ROOT, "%.1f / %.1f ♥", le.getHealth(), le.getMaxHealth());
        }
        if (line == null) return;
        int w = Math.max(font.getWidth(line), font.getWidth(sub)) + (icon.isEmpty() ? 12 : 32);
        int x = sw / 2 - w / 2;
        int y = 6;
        Theme.round(ctx, x, y, w, 26, 5, Theme.BG);
        int tx = x + 6;
        if (!icon.isEmpty()) {
            ctx.drawItem(icon, x + 5, y + 5);
            tx = x + 26;
        }
        ctx.drawText(font, line, tx, y + 4, Theme.TEXT, false);
        ctx.drawText(font, sub, tx, y + 15, Theme.MUTED, false);
    }

    private static long lastPlates;
    private static final java.util.WeakHashMap<PlayerEntity, long[]> OWN_TAG = new java.util.WeakHashMap<>();

    /** True when the server already shows its own nick above this player (text display or named armor stand). */
    public static boolean serverTag(PlayerEntity p) {
        long now = System.nanoTime();
        long[] cached = OWN_TAG.get(p);
        if (cached != null && now - cached[0] < 500_000_000L) return cached[1] == 1;
        boolean found = false;
        try {
            double top = p.getY() + p.getHeight();
            net.minecraft.util.math.Box box = new net.minecraft.util.math.Box(p.getX() - 0.7, top - 0.3, p.getZ() - 0.7,
                    p.getX() + 0.7, top + 2.0, p.getZ() + 0.7);
            for (net.minecraft.entity.Entity e : p.getEntityWorld().getOtherEntities(p, box)) {
                if (e instanceof net.minecraft.entity.decoration.DisplayEntity.TextDisplayEntity
                        || (e instanceof net.minecraft.entity.decoration.ArmorStandEntity && e.hasCustomName()
                        && e.isCustomNameVisible())) {
                    found = true;
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        OWN_TAG.put(p, new long[]{now, found ? 1 : 0});
        return found;
    }

    /** True while the mod draws the backgrounds of nicks itself, so the game's own label is left empty. */
    public static boolean platesRecent() {
        return System.nanoTime() - lastPlates < 200_000_000L;
    }

    /**
     * Nick above the head with a colored background. The game's label for these players is hidden (see EntityMixin)
     * and drawn here instead, because the background of the game's own label cannot be changed from the outside.
     */
    private static void nickPlates(DrawContext ctx, MinecraftClient mc) {
        Config c = AzureVisuals.config;
        if (!c.nickStyle || (c.nickBgArgb(0) == 0 && c.nickBgArgb(1) == 0)) return;
        lastPlates = System.nanoTime();
        TextRenderer font = mc.textRenderer;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        for (PlayerEntity other : mc.world.getPlayers()) {
            if (other == mc.player || other.isInvisible() || other.isSpectator()) continue;
            if (mc.player.squaredDistanceTo(other) > 64 * 64) continue;
            if (serverTag(other)) continue;
            String name = other.getName().getString();
            int kind = c.nickKind(name);
            int bg = c.nickBgArgb(kind);
            if (bg == 0) continue;
            float[] p = Projection.project(mc, other.getX(), other.getY() + other.getHeight() + 0.5
                    - (other.isSneaking() ? 0.25 : 0.0), other.getZ(), sw, sh);
            if (p == null) continue;
            float k = 0.025f * p[2];
            if (k < 0.3f || k > 3f) continue;
            String label = c.nickIcon(name, kind) + name;
            int rgb = c.nickRgb(name, kind);
            int color = 0xFF000000 | (rgb == -1 ? 0xFFFFFF : rgb);
            int w = font.getWidth(label);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(p[0], p[1]);
            ctx.getMatrices().scale(k, k);
            ctx.fill(-w / 2 - 2, -1, -w / 2 + w + 2, 10, bg);
            ctx.drawText(font, Lang.t(label), -w / 2, 0, color, false);
            ctx.getMatrices().popMatrix();
        }
    }

    private static void keyBox(DrawContext ctx, TextRenderer font, String label, int x, int y, int w, boolean down) {
        ctx.fill(x, y, x + w, y + 20, down ? Theme.accent() : Theme.BG);
        ctx.drawCenteredTextWithShadow(font, label, x + w / 2, y + 6, Theme.TEXT);
    }

    private static float crossSpread;

    static void crosshair(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!mc.options.getPerspective().isFirstPerson()) return;
        Config c = AzureVisuals.config;
        int x = ctx.getScaledWindowWidth() / 2;
        int y = ctx.getScaledWindowHeight() / 2;
        int color = 0xFF000000 | HitParticles.paletteRgb(c.crosshairColor);
        if (c.crosshairOnTarget && mc.targetedEntity != null) {
            color = mc.targetedEntity instanceof net.minecraft.entity.mob.Monster ? 0xFFFF5555
                    : mc.targetedEntity instanceof net.minecraft.entity.player.PlayerEntity ? 0xFFFFAA33
                    : mc.targetedEntity instanceof net.minecraft.entity.LivingEntity ? 0xFF55FF55 : color;
        }
        if (c.crosshairDynamic && mc.player != null) {
            double speed = mc.player.getVelocity().horizontalLength();
            float want = (float) Math.min(5.0, speed * 18.0);
            if (mc.player.isSprinting()) want += 2f;
            if (!mc.player.isOnGround()) want += 3f;
            if (mc.player.handSwinging) want += 2f;
            crossSpread += (want - crossSpread) * 0.25f;
        } else {
            crossSpread = 0f;
        }
        int size = Math.floorMod(c.crosshairSize, 4);
        int arm = new int[]{4, 6, 8, 11}[size];
        int dot = new int[]{1, 1, 2, 2}[size];
        int style = c.crosshairStyle;
        if (style == 1) {
            ctx.fill(x - dot, y - dot, x + dot + 1, y + dot + 1, color);
            return;
        }
        int gap = (style == 2 ? 0 : 2 + size / 2) + Math.round(crossSpread);
        ctx.fill(x - gap - arm, y, x - gap, y + 1, color);
        ctx.fill(x + gap + 1, y, x + gap + arm + 1, y + 1, color);
        ctx.fill(x, y - gap - arm, x + 1, y - gap, color);
        ctx.fill(x, y + gap + 1, x + 1, y + gap + arm + 1, color);
        if (style == 2) ctx.fill(x - dot + 1, y - dot + 1, x + dot, y + dot, color);
    }
}
