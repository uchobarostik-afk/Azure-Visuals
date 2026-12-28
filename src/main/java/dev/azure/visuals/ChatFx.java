package dev.azure.visuals;

import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.regex.Pattern;

/** Puts a colored mark in front of chat lines with your nick or with friends, enemies and staff. */
public final class ChatFx {
    public static Text modify(Text message) {
        Text result = modify0(message);
        Config c = AzureVisuals.config;
        if (c == null) return result;
        if (c.nickHider) result = Comfort.hideNick(result);
        if (c.chatTime) {
            result = Text.empty().append(Text.literal("[" + java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + "] ")
                    .formatted(Formatting.GRAY)).append(result);
        }
        return result;
    }

    private static Text modify0(Text message) {
        Config c = AzureVisuals.config;
        if (c == null || (!c.chatHighlight && !c.friendChat)) return message;
        try {
            String plain = message.getString();
            String me = Accounts.current();
            if (c.friendChat) {
                for (String n : c.friends) {
                    int at = indexOfName(plain, n);
                    if (at >= 0 && at <= 12) {
                        int rgb = c.friendRgb(n);
                        return Text.empty().append(message.copy().styled(style -> style.withColor(rgb)));
                    }
                }
            }
            if (!c.chatHighlight) return message;
            if (me != null && !me.isEmpty() && !plain.startsWith("<" + me + ">") && has(plain, me)) {
                return mark("▶ ", Formatting.YELLOW, message);
            }
            for (String n : c.friends) if (has(plain, n)) return mark("★ ", Formatting.GREEN, message);
            for (String n : c.enemies) if (has(plain, n)) return mark("✖ ", Formatting.RED, message);
            for (String n : c.staff) if (has(plain, n)) return mark("♛ ", Formatting.GOLD, message);
        } catch (Exception ignored) {
        }
        return message;
    }

    private static int indexOfName(String text, String name) {
        if (name == null || name.isBlank()) return -1;
        java.util.regex.Matcher m = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])",
                Pattern.CASE_INSENSITIVE).matcher(text);
        return m.find() ? m.start() : -1;
    }

    private static boolean has(String text, String name) {
        if (name == null || name.isBlank()) return false;
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])", Pattern.CASE_INSENSITIVE)
                .matcher(text).find();
    }

    private static Text mark(String icon, Formatting color, Text message) {
        return Text.empty().append(Lang.lit(icon).formatted(color)).append(message);
    }
}
