package dev.ersa.redis;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Placeholders {
    private static final Pattern PATTERN = Pattern.compile("%([A-Za-z_]+)%");

    private Placeholders() {
    }

    static String apply(String template, Map<String, String> values) {
        if (template == null || template.isEmpty()) return "";
        Matcher matcher = PATTERN.matcher(template);
        StringBuilder out = new StringBuilder(template.length());
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            if (value == null) value = matcher.group(0);
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
