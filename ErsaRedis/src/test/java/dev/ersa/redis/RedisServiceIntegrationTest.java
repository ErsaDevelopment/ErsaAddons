package dev.ersa.redis;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisServiceIntegrationTest {
    private static final Logger LOGGER = Logger.getLogger("ErsaRedisTest");

    @Test
    void publishAndSubscribeRoundTrip() throws Exception {
        Assumptions.assumeTrue(Boolean.parseBoolean(System.getProperty("ersa.redis.test", "false")),
                "Set -Dersa.redis.test=true to run Redis integration test");

        String host = System.getProperty("ersa.redis.host", "localhost");
        int port = Integer.parseInt(System.getProperty("ersa.redis.port", "6379"));
        String password = System.getProperty("ersa.redis.password", "");
        String channel = "ersa:test:" + System.nanoTime();

        String yaml = "enabled: true\n"
                + "server-name: target\n"
                + "host: \"" + host + "\"\n"
                + "port: " + port + "\n"
                + "password: \"" + password + "\"\n"
                + "database: 0\n"
                + "channel: \"" + channel + "\"\n"
                + "connection-timeout-ms: 3000\n"
                + "socket-timeout-ms: 3000\n"
                + "reconnect-delay-ms: 300\n"
                + "publish-queue-size: 16\n"
                + "command-marker: \"[redis]\"\n"
                + "skip-own: true\n"
                + "console: true\n"
                + "permission: \"ersa.redis.alerts\"\n"
                + "prefix: \"&8[&dErsaRedis&8]&r\"\n"
                + "alert-format: \"%prefix% %server% %player% %check% %vl% %verbose%\"\n";
        RedisConfig config = RedisConfig.from(YamlConfiguration.loadConfiguration(new StringReader(yaml)));

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        RedisService subscriber = new RedisService(LOGGER, payload -> {
            received.add(payload);
            latch.countDown();
        });
        RedisService publisher = new RedisService(LOGGER, payload -> {
        });

        try {
            subscriber.start(config);
            waitForConnection(subscriber, 5000L);
            publisher.start(config);
            waitForConnection(publisher, 5000L);

            UUID uuid = UUID.randomUUID();
            AlertPayload sent = new AlertPayload(
                    "source", "OnixNine", uuid.toString(), "Reach", 12.5,
                    "verbose details", "vanilla", "1.20.4", 101, 102, 42, System.currentTimeMillis());
            publisher.publish(sent);

            assertTrue(latch.await(5, TimeUnit.SECONDS), "Alert was not received through Redis pub/sub");
            assertEquals(1, received.size());

            AlertPayload got = received.get(0);
            assertEquals("source", got.server);
            assertEquals("OnixNine", got.player);
            assertEquals(uuid.toString(), got.uuid);
            assertEquals("Reach", got.check);
            assertEquals(12.5, got.vl);
            assertEquals("verbose details", got.verbose);
            assertEquals("vanilla", got.brand);
            assertEquals("1.20.4", got.version);
            assertEquals(101, got.sensX);
            assertEquals(102, got.sensY);
            assertEquals(42, got.ping);
            assertTrue(got.timestamp > 0L);
        } finally {
            publisher.stop();
            subscriber.stop();
        }
    }

    private static void waitForConnection(RedisService service, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (!service.isConnected() && System.currentTimeMillis() < deadline) {
            Thread.sleep(25L);
        }
        assertTrue(service.isConnected(), "Redis service did not connect: " + service.statusLine());
    }
}
