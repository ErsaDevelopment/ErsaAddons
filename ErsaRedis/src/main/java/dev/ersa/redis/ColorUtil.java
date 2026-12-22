package dev.ersa.redis;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ColorUtil {
    private static final Pattern HEX = Pattern.compile("&#([0-9A-Fa-f]{6})");
    private static final Pattern LEGACY = Pattern.compile("&([0-9A-FK-ORa-fk-or])");

    private ColorUtil() {
    }

    public static String colorize(String input) {
        if (input == null || input.isEmpty()) return "";
        Matcher hex = HEX.matcher(input);
        StringBuffer withHex = new StringBuffer();
        while (hex.find()) {
            String value = hex.group(1).toLowerCase(Locale.ROOT);
            StringBuilder replacement = new StringBuilder("\u00A7x");
            for (int i = 0; i < value.length(); i++) {
                replacement.append('\u00A7').append(value.charAt(i));
            }
            hex.appendReplacement(withHex, Matcher.quoteReplacement(replacement.toString()));
        }
        hex.appendTail(withHex);

        Matcher legacy = LEGACY.matcher(withHex.toString());
        StringBuffer out = new StringBuffer();
        while (legacy.find()) {
            legacy.appendReplacement(out, Matcher.quoteReplacement("\u00A7" + legacy.group(1).toLowerCase(Locale.ROOT)));
        }
        legacy.appendTail(out);
        return out.toString();
    }
}
