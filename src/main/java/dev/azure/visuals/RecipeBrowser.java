package dev.azure.visuals;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.recipebook.ClientRecipeBook;
import net.minecraft.client.recipebook.ClientRecipeManager;
import net.minecraft.client.gui.screen.recipebook.RecipeResultCollection;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeDisplayEntry;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.display.FurnaceRecipeDisplay;
import net.minecraft.recipe.display.RecipeDisplay;
import net.minecraft.recipe.display.ShapedCraftingRecipeDisplay;
import net.minecraft.recipe.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.recipe.display.SlotDisplay;
import net.minecraft.recipe.display.SlotDisplayContexts;
import net.minecraft.recipe.display.SmithingRecipeDisplay;
import net.minecraft.recipe.display.StonecutterRecipeDisplay;
import net.minecraft.recipe.display.CuttingRecipeDisplay;
import net.minecraft.registry.Registries;
import net.minecraft.util.context.ContextParameterMap;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Recipe browser on the right side of every inventory-like window: a list of everything that can be made,
 * click for the recipe (workbench, furnace, stonecutter, smithing table), key U on a hovered item opens its recipe,
 * Shift+U shows where the item is used. Works with custom server items as far as the server sends the recipes.
 */
public final class RecipeBrowser {
    static final class Entry {
        String station = "";
        ItemStack stationIcon = ItemStack.EMPTY;
        ItemStack result = ItemStack.EMPTY;
        List<List<ItemStack>> in = new ArrayList<>();
        int w = 3, h = 3;
        int kind; // 0 craft, 1 smelt, 2 stonecut, 3 smith
        boolean shapeless;
        String note = "";
    }

    static final class Group {
        ItemStack icon;
        String name;
        String id;
        List<Entry> entries = new ArrayList<>();
        boolean ready;
    }

    private static final int PW = 152;
    private static boolean open = true;
    private static long readyAt;
    private static List<Entry> all = new ArrayList<>();
    private static List<Group> groups = new ArrayList<>();
    private static List<Group> shown = new ArrayList<>();
    private static long built;
    private static int builtBookSize = -1;
    private static String query = "";
    private static boolean searchFocus;
    private static int scroll;
    private static boolean detail;
    private static boolean usageMode;
    private static ItemStack focus = ItemStack.EMPTY;
    private static List<Entry> view = new ArrayList<>();
    private static int viewIdx;
    private static final Deque<ItemStack> history = new ArrayDeque<>();

    private record Hit(int x, int y, int w, int h, ItemStack stack) {
    }

    private static final List<Hit> hits = new ArrayList<>();

    private RecipeBrowser() {
    }

    // ------------------------------------------------------------------ data

    private static boolean enabled() {
        return AzureVisuals.config != null && AzureVisuals.config.recipeHints;
    }

    private static List<ItemStack> alts(SlotDisplay display, ContextParameterMap ctx) {
        List<ItemStack> out = new ArrayList<>();
        try {
            for (ItemStack s : display.getStacks(ctx)) {
                if (!s.isEmpty()) out.add(s);
                if (out.size() >= 24) break;
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static ItemStack first(SlotDisplay display, ContextParameterMap ctx) {
        try {
            return display.getFirst(ctx);
        } catch (Exception e) {
            return ItemStack.EMPTY;
        }
    }

    private static Entry convert(RecipeDisplay d, ContextParameterMap ctx) {
        Entry e = new Entry();
        e.result = first(d.result(), ctx);
        if (e.result.isEmpty()) return null;
        e.stationIcon = first(d.craftingStation(), ctx);
        e.station = e.stationIcon.isEmpty() ? "" : e.stationIcon.getName().getString();
        if (d instanceof ShapedCraftingRecipeDisplay s) {
            e.kind = 0;
            e.w = Math.max(1, s.width());
            e.h = Math.max(1, s.height());
            for (SlotDisplay sd : s.ingredients()) e.in.add(alts(sd, ctx));
        } else if (d instanceof ShapelessCraftingRecipeDisplay s) {
            e.kind = 0;
            e.shapeless = true;
            for (SlotDisplay sd : s.ingredients()) e.in.add(alts(sd, ctx));
            int n = e.in.size();
            e.w = n <= 4 ? Math.min(2, Math.max(1, n)) : 3;
            if (n > 4) e.w = 3;
            e.h = (n + e.w - 1) / e.w;
        } else if (d instanceof FurnaceRecipeDisplay f) {
            e.kind = 1;
            e.in.add(alts(f.ingredient(), ctx));
            e.note = String.format(Locale.ROOT, "%.1f c  |  %.2f XP", f.duration() / 20f, f.experience());
        } else if (d instanceof StonecutterRecipeDisplay s) {
            e.kind = 2;
            e.in.add(alts(s.input(), ctx));
        } else if (d instanceof SmithingRecipeDisplay s) {
            e.kind = 3;
            e.in.add(alts(s.template(), ctx));
            e.in.add(alts(s.base(), ctx));
            e.in.add(alts(s.addition(), ctx));
        } else {
            return null;
        }
        return e;
    }

    private static String sig(Entry e) {
        StringBuilder b = new StringBuilder();
        b.append(e.kind).append(e.station).append(Registries.ITEM.getId(e.result.getItem())).append('x').append(e.result.getCount());
        for (List<ItemStack> l : e.in) {
            b.append('|');
            for (ItemStack s : l) b.append(Registries.ITEM.getId(s.getItem())).append(',');
        }
        return b.toString();
    }

    private static void rebuild(MinecraftClient mc) {
        built = System.currentTimeMillis();
        List<Entry> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (mc.world == null || mc.player == null) {
            all = list;
            groups = new ArrayList<>();
            return;
        }
        try {
            ContextParameterMap ctx = SlotDisplayContexts.createParameters(mc.world);
            boolean full = false;
            // single player: the server knows every recipe
            try {
                if (mc.getServer() != null) {
                    for (RecipeEntry<?> re : mc.getServer().getRecipeManager().values()) {
                        Recipe<?> r = re.value();
                        for (RecipeDisplay d : r.getDisplays()) add(list, seen, convert(d, ctx));
                    }
                    full = !list.isEmpty();
                }
            } catch (Throwable ignored) {
            }
            // multiplayer: what the server put in the recipe book (this is also how custom server recipes arrive)
            ClientRecipeBook book = mc.player.getRecipeBook();
            int bookSize = 0;
            for (RecipeResultCollection coll : book.getOrderedResults()) {
                for (RecipeDisplayEntry de : coll.getAllRecipes()) {
                    bookSize++;
                    add(list, seen, convert(de.display(), ctx));
                }
            }
            builtBookSize = bookSize;
            ClientPlayNetworkHandler handler = mc.getNetworkHandler();
            if (!full && handler != null && handler.getRecipeManager() instanceof ClientRecipeManager crm) {
                for (CuttingRecipeDisplay.GroupEntry<?> ge : crm.getStonecutterRecipes().entries()) {
                    Entry e = new Entry();
                    e.kind = 2;
                    e.result = first(ge.recipe().optionDisplay(), ctx);
                    if (e.result.isEmpty()) continue;
                    e.stationIcon = new ItemStack(Items.STONECUTTER);
                    e.station = e.stationIcon.getName().getString();
                    List<ItemStack> ins = new ArrayList<>();
                    ge.input().getMatchingItems().limit(24).forEach(entry -> ins.add(new ItemStack(entry.value())));
                    e.in.add(ins);
                    add(list, seen, e);
                }
            }
            if (!full) addFallback(list, seen);
        } catch (Throwable t) {
            // never break the inventory because of a recipe
        }
        all = list;
        // group by result
        Map<String, Group> map = new LinkedHashMap<>();
        for (Entry e : list) {
            String id = Registries.ITEM.getId(e.result.getItem()).toString();
            String name = e.result.getName().getString();
            Group g = map.computeIfAbsent(id + "|" + name, k -> {
                Group n = new Group();
                n.icon = e.result;
                n.name = name;
                n.id = id;
                return n;
            });
            g.entries.add(e);
        }
        List<Group> gl = new ArrayList<>(map.values());
        updateReady(mc, gl);
        gl.sort(Comparator.comparing((Group g) -> !g.ready).thenComparing(g -> g.name.toLowerCase(Locale.ROOT)));
        groups = gl;
        filter();
    }

    private static void add(List<Entry> list, Set<String> seen, Entry e) {
        if (e == null) return;
        if (seen.add(sig(e))) list.add(e);
    }

    /** Built-in list of the main recipes. Used when the server did not send any (and for smithing on servers). */
    private static void addFallback(List<Entry> list, Set<String> seen) {
        Set<Item> have = new HashSet<>();
        for (Entry e : list) if (e.kind == 0) have.add(e.result.getItem());
        for (RecipeHints.Recipe r : RecipeHints.ALL) {
            if (have.contains(r.result())) continue;
            Entry e = new Entry();
            e.result = new ItemStack(r.result());
            e.stationIcon = new ItemStack(Items.CRAFTING_TABLE);
            e.station = e.stationIcon.getName().getString();
            for (Item it : r.grid()) {
                List<ItemStack> l = new ArrayList<>();
                if (it != null) l.add(new ItemStack(it));
                e.in.add(l);
            }
            add(list, seen, e);
        }
        Item[][] up = {
                {Items.DIAMOND_SWORD, Items.NETHERITE_SWORD}, {Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE},
                {Items.DIAMOND_AXE, Items.NETHERITE_AXE}, {Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL},
                {Items.DIAMOND_HOE, Items.NETHERITE_HOE}, {Items.DIAMOND_HELMET, Items.NETHERITE_HELMET},
                {Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE}, {Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS},
                {Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS}};
        for (Item[] p : up) {
            Entry e = new Entry();
            e.kind = 3;
            e.result = new ItemStack(p[1]);
            e.stationIcon = new ItemStack(Items.SMITHING_TABLE);
            e.station = e.stationIcon.getName().getString();
            e.in.add(List.of(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE)));
            e.in.add(List.of(new ItemStack(p[0])));
            e.in.add(List.of(new ItemStack(Items.NETHERITE_INGOT)));
            add(list, seen, e);
        }
    }

    private static void updateReady(MinecraftClient mc, List<Group> gl) {
        if (mc.player == null) return;
        for (Group g : gl) {
            g.ready = false;
            for (Entry e : g.entries) {
                if (canMake(mc, e)) {
                    g.ready = true;
                    break;
                }
            }
        }
    }

    private static boolean canMake(MinecraftClient mc, Entry e) {
        int n = 36;
        ItemStack[] inv = new ItemStack[n];
        int[] cnt = new int[n];
        for (int i = 0; i < n; i++) {
            inv[i] = mc.player.getInventory().getStack(i);
            cnt[i] = inv[i].getCount();
        }
        for (List<ItemStack> slot : e.in) {
            if (slot.isEmpty()) continue;
            boolean ok = false;
            for (int i = 0; i < n && !ok; i++) {
                if (cnt[i] <= 0 || inv[i].isEmpty()) continue;
                for (ItemStack a : slot) {
                    if (ItemStack.areItemsEqual(a, inv[i])) {
                        cnt[i]--;
                        ok = true;
                        break;
                    }
                }
            }
            if (!ok) return false;
        }
        return true;
    }

    private static void filter() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Group> out = new ArrayList<>();
        for (Group g : groups) {
            if (q.isEmpty() || g.name.toLowerCase(Locale.ROOT).contains(q) || g.id.contains(q)) out.add(g);
        }
        shown = out;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - 1)));
    }

    // ------------------------------------------------------------------ opening a recipe

    /** Called from the U key: shows how the given item is made (or, with usage = true, where it is used). */
    public static void show(ItemStack stack, boolean usage) {
        if (stack == null || stack.isEmpty() || !enabled()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (System.currentTimeMillis() - built > 600 || all.isEmpty()) rebuild(mc);
        open = true;
        if (detail && !focus.isEmpty()) history.push(focus);
        while (history.size() > 20) history.removeLast();
        select(stack, usage);
    }

    private static void select(ItemStack stack, boolean usage) {
        focus = stack.copyWithCount(1);
        usageMode = usage;
        detail = true;
        viewIdx = 0;
        view = new ArrayList<>();
        // exact match (with custom data) first, then only the item
        for (Entry e : all) {
            if (usage ? usesItem(e, focus, true) : ItemStack.areItemsAndComponentsEqual(e.result, focus)) view.add(e);
        }
        if (view.isEmpty()) {
            for (Entry e : all) {
                if (usage ? usesItem(e, focus, false) : ItemStack.areItemsEqual(e.result, focus)) view.add(e);
            }
        }
    }

    private static boolean usesItem(Entry e, ItemStack s, boolean exact) {
        for (List<ItemStack> slot : e.in) {
            for (ItemStack a : slot) {
                if (exact ? ItemStack.areItemsAndComponentsEqual(a, s) : ItemStack.areItemsEqual(a, s)) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ drawing

    private static int left(int sw) {
        return sw - PW - 2;
    }

    private static int top() {
        return 18;
    }

    private static int height(int sh) {
        return sh - 36;
    }

    public static void render(DrawContext ctx, int sw, int sh, int mx, int my) {
        if (!enabled()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        if (now - built > 4000) rebuild(mc);
        else if (now - readyAt > 1200) {
            readyAt = now;
            updateReady(mc, groups);
        }
        hits.clear();
        int x = left(sw);
        int y = top();
        int h = height(sh);
        if (!open) {
            Theme.round(ctx, sw - 12, sh / 2 - 22, 12, 44, 3, Theme.BG);
            ctx.drawText(mc.textRenderer, "<", sw - 9, sh / 2 - 4, Theme.TEXT, false);
            return;
        }
        Theme.round(ctx, x, y, PW, h, 5, Theme.BG);
        // header
        ctx.drawText(mc.textRenderer, Lang.t("Рецепти"), x + 6, y + 5, Theme.accent(), false);
        ctx.drawText(mc.textRenderer, ">", x + PW - 11, y + 5, Theme.MUTED, false);
        if (detail) drawDetail(ctx, mc, x, y, h, mx, my);
        else drawList(ctx, mc, x, y, h, mx, my);
        for (Hit hit : hits) {
            if (mx >= hit.x && mx < hit.x + hit.w && my >= hit.y && my < hit.y + hit.h && !hit.stack.isEmpty()) {
                ctx.drawItemTooltip(mc.textRenderer, hit.stack, mx, my);
                break;
            }
        }
    }

    private static void drawList(DrawContext ctx, MinecraftClient mc, int x, int y, int h, int mx, int my) {
        // search box
        int by = y + 17;
        ctx.fill(x + 5, by, x + PW - 5, by + 13, searchFocus ? 0x80FFFFFF : 0x40FFFFFF);
        String shownQuery = query.isEmpty() && !searchFocus ? Lang.t("Пошук…") : query + (searchFocus && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
        ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(shownQuery, PW - 16), x + 8, by + 3,
                query.isEmpty() && !searchFocus ? Theme.MUTED : Theme.TEXT, false);
        int listTop = by + 17;
        int rows = Math.max(1, (y + h - 14 - listTop) / 18);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - rows)));
        ctx.enableScissor(x, listTop, x + PW, listTop + rows * 18);
        for (int i = 0; i < rows && scroll + i < shown.size(); i++) {
            Group g = shown.get(scroll + i);
            int ry = listTop + i * 18;
            boolean hover = mx >= x + 4 && mx < x + PW - 4 && my >= ry && my < ry + 18;
            if (hover) ctx.fill(x + 4, ry, x + PW - 4, ry + 18, 0x30FFFFFF);
            ctx.drawItem(g.icon, x + 5, ry + 1);
            ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(g.name, PW - 44), x + 25, ry + 5,
                    g.ready ? 0xFF4ADE80 : Theme.TEXT, false);
            if (g.entries.size() > 1) {
                ctx.drawText(mc.textRenderer, String.valueOf(g.entries.size()), x + PW - 14, ry + 5, Theme.MUTED, false);
            }
        }
        ctx.disableScissor();
        String foot = shown.isEmpty() ? Lang.t("Рецептів немає") : (scroll + 1) + "/" + shown.size() + "  U";
        ctx.drawText(mc.textRenderer, foot, x + 6, y + h - 11, Theme.MUTED, false);
        if (all.isEmpty()) {
            ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(Lang.t("Сервер не надіслав рецептів"), PW - 12), x + 6, listTop + 4,
                    Theme.MUTED, false);
        }
    }

    private static void slot(DrawContext ctx, MinecraftClient mc, int sx, int sy, List<ItemStack> alts, int mx, int my) {
        ctx.fill(sx, sy, sx + 18, sy + 18, 0x40FFFFFF);
        if (alts == null || alts.isEmpty()) return;
        int idx = (int) ((System.currentTimeMillis() / 1000) % alts.size());
        ItemStack s = alts.get(idx);
        ctx.drawItem(s, sx + 1, sy + 1);
        ctx.drawStackOverlay(mc.textRenderer, s, sx + 1, sy + 1);
        hits.add(new Hit(sx, sy, 18, 18, s));
    }

    private static void drawDetail(DrawContext ctx, MinecraftClient mc, int x, int y, int h, int mx, int my) {
        int ty = y + 17;
        // back + mode switch
        ctx.fill(x + 5, ty, x + 21, ty + 13, 0x40FFFFFF);
        ctx.drawText(mc.textRenderer, "<-", x + 8, ty + 3, Theme.TEXT, false);
        String mode = usageMode ? Lang.t("Використання") : Lang.t("Рецепт");
        ctx.fill(x + 25, ty, x + PW - 5, ty + 13, 0x40FFFFFF);
        ctx.drawText(mc.textRenderer, mode + " ⇄", x + 29, ty + 3, Theme.TEXT, false);
        ctx.drawItem(focus, x + 6, ty + 18);
        ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(focus.getName().getString(), PW - 34), x + 26, ty + 23, Theme.TEXT, false);
        hits.add(new Hit(x + 6, ty + 18, 16, 16, focus));
        if (view.isEmpty()) {
            ctx.drawText(mc.textRenderer, Lang.t("Рецептів немає"), x + 8, ty + 48, Theme.MUTED, false);
            ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(Lang.t("Сервер їх не надіслав"), PW - 14), x + 8, ty + 60, Theme.MUTED, false);
            return;
        }
        viewIdx = Math.max(0, Math.min(viewIdx, view.size() - 1));
        Entry e = view.get(viewIdx);
        int py = ty + 42;
        if (view.size() > 1) {
            ctx.drawText(mc.textRenderer, "<  " + (viewIdx + 1) + "/" + view.size() + "  >", x + 8, py, Theme.accent(), false);
            py += 12;
        }
        if (!e.stationIcon.isEmpty()) {
            ctx.drawItem(e.stationIcon, x + 6, py);
            ctx.drawText(mc.textRenderer, mc.textRenderer.trimToWidth(e.station, PW - 30), x + 26, py + 4, Theme.MUTED, false);
            hits.add(new Hit(x + 6, py, 16, 16, e.stationIcon));
            py += 22;
        }
        if (e.kind == 0) {
            for (int r = 0; r < e.h; r++) {
                for (int c = 0; c < e.w; c++) {
                    int i = r * e.w + c;
                    slot(ctx, mc, x + 8 + c * 18, py + r * 18, i < e.in.size() ? e.in.get(i) : null, mx, my);
                }
            }
            int mid = py + (Math.max(e.h, 1) * 18) / 2 - 9;
            ctx.drawText(mc.textRenderer, "->", x + 8 + 3 * 18 + 6, mid + 5, Theme.TEXT, false);
            slot(ctx, mc, x + 8 + 3 * 18 + 24, mid, List.of(e.result), mx, my);
            py += e.h * 18 + 6;
            if (e.shapeless) {
                ctx.drawText(mc.textRenderer, Lang.t("Без форми"), x + 8, py, Theme.MUTED, false);
            }
        } else {
            int n = e.in.size();
            for (int i = 0; i < n; i++) slot(ctx, mc, x + 8 + i * 18, py, e.in.get(i), mx, my);
            ctx.drawText(mc.textRenderer, "->", x + 8 + 3 * 18 + 6, py + 5, Theme.TEXT, false);
            slot(ctx, mc, x + 8 + 3 * 18 + 24, py, List.of(e.result), mx, my);
            py += 24;
            if (!e.note.isEmpty()) ctx.drawText(mc.textRenderer, e.note, x + 8, py, Theme.MUTED, false);
        }
        ctx.drawText(mc.textRenderer, Lang.t("Клік по предмету — його рецепт"), x + 6, y + h - 11, Theme.MUTED, false);
    }

    // ------------------------------------------------------------------ input

    private static boolean inPanel(int sw, int sh, double mx, double my) {
        if (!open) return mx >= sw - 12 && my >= sh / 2.0 - 22 && my < sh / 2.0 + 22;
        return mx >= left(sw) && mx < left(sw) + PW && my >= top() && my < top() + height(sh);
    }

    /** Returns true when the click was used by the panel. */
    public static boolean click(double mx, double my, int button, int sw, int sh) {
        if (!enabled() || !inPanel(sw, sh, mx, my)) {
            if (enabled()) searchFocus = false;
            return false;
        }
        if (!open) {
            open = true;
            return true;
        }
        int x = left(sw);
        int y = top();
        int h = height(sh);
        if (my < y + 15 && mx > x + PW - 16) {
            open = false;
            searchFocus = false;
            return true;
        }
        if (detail) return clickDetail(mx, my, button, x, y, h);
        int by = y + 17;
        if (my >= by && my < by + 13) {
            searchFocus = true;
            if (button == 1) {
                query = "";
                filter();
            }
            return true;
        }
        searchFocus = false;
        int listTop = by + 17;
        if (my >= listTop && my < y + h - 14) {
            int idx = scroll + (int) ((my - listTop) / 18);
            if (idx >= 0 && idx < shown.size()) {
                history.clear();
                select(shown.get(idx).icon, false);
            }
        }
        return true;
    }

    private static boolean clickDetail(double mx, double my, int button, int x, int y, int h) {
        int ty = y + 17;
        if (my >= ty && my < ty + 13) {
            if (mx < x + 22) {
                if (!history.isEmpty()) select(history.pop(), false);
                else detail = false;
            } else {
                select(focus, !usageMode);
            }
            return true;
        }
        for (Hit hit : hits) {
            if (mx >= hit.x && mx < hit.x + hit.w && my >= hit.y && my < hit.y + hit.h && !hit.stack.isEmpty()) {
                if (!ItemStack.areItemsEqual(hit.stack, focus)) {
                    history.push(focus);
                    select(hit.stack, button == 1);
                }
                return true;
            }
        }
        if (view.size() > 1) {
            int py = ty + 42;
            if (my >= py && my < py + 11) {
                if (mx < x + 60) viewIdx = (viewIdx + view.size() - 1) % view.size();
                else viewIdx = (viewIdx + 1) % view.size();
            }
        }
        return true;
    }

    public static boolean scroll(double mx, double my, double amount, int sw, int sh) {
        if (!enabled() || !open || !inPanel(sw, sh, mx, my)) return false;
        if (detail) {
            if (view.size() > 1) viewIdx = (viewIdx + (amount < 0 ? 1 : view.size() - 1)) % view.size();
        } else {
            scroll -= (int) Math.signum(amount) * 2;
            scroll = Math.max(0, Math.min(scroll, Math.max(0, shown.size() - 1)));
        }
        return true;
    }

    /** Typing into the search box. Returns true if the key was used. */
    public static boolean key(int code, int modifiers) {
        if (!enabled() || !open || detail || !searchFocus) return false;
        if (code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_ENTER) {
            searchFocus = false;
            return true;
        }
        if (code == GLFW.GLFW_KEY_BACKSPACE) {
            if (!query.isEmpty()) query = query.substring(0, query.length() - 1);
        } else if (code >= GLFW.GLFW_KEY_A && code <= GLFW.GLFW_KEY_Z) {
            query += (char) ('a' + (code - GLFW.GLFW_KEY_A));
        } else if (code >= GLFW.GLFW_KEY_0 && code <= GLFW.GLFW_KEY_9) {
            query += (char) ('0' + (code - GLFW.GLFW_KEY_0));
        } else if (code == GLFW.GLFW_KEY_SPACE) {
            query += ' ';
        } else if (code == GLFW.GLFW_KEY_MINUS) {
            query += (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? '_' : '-';
        }
        if (query.length() > 30) query = query.substring(0, 30);
        filter();
        return true;
    }

    public static boolean searching() {
        return enabled() && open && !detail && searchFocus;
    }
}
