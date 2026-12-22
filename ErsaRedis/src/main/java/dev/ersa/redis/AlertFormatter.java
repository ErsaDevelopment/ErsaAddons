package dev.ersa.redis;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

final class AlertFormatter {
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private AlertFormatter() {
    }

    static boolean shouldDisplay(RedisConfig cfg, AlertPayload payload) {
        if (cfg == null || payload == null || !cfg.enabled()) return false;
        return !(cfg.skipOwn() && payload.server != null && cfg.serverName().equalsIgnoreCase(payload.server));
    }

    static String format(RedisConfig cfg, AlertPayload payload) {
        Map<String, String> values = new HashMap<>();
        values.put("prefix", cfg.prefix());
        values.put("server", safe(payload.server));
        values.put("player", safe(payload.player));
        values.put("uuid", safe(payload.uuid));
        values.put("check", safe(payload.check));
        values.put("vl", formatVl(payload.vl));
        values.put("verbose", safe(payload.verbose));
        values.put("brand", safe(payload.brand));
        values.put("version", safe(payload.version));
        values.put("sensX", String.valueOf(payload.sensX));
        values.put("sensY", String.valueOf(payload.sensY));
        values.put("ping", String.valueOf(payload.ping));
        values.put("time", formatTime(payload.timestamp));
        return Placeholders.apply(cfg.alertFormat(), values);
    }

    private static String formatTime(long timestamp) {
        if (timestamp <= 0L) return "--:--:--";
        return TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp));
    }

    private static String formatVl(double vl) {
        if (vl == Math.rint(vl) && !Double.isInfinite(vl)) {
            return Long.toString((long) vl);
        }
        return Double.toString(vl);
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
