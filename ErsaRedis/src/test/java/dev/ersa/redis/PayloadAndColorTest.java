package dev.ersa.redis;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PayloadAndColorTest {
    @Test
    void payloadRoundTrip() {
        AlertPayload original = new AlertPayload(
                "survival-1", "Player", "uuid-1", "Reach", 4.0, "verbose",
                "fabric", "1.20.4", 100, 90, 25, 123456789L);

        AlertPayload parsed = AlertPayload.fromJson(original.toJson());

        assertEquals("survival-1", parsed.server);
        assertEquals("Player", parsed.player);
        assertEquals("uuid-1", parsed.uuid);
        assertEquals("Reach", parsed.check);
        assertEquals(4.0, parsed.vl);
        assertEquals("verbose", parsed.verbose);
        assertEquals("fabric", parsed.brand);
        assertEquals("1.20.4", parsed.version);
        assertEquals(100, parsed.sensX);
        assertEquals(90, parsed.sensY);
        assertEquals(25, parsed.ping);
        assertEquals(123456789L, parsed.timestamp);
    }

    @Test
    void rejectsMalformedPayload() {
        assertNull(AlertPayload.fromJson(null));
        assertNull(AlertPayload.fromJson(""));
        assertNull(AlertPayload.fromJson("not json"));
        assertNull(AlertPayload.fromJson("{\"player\":\"x\"}"));
    }

    @Test
    void colorizesLegacyAndHexCodes() {
        assertEquals("\u00A78[\u00A7dErsaRedis\u00A78]\u00A7r",
                ColorUtil.colorize("&8[&dErsaRedis&8]&r"));
        assertEquals("\u00A7x\u00A7f\u00A7f\u00A78\u00A70\u00A70\u00A70Hello",
                ColorUtil.colorize("&#FF8000Hello"));
        assertEquals("", ColorUtil.colorize(null));
    }
}
