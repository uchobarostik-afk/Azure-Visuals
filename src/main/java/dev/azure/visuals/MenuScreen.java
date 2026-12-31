package dev.azure.visuals;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"HUD", "Візуали", "Карта", "Друзі", "Клавіші", "Стиль", "Профілі", "Удар", "Світ", "Інфо", "Косметика", "Утиліти", "Система"};
    private static final int W = 342, H = 340, SIDE = 96, PER_PAGE = 5, KEY_ROWS = 8;
    private static int tab = 0;
    private static int sub = 0;
    private static final int SLIDER_OFFSET = 14, SLIDER_WIDTH = 180;

    private final int[] sliderY = new int[3];
    private int draggingSlider = -1;
    private record Bar(int x, int y, int w, int min, int max, java.util.function.IntConsumer set) {
    }

    private final List<Bar> bars = new ArrayList<>();
    private Bar dragBar;

    private record Zone(int x, int y, int w, int h, Runnable action, Runnable right) {
        Zone(int x, int y, int w, int h, Runnable action) {
            this(x, y, w, h, action, null);
        }
    }

    private final List<Zone> zones = new ArrayList<>();
    private final List<TextFieldWidget> fields = new ArrayList<>();
    private TextFieldWidget searchField;
    private static String searchText = "";
    private final Map<String, Float> knobs = new HashMap<>();

    private float open = 0f;
    private float slide = 0f;
    private boolean closing = false;
    private long last = System.nanoTime();
    private int scroll = 0;
    private boolean waitingKey = false;
    private KeyBinding rebinding = null;
    private String pendingCommand = "";

    // hover hints
    private int lmx, lmy;
    private String hoverField, tipFor;
    private long tipSince;
    // reset buttons: first click arms, second click within 3 seconds does it
    private String resetArmed = "";
    private long resetUntil;
    // favorites: tiles can be dragged to change their order
    private final List<int[]> favRects = new ArrayList<>();
    private final List<String> favFields = new ArrayList<>();
    private int favDrag = -1;
    private String favDragField;
    private boolean favMoved;
    private double favDownX, favDownY;

    /** Settings that each tab's "Скинути" puts back to the default. Saved lists and notes are not touched. */
    private static final String[][] TAB_RESET = {
            {"watermark", "fps", "coords", "effects", "armor", "targetHud", "inspect", "keystrokes", "clock", "speed",
                    "lowHpWarning", "targetInfo", "targetExtra", "armorWarning", "notifications", "itemCounter", "combat", "notesOn", "speedGraph",
                    "durabilityHud", "hpColor", "hudSnap", "onePanel", "sbSize", "sbPos", "hudGrid", "positions", "hudScale", "hudTextScale"},
            {"trail", "jumpCircle", "chinaHat", "crosshair", "zoom", "economy", "smoothHotbar", "smoothInventory", "sprintFov",
                    "overlay", "fxColor", "circleSize", "trailLen", "handScale", "handX", "handY", "crosshairStyle", "overlayScale", "crosshairColor", "crosshairSize", "crosshairDynamic", "crosshairOnTarget", "itemsFlat", "freelook", "betterCam", "camDist", "camSide", "camUp", "outlineOn", "outlineRainbow", "outlineColor", "outlineWidth", "hitColors", "fogOn", "fogDensity", "waterClarity", "fireflies", "leavesFx", "bubbles", "wakes", "atmoPower", "rainSplash", "snowFx",
                    "footprints", "screenDrops", "rainPower", "snowPower", "printPower", "dropPower"},
            {"navigation", "screenMarker", "waypointBeam", "waypointHud", "deathPoint", "eventCoords", "eventDim", "minimap",
                    "mapRotate", "mapMobs", "mapHeads", "mapBlocks", "mapShape", "mapFrame"},
            {"nickMarks", "friendGreen", "friendHud", "friendChat", "friendTint", "friendColor", "friendOnline", "nickStyle",
                    "nickColor", "nickBg", "nickBgAlpha", "nickFriendColor", "nickFriendBg", "friendLeave"},
            {"bindsEnabled"},
            {"accent", "red", "green", "blue", "menuTheme", "menuAnim", "menuScale", "animations", "menuAlpha", "menuStyle", "menuIcons"},
            {},
            {"targetEsp", "killFx", "hitParticles", "attackBar", "cooldownBar", "totemAlert", "damageNumbers", "handSmall", "killStats", "particleType",
                    "particleAmount", "particleColor", "particleAlpha", "swingStyle", "hitSound", "killSound", "killVolume",
                    "particleAnim", "hitTrail", "hitGlow", "damageColor"},
            {"timeMode", "customTime", "weatherMode", "autoSprint", "toolWarning", "elytraWarning", "fullWarning",
                    "hungerWarning", "breakReminder", "skyColor", "cloudColor", "starMode", "fogMatch", "nightVision", "nvPower"},
            {"infoBiome", "infoLight", "infoChunk", "infoDay", "infoNether", "infoSaturation", "infoSlots", "infoHeld",
                    "infoBlock", "infoSession", "infoDistance", "infoDeaths", "infoMemory", "infoDirection", "infoDurability",
                    "infoEntities", "infoTargetDist"},
            {"showCapes", "capeAnim", "capesUrl", "petOn", "petType", "realDrop", "petDance", "petSkin", "accOn", "accModel", "accSlot", "accScale"},
            {"recipeHints", "chatCollapse", "layoutFix", "shulkerView", "tipExtras", "planPin", "userTimers", "pickupLog", "totemRemind", "hotbarWarn", "mentionAlert", "chatHighlight",
                    "timers"},
            {"updateCheck", "fpsPrompt", "favoritesOn", "notifySound", "notifyVolume", "toggleSneak", "dynFps", "nickHider", "lowFire",
                    "noHurtCam", "chatTime"}};

    public MenuScreen() {
        super(Lang.lit("Azure Visuals"));
    }

    // ---- look: icons, colors, collapsible groups

    private static final int[] TAB_COLORS = {0x38BDF8, 0xA78BFA, 0x4ADE80, 0xF472B6, 0xFACC15, 0xFB923C, 0x94A3B8, 0xEF4444,
            0x2DD4BF, 0x60A5FA, 0xE879F9, 0xA3E635, 0x9CA3AF};
    private static final int[] TAB_ICONS = {11, 1, 4, 5, 10, 12, 3, 6, 7, 9, 2, 8, 0};
    /** 7x7 pictures: gear, eye, heart, shield, pin, person, sword, cloud, bell, info, keyboard, box, star. */
    private static final String[][] ICONS = {
            {"...#...", ".#####.", ".#...#.", "##.#.##", ".#...#.", ".#####.", "...#..."},
            {".......", "..###..", ".#...#.", "#..#..#", ".#...#.", "..###..", "......."},
            {".##.##.", "#######", "#######", ".#####.", "..###..", "...#...", "......."},
            {"#######", "#######", "#######", ".#####.", ".#####.", "..###..", "...#..."},
            {"..###..", ".#####.", ".##.##.", ".#####.", "..###..", "...#...", "...#..."},
            {"..###..", "..###..", "..###..", ".#####.", "#.###.#", "..#.#..", "..#.#.."},
            {"......#", ".....##", "....##.", "#..##..", ".####..", "..##...", ".#..#.."},
            {".......", "..##...", ".####.#", "#######", "#######", ".#####.", "......."},
            {"...#...", "..###..", ".#####.", ".#####.", ".#####.", "#######", "..###.."},
            {"..###..", "..###..", ".......", "..###..", "..###..", "..###..", "..###.."},
            {".......", "#######", "#.#.#.#", "#######", "#.....#", "#######", "......."},
            {".......", ".#####.", "###.###", "#######", "#.###.#", "#.....#", "#######"},
            {"...#...", "...#...", "#######", ".#####.", "..###..", ".##.##.", ".#...#."}};
    private static final Object[][] FIELD_ICONS = {
            {"hp", 2}, {"health", 2}, {"hunger", 2}, {"saturation", 2}, {"armor", 3}, {"durab", 3}, {"totem", 3}, {"tool", 3},
            {"waypoint", 4}, {"map", 4}, {"nav", 4}, {"coords", 4}, {"death", 4}, {"event", 4}, {"screenmarker", 4},
            {"friend", 5}, {"nick", 5}, {"pet", 5}, {"inspect", 5}, {"capes", 5}, {"target", 5},
            {"hit", 6}, {"attack", 6}, {"combat", 6}, {"damage", 6}, {"kill", 6}, {"swing", 6}, {"particle", 6}, {"cooldown", 6},
            {"weather", 7}, {"rain", 7}, {"snow", 7}, {"sky", 7}, {"fog", 7}, {"cloud", 7}, {"star", 7}, {"time", 7}, {"night", 7},
            {"foot", 7}, {"screendrops", 7},
            {"notif", 8}, {"sound", 8}, {"warn", 8}, {"remind", 8}, {"alert", 8}, {"mention", 8}, {"break", 8},
            {"keystroke", 10}, {"bind", 10},
            {"item", 11}, {"drop", 11}, {"pickup", 11}, {"hotbar", 11}, {"inventory", 11}, {"slots", 11}, {"recipe", 11}, {"timers", 11},
            {"info", 9}, {"fps", 9}, {"clock", 9}, {"speed", 9}, {"watermark", 9}, {"effects", 1}, {"zoom", 1}, {"crosshair", 1},
            {"overlay", 1}, {"trail", 1}, {"jump", 1}, {"hat", 1}, {"sprint", 1}, {"smooth", 1}};
    private static final Set<String> COLLAPSED = new HashSet<>(Set.of("Зручності", "Інше"));

    private static int iconFor(String field) {
        String f = field.toLowerCase();
        for (Object[] rule : FIELD_ICONS) if (f.contains((String) rule[0])) return (Integer) rule[1];
        return 0;
    }

    private static boolean colorful() {
        return AzureVisuals.config.menuStyle == 1;
    }

    private static int mix(int from, int to, float part) {
        int r = (int) (((from >> 16) & 255) * (1 - part) + ((to >> 16) & 255) * part);
        int g = (int) (((from >> 8) & 255) * (1 - part) + ((to >> 8) & 255) * part);
        int b = (int) ((from & 255) * (1 - part) + (to & 255) * part);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Colour of buttons and rows: plain dark, or tinted with the accent in the colourful style. */
    private static int card() {
        return colorful() ? mix(Theme.CARD, Theme.accent(), 0.16f) : Theme.CARD;
    }

    private static float panelAlpha() {
        return Math.max(0.3f, Math.min(1f, AzureVisuals.config.menuAlpha / 100f));
    }

    private void icon(DrawContext ctx, int index, int x, int y, int color, float a) {
        String[] rows = ICONS[Math.floorMod(index, ICONS.length)];
        int argb = Theme.fade(0xFF000000 | color, a);
        for (int r = 0; r < 7; r++) {
            for (int c = 0; c < 7; c++) {
                if (rows[r].charAt(c) == '#') ctx.fill(x + c, y + r, x + c + 1, y + r + 1, argb);
            }
        }
    }

    /** Switches in two columns. A row with an empty field is a group header that folds the switches below it. */
    private int grid(DrawContext ctx, String[][] items, int cx, int y0, float a, float dt) {
        int y = y0;
        int col = 0;
        boolean hidden = false;
        for (String[] item : items) {
            if (item[1].isEmpty()) {
                if (col == 1) {
                    y += 22;
                    col = 0;
                }
                boolean closed = COLLAPSED.contains(item[0]);
                boolean hover = inside(lmx, lmy, cx, y, 226, 17);
                Theme.round(ctx, cx, y, 226, 17, 5, Theme.fade(mix(Theme.CARD, Theme.accent(), hover ? 0.3f : 0.12f), a));
                int ax = cx + 7, ay = y + 6;
                int tri = Theme.fade(Theme.accent(), a);
                if (closed) {
                    for (int i = 0; i < 3; i++) ctx.fill(ax + i, ay + i, ax + i + 1, ay + 5 - i, tri);
                } else {
                    for (int i = 0; i < 3; i++) ctx.fill(ax + i, ay + i, ax + 5 - i, ay + i + 1, tri);
                }
                text(ctx, item[0], cx + 17, y + 5, Theme.TEXT, a);
                String name = item[0];
                zones.add(new Zone(cx, y, 226, 17, () -> {
                    if (!COLLAPSED.remove(name)) COLLAPSED.add(name);
                }));
                y += 20;
                hidden = closed;
                col = 0;
                continue;
            }
            if (hidden) continue;
            tgAt(ctx, item[0], item[1], cx + col * 116, y, a, dt);
            if (++col == 2) {
                col = 0;
                y += 22;
            }
        }
        return (col == 1 ? y + 22 : y) - y0;
    }

    private float uiScale() {
        int percent = AzureVisuals.config.menuScale;
        float fit = Math.min(width / (W + 12f), height / (H + 12f));
        float want = percent <= 0 ? 9f : percent / 100f;
        return Math.max(0.6f, Math.min(want, fit));
    }

    private int left() {
        return (int) ((width / uiScale() - W) / 2);
    }

    private int top() {
        return (int) ((height / uiScale() - H) / 2);
    }

    @Override
    protected void init() {
        fields.clear();
        int x = left() + SIDE + 8;
        int y = top();
        if (tab == 2 && sub == 0) {
            field(x, y + 48, 90, "Назва", 24);
            field(x + 94, y + 48, 94, "x y z", 40);
        } else if (tab == 3 && sub == 0) {
            field(x, y + 48, 188, "Нік", 16);
        } else if (tab == 3 && sub == 2) {
            field(x, y + 48, 226, "Нова назва групи", 16);
        } else if (tab == 4 && sub == 0) {
            field(x, y + 48, 226, "/команда", 200);
        } else if (tab == 8) {
            field(x, y + 30, 140, "18:30", 5);
        } else if (tab == 6 && sub == 1) {
            field(x, y + 76, 140, "https://…", 300);
        } else if (tab == 10) {
            field(x, y + 98, 226, "https://…/capes.json", 300);
            fields.get(0).setText(AzureVisuals.config.capesUrl);
        }
        makeSearch();
    }

    private void makeSearch() {
        searchField = new TextFieldWidget(textRenderer, Math.round((left() + W - 124) * uiScale()),
                Math.round((top() + 7) * uiScale()), Math.round(112 * uiScale()), Math.round(16 * uiScale()), Lang.lit("Пошук"));
        searchField.setMaxLength(24);
        searchField.setPlaceholder(Lang.lit("§8Пошук функцій"));
        searchField.setText(searchText);
        searchField.setChangedListener(t -> searchText = t);
        searchField.visible = false;
        addDrawableChild(searchField);
    }

    private static boolean flag(String name) {
        try {
            return Config.class.getField(name).getBoolean(AzureVisuals.config);
        } catch (Exception e) {
            return false;
        }
    }

    private static void flip(String name) {
        try {
            java.lang.reflect.Field f = Config.class.getField(name);
            f.setBoolean(AzureVisuals.config, !f.getBoolean(AzureVisuals.config));
        } catch (Exception ignored) {
        }
    }

    private boolean showingFavorites() {
        Config c = AzureVisuals.config;
        return c.favoritesOn && searchText.isBlank() && searchField != null && searchField.isFocused();
    }

    private void searchResults(DrawContext ctx, int cx, int y, float a, float dt) {
        Config c = AzureVisuals.config;
        boolean favs = searchText.isBlank();
        String q = searchText.trim().toLowerCase();
        favRects.clear();
        favFields.clear();
        int shown = 0;
        if (favs) {
            text(ctx, c.favorites.size() > 1 ? "★ Улюблені · тягни, щоб змінити порядок" : "★ Улюблені", cx, y + 28,
                    Theme.MUTED, a);
            // in the order the player arranged them
            for (String field : new ArrayList<>(c.favorites)) {
                String label = SearchIndex.label(field);
                if (label == null) continue;
                if (shown >= 20) break;
                int x = cx + (shown % 2) * 116;
                int ty = y + 40 + (shown / 2) * 22;
                Runnable right = tgDraw(ctx, label, field, x, ty, a, dt);
                zones.add(new Zone(x, ty, 110, 18, () -> {
                }, right));
                favRects.add(new int[]{x, ty, 110, 18});
                favFields.add(field);
                shown++;
            }
        } else {
            for (String[] item : SearchIndex.ITEMS) {
                String tp = SearchIndex.tip(item[1]);
                if (!Lang.t(item[0]).toLowerCase().contains(q) && (tp == null || !tp.toLowerCase().contains(q))) continue;
                if (shown >= 20) break;
                tgAt(ctx, item[0], item[1], cx + (shown % 2) * 116, y + 28 + (shown / 2) * 22, a, dt);
                shown++;
            }
        }
        if (shown == 0) {
            note(ctx, favs ? "Поки порожньо. Натисни ПКМ по будь-якому перемикачу, щоб додати його сюди."
                    : "Нічого не знайдено", cx, y + (favs ? 44 : 34), a);
        }
    }

    // ---- resets

    private void armReset(String id, Runnable action) {
        long now = System.currentTimeMillis();
        if (id.equals(resetArmed) && now < resetUntil) {
            resetArmed = "";
            action.run();
        } else {
            resetArmed = id;
            resetUntil = now + 3000;
        }
    }

    private boolean armed(String id) {
        return id.equals(resetArmed) && System.currentTimeMillis() < resetUntil;
    }

    private void resetKeys() {
        for (KeyBinding k : AzureVisuals.KEYS) {
            Integer code = AzureVisuals.KEY_DEFAULTS.get(k);
            if (code != null) k.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(code));
        }
        KeyBinding.updateKeysByCode();
        client.options.write();
    }

    private void resetTab(int index) {
        Config c = AzureVisuals.config;
        if (index == 6) {
            c.profiles.clear();
            c.layouts.clear();
        } else {
            c.resetFields(TAB_RESET[index]);
        }
        if (index == 4) resetKeys();
        HitParticles.markDirty();
        c.save();
        Extras.notify("Вкладку «" + TABS[index] + "» скинуто");
    }

    private void resetEverything() {
        Backup.snapshot();
        AzureVisuals.config.resetAll();
        resetKeys();
        HitParticles.markDirty();
        Extras.notify("Усі налаштування скинуто. Копія збережена");
    }

    private void drawTip(DrawContext ctx, float lw, float lh, long now, boolean ready) {
        if (!ready || hoverField == null) {
            tipFor = null;
            return;
        }
        if (!hoverField.equals(tipFor)) {
            tipFor = hoverField;
            tipSince = now;
        }
        String tip = SearchIndex.tip(hoverField);
        if (tip == null || now - tipSince < 350_000_000L) return;
        List<OrderedText> lines = textRenderer.wrapLines(Lang.lit(tip), 150);
        int w = 0;
        for (OrderedText line : lines) w = Math.max(w, textRenderer.getWidth(line));
        int h = lines.size() * 10;
        int x = Math.max(2, Math.min(lmx + 10, (int) lw - w - 14));
        int y = Math.max(2, Math.min(lmy + 12, (int) lh - h - 10));
        Theme.round(ctx, x - 1, y - 1, w + 10, h + 8, 4, Theme.fade(Theme.accent(), 0.7f));
        Theme.round(ctx, x, y, w + 8, h + 6, 4, 0xF0101420);
        for (int i = 0; i < lines.size(); i++) {
            ctx.drawText(textRenderer, lines.get(i), x + 4, y + 3 + i * 10, Theme.TEXT, false);
        }
    }

    private void field(int x, int y, int w, String hint, int max) {
        TextFieldWidget f = new TextFieldWidget(textRenderer, Math.round(x * uiScale()), Math.round(y * uiScale()),
                Math.round(w * uiScale()), Math.round(18 * uiScale()), Lang.lit(hint));
        f.setMaxLength(max);
        f.setPlaceholder(Lang.lit("§8" + hint));
        f.visible = false;
        fields.add(f);
        addDrawableChild(f);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
    }

    private static final String[] WAYPOINT_SUBS = {"Мітки", "Мінікарта"};
    private static final String[] KEY_SUBS = {"Команди", "Клавіші мода"};
    private static final String[] PROFILE_SUBS = {"Профілі", "Обмін"};
    private static final String[] VISUAL_SUBS = {"Основне", "Погода й земля", "Атмосфера", "Камера"};
    private static final String[] COMBAT_SUBS = {"Удар", "Частинки"};
    private static final String[] FRIEND_SUBS = {"Список", "Вигляд", "Групи"};

    @Override
    public void render(DrawContext ctx, int rawX, int rawY, float delta) {
        float ui = uiScale();
        int mouseX = (int) (rawX / ui);
        int mouseY = (int) (rawY / ui);
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1_000_000_000f);
        last = now;
        boolean anim = AzureVisuals.config.animations;
        if (anim) {
            open = closing ? Math.max(0f, open - dt * 5f) : Math.min(1f, open + dt * 4f);
            slide = Math.min(1f, slide + dt * 5f);
        } else {
            open = closing ? 0f : 1f;
            slide = 1f;
        }
        if (closing && open <= 0f) {
            AzureVisuals.config.save();
            client.setScreen(null);
            return;
        }
        float ease = 1f - (float) Math.pow(1f - open, 3);
        float slideEase = 1f - (float) Math.pow(1f - slide, 3);
        boolean ready = open >= 1f && !closing;
        boolean searching = !searchText.isBlank() || showingFavorites();
        for (TextFieldWidget f : fields) f.visible = ready && !searching;
        if (searchField != null) searchField.visible = ready;

        float pa = panelAlpha();
        ctx.fill(0, 0, width, height, Theme.fade(0x90000000, ease * (0.35f + 0.65f * pa)));
        zones.clear();
        bars.clear();
        lmx = mouseX;
        lmy = mouseY;
        hoverField = null;

        int style = AzureVisuals.config.menuAnim;
        float scale = style == 2 ? 0.5f + 0.5f * ease : style == 3 ? 1f : 0.85f + 0.15f * ease;
        float offsetX = style == 1 ? (1f - ease) * -90f : 0f;
        float offsetY = style == 0 ? (1f - ease) * 20f : 0f;
        float lw = width / ui;
        float lh = height / ui;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(ui, ui);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(lw / 2f + offsetX, lh / 2f + offsetY);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-lw / 2f, -lh / 2f);

        int x = left();
        int y = top();
        Theme.shadow(ctx, x, y, W, H, ease * pa);
        Theme.round(ctx, x, y, W, H, 8, Theme.fade(Theme.menuBg(), ease * pa));
        Theme.round(ctx, x + 3, y + 3, SIDE - 3, H - 6, 6, Theme.fade(Theme.CARD, ease * pa));
        boolean fancy = colorful();
        int headColor = fancy ? 0xFF000000 | TAB_COLORS[Math.floorMod(tab, TAB_COLORS.length)] : Theme.accent();
        ctx.fillGradient(x + SIDE, y + 3, x + W - 6, y + 28, Theme.fade(headColor, (fancy ? 0.38f : 0.22f) * ease), 0);
        text(ctx, "§lAzure", x + 10, y + 10, Theme.accent(), ease);

        for (int i = 0; i < TABS.length; i++) {
            int ty = y + 28 + i * 22;
            int index = i;
            int tabColor = fancy ? 0xFF000000 | TAB_COLORS[i] : Theme.accent();
            boolean hover = inside(mouseX, mouseY, x + 4, ty, SIDE - 8, 20);
            float glow = animate("tab" + i, i == tab ? 1f : hover ? 0.4f : 0f, dt);
            if (glow > 0.02f) Theme.round(ctx, x + 6, ty, SIDE - 9, 20, 5, Theme.fade(tabColor, (fancy ? 0.4f : 0.3f) * glow * ease));
            icon(ctx, TAB_ICONS[i], x + 11, ty + 6, fancy ? tabColor & 0xFFFFFF : (i == tab ? 0xE6EDF3 : 0x8B98AD), ease);
            text(ctx, TABS[i], x + 23, ty + 6, i == tab ? Theme.TEXT : Theme.MUTED, ease);
            zones.add(new Zone(x + 4, ty, SIDE - 8, 20, () -> switchTab(index)));
        }

        int cx = x + SIDE + 8 + (int) ((1f - slideEase) * 14);
        int cy = y + 10;
        float a = ease * Math.max(0.05f, slideEase);
        text(ctx, TABS[tab], cx, cy, Theme.TEXT, a);
        if (!searching) {
            String resetId = "tab" + tab;
            boolean on = armed(resetId);
            String resetLabel = on ? "Точно?" : "Скинути";
            int rx = cx + textRenderer.getWidth(Lang.t(TABS[tab])) + 10;
            int rw = textRenderer.getWidth(Lang.t(resetLabel)) + 6;
            boolean hover = inside(mouseX, mouseY, rx - 3, y + 7, rw, 16);
            text(ctx, resetLabel, rx, cy, on ? 0xFFFF5555 : hover ? Theme.accent() : Theme.MUTED, a);
            int tabIndex = tab;
            zones.add(new Zone(rx - 3, y + 7, rw, 16, () -> armReset(resetId, () -> resetTab(tabIndex))));
        }

        Config c = AzureVisuals.config;
        if (searching) {
            searchResults(ctx, cx, y, a, dt);
        } else switch (tab) {
            case 0 -> hudTab(ctx, cx, y, mouseX, mouseY, a, dt);
            case 1 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, VISUAL_SUBS);
                if (sub == 0) visualsTab(ctx, cx, y + 22, mouseX, mouseY, a, dt);
                else if (sub == 1) weatherTab(ctx, cx, y, mouseX, mouseY, a, dt);
                else if (sub == 2) atmoTab(ctx, cx, y + 22, mouseX, mouseY, a, dt);
                else cameraTab(ctx, cx, y + 22, mouseX, mouseY, a, dt);
            }
            case 2 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, WAYPOINT_SUBS);
                if (sub == 0) waypointTab(ctx, cx, y, mouseX, mouseY, a, dt);
                else minimapTab(ctx, cx, y, mouseX, mouseY, a, dt);
            }
            case 3 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, FRIEND_SUBS);
                if (sub == 0) friendTab(ctx, cx, y, mouseX, mouseY, a, dt);
                else if (sub == 1) friendLook(ctx, cx, y, mouseX, mouseY, a, dt);
                else groupTab(ctx, cx, y, mouseX, mouseY, a);
            }
            case 4 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, KEY_SUBS);
                if (sub == 0) bindTab(ctx, cx, y, mouseX, mouseY, a, dt);
                else modKeysTab(ctx, cx, y, mouseX, mouseY, a);
            }
            case 5 -> styleTab(ctx, cx, y, mouseX, mouseY, a, dt);
            case 6 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, PROFILE_SUBS);
                if (sub == 0) profilesTab(ctx, cx, y, mouseX, mouseY, a);
                else shareTab(ctx, cx, y, mouseX, mouseY, a);
            }
            case 7 -> {
                subTabs(ctx, cx, y, mouseX, mouseY, a, COMBAT_SUBS);
                combatTab(ctx, cx, y, mouseX, mouseY, a, dt);
            }
            case 8 -> worldTab(ctx, cx, y, mouseX, mouseY, a, dt);
            case 9 -> infoTab(ctx, cx, y, a, dt);
            case 10 -> cosmeticsTab(ctx, cx, y, mouseX, mouseY, a, dt);
            case 11 -> toolsTab(ctx, cx, y, mouseX, mouseY, a, dt);
            case 12 -> systemTab(ctx, cx, y, mouseX, mouseY, a, dt);
        }

        drawTip(ctx, lw, lh, now, ready);
        ctx.getMatrices().popMatrix();
        ctx.getMatrices().popMatrix();
        super.render(ctx, rawX, rawY, delta);
    }

    private void subTabs(DrawContext ctx, int cx, int y, int mx, int my, float a, String[] names) {
        int n = names.length;
        int w = (226 - (n - 1) * 6) / n;
        for (int i = 0; i < n; i++) {
            int index = i;
            int bx = cx + i * (w + 6);
            boolean active = i == sub;
            boolean hover = inside(mx, my, bx, y + 26, w, 18);
            Theme.round(ctx, bx, y + 26, w, 18, 5, Theme.fade(active ? Theme.accent() : card(), active ? 0.55f * a : a));
            if (hover && !active) Theme.round(ctx, bx, y + 26, w, 18, 5, Theme.fade(Theme.accent(), 0.25f * a));
            String label = textRenderer.trimToWidth(Lang.t(names[i]), w - 8);
            text(ctx, label, bx + (w - textRenderer.getWidth(label)) / 2, y + 31, Theme.TEXT, a);
            zones.add(new Zone(bx, y + 26, w, 18, () -> switchSub(index)));
        }
    }

    private void hudTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        String[][] items = {
                {"Інформація", ""},
                {"Watermark", "watermark"}, {"FPS і пінг", "fps"}, {"Координати", "coords"}, {"Ефекти", "effects"},
                {"Броня", "armor"}, {"Годинник", "clock"}, {"Швидкість", "speed"}, {"Графік пінгу", "speedGraph"},
                {"Бій і ціль", ""},
                {"Target HUD", "targetHud"}, {"Одяг у Target", "inspect"}, {"CPS і комбо", "combat"},
                {"Кольорове HP", "hpColor"}, {"Міцність (HUD)", "durabilityHud"}, {"Мало HP", "lowHpWarning"}, {"Блок/моб у цілі", "targetInfo"}, {"Дистанція й броня цілі", "targetExtra"},
                {"Інше", ""},
                {"Клавіші", "keystrokes"}, {"Знос броні", "armorWarning"}, {"Сповіщення", "notifications"},
                {"Предмети", "itemCounter"}, {"Нотатки", "notesOn"}, {"Прилипання HUD", "hudSnap"}};
        grid(ctx, items, cx, y + 28, a, dt);
        Config c = AzureVisuals.config;
        String[] sbSizes = {"Як є", "Менша", "Маленька", "Сховати"};
        String[] sbPlaces = {"Посередині", "Нижче", "Значно нижче", "Значно вище", "Вище"};
        button(ctx, "Таблиця: " + sbSizes[Math.floorMod(c.sbSize, 4)], cx, y + H - 70, 110, mx, my, a,
                () -> c.sbSize = (c.sbSize + 1) % 4);
        button(ctx, sbPlaces[Math.floorMod(c.sbPos, 5)], cx + 116, y + H - 70, 110, mx, my, a,
                () -> c.sbPos = (c.sbPos + 1) % 5);
        tgAt(ctx, "Одна панель", "onePanel", cx, y + H - 48, a, dt);
        button(ctx, "Перемістити HUD", cx, y + H - 26, 110, mx, my, a, () -> client.setScreen(new HudEditorScreen()));
        button(ctx, "Текст цілі: " + c.hudTextScale + "%", cx + 116, y + H - 26, 110, mx, my, a,
                () -> c.hudTextScale = c.hudTextScale >= 130 ? 70 : c.hudTextScale + 10);
    }

    private void visualsTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {
                {"Слід", "trail"}, {"Коло стрибка", "jumpCircle"}, {"China hat", "chinaHat"}, {"Свій приціл", "crosshair"},
                {"Зум", "zoom"}, {"Економ FPS", "economy"}, {"Плавн. хотбар", "smoothHotbar"}, {"Плавн. інвентар", "smoothInventory"},
                {"FOV спринту", "sprintFov"}, {"Картинка", "overlay"}, {"Приціл динамічний", "crosshairDynamic"}, {"Колір на цілі", "crosshairOnTarget"}};
        int d = grid(ctx, items, cx, y + 28, a, dt) - 110;
        String[] styles = {"Хрест", "Крапка", "Хрест із крапкою"};
        button(ctx, "Приціл: " + styles[Math.floorMod(c.crosshairStyle, 3)], cx, y + d + 142, 226, mx, my, a,
                () -> c.crosshairStyle = (c.crosshairStyle + 1) % 3);
        button(ctx, "Колір: " + HitParticles.COLOR_NAMES[Math.floorMod(c.crosshairColor, HitParticles.COLOR_NAMES.length)],
                cx, y + d + 164, 110, mx, my, a, () -> c.crosshairColor = (c.crosshairColor + 1) % HitParticles.COLOR_NAMES.length);
        String[] sizes = {"Малий", "Середній", "Великий", "Дуже великий"};
        button(ctx, "Розмір: " + sizes[Math.floorMod(c.crosshairSize, 4)], cx + 116, y + d + 164, 110, mx, my, a,
                () -> c.crosshairSize = (c.crosshairSize + 1) % 4);
        button(ctx, "Оновити картинку", cx, y + d + 186, 110, mx, my, a, () -> Extras.notify(Overlay.reload()));
        button(ctx, "Розмір: " + c.overlayScale + "%", cx + 116, y + d + 186, 110, mx, my, a,
                () -> c.overlayScale = c.overlayScale >= 200 ? 50 : c.overlayScale + 25);
        note(ctx, "Картинка береться з файлу config/azurevisuals/overlay.png", cx, y + d + 210, a);
        button(ctx, "Колір ефектів: " + Fx.colorName(c.fxColor), cx, y + d + 228, 226, mx, my, a,
                () -> c.fxColor = (c.fxColor + 1) % (HitParticles.COLOR_NAMES.length + 1));
        button(ctx, "Коло: " + Fx.CIRCLE_NAMES[Math.floorMod(c.circleSize, 3)], cx, y + d + 250, 110, mx, my, a,
                () -> c.circleSize = (c.circleSize + 1) % 3);
        button(ctx, "Слід: " + Fx.TRAIL_NAMES[Math.floorMod(c.trailLen, 3)], cx + 116, y + d + 250, 110, mx, my, a,
                () -> c.trailLen = (c.trailLen + 1) % 3);
    }

    private void waypointTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        button(ctx, "+", cx + 192, y + 48, 34, mx, my, a, this::addWaypoint);
        List<Config.Waypoint> list = Waypoints.here(client);
        scroll = Math.max(0, Math.min(scroll, list.size() - 4));
        for (int i = scroll; i < Math.min(list.size(), scroll + 4); i++) {
            Config.Waypoint w = list.get(i);
            int ry = y + 70 + (i - scroll) * 20;
            Theme.round(ctx, cx, ry, 226, 18, 5, Theme.fade(card(), a));
            int catColor = 0xFF000000 | Waypoints.CAT_COLORS[Waypoints.cat(w)];
            Theme.round(ctx, cx + 4, ry + 4, 10, 10, 3, Theme.fade(catColor, a));
            zones.add(new Zone(cx + 2, ry, 16, 18, () -> {
                w.category = (Waypoints.cat(w) + 1) % Waypoints.CAT_NAMES.length;
                Extras.notify("Категорія: " + Waypoints.CAT_NAMES[w.category]);
            }));
            text(ctx, textRenderer.trimToWidth(w.name + " §7" + w.x + " " + w.z, 124), cx + 19, ry + 5,
                    w.pinned ? 0xFFFFD84A : Theme.TEXT, a);
            link(ctx, "Йти", cx + 148, ry, mx, my, a, () -> {
                if (w.pinned) w.pinned = false;
                else Waypoints.pin(w);
            });
            link(ctx, "Дати", cx + 178, ry, mx, my, a, () -> Sharing.share(client, w));
            link(ctx, "✕", cx + 212, ry, mx, my, a, () -> c.waypoints.remove(w));
        }
        if (list.isEmpty()) text(ctx, "Міток ще немає", cx, y + 76, Theme.MUTED, a);
        String[][] items = {
                {"Стрілка", "navigation"}, {"Маркер", "screenMarker"}, {"Стовп", "waypointBeam"},
                {"Список міток", "waypointHud"}, {"Мітка смерті", "deathPoint"}, {"Мітка з івенту", "eventCoords"}};
        grid(ctx, items, cx, y + 158, a, dt);
        button(ctx, "Світ івенту: " + EventCoords.WORLDS[Math.floorMod(c.eventDim, EventCoords.WORLDS.length)], cx, y + 224, 226,
                mx, my, a, () -> c.eventDim = (c.eventDim + 1) % EventCoords.WORLDS.length);
        if (Sharing.pending != null) {
            button(ctx, "Прийняти: " + Sharing.pending.name, cx, y + 246, 226, mx, my, a, Sharing::accept);
        }
    }

    private void minimapTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {{"Мінікарта", "minimap"}, {"Крутити карту", "mapRotate"}, {"Радар мобів", "mapMobs"}, {"Голови мобів", "mapHeads"}, {"Режим печер", "mapCave"}};
        grid(ctx, items, cx, y + 52, a, dt);
        button(ctx, "Масштаб: " + Minimap.blocks() + " бл.", cx, y + 102, 110, mx, my, a, () -> {
            int[] steps = {40, 64, 88, 112};
            int next = 0;
            for (int i = 0; i < steps.length; i++) if (steps[i] == Minimap.blocks()) next = (i + 1) % steps.length;
            c.mapBlocks = steps[next];
        });
        button(ctx, "Форма: " + Minimap.SHAPE_NAMES[Math.floorMod(c.mapShape, 3)], cx + 116, y + 102, 110, mx, my, a,
                () -> c.mapShape = (c.mapShape + 1) % 3);
        button(ctx, "Рамка: " + Minimap.FRAME_NAMES[Math.floorMod(c.mapFrame, 5)], cx, y + 124, 110, mx, my, a,
                () -> c.mapFrame = (c.mapFrame + 1) % 5);
        button(ctx, "Повна карта", cx + 116, y + 124, 110, mx, my, a, () -> client.setScreen(new FullMapScreen()));
        note(ctx, "Обертання працює лише для круглої форми. Повну карту відкриває клавіша зі вкладки «Клавіші».", cx, y + 152, a);
    }

    private void link(DrawContext ctx, String label, int x, int y, int mx, int my, float a, Runnable action) {
        int w = textRenderer.getWidth(Lang.t(label)) + 6;
        boolean hover = inside(mx, my, x, y, w, 18);
        text(ctx, label, x + 3, y + 5, hover ? Theme.accent() : Theme.MUTED, a);
        zones.add(new Zone(x, y, w, 18, action));
    }

    private static int listMode = 0;
    private static final String[] LIST_NAMES = {"Друзі ★", "Вороги ✖", "Адміни ♛"};

    private List<String> activeList() {
        Config c = AzureVisuals.config;
        return listMode == 0 ? c.friends : listMode == 1 ? c.enemies : c.staff;
    }

    private void friendTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        List<String> names = activeList();
        button(ctx, "+", cx + 192, y + 48, 34, mx, my, a, this::addFriend);
        scroll = Math.max(0, Math.min(scroll, names.size() - 4));
        for (int i = scroll; i < Math.min(names.size(), scroll + 4); i++) {
            String name = names.get(i);
            int ry = y + 70 + (i - scroll) * 20;
            Runnable delete = () -> {
                names.remove(name);
                if (listMode == 0) {
                    String key = name.toLowerCase();
                    c.friendMarks.remove(key);
                    c.friendColors.remove(key);
                    c.friendSounds.remove(key);
                    c.friendGroupOf.remove(key);
                }
            };
            if (listMode != 0) {
                row(ctx, name, cx, ry, mx, my, a, delete);
                continue;
            }
            String key = name.toLowerCase();
            Theme.round(ctx, cx, ry, 226, 18, 5, Theme.fade(card(), a));
            text(ctx, textRenderer.trimToWidth(name, 66), cx + 5, ry + 5, Theme.TEXT, a);
            // own colour: click for the next one, the last click puts it back to common
            int swatch = 0xFF000000 | c.friendRgb(name);
            Theme.round(ctx, cx + 74, ry + 4, 10, 10, 3, Theme.fade(swatch, a));
            zones.add(new Zone(cx + 72, ry, 14, 18, () -> {
                Integer cur = c.friendColors.get(key);
                int next = cur == null ? 0 : cur + 1;
                if (next >= Config.FRIEND_COLORS.length) c.friendColors.remove(key);
                else c.friendColors.put(key, next);
            }, () -> c.friendColors.remove(key)));
            int group = c.groupOf(name);
            link(ctx, group < 0 ? "Гр." : textRenderer.trimToWidth(Lang.t(c.groupNames[group]), 34), cx + 88, ry, mx, my, a, () -> {
                int next = group + 1;
                if (next >= c.groupNames.length) c.friendGroupOf.remove(key);
                else c.friendGroupOf.put(key, next);
            });
            String mark = c.friendMark(name);
            link(ctx, mark.isEmpty() ? "Мітка" : mark, cx + 130, ry, mx, my, a, () -> markClick(name));
            int snd = c.friendSounds.getOrDefault(key, 0);
            link(ctx, snd == 0 ? "♪" : snd >= 5 ? "♪✕" : "♪" + snd, cx + 176, ry, mx, my, a, () -> {
                int next = (snd + 1) % 6;
                if (next == 0) c.friendSounds.remove(key);
                else c.friendSounds.put(key, next);
                if (next >= 1 && next <= 4) Extras.playNotify(client, next);
            });
            boolean hover = inside(mx, my, cx + 210, ry, 16, 18);
            text(ctx, "✕", cx + 215, ry + 5, hover ? 0xFFFF5555 : Theme.MUTED, a);
            zones.add(new Zone(cx + 210, ry, 16, 18, delete));
        }
        if (names.isEmpty()) text(ctx, "Список порожній", cx, y + 76, Theme.MUTED, a);
        button(ctx, "Список: " + LIST_NAMES[listMode], cx, y + 154, 226, mx, my, a, () -> {
            listMode = (listMode + 1) % 3;
            scroll = 0;
        });
        if (listMode == 0) {
            note(ctx, "У рядку: колір (ПКМ — скинути), група, мітка, звук ♪ (♪✕ — без звуку). Впиши до 6 символів у поле й клікни «Мітка» — буде свій текст.",
                    cx, y + 178, a);
        }
    }

    /** Click on a friend's mark: typed text becomes the mark, otherwise the next ready icon is taken. */
    private void markClick(String name) {
        Config c = AzureVisuals.config;
        String typed = fields.isEmpty() ? "" : fields.get(0).getText().trim();
        if (!typed.isEmpty()) {
            c.setFriendMark(name, typed.length() > 6 ? typed.substring(0, 6) : typed);
            fields.get(0).setText("");
            return;
        }
        String current = c.ownMark(name);
        int at = 0;
        for (int i = 0; i < Config.MARKS.length; i++) if (Config.MARKS[i].equals(current)) at = i;
        c.setFriendMark(name, Config.MARKS[(at + 1) % Config.MARKS.length]);
    }

    private void friendLook(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {{"Значки ніків", "nickMarks"}, {"Зелені ніки", "friendGreen"}, {"Список друзів", "friendHud"},
                {"Колір у чаті", "friendChat"}, {"Колір броні", "friendTint"}, {"Друг онлайн", "friendOnline"},
                {"Друг вийшов", "friendLeave"}};
        grid(ctx, items, cx, y + 50, a, dt);
        int swatch = 0xFF000000 | c.friendRgb();
        button(ctx, "Колір друзів: " + Config.FRIEND_COLOR_NAMES[Math.floorMod(c.friendColor, Config.FRIEND_COLOR_NAMES.length)],
                cx, y + 118, 206, mx, my, a, () -> c.friendColor = (c.friendColor + 1) % Config.FRIEND_COLOR_NAMES.length);
        Theme.round(ctx, cx + 210, y + 118, 16, 18, 4, Theme.fade(swatch, a));
        tgAt(ctx, "Стиль ніків", "nickStyle", cx, y + 142, a, dt);
        int colors = Config.NICK_COLOR_NAMES.length;
        int backs = Config.NICK_BG_NAMES.length;
        text(ctx, "Усі гравці", cx, y + 166, Theme.MUTED, a);
        button(ctx, "Колір: " + Config.NICK_COLOR_NAMES[Math.floorMod(c.nickColor, colors)], cx, y + 178, 110, mx, my, a,
                () -> c.nickColor = (c.nickColor + 1) % colors);
        button(ctx, "Фон: " + Config.NICK_BG_NAMES[Math.floorMod(c.nickBg, backs)], cx + 116, y + 178, 110, mx, my, a,
                () -> c.nickBg = (c.nickBg + 1) % backs);
        text(ctx, "Друзі", cx, y + 200, Theme.MUTED, a);
        button(ctx, "Колір: " + Config.NICK_COLOR_NAMES[Math.floorMod(c.nickFriendColor, colors)], cx, y + 212, 110, mx, my, a,
                () -> c.nickFriendColor = (c.nickFriendColor + 1) % colors);
        button(ctx, "Фон: " + Config.NICK_BG_NAMES[Math.floorMod(c.nickFriendBg, backs)], cx + 116, y + 212, 110, mx, my, a,
                () -> c.nickFriendBg = (c.nickFriendBg + 1) % backs);
        button(ctx, "Прозорість фону: " + c.nickBgAlpha + "%", cx, y + 234, 226, mx, my, a,
                () -> c.nickBgAlpha = c.nickBgAlpha >= 100 ? 20 : c.nickBgAlpha + 20);
        note(ctx, "Фон малює мод замість рідкого напису гри (експериментально).", cx, y + 256, a);
    }

    private void groupTab(DrawContext ctx, int cx, int y, int mx, int my, float a) {
        Config c = AzureVisuals.config;
        text(ctx, "Групи друзів", cx, y + 34, Theme.MUTED, a);
        for (int i = 0; i < c.groupNames.length; i++) {
            int g = i;
            int ry = y + 72 + i * 22;
            int rgb = 0xFF000000 | Config.FRIEND_COLORS[Math.floorMod(c.groupColors[g], Config.FRIEND_COLORS.length)];
            button(ctx, c.groupNames[g], cx, ry, 100, mx, my, a, () -> {
                String typed = fields.isEmpty() ? "" : fields.get(0).getText().trim();
                if (typed.isEmpty()) {
                    Extras.notify("Впиши нову назву в поле зверху і клікни на групу");
                    return;
                }
                c.groupNames[g] = typed;
                fields.get(0).setText("");
            });
            String m = Config.MARKS[Math.floorMod(c.groupMarks[g], Config.MARKS.length)];
            button(ctx, "Мітка: " + (m.isEmpty() ? "—" : m), cx + 104, ry, 66, mx, my, a,
                    () -> c.groupMarks[g] = (c.groupMarks[g] + 1) % Config.MARKS.length);
            button(ctx, "Колір", cx + 174, ry, 52, mx, my, a,
                    () -> c.groupColors[g] = (c.groupColors[g] + 1) % Config.FRIEND_COLORS.length);
            Theme.round(ctx, cx + 216, ry + 2, 8, 14, 3, Theme.fade(rgb, a));
        }
        note(ctx, "Група дає друзям спільні мітку й колір. Призначити групу можна у вкладці «Список».", cx, y + 164, a);
    }

    private void bindTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        button(ctx, waitingKey ? "Натисни клавішу (Esc — скасувати)" : "Призначити клавішу на команду", cx, y + 70, 226,
                mx, my, a, this::startBinding);
        clampScroll(c.binds.size());
        for (int i = scroll; i < Math.min(c.binds.size(), scroll + PER_PAGE); i++) {
            Config.Bind b = c.binds.get(i);
            String key = InputUtil.Type.KEYSYM.createFromCode(b.key).getLocalizedText().getString();
            row(ctx, "[" + key + "] " + b.command, cx, y + 94 + (i - scroll) * 20, mx, my, a, () -> c.binds.remove(b));
        }
        tgAt(ctx, "Бінди увімкнені", "bindsEnabled", cx, y + H - 28, a, dt);
    }

    private void modKeysTab(DrawContext ctx, int cx, int y, int mx, int my, float a) {
        List<KeyBinding> keys = AzureVisuals.KEYS;
        scroll = Math.max(0, Math.min(scroll, keys.size() - KEY_ROWS));
        for (int i = scroll; i < Math.min(keys.size(), scroll + KEY_ROWS); i++) {
            KeyBinding binding = keys.get(i);
            int ry = y + 50 + (i - scroll) * 20;
            boolean waiting = rebinding == binding;
            boolean hover = inside(mx, my, cx, ry, 226, 18);
            Theme.round(ctx, cx, ry, 226, 18, 5, Theme.fade(card(), a));
            if (hover || waiting) Theme.round(ctx, cx, ry, 226, 18, 5, Theme.fade(Theme.accent(), (waiting ? 0.45f : 0.25f) * a));
            String name = Text.translatable(AzureVisuals.KEY_NAMES.getOrDefault(binding, "key.azurevisuals.menu")).getString();
            text(ctx, textRenderer.trimToWidth(name, 130), cx + 5, ry + 5, Theme.TEXT, a);
            String keyName = waiting ? "натисни…" : binding.getBoundKeyLocalizedText().getString();
            keyName = textRenderer.trimToWidth(keyName, 80);
            text(ctx, keyName, cx + 222 - textRenderer.getWidth(keyName), ry + 5, waiting ? Theme.accent() : Theme.MUTED, a);
            zones.add(new Zone(cx, ry, 226, 18, () -> rebinding = binding));
        }
        note(ctx, "Клік — змінити клавішу. Esc — скасувати, Delete — зняти. Колесо — гортати.", cx, y + 214, a);
    }

    private void styleTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        button(ctx, "Колір: " + Theme.NAMES[Math.floorMod(c.accent, Theme.NAMES.length)], cx, y + 30, 226,
                mx, my, a, () -> c.accent = (c.accent + 1) % Theme.NAMES.length);
        slider(ctx, 0, "R", c.red, cx, y + 53, a);
        slider(ctx, 1, "G", c.green, cx, y + 67, a);
        slider(ctx, 2, "B", c.blue, cx, y + 81, a);
        button(ctx, "Тема меню: " + Theme.MENU_NAMES[Math.floorMod(c.menuTheme, Theme.MENU_NAMES.length)], cx, y + 100, 226,
                mx, my, a, () -> c.menuTheme = (c.menuTheme + 1) % Theme.MENU_NAMES.length);
        String[] anims = {"Зсув і масштаб", "З боку", "Збільшення", "Затухання"};
        button(ctx, "Відкриття: " + anims[Math.floorMod(c.menuAnim, 4)], cx, y + 122, 226, mx, my, a,
                () -> c.menuAnim = (c.menuAnim + 1) % 4);
        button(ctx, "Розмір: " + (c.menuScale <= 0 ? "На весь екран" : c.menuScale + "%"), cx, y + 144, 110,
                mx, my, a, () -> c.menuScale = c.menuScale <= 0 ? 100 : c.menuScale >= 300 ? 0 : c.menuScale + 25);
        button(ctx, "Прозорість: " + c.menuAlpha + "%", cx + 116, y + 144, 110, mx, my, a,
                () -> c.menuAlpha = c.menuAlpha <= 30 ? 100 : c.menuAlpha - 10);
        tgAt(ctx, "Анімації GUI", "animations", cx, y + 168, a, dt);
        tgAt(ctx, "Іконки", "menuIcons", cx + 116, y + 168, a, dt);
        button(ctx, "Копіювати код теми", cx, y + 190, 110, mx, my, a, () -> {
            client.keyboard.setClipboard(c.themeCode());
            Extras.notify("Код теми скопійовано");
        });
        button(ctx, "Вставити код", cx + 116, y + 190, 110, mx, my, a, () -> {
            boolean ok = c.applyThemeCode(client.keyboard.getClipboard());
            Extras.notify(ok ? "Тему застосовано" : "У буфері немає коду теми");
        });
        for (int i = 1; i <= 3; i++) {
            String slot = String.valueOf(i);
            int bx = cx + (i - 1) * 77;
            button(ctx, "Зберегти " + slot, bx, y + 212, 72, mx, my, a, () -> {
                c.themes.put(slot, c.themeCode());
                Extras.notify("Тему " + slot + " збережено");
            });
            button(ctx, c.themes.containsKey(slot) ? "Тема " + slot : "Тема " + slot + " —", bx, y + 232, 72, mx, my, a, () -> {
                String code = c.themes.get(slot);
                Extras.notify(code != null && c.applyThemeCode(code) ? "Тему " + slot + " увімкнено" : "Слот порожній");
            });
        }
        button(ctx, "Вигляд: " + (c.menuStyle == 1 ? "Яскравий з кольорами" : "Темний мінімалізм"), cx, y + 254, 226, mx, my, a,
                () -> c.menuStyle = c.menuStyle == 1 ? 0 : 1);
        note(ctx, "Код теми можна надіслати другу — він вставить його тут.", cx, y + 278, a);
    }

    private void profilesTab(DrawContext ctx, int cx, int y, int mx, int my, float a) {
        Config c = AzureVisuals.config;
        String[] presets = {"PvP", "Виживання", "Будівництво"};
        for (int i = 0; i < 3; i++) {
            int id = i;
            button(ctx, "Набір: " + presets[i], cx + (i % 2) * 116, y + 50 + (i / 2) * 20, i == 2 ? 226 : 110, mx, my, a, () -> {
                c.preset(id);
                Extras.notify("Увімкнено набір: " + presets[id]);
            });
        }
        text(ctx, "Мої профілі", cx, y + 100, Theme.MUTED, a);
        for (int i = 1; i <= 3; i++) {
            String slot = String.valueOf(i);
            int by = y + 100 + i * 20;
            button(ctx, "Зберегти " + slot, cx, by, 110, mx, my, a, () -> {
                c.saveProfile(slot);
                Extras.notify("Профіль " + slot + " збережено");
            });
            button(ctx, "Завантажити " + slot, cx + 116, by, 110, mx, my, a,
                    () -> Extras.notify(c.loadProfile(slot) ? "Профіль " + slot + " увімкнено" : "Профіль порожній"));
        }
        text(ctx, "Розкладки HUD", cx, y + 184, Theme.MUTED, a);
        for (int i = 1; i <= 3; i++) {
            String slot = String.valueOf(i);
            button(ctx, "Зберегти " + slot, cx + (i - 1) * 76, y + 196, 72, mx, my, a, () -> {
                c.saveLayout(slot);
                Extras.notify("Розкладку " + slot + " збережено");
            });
            button(ctx, "Розкладка " + slot, cx + (i - 1) * 76, y + 216, 72, mx, my, a,
                    () -> Extras.notify(c.loadLayout(slot) ? "Розкладку " + slot + " увімкнено" : "Розкладка порожня"));
        }
        note(ctx, "Розкладки перемикає клавіша зі вкладки «Клавіші».", cx, y + 240, a);
    }

    private void shareTab(DrawContext ctx, int cx, int y, int mx, int my, float a) {
        button(ctx, "Експорт у буфер", cx, y + 52, 110, mx, my, a, () -> Features.export(client));
        button(ctx, "Імпорт з буфера", cx + 116, y + 52, 110, mx, my, a, () -> Features.importFromClipboard(client));
        button(ctx, "Імпорт", cx + 146, y + 76, 80, mx, my, a, () -> {
            if (!fields.isEmpty()) Features.importFromUrl(client, fields.get(0).getText().trim());
        });
        note(ctx, "Встав посилання на JSON (raw GitHub або gist) і натисни «Імпорт».", cx, y + 100, a);
        button(ctx, "Відновити налаштування з копії", cx, y + 140, 226, mx, my, a, () -> Backup.restore(client));
        note(ctx, "Копії лежать у config/azurevisuals/backups.", cx, y + 164, a);
    }

    private void combatTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        int count = HitParticles.NAMES.length;
        if (sub == 1) {
            String[][] parts = {{"Партикли", "hitParticles"}, {"Анімація малюнка", "particleAnim"}};
            grid(ctx, parts, cx, y + 50, a, dt);
            button(ctx, "‹", cx, y + 74, 20, mx, my, a, () -> c.particleType = Math.floorMod(c.particleType - 1, count));
            button(ctx, HitParticles.NAMES[Math.floorMod(c.particleType, count)], cx + 24, y + 74, 178, mx, my, a,
                    () -> c.particleType = (c.particleType + 1) % count);
            button(ctx, "›", cx + 206, y + 74, 20, mx, my, a, () -> c.particleType = (c.particleType + 1) % count);
            button(ctx, "Кількість: " + HitParticles.AMOUNTS[Math.floorMod(c.particleAmount, 3)], cx, y + 96, 110, mx, my, a,
                    () -> c.particleAmount = (c.particleAmount + 1) % 3);
            button(ctx, "Свій партикл", cx + 116, y + 96, 110, mx, my, a, () -> client.setScreen(new ParticleEditorScreen()));
            button(ctx, "Колір: " + HitParticles.COLOR_NAMES[Math.floorMod(c.particleColor, HitParticles.COLOR_NAMES.length)], cx,
                    y + 118, 110, mx, my, a, () -> {
                        c.particleColor = (c.particleColor + 1) % HitParticles.COLOR_NAMES.length;
                        HitParticles.markDirty();
                    });
            button(ctx, "Прозорість: " + c.particleAlpha + "%", cx + 116, y + 118, 110, mx, my, a, () -> {
                c.particleAlpha = c.particleAlpha >= 100 ? 20 : c.particleAlpha + 20;
                HitParticles.markDirty();
            });
            int ny = y + 142;
            if (c.particleAlpha < 100 && !HitParticles.isSprite(Math.floorMod(c.particleType, count))) {
                ny += note(ctx, "Прозорість діє на форми (Зірка, Ромб…) і власний малюнок.", cx, ny, a);
            }
            note(ctx, "Анімація: малюнок або форма пульсує розміром і плавно міняє колір. Свій малюнок — кнопка «Свій партикл».",
                    cx, ny, a);
            return;
        }
        String[][] items = {{"Шкала удару", "attackBar"}, {"Кулдаун", "cooldownBar"}, {"Тотем", "totemAlert"},
                {"Урон цифрами", "damageNumbers"}, {"Кольорові числа", "damageColor"}, {"Менша рука", "handSmall"},
                {"K/D", "killStats"}, {"Слід удару", "hitTrail"}, {"Підсвітка цілі", "hitGlow"},
                {"Target ESP", "targetEsp"}, {"Ефект вбивства", "killFx"}};
        grid(ctx, items, cx, y + 50, a, dt);
        button(ctx, "Анімація удару: " + SwingStyles.NAMES[Math.floorMod(c.swingStyle, SwingStyles.NAMES.length)], cx, y + 230, 226,
                mx, my, a, () -> c.swingStyle = (c.swingStyle + 1) % SwingStyles.NAMES.length);
        button(ctx, "Звук удару: " + Extras.SOUNDS[Math.floorMod(c.hitSound, 4)], cx, y + 230, 226, mx, my, a, () -> {
            c.hitSound = (c.hitSound + 1) % 4;
            Extras.playHitSound(client);
        });
        button(ctx, "Вбивство: " + KillSound.NAMES[Math.floorMod(c.killSound, KillSound.NAMES.length)], cx, y + 230, 150, mx, my, a, () -> {
            c.killSound = (c.killSound + 1) % KillSound.NAMES.length;
            KillSound.play(client);
        });
        button(ctx, "Гучн.: " + c.killVolume + "%", cx + 154, y + 230, 72, mx, my, a, () -> {
            c.killVolume = c.killVolume >= 100 ? 20 : c.killVolume + 20;
            KillSound.play(client);
        });
        int ny = y + 254;
        if (c.killSound == KillSound.NAMES.length - 1) {
            ny += note(ctx, "Свій звук: файл config/azurevisuals/kill.wav (тільки WAV).", cx, ny, a);
        }
        if (c.swingStyle > 0) {
            note(ctx, SwingStyles.seen ? "Анімація удару працює." : "Анімація ще не спрацювала — махни рукою в грі.", cx, ny, a);
        }
    }

    private void stepper(DrawContext ctx, String label, String value, int cx, int y, int mx, int my, float a,
                         Runnable minus, Runnable plus) {
        text(ctx, label, cx, y + 5, Theme.TEXT, a);
        button(ctx, "−", cx + 150, y, 18, mx, my, a, minus);
        text(ctx, value, cx + 174, y + 5, Theme.TEXT, a);
        button(ctx, "+", cx + 208, y, 18, mx, my, a, plus);
    }

    private void cameraTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {{"Freelook", "freelook"}, {"Своя камера 3-ї особи", "betterCam"}, {"Контур блока", "outlineOn"},
                {"Райдужний контур", "outlineRainbow"}, {"Кольорові хітбокси", "hitColors"}, {"Свій туман", "fogOn"}};
        grid(ctx, items, cx, y + 28, a, dt);
        stepper(ctx, "Відстань камери", c.camDist + "%", cx, y + 98, mx, my, a,
                () -> c.camDist = Math.max(30, c.camDist - 10), () -> c.camDist = Math.min(300, c.camDist + 10));
        stepper(ctx, "Зсув убік", String.valueOf(c.camSide), cx, y + 120, mx, my, a,
                () -> c.camSide = Math.max(-20, c.camSide - 1), () -> c.camSide = Math.min(20, c.camSide + 1));
        stepper(ctx, "Висота камери", String.valueOf(c.camUp), cx, y + 142, mx, my, a,
                () -> c.camUp = Math.max(-20, c.camUp - 1), () -> c.camUp = Math.min(20, c.camUp + 1));
        button(ctx, "Колір контуру: " + HitParticles.COLOR_NAMES[Math.floorMod(c.outlineColor, HitParticles.COLOR_NAMES.length)],
                cx, y + 168, 226, mx, my, a, () -> c.outlineColor = (c.outlineColor + 1) % HitParticles.COLOR_NAMES.length);
        stepper(ctx, "Товщина контуру", String.valueOf(c.outlineWidth), cx, y + 190, mx, my, a,
                () -> c.outlineWidth = Math.max(1, c.outlineWidth - 1), () -> c.outlineWidth = Math.min(8, c.outlineWidth + 1));
        stepper(ctx, "Густота туману", c.fogDensity + "%", cx, y + 212, mx, my, a,
                () -> c.fogDensity = Math.max(0, c.fogDensity - 10), () -> c.fogDensity = Math.min(300, c.fogDensity + 10));
        stepper(ctx, "Чистота води", c.waterClarity + "%", cx, y + 234, mx, my, a,
                () -> c.waterClarity = Math.max(20, c.waterClarity - 10), () -> c.waterClarity = Math.min(400, c.waterClarity + 10));
        note(ctx, "Freelook: тримай клавішу (Alt, змінюється у «Клавіші») і дивись навколо. Хітбокси видно після F3+B.", cx, y + 256, a);
        bar(ctx, "Розмір руки", "%", c.handScale, 40, 140, cx, y + 286, 74, a, v -> c.handScale = v);
        bar(ctx, "Рука вбік", "", c.handX, -50, 50, cx, y + 302, 74, a, v -> c.handX = v);
        bar(ctx, "Рука вгору", "", c.handY, -50, 50, cx, y + 318, 74, a, v -> c.handY = v);
    }

    private void atmoTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {{"Світлячки", "fireflies"}, {"Падіння листя", "leavesFx"}, {"Бульбашки під водою", "bubbles"},
                {"Хвилі на воді", "wakes"}};
        grid(ctx, items, cx, y + 28, a, dt);
        button(ctx, "Сила: " + Weather.POWER[Math.floorMod(c.atmoPower, 3)], cx, y + 78, 226, mx, my, a,
                () -> c.atmoPower = (c.atmoPower + 1) % 3);
        note(ctx, "Світлячки: уночі над травою. Листя падає з крон дерев. Хвилі: за тобою на воді й кільця від дощу. Лише в твоїй грі.",
                cx, y + 104, a);
    }

    private void weatherTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        tgAt(ctx, "Предмети лежать", "itemsFlat", cx, y + 52, a, dt);
        text(ctx, "Блоки стоять, інше лежить плоско", cx + 116, y + 57, Theme.MUTED, a);
        text(ctx, "Погода й земля (лише в твоїй грі)", cx, y + 80, Theme.MUTED, a);
        String[][] effects = {{"Бризки дощу", "rainSplash"}, {"Сніг", "snowFx"}, {"Сліди на землі", "footprints"},
                {"Краплі на екрані", "screenDrops"}};
        int[] power = {c.rainPower, c.snowPower, c.printPower, c.dropPower};
        int hovered = -1;
        for (int i = 0; i < effects.length; i++) {
            int ry = y + 94 + i * 22;
            int index = i;
            tgAt(ctx, effects[i][0], effects[i][1], cx, ry, a, dt);
            button(ctx, "Сила: " + Weather.POWER[Math.floorMod(power[i], 3)], cx + 116, ry, 110, mx, my, a, () -> {
                switch (index) {
                    case 0 -> c.rainPower = (c.rainPower + 1) % 3;
                    case 1 -> c.snowPower = (c.snowPower + 1) % 3;
                    case 2 -> c.printPower = (c.printPower + 1) % 3;
                    default -> c.dropPower = (c.dropPower + 1) % 3;
                }
            });
            if (inside(mx, my, cx, ry, 226, 18)) hovered = i;
        }
        int which = hovered >= 0 ? hovered : (int) ((System.currentTimeMillis() / 3000) % 4);
        weatherPreview(ctx, cx, y + 186, which, a);
        note(ctx, "Бризки дощу ширші, коли «Економ FPS» вимкнено. Сніг іде завжди, коли ввімкнений. Краплі на екрані з'являються, коли дивишся вгору під дощем.",
                cx, y + 256, a);
    }

    /** Small animated picture of the effect under the pointer (or each effect in turn). */
    private void weatherPreview(DrawContext ctx, int x, int y, int which, float a) {
        int w = 226, h = 62;
        Theme.round(ctx, x, y, w, h, 6, Theme.fade(0xFF0B1020, a));
        ctx.fillGradient(x + 2, y + 2, x + w - 2, y + h - 12, Theme.fade(which == 1 ? 0xFF334155 : 0xFF1E293B, a),
                Theme.fade(0xFF0F172A, a));
        int groundY = y + h - 12;
        ctx.fill(x + 2, groundY, x + w - 2, y + h - 3, Theme.fade(which == 1 ? 0xFFCBD5E1 : 0xFF35452F, a));
        long now = System.currentTimeMillis();
        switch (which) {
            case 0 -> {
                for (int i = 0; i < 26; i++) {
                    float phase = (i * 0.173f) % 1f;
                    float speed = 0.0011f + (i % 5) * 0.0001f;
                    float t = (now * speed + phase) % 1f;
                    int dx = x + 6 + (i * 37) % (w - 12);
                    int fall = groundY - y - 8;
                    int dy = y + 3 + (int) (t * fall);
                    if (t < 0.9f) {
                        ctx.fill(dx, dy, dx + 1, dy + 4, Theme.fade(0xFF9CC7F5, a));
                    } else {
                        float s = (t - 0.9f) * 10f;
                        int sy = groundY - 1 - (int) (Math.sin(s * Math.PI) * 4);
                        ctx.fill(dx - 3 - (int) (s * 2), sy, dx - 2 - (int) (s * 2), sy + 1, Theme.fade(0xFFBFDBFE, a * (1 - s)));
                        ctx.fill(dx + 3 + (int) (s * 2), sy, dx + 4 + (int) (s * 2), sy + 1, Theme.fade(0xFFBFDBFE, a * (1 - s)));
                        ctx.fill(dx, sy - 1, dx + 1, sy, Theme.fade(0xFFBFDBFE, a * (1 - s)));
                    }
                }
            }
            case 1 -> {
                for (int i = 0; i < 24; i++) {
                    float t = (now * (0.0002f + (i % 4) * 0.00008f) + i * 0.137f) % 1f;
                    int dx = x + 6 + (i * 41) % (w - 12) + (int) (Math.sin(now / 500.0 + i) * 4);
                    int dy = y + 3 + (int) (t * (groundY - y - 6));
                    ctx.fill(dx, dy, dx + 2, dy + 2, Theme.fade(0xFFFFFFFF, a * 0.9f));
                }
            }
            case 2 -> {
                float t = (now % 4000) / 4000f;
                for (int i = 0; i < 9; i++) {
                    float shown = t * 10f - i;
                    if (shown < 0 || shown > 5f) continue;
                    float alpha = Math.max(0f, 1f - shown / 5f);
                    int fx = x + 14 + i * 22;
                    int fy = groundY + 2 + (i % 2) * 4;
                    int color = Theme.fade(0xFF1B2518, a * alpha);
                    ctx.fill(fx, fy, fx + 3, fy + 2, color);
                    ctx.fill(fx + 5, fy, fx + 7, fy + 2, color);
                }
            }
            default -> {
                ctx.fill(x + 2, y + 2, x + w - 2, groundY, Theme.fade(0x33FFFFFF, a));
                for (int i = 0; i < 9; i++) {
                    float t = (now * 0.00025f + i * 0.31f) % 1f;
                    int dx = x + 12 + i * 23;
                    int dy = y + 6 + (int) (t * (groundY - y - 14));
                    int r = 3 + i % 3;
                    ctx.fill(dx, dy - r * 3, dx + 1, dy - r, Theme.fade(0xFFBFD9F0, 0.2f * a));
                    Theme.round(ctx, dx - r, dy - r, r * 2, (int) (r * 2.6f), r, Theme.fade(0xFFAFCDEB, 0.45f * a));
                    ctx.fill(dx - r + 1, dy - r + 1, dx - r + 3, dy - r + 3, Theme.fade(0xFFFFFFFF, 0.8f * a));
                }
            }
        }
    }

    private void worldTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        button(ctx, "Задати час", cx + 146, y + 30, 80, mx, my, a, this::applyTime);
        int mode = Math.floorMod(c.timeMode, Tweaks.TIMES.length);
        String timeLabel = mode == Tweaks.TIMES.length - 1 ? "Свій " + Tweaks.clock(c.customTime) : Tweaks.TIMES[mode];
        button(ctx, "Час: " + timeLabel, cx, y + 52, 226, mx, my, a, () -> c.timeMode = (c.timeMode + 1) % Tweaks.TIMES.length);
        text(ctx, "Погода", cx, y + 76, Theme.MUTED, a);
        for (int i = 0; i < Tweaks.WEATHER.length; i++) {
            int id = i;
            String label = (c.weatherMode == i ? "● " : "") + Tweaks.WEATHER[i];
            button(ctx, label, cx + (i % 2) * 116, y + 88 + (i / 2) * 20, 110, mx, my, a, () -> c.weatherMode = id);
        }
        String[][] items = {{"Авто-спринт", "autoSprint"}, {"Інструмент", "toolWarning"}, {"Елітри", "elytraWarning"},
                {"Інв. повний", "fullWarning"}, {"Голод", "hungerWarning"}, {"Перерва", "breakReminder"},
                {"Туман як небо", "fogMatch"}};
        grid(ctx, items, cx, y + 138, a, dt);
        button(ctx, "Небо: " + Tweaks.SKY_NAMES[Math.floorMod(c.skyColor, Tweaks.SKY_NAMES.length)], cx, y + 226, 110, mx, my, a,
                () -> c.skyColor = (c.skyColor + 1) % Tweaks.SKY_NAMES.length);
        button(ctx, "Хмари: " + Tweaks.CLOUD_NAMES[Math.floorMod(c.cloudColor, Tweaks.CLOUD_NAMES.length)], cx + 116, y + 226, 110,
                mx, my, a, () -> c.cloudColor = (c.cloudColor + 1) % Tweaks.CLOUD_NAMES.length);
        button(ctx, "Зірки: " + Tweaks.STAR_NAMES[Math.floorMod(c.starMode, Tweaks.STAR_NAMES.length)], cx, y + 248, 226, mx, my, a,
                () -> c.starMode = (c.starMode + 1) % Tweaks.STAR_NAMES.length);
        String[] nv = {"Вимк", "Темрява", "Завжди"};
        button(ctx, "Fullbright: " + nv[Math.floorMod(c.nightVision, 3)], cx, y + 270, 226, mx, my, a,
                () -> c.nightVision = (c.nightVision + 1) % 3);
        bar(ctx, "Сила", "%", c.nvPower, 10, 100, cx, y + 292, 34, a, v -> c.nvPower = v);
        note(ctx, "Лише в твоїй грі. Fullbright працює без зілля й вмикається плавно.", cx, y + 308, a);
    }

    private void infoTab(DrawContext ctx, int cx, int y, float a, float dt) {
        String[][] items = {{"Світ", ""},
                {"Біом", "infoBiome"}, {"Світло", "infoLight"}, {"Чанк", "infoChunk"}, {"День і час", "infoDay"},
                {"Незер XZ", "infoNether"}, {"Блок", "infoBlock"}, {"Напрям", "infoDirection"}, {"Істоти поруч", "infoEntities"},
                {"Гравець", ""},
                {"Насичення", "infoSaturation"}, {"Вільні слоти", "infoSlots"}, {"К-сть в руці", "infoHeld"},
                {"Міцність в руці", "infoDurability"}, {"Смерті", "infoDeaths"}, {"Відстань цілі", "infoTargetDist"},
                {"Система", ""},
                {"Час у грі", "infoSession"}, {"Відстань", "infoDistance"}, {"Пам'ять", "infoMemory"}};
        grid(ctx, items, cx, y + 28, a, dt);
        note(ctx, "Секундомір, копіювання XYZ і сховати HUD — клавіші у вкладці «Клавіші».", cx, y + H - 36, a);
    }

    private void cosmeticsTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        tgAt(ctx, "Плащі", "showCapes", cx, y + 28, a, dt);
        button(ctx, "Бібліотека плащів", cx, y + 52, 110, mx, my, a, () -> client.setScreen(new CapeScreen(this)));
        button(ctx, "Редактор плаща", cx + 116, y + 52, 110, mx, my, a, () -> client.setScreen(new CapeEditorScreen(this)));
        button(ctx, "Оновити плащі", cx, y + 74, 226, mx, my, a, () -> {
            Capes.refresh();
            Extras.notify("Плащі оновлюються");
        });
        text(ctx, "Адреса capes.json", cx, y + 88 - 0, Theme.MUTED, a);
        button(ctx, "Зберегти адресу", cx, y + 122, 226, mx, my, a, () -> {
            if (!fields.isEmpty()) c.capesUrl = fields.get(0).getText().trim();
            c.save();
            Capes.refresh();
            Extras.notify("Адресу збережено");
        });
        note(ctx, "Свій плащ: файл config/azurevisuals/cape.png. Інші гравці бачать його, лише якщо вони є у списку capes.json.", cx, y + 148, a);
        tgAt(ctx, "Улюбленець", "petOn", cx, y + 176, a, dt);
        button(ctx, "Хто: " + Pets.NAMES[Math.floorMod(c.petType, Pets.NAMES.length)], cx + 116, y + 176, 110, mx, my, a,
                () -> c.petType = (c.petType + 1) % Pets.NAMES.length);
        tgAt(ctx, "Дроп без обертання", "realDrop", cx, y + 198, a, dt);
        tgAt(ctx, "Танець улюбленця", "petDance", cx + 116, y + 198, a, dt);
        button(ctx, "Скіни, моделі й аксесуари", cx, y + 220, 226, mx, my, a, () -> client.setScreen(new PetScreen(this)));
        note(ctx, "Улюбленець: тільки на клієнті, видно лише тобі, працює і в одиночній грі.", cx, y + 244, a);
    }

    private void toolsTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        String[][] items = {{"Підказки крафтів", "recipeHints"}, {"Планувальник у HUD", "planPin"}, {"Мої таймери", "userTimers"},
                {"Лог підбору", "pickupLog"}, {"Нагад. тотем", "totemRemind"}, {"Міцність хотбар", "hotbarWarn"},
                {"Згадки в чаті", "mentionAlert"}, {"Підсвітка чату", "chatHighlight"}, {"Таймери (HUD)", "timers"},
                {"Склеїти повтори", "chatCollapse"}, {"Інфо у підказках", "tipExtras"},
                {"Розкладка команд", "layoutFix"}, {"Вміст шалкера", "shulkerView"}};
        int d = grid(ctx, items, cx, y + 28, a, dt) - 110;
        button(ctx, "Планувальник", cx, y + d + 142, 110, mx, my, a, () -> client.setScreen(new PlannerScreen(this)));
        button(ctx, "Нотатки", cx + 116, y + d + 142, 110, mx, my, a, () -> client.setScreen(new NotesScreen(this)));
        button(ctx, "Таймери: задати", cx, y + d + 164, 110, mx, my, a, () -> client.setScreen(new TimerScreen(this)));
        button(ctx, "Журнал чату", cx + 116, y + d + 164, 110, mx, my, a, () -> client.setScreen(new ChatLogScreen()));
        button(ctx, "Швидкі налаштування", cx, y + d + 186, 132, mx, my, a, () -> client.setScreen(new QuickScreen()));
        String quickKey = rebinding == AzureVisuals.quickKeyBinding ? "натисни…"
                : AzureVisuals.quickKeyBinding == null ? "—" : AzureVisuals.quickKeyBinding.getBoundKeyLocalizedText().getString();
        button(ctx, quickKey, cx + 136, y + d + 186, 90, mx, my, a, () -> rebinding = AzureVisuals.quickKeyBinding);
        note(ctx, "Лог підбору показується, поки тримаєш клавішу з вкладки «Клавіші». Швидкі налаштування закриваються тією ж клавішею, яку можна змінити праворуч або прямо на панелі.", cx, y + d + 212, a);
    }

    private void systemTab(DrawContext ctx, int cx, int y, int mx, int my, float a, float dt) {
        Config c = AzureVisuals.config;
        String[][] items = {{"Перевірка оновлень", "updateCheck"}, {"Моди для FPS", "fpsPrompt"}, {"Улюблені (ПКМ)", "favoritesOn"},
                {"Зручності", ""}, {"Toggle Sneak", "toggleSneak"}, {"Мало FPS у фоні", "dynFps"}, {"Сховати мій нік", "nickHider"},
                {"Низький вогонь", "lowFire"}, {"Без тряски при ударі", "noHurtCam"}, {"Час у чаті", "chatTime"}};
        int d = grid(ctx, items, cx, y + 28, a, dt) - 44;
        y += d;
        button(ctx, "Звук сповіщень: " + Extras.NOTIFY_SOUNDS[Math.floorMod(c.notifySound, Extras.NOTIFY_SOUNDS.length)],
                cx, y + 78, 226, mx, my, a, () -> {
                    c.notifySound = (c.notifySound + 1) % Extras.NOTIFY_SOUNDS.length;
                    Extras.notifySound(client);
                });
        button(ctx, "Гучність: " + c.notifyVolume + "%", cx, y + 100, 226, mx, my, a, () -> {
            c.notifyVolume = c.notifyVolume >= 100 ? 20 : c.notifyVolume + 20;
            Extras.notifySound(client);
        });
        button(ctx, "Акаунт: " + Accounts.current(), cx, y + 122, 226, mx, my, a, () -> client.setScreen(new AccountScreen(this)));
        button(ctx, "Моди для FPS…", cx, y + 144, 226, mx, my, a, () -> client.setScreen(new FpsModsScreen(this)));
        int langIndex = Math.max(0, java.util.Arrays.asList(Lang.CODES).indexOf(c.language));
        button(ctx, "Мова: " + Lang.optionName(langIndex), cx, y + 166, 226, mx, my, a, () -> {
            c.language = Lang.CODES[(langIndex + 1) % Lang.CODES.length];
            Extras.notify("Мова: " + Lang.status());
        });
        note(ctx, c.favoritesOn ? "Улюблені: ПКМ по перемикачу, потім клік у пошук."
                : "Увімкни «Улюблені», щоб додавати функції правим кліком.", cx, y + 190, a);
        boolean sure = armed("all");
        button(ctx, sure ? "Точно? Натисни ще раз" : "Скинути весь мод до стандарту", cx, y + 212, 226, mx, my, a,
                () -> armReset("all", this::resetEverything));
        note(ctx, "Списки друзів, мітки, нотатки й збережені профілі лишаються. Перед скиданням робиться копія: її можна повернути у «Профілі → Обмін».",
                cx, y + 234, a);
    }

    private float animate(String id, float goal, float dt) {
        float v = knobs.getOrDefault(id, 0f);
        v += (goal - v) * Math.min(1f, dt * 12f);
        knobs.put(id, v);
        return v;
    }

    private void slider(DrawContext ctx, int channel, String label, int value, int x, int y, float a) {
        text(ctx, label, x, y + 1, Theme.MUTED, a);
        int start = x + SLIDER_OFFSET;
        Theme.round(ctx, start, y + 3, SLIDER_WIDTH, 4, 2, Theme.fade(0xFF3A4557, a));
        int knob = start + value * SLIDER_WIDTH / 255;
        Theme.round(ctx, knob - 3, y + 1, 7, 8, 3, Theme.fade(Theme.accent(), a));
        text(ctx, String.valueOf(value), start + SLIDER_WIDTH + 8, y + 1, Theme.TEXT, a);
        sliderY[channel] = y;
    }

    private void bar(DrawContext ctx, String label, String unit, int value, int min, int max, int x, int y, int offset,
                     float a, java.util.function.IntConsumer set) {
        int width = 226 - offset - 34;
        int shown = Math.max(min, Math.min(max, value));
        text(ctx, label, x, y + 1, Theme.MUTED, a);
        Theme.round(ctx, x + offset, y + 3, width, 4, 2, Theme.fade(0xFF3A4557, a));
        Theme.round(ctx, x + offset + (shown - min) * width / (max - min) - 3, y + 1, 7, 8, 3, Theme.fade(Theme.accent(), a));
        text(ctx, shown + unit, x + offset + width + 8, y + 1, Theme.TEXT, a);
        bars.add(new Bar(x + offset, y, width, min, max, set));
    }

    private boolean moveBar(double mx) {
        double at = Math.max(0, Math.min(1, (mx - dragBar.x()) / dragBar.w()));
        dragBar.set().accept(dragBar.min() + (int) Math.round(at * (dragBar.max() - dragBar.min())));
        return true;
    }

    private boolean setSlider(double mx, int channel) {
        int start = left() + SIDE + 8 + SLIDER_OFFSET;
        int value = (int) Math.round((mx - start) * 255.0 / SLIDER_WIDTH);
        value = Math.max(0, Math.min(255, value));
        Config c = AzureVisuals.config;
        if (channel == 0) c.red = value;
        else if (channel == 1) c.green = value;
        else c.blue = value;
        c.accent = Theme.CUSTOM;
        return true;
    }

    private void applyTime() {
        if (fields.isEmpty()) return;
        if (Tweaks.setClock(fields.get(0).getText())) fields.get(0).setText("");
        else Extras.notify("Впиши час так: 18:30");
    }

    private void addWaypoint() {
        if (client.player == null) return;
        int px = client.player.getBlockX();
        int py = client.player.getBlockY();
        int pz = client.player.getBlockZ();
        String coords = fields.get(1).getText().trim();
        if (!coords.isEmpty()) {
            String[] parts = coords.split("[ ,]+");
            try {
                if (parts.length != 3) return;
                px = Integer.parseInt(parts[0]);
                py = Integer.parseInt(parts[1]);
                pz = Integer.parseInt(parts[2]);
            } catch (NumberFormatException e) {
                return;
            }
        }
        Waypoints.add(client, fields.get(0).getText(), px, py, pz);
        fields.get(0).setText("");
        fields.get(1).setText("");
    }

    private void addFriend() {
        String name = fields.get(0).getText().trim();
        List<String> names = activeList();
        if (name.isEmpty() || names.stream().anyMatch(n -> n.equalsIgnoreCase(name))) return;
        names.add(name);
        fields.get(0).setText("");
    }

    private void startBinding() {
        String command = fields.get(0).getText().trim();
        if (command.isEmpty()) return;
        pendingCommand = command;
        waitingKey = true;
        setFocused(null);
    }

    private void switchSub(int index) {
        if (sub == index) return;
        sub = index;
        scroll = 0;
        waitingKey = false;
        rebinding = null;
        setFocused(null);
        clearAndInit();
    }

    private void switchTab(int index) {
        if (tab == index) return;
        tab = index;
        sub = 0;
        favDrag = -1;
        searchText = "";
        scroll = 0;
        slide = 0f;
        waitingKey = false;
        rebinding = null;
        setFocused(null);
        clearAndInit();
    }

    private void clampScroll(int size) {
        scroll = Math.max(0, Math.min(scroll, size - PER_PAGE));
    }

    private void text(DrawContext ctx, String s, int x, int y, int color, float a) {
        ctx.drawText(textRenderer, Lang.t(s), x, y, Theme.fade(color, Math.max(0.05f, a)), false);
    }

    /** Muted text that wraps inside the 226px content column. Returns its height. */
    private int note(DrawContext ctx, String s, int x, int y, float a) {
        List<OrderedText> lines = textRenderer.wrapLines(Lang.lit(s), 226);
        int i = 0;
        for (OrderedText line : lines) {
            ctx.drawText(textRenderer, line, x, y + i * 10, Theme.fade(Theme.MUTED, Math.max(0.05f, a)), false);
            i++;
        }
        return lines.size() * 10;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(DrawContext ctx, String label, int x, int y, int w, int mx, int my, float a, Runnable action) {
        boolean hover = inside(mx, my, x, y, w, 18);
        float glow = animate("button" + x + ":" + y + ":" + w, hover ? 1f : 0f, 1f / 60f);
        Theme.round(ctx, x, y, w, 18, 5, Theme.fade(card(), a));
        Theme.round(ctx, x, y, w, 18, 5, Theme.fade(Theme.accent(), 0.3f * glow * a));
        String shown = textRenderer.trimToWidth(Lang.t(label), w - 8);
        text(ctx, shown, x + (w - textRenderer.getWidth(shown)) / 2, y + 5, Theme.TEXT, a);
        zones.add(new Zone(x, y, w, 18, action));
    }

    private void row(DrawContext ctx, String label, int x, int y, int mx, int my, float a, Runnable delete) {
        Theme.round(ctx, x, y, 226, 18, 5, Theme.fade(card(), a));
        text(ctx, textRenderer.trimToWidth(Lang.t(label), 200), x + 5, y + 5, Theme.TEXT, a);
        boolean hover = inside(mx, my, x + 210, y, 16, 18);
        text(ctx, "✕", x + 215, y + 5, hover ? 0xFFFF5555 : Theme.MUTED, a);
        zones.add(new Zone(x + 210, y, 16, 18, delete));
    }

    private void tgAt(DrawContext ctx, String name, String field, int x, int y, float a, float dt) {
        Runnable right = tgDraw(ctx, name, field, x, y, a, dt);
        zones.add(new Zone(x, y, 110, 18, () -> flip(field), right));
    }

    /** Draws a switch and returns what the right click does (adds it to favorites), or null. */
    private Runnable tgDraw(DrawContext ctx, String name, String field, int x, int y, float a, float dt) {
        Config c = AzureVisuals.config;
        boolean on = flag(field);
        boolean fav = c.favorites.contains(field);
        float goal = on ? 1f : 0f;
        float k = knobs.getOrDefault("t" + field, goal);
        k += (goal - k) * Math.min(1f, dt * 14f);
        knobs.put("t" + field, k);
        if (inside(lmx, lmy, x, y, 110, 18)) hoverField = field;

        if (favDrag >= 0 && field.equals(favDragField)) {
            Theme.round(ctx, x - 1, y - 1, 112, 20, 6, Theme.fade(Theme.accent(), 0.7f * a));
        }
        Theme.round(ctx, x, y, 110, 18, 5, Theme.fade(card(), a));
        boolean icons = c.menuIcons;
        int textX = x + (icons ? 14 : 5) + (fav ? 8 : 0);
        int room = (icons ? 76 : 78) - (fav ? 8 : 0);
        String shown = textRenderer.trimToWidth(Lang.t(name), room);
        if (icons) {
            int iconColor = colorful() ? TAB_COLORS[Math.floorMod(tab, TAB_COLORS.length)] : (on ? Theme.rgb() : 0x8B98AD);
            icon(ctx, iconFor(field), x + 4, y + 5, iconColor, a);
        }
        if (fav) text(ctx, "★", x + (icons ? 13 : 4), y + 5, 0xFFFFD84A, a);
        text(ctx, shown, textX, y + 5, Theme.TEXT, a);
        int sw = icons ? 14 : 18;
        int sx = x + 105 - sw;
        Theme.round(ctx, sx, y + 5, sw, 8, 4, Theme.fade(on ? Theme.accent() : 0xFF3A4557, a));
        int kx = sx + 1 + Math.round(k * (sw - 8));
        Theme.round(ctx, kx, y + 6, 6, 6, 3, Theme.fade(0xFFFFFFFF, a));
        return !c.favoritesOn ? null : () -> {
            if (!c.favorites.remove(field)) c.favorites.add(field);
            Extras.notify(c.favorites.contains(field) ? "★ Додано в улюблені: " + name : "Прибрано з улюблених: " + name);
        };
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (open < 1f || closing) return false;
        double lx = click.x() / uiScale();
        double ly = click.y() / uiScale();
        int favHit = -1;
        if (showingFavorites()) {
            for (int i = 0; i < favRects.size(); i++) {
                int[] r = favRects.get(i);
                if (inside(lx, ly, r[0], r[1], r[2], r[3])) favHit = i;
            }
        }
        if (favHit < 0 && searchField != null && searchField.isFocused() && !searchField.isMouseOver(click.x(), click.y())) {
            searchField.setFocused(false);
            if (getFocused() == searchField) setFocused(null);
        }
        if (click.button() == 0 && favHit >= 0) {
            favDrag = favHit;
            favDragField = favFields.get(favHit);
            favMoved = false;
            favDownX = lx;
            favDownY = ly;
            return true;
        }
        if (click.button() == 0) {
            if (rebinding != null) rebinding = null;
            for (Bar bar : bars) {
                if (inside(lx, ly, bar.x() - 4, bar.y(), bar.w() + 8, 11)) {
                    dragBar = bar;
                    return moveBar(lx);
                }
            }
            if (tab == 5) {
                int start = left() + SIDE + 8 + SLIDER_OFFSET;
                for (int i = 0; i < 3; i++) {
                    if (inside(lx, ly, start - 4, sliderY[i], SLIDER_WIDTH + 8, 11)) {
                        draggingSlider = i;
                        return setSlider(lx, i);
                    }
                }
            }
            for (Zone z : new ArrayList<>(zones)) {
                if (inside(lx, ly, z.x(), z.y(), z.w(), z.h())) {
                    z.action().run();
                    return true;
                }
            }
        } else if (click.button() == 1) {
            for (Zone z : new ArrayList<>(zones)) {
                if (z.right() != null && inside(lx, ly, z.x(), z.y(), z.w(), z.h())) {
                    z.right().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragBar != null) return moveBar(click.x() / uiScale());
        if (draggingSlider >= 0) return setSlider(click.x() / uiScale(), draggingSlider);
        if (favDrag >= 0 && favDragField != null) {
            double lx = click.x() / uiScale();
            double ly = click.y() / uiScale();
            if (!favMoved && Math.hypot(lx - favDownX, ly - favDownY) < 4) return true;
            favMoved = true;
            for (int i = 0; i < favRects.size(); i++) {
                int[] r = favRects.get(i);
                if (!inside(lx, ly, r[0], r[1], r[2], r[3])) continue;
                String target = favFields.get(i);
                List<String> order = AzureVisuals.config.favorites;
                int to = order.indexOf(target);
                if (!target.equals(favDragField) && to >= 0 && order.remove(favDragField)) order.add(Math.min(to, order.size()), favDragField);
                break;
            }
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (favDrag >= 0) {
            // a click without moving still flips the switch
            if (!favMoved && favDragField != null) flip(favDragField);
            favDrag = -1;
            favDragField = null;
            return true;
        }
        draggingSlider = -1;
        dragBar = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.max(0, scroll - (int) Math.signum(vertical));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (rebinding != null) {
            int key = input.key();
            KeyBinding target = rebinding;
            rebinding = null;
            if (key != GLFW.GLFW_KEY_ESCAPE) {
                InputUtil.Key bound = key == GLFW.GLFW_KEY_DELETE ? InputUtil.UNKNOWN_KEY : InputUtil.Type.KEYSYM.createFromCode(key);
                target.setBoundKey(bound);
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            return true;
        }
        if (waitingKey) {
            int key = input.key();
            if (key != GLFW.GLFW_KEY_ESCAPE && key != AzureVisuals.codeOf(AzureVisuals.menuKeyBinding) && key > 0) {
                AzureVisuals.config.binds.removeIf(b -> b.key == key);
                Config.Bind bind = new Config.Bind();
                bind.key = key;
                bind.command = pendingCommand;
                AzureVisuals.config.binds.add(bind);
                fields.get(0).setText("");
            }
            waitingKey = false;
            return true;
        }
        if (tab == 8 && (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            applyTime();
            return true;
        }
        if (input.key() == AzureVisuals.codeOf(AzureVisuals.menuKeyBinding) && !(getFocused() instanceof TextFieldWidget)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        closing = true;
        setFocused(null);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
