package dev.ersa.redis;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;

import java.io.StringReader;
import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(30)
class RedisEdgeCasesIntegrationTest {
    private static final Logger LOGGER = Logger.getLogger("ErsaRedisEdgeTest");

    static {
        LOGGER.setLevel(Level.OFF);
        LOGGER.setUseParentHandlers(false);
    }

    private static String redisHost() {
        return System.getProperty("ersa.redis.host", "localhost");
    }

    private static int redisPort() {
        return Integer.parseInt(System.getProperty("ersa.redis.port", "6379"));
    }

    private static String redisPassword() {
        return System.getProperty("ersa.redis.password", "");
    }

    private static void requireRedis() {
        Assumptions.assumeTrue(Boolean.parseBoolean(System.getProperty("ersa.redis.test", "false")),
                "Set -Dersa.redis.test=true to run Redis integration test");
    }

    private static int freePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static RedisConfig config(String host, int port, String password, String channel,
                                      String serverName, int queueSize, long reconnectDelay) {
        String yaml = "enabled: true\n"
                + "server-name: \"" + serverName + "\"\n"
                + "host: \"" + host + "\"\n"
                + "port: " + port + "\n"
                + "password: \"" + password + "\"\n"
                + "database: 0\n"
                + "channel: \"" + channel + "\"\n"
                + "connection-timeout-ms: 500\n"
                + "socket-timeout-ms: 500\n"
                + "reconnect-delay-ms: " + reconnectDelay + "\n"
                + "publish-queue-size: " + queueSize + "\n"
                + "command-marker: \"[redis]\"\n"
                + "skip-own: true\n"
                + "console: true\n"
                + "permission: \"ersa.redis.alerts\"\n"
                + "prefix: \"\"\n"
                + "alert-format: \"%server% %player% %check% %vl% %verbose%\"\n";
        return RedisConfig.from(YamlConfiguration.loadConfiguration(new StringReader(yaml)));
    }

    private static void await(String what, long timeoutMillis, Check check) throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (check.ok()) return;
            Thread.sleep(25L);
        }
        assertTrue(check.ok(), "Timed out waiting for: " + what);
    }

    private interface Check {
        boolean ok() throws Exception;
    }

    private static AlertPayload payload(String server, String player, String verbose) {
        return new AlertPayload(server, player, "uuid-" + player, "Reach", 4.0, verbose,
                "vanilla", "1.8.9", 100, 100, 10, System.currentTimeMillis());
    }

    @Test
    void reconnectsAfterConnectionLossAndDeliversAgain() throws Exception {
        requireRedis();
        int proxyPort = freePort();
        String channel = "ersa:edge:reconnect:" + System.nanoTime();
        RedisConfig cfg = config("127.0.0.1", proxyPort, redisPassword(), channel, "target", 16, 150L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService subscriber = new RedisService(LOGGER, received::add);
        RedisService publisher = new RedisService(LOGGER, payload -> {
        });
        try (TcpProxy proxy = new TcpProxy(redisHost(), redisPort(), proxyPort)) {
            proxy.start();
            subscriber.start(cfg);
            publisher.start(cfg);
            await("subscriber connected", 5000, subscriber::isConnected);
            await("publisher connected", 5000, publisher::isConnected);

            publisher.publish(payload("src", "Player1", "first"));
            await("first alert", 5000, () -> received.size() == 1);

            proxy.stop();
            await("subscriber reports disconnect", 5000, () -> !subscriber.isConnected());
            assertTrue(subscriber.statusLine().contains("reconnecting"), subscriber.statusLine());

            publisher.publish(payload("src", "Player2", "while-down"));
            Thread.sleep(400L);
            assertFalse(received.stream().anyMatch(p -> "while-down".equals(p.verbose)),
                    "Alert published while Redis is down must not be delivered");

            proxy.start();
            await("subscriber reconnected", 5000, subscriber::isConnected);

            publisher.publish(payload("src", "Player3", "after-reconnect"));
            await("alert after reconnect", 5000,
                    () -> received.stream().anyMatch(p -> "after-reconnect".equals(p.verbose)));
            assertTrue(subscriber.isConnected());
        } finally {
            publisher.stop();
            subscriber.stop();
        }
    }

    @Test
    void connectsWhenRedisAppearsAfterStartup() throws Exception {
        requireRedis();
        int proxyPort = freePort();
        String channel = "ersa:edge:late:" + System.nanoTime();
        RedisConfig cfg = config("127.0.0.1", proxyPort, redisPassword(), channel, "target", 16, 100L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService subscriber = new RedisService(LOGGER, received::add);
        RedisService publisher = new RedisService(LOGGER, payload -> {
        });
        try (TcpProxy proxy = new TcpProxy(redisHost(), redisPort(), proxyPort)) {
            subscriber.start(cfg);
            publisher.start(cfg);
            Thread.sleep(500L);
            assertFalse(subscriber.isConnected());
            assertTrue(subscriber.isRunning());
            assertTrue(subscriber.statusLine().contains("reconnecting"), subscriber.statusLine());

            proxy.start();
            await("subscriber connected after Redis appears", 5000, subscriber::isConnected);
            await("publisher connected after Redis appears", 5000, publisher::isConnected);

            publisher.publish(payload("src", "Player", "late-redis"));
            await("alert after late Redis start", 5000, () -> received.size() == 1);
        } finally {
            publisher.stop();
            subscriber.stop();
        }
    }

    @Test
    void ignoresMalformedPayloadsAndKeepsDelivering() throws Exception {
        requireRedis();
        String channel = "ersa:edge:malformed:" + System.nanoTime();
        RedisConfig cfg = config(redisHost(), redisPort(), redisPassword(), channel, "target", 16, 150L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService subscriber = new RedisService(LOGGER, received::add);
        try {
            subscriber.start(cfg);
            await("subscriber connected", 5000, subscriber::isConnected);

            DefaultJedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                    .password(redisPassword().isEmpty() ? null : redisPassword())
                    .connectionTimeoutMillis(2000)
                    .socketTimeoutMillis(2000)
                    .build();
            try (Jedis raw = new Jedis(new HostAndPort(redisHost(), redisPort()), clientConfig)) {
                raw.publish(channel, "not json at all");
                raw.publish(channel, "{}");
                raw.publish(channel, "[]");
                raw.publish(channel, "{\"server\":null,\"check\":\"Reach\"}");
                Thread.sleep(300L);
                assertEquals(0, received.size(), "Malformed payloads must be ignored");
                assertTrue(subscriber.isConnected(), "Malformed payloads must not break the subscriber");

                raw.publish(channel, payload("src", "AfterBad", "valid-after-garbage").toJson());
                await("valid payload after garbage", 5000, () -> received.size() == 1);

                raw.publish(channel, "{\"server\":\"src\",\"check\":\"Reach\",\"vl\":2}");
                await("partial payload accepted", 5000, () -> received.size() == 2);
                AlertPayload partial = received.get(1);
                assertEquals("src", partial.server);
                assertEquals("Reach", partial.check);
                assertEquals(2.0, partial.vl);
            }

            String formatted = AlertFormatter.format(cfg, received.get(1));
            assertNotNull(formatted);
            assertFalse(formatted.contains("null"), formatted);
            assertTrue(subscriber.isConnected());
        } finally {
            subscriber.stop();
        }
    }

    @Test
    void unicodeAndSpecialCharactersSurviveRoundTrip() throws Exception {
        requireRedis();
        String channel = "ersa:edge:unicode:" + System.nanoTime();
        RedisConfig cfg = config(redisHost(), redisPort(), redisPassword(), channel, "target", 16, 150L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService subscriber = new RedisService(LOGGER, received::add);
        RedisService publisher = new RedisService(LOGGER, payload -> {
        });
        try {
            subscriber.start(cfg);
            await("subscriber connected", 5000, subscriber::isConnected);
            publisher.start(cfg);
            await("publisher connected", 5000, publisher::isConnected);

            String verbose = "Кириллица \"quoted\" {json-like} \\ slash\nnew line 😀 %check%";
            publisher.publish(payload("src", "Игрок", verbose));
            await("unicode alert", 5000, () -> received.size() == 1);

            AlertPayload got = received.get(0);
            assertEquals("Игрок", got.player);
            assertEquals(verbose, got.verbose);
        } finally {
            publisher.stop();
            subscriber.stop();
        }
    }

    @Test
    void publishQueueIsBoundedAndDoesNotBlockWhenRedisIsDown() throws Exception {
        requireRedis();
        int proxyPort = freePort();
        String channel = "ersa:edge:queue:" + System.nanoTime();
        RedisConfig cfg = config("127.0.0.1", proxyPort, redisPassword(), channel, "target", 2, 100L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService service = new RedisService(LOGGER, received::add);
        try (TcpProxy proxy = new TcpProxy(redisHost(), redisPort(), proxyPort)) {
            proxy.start();
            service.start(cfg);
            await("service connected", 5000, service::isConnected);
            assertEquals(0, service.droppedCount());

            proxy.stop();
            await("service disconnected", 5000, () -> !service.isConnected());

            long startNanos = System.nanoTime();
            for (int i = 0; i < 100; i++) {
                service.publish(payload("src", "P" + i, "down-" + i));
            }
            long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            assertTrue(elapsedMillis < 1000L, "publish() blocked for " + elapsedMillis + " ms");
            assertTrue(service.droppedCount() > 0, "Queue overflow should increment dropped counter");
            assertEquals(0, service.publishedCount());

            proxy.start();
            await("service reconnected", 5000, service::isConnected);

            service.publish(payload("src", "Recovered", "after-queue-overflow"));
            await("alert after recovery", 5000,
                    () -> received.stream().anyMatch(p -> "after-queue-overflow".equals(p.verbose)));
            assertTrue(service.publishedCount() >= 1);
        } finally {
            service.stop();
        }
    }

    @Test
    void wrongPasswordKeepsServiceAliveAndStopsPromptly() throws Exception {
        requireRedis();
        String channel = "ersa:edge:badpass:" + System.nanoTime();
        RedisConfig cfg = config(redisHost(), redisPort(), "wrong-password-" + System.nanoTime(),
                channel, "target", 8, 100L);

        RedisService service = new RedisService(LOGGER, payload -> {
        });
        service.start(cfg);
        Thread.sleep(700L);
        assertTrue(service.isRunning());
        assertFalse(service.isConnected());
        assertTrue(service.statusLine().contains("reconnecting"), service.statusLine());

        long publishStart = System.nanoTime();
        service.publish(payload("src", "Player", "with-bad-password"));
        long publishMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - publishStart);
        assertTrue(publishMillis < 500L, "publish() blocked for " + publishMillis + " ms");

        long stopStart = System.currentTimeMillis();
        service.stop();
        long stopMillis = System.currentTimeMillis() - stopStart;
        assertTrue(stopMillis < 3000L, "stop() took " + stopMillis + " ms");
        assertFalse(service.isRunning());
    }

    @Test
    void restartMovesSubscriptionToNewChannel() throws Exception {
        requireRedis();
        String channelA = "ersa:edge:restart-a:" + System.nanoTime();
        String channelB = "ersa:edge:restart-b:" + System.nanoTime();
        RedisConfig cfgA = config(redisHost(), redisPort(), redisPassword(), channelA, "target-a", 8, 150L);
        RedisConfig cfgB = config(redisHost(), redisPort(), redisPassword(), channelB, "target-b", 8, 150L);

        List<AlertPayload> received = new CopyOnWriteArrayList<>();
        RedisService service = new RedisService(LOGGER, received::add);
        try {
            service.start(cfgA);
            await("connected on channel A", 5000, service::isConnected);
            service.restart(cfgB);
            await("connected on channel B", 5000, service::isConnected);

            DefaultJedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                    .password(redisPassword().isEmpty() ? null : redisPassword())
                    .connectionTimeoutMillis(2000)
                    .socketTimeoutMillis(2000)
                    .build();
            try (Jedis raw = new Jedis(new HostAndPort(redisHost(), redisPort()), clientConfig)) {
                raw.publish(channelA, payload("old", "Player", "old-channel").toJson());
                Thread.sleep(250L);
                assertTrue(received.isEmpty(), "Old channel must be unsubscribed after restart");

                raw.publish(channelB, payload("new", "Player", "new-channel").toJson());
                await("new channel message", 5000, () -> received.size() == 1);
                assertEquals("new", received.get(0).server);
            }
        } finally {
            service.stop();
        }
    }
}
