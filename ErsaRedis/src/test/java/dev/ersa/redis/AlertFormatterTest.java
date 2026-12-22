package dev.ersa.redis;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertFormatterTest {
    private static RedisConfig config(String yaml) {
        return RedisConfig.from(YamlConfiguration.loadConfiguration(new StringReader(yaml)));
    }

    private static RedisConfig defaults(boolean skipOwn) {
        return config("enabled: true\n"
                + "server-name: \"target\"\n"
                + "skip-own: " + skipOwn + "\n"
                + "prefix: \"&8[&dErsaRedis&8]&r\"\n"
                + "alert-format: \"%prefix% %server%|%player%|%uuid%|%check%|%vl%|%verbose%|%brand%|%version%|%sensX%|%sensY%|%ping%\"\n");
    }

    @Test
    void replacesAllPlaceholders() {
        AlertPayload payload = new AlertPayload(
                "source", "OnixNine", "uuid-1", "Reach", 12.5, "verbose",
                "vanilla", "1.20.4", 101, 102, 42, 123L);

        String formatted = AlertFormatter.format(defaults(true), payload);

        assertEquals("\u00A78[\u00A7dErsaRedis\u00A78]\u00A7r source|OnixNine|uuid-1|Reach|12.5|verbose|vanilla|1.20.4|101|102|42",
                ColorUtil.colorize(formatted));
    }

    @Test
    void wholeVlIsFormattedWithoutDecimal() {
        AlertPayload payload = new AlertPayload(
                "source", "Player", "uuid", "Reach", 5.0, "", "", "", 0, 0, 0, 0L);

        String formatted = AlertFormatter.format(defaults(true), payload);

        assertTrue(formatted.contains("|5|"), formatted);
    }

    @Test
    void skipOwnFiltersMatchingServer() {
        RedisConfig cfg = defaults(true);
        AlertPayload own = new AlertPayload(
                "target", "Player", "uuid", "Reach", 1.0, "", "", "", 0, 0, 0, 0L);
        AlertPayload other = new AlertPayload(
                "source", "Player", "uuid", "Reach", 1.0, "", "", "", 0, 0, 0, 0L);

        assertFalse(AlertFormatter.shouldDisplay(cfg, own));
        assertTrue(AlertFormatter.shouldDisplay(cfg, other));
    }

    @Test
    void skipOwnCanBeDisabled() {
        RedisConfig cfg = defaults(false);
        AlertPayload own = new AlertPayload(
                "target", "Player", "uuid", "Reach", 1.0, "", "", "", 0, 0, 0, 0L);

        assertTrue(AlertFormatter.shouldDisplay(cfg, own));
    }

    @Test
    void disabledConfigNeverDisplays() {
        RedisConfig cfg = config("enabled: false\n");
        AlertPayload payload = new AlertPayload(
                "source", "Player", "uuid", "Reach", 1.0, "", "", "", 0, 0, 0, 0L);

        assertFalse(AlertFormatter.shouldDisplay(cfg, payload));
    }

    @Test
    void placeholdersInsideValuesAreNotSubstitutedAgain() {
        RedisConfig cfg = config("enabled: true\n"
                + "prefix: \"P\"\n"
                + "alert-format: \"%check%|%verbose%|%time%|%unknown%\"\n");
        AlertPayload payload = new AlertPayload(
                "src", "Player", "uuid", "Reach", 1.0, "literal %check% and %time%",
                "", "", 0, 0, 0, 0L);

        assertEquals("Reach|literal %check% and %time%|--:--:--|%unknown%",
                AlertFormatter.format(cfg, payload));
    }

    @Test
    void defaultStyleMatchesErsaPalette() {
        RedisConfig cfg = config("enabled: true\n");
        assertEquals("&b&lErsa &7»", cfg.prefix());
        assertTrue(cfg.alertFormat().contains("&b%check%"), cfg.alertFormat());
        assertTrue(cfg.msgReloadSuccess().contains("%status%"), cfg.msgReloadSuccess());
    }

    @Test
    void blankFieldsGetSafeFallbacks() {
        RedisConfig cfg = config("enabled: true\n"
                + "server-name: \"\"\n"
                + "host: \"\"\n"
                + "channel: \"\"\n"
                + "command-marker: \"\"\n"
                + "permission: \"\"\n");
        assertEquals("default", cfg.serverName());
        assertEquals("localhost", cfg.host());
        assertEquals("ersa:alerts", cfg.channel());
        assertEquals("[redis]", cfg.commandMarker());
        assertEquals("ersa.redis.alerts", cfg.permission());
    }
}
