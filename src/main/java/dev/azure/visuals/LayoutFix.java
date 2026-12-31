package dev.azure.visuals;

import java.util.Set;
import java.util.function.Predicate;

/** Fixes a command typed with the Ukrainian (or Russian) keyboard layout by mistake. Pure text, no game classes. */
public final class LayoutFix {
    private static final String FROM = "йцукенгшщзхїфівапролджєячсмитьбю" + "ЙЦУКЕНГШЩЗХЇФІВАПРОЛДЖЄЯЧСМИТЬБЮ"
            + "ыэъёЫЭЪЁ" + ".,\"№;:?'₴";
    private static final String TO = "qwertyuiop[]asdfghjkl;'zxcvbnm,." + "QWERTYUIOP{}ASDFGHJKL:\"ZXCVBNM<>"
            + "s']`S\"}~" + "/?@#$^&`~";

    /** Commands whose text is a message: it was typed in the right language, so it stays. */
    private static final Set<String> MESSAGE = Set.of("r", "me", "say", "reply", "teammsg", "tm", "g", "gc", "pc", "global");
    /** Same, but the first word is a nick that needs fixing. */
    private static final Set<String> PRIVATE = Set.of("msg", "tell", "w", "whisper", "m", "pm", "dm", "t");

    private LayoutFix() {
    }

    /**
     * @param command command without the leading slash
     * @param known   whether the server has a command with this name
     * @return the fixed command, or null when nothing should change
     */
    public static String fix(String command, Predicate<String> known) {
        int space = command.indexOf(' ');
        String name = space < 0 ? command : command.substring(0, space);
        if (!name.codePoints().anyMatch(ch -> ch >= 0x400 && ch <= 0x4FF) || known.test(name)) return null;
        String fixedName = map(name);
        if (!known.test(fixedName)) return null;
        if (space < 0) return fixedName;
        String rest = command.substring(space + 1);
        String base = fixedName.substring(fixedName.indexOf(':') + 1);
        if (MESSAGE.contains(base)) return fixedName + " " + rest;
        if (PRIVATE.contains(base)) {
            int next = rest.indexOf(' ');
            return fixedName + " " + (next < 0 ? map(rest) : map(rest.substring(0, next)) + rest.substring(next));
        }
        return fixedName + " " + map(rest);
    }

    static String map(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            // a comma or dot between digits is a decimal point, not a layout mistake
            if ((ch == ',' || ch == '.') && i > 0 && i + 1 < text.length()
                    && Character.isDigit(text.charAt(i - 1)) && Character.isDigit(text.charAt(i + 1))) {
                out.append('.');
                continue;
            }
            int at = FROM.indexOf(ch);
            out.append(at < 0 ? ch : TO.charAt(at));
        }
        return out.toString();
    }
}
