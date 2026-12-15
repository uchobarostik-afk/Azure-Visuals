package dev.azure.visuals;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Translates the mod's interface. The mod's own texts are written in Ukrainian; for any other language the text is
 * looked up in assets/azurevisuals/ui_lang/&lt;code&gt;.json (key: the Ukrainian text), then in English, and if
 * nothing is found the original is shown. The language follows the game language unless the player picks one.
 */
final class Lang {
    static final String[] CODES = {"auto", "uk", "en", "pl", "sk", "de", "fr", "es", "pt", "it", "tr", "ru"};
    static final String[] NAMES = {"Авто", "Українська", "English", "Polski", "Slovenčina", "Deutsch", "Français", "Español",
            "Português", "Italiano", "Türkçe", "Русский"};

    private static final String CY = "А-Яа-яІіЇїЄєҐґ";
    private static final Pattern SEGMENT = Pattern.compile(
            "[" + CY + "](?:[" + CY + "'’\\- ,.!?«»…—/]*[" + CY + ".!?»…])?");

    private static final Map<String, String> CACHE = new HashMap<>();
    private static Map<String, String> dict = Map.of();
    private static Map<String, String> english = Map.of();
    private static String active = "uk";
    private static String detected = "en";
    private static long detectedAt;

    private Lang() {
    }

    /** Code of the language in use: uk, en, pl, ... */
    static String current() {
        String chosen = AzureVisuals.config == null ? "auto" : AzureVisuals.config.language;
        if (chosen != null && !chosen.equals("auto")) {
            for (String code : CODES) if (code.equals(chosen)) return chosen;
        }
        long now = System.currentTimeMillis();
        if (now - detectedAt > 1000) {
            detectedAt = now;
            detected = detect();
        }
        return detected;
    }

    private static String detect() {
        try {
            String raw = I18n.translate("language.code");
            String code = pick(raw);
            if (code != null) return code;
            // fallback: recognise the language by a common word
            String yes = I18n.translate("gui.yes");
            switch (yes) {
                case "Так":
                    return "uk";
                case "Да":
                    return "ru";
                case "Tak":
                    return "pl";
                case "Áno":
                    return "sk";
                case "Ja":
                    return "de";
                case "Oui":
                    return "fr";
                case "Sí":
                    return "es";
                case "Sim":
                    return "pt";
                case "Sì":
                    return "it";
                case "Evet":
                    return "tr";
                default:
                    return "en";
            }
        } catch (Throwable t) {
            return "en";
        }
    }

    private static String pick(String raw) {
        if (raw == null || raw.length() < 2 || raw.contains(".")) return null;
        String two = raw.substring(0, 2).toLowerCase();
        for (String code : CODES) if (code.equals(two)) return code;
        return raw.matches("[a-z]{2,3}_[a-z]{2}") ? "en" : null;
    }

    private static Map<String, String> load(String code) {
        try (InputStream in = Lang.class.getResourceAsStream("/assets/azurevisuals/ui_lang/" + code + ".json")) {
            if (in == null) return Map.of();
            Map<String, String> map = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, String>>() {
                    }.getType());
            return map == null ? Map.of() : map;
        } catch (Throwable t) {
            return Map.of();
        }
    }

    private static void sync() {
        String code = current();
        if (code.equals(active)) return;
        active = code;
        CACHE.clear();
        dict = code.equals("uk") ? Map.of() : load(code);
        english = code.equals("uk") ? Map.of() : load("en");
    }

    private static String lookup(String key) {
        String v = dict.get(key);
        if (v == null) v = english.get(key);
        return v;
    }

    /** Translates an interface text (the original is Ukrainian). */
    static String t(String s) {
        if (s == null || s.isEmpty()) return s;
        sync();
        if (active.equals("uk")) return s;
        String cached = CACHE.get(s);
        if (cached != null) return cached;
        String out = lookup(s);
        if (out == null) {
            Matcher m = SEGMENT.matcher(s);
            StringBuilder sb = new StringBuilder();
            while (m.find()) {
                String part = lookup(m.group());
                m.appendReplacement(sb, Matcher.quoteReplacement(part == null ? m.group() : part));
            }
            m.appendTail(sb);
            out = sb.toString();
        }
        if (CACHE.size() > 4000) CACHE.clear();
        CACHE.put(s, out);
        return out;
    }

    /** Short diagnostic line: the active language and how many texts were loaded for it. */
    static String status() {
        sync();
        if (active.equals("uk")) return "uk (original)";
        return active + ": " + dict.size() + (dict.isEmpty() ? " - file not found" : " texts");
    }

    /** Text.literal with translation. */
    static MutableText lit(String s) {
        return Text.literal(t(s));
    }

    /** Shown name of the language option at the given index. */
    static String optionName(int index) {
        int i = Math.floorMod(index, CODES.length);
        return i == 0 ? t("Авто") : NAMES[i];
    }
}
