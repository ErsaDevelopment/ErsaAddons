package dev.ersa.redis;

import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;
import redis.clients.jedis.JedisPubSub;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Logger;

public final class RedisService {
    private final Logger logger;
    private final Consumer<AlertPayload> onAlert;

    private final AtomicLong published = new AtomicLong();
    private final AtomicLong received = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();

    private volatile RedisConfig config;
    private volatile boolean running;
    private volatile boolean connected;
    private volatile String lastError;
    private volatile JedisPool pool;
    private volatile Thread subscriberThread;
    private volatile JedisPubSub pubSub;
    private volatile Jedis subscriberJedis;
    private volatile ExecutorService publisher;
    private volatile long lastWarnAt;

    public RedisService(Logger logger, Consumer<AlertPayload> onAlert) {
        this.logger = logger;
        this.onAlert = onAlert;
    }

    public synchronized void start(RedisConfig cfg) {
        stop();
        this.config = cfg;
        if (cfg == null || !cfg.enabled()) {
            logger.info("Redis alerts are disabled in config.");
            return;
        }
        this.running = true;

        JedisPoolConfig poolConfig = new JedisPoolConfig();
        poolConfig.setMaxTotal(2);
        poolConfig.setMaxIdle(2);
        poolConfig.setMinIdle(0);
        poolConfig.setJmxEnabled(false);
        poolConfig.setTestOnBorrow(true);
        poolConfig.setTestWhileIdle(true);
        poolConfig.setMinEvictableIdleTimeMillis(30_000L);
        poolConfig.setTimeBetweenEvictionRunsMillis(30_000L);
        this.lastError = null;

        DefaultJedisClientConfig clientConfig = DefaultJedisClientConfig.builder()
                .connectionTimeoutMillis(cfg.connectionTimeoutMillis())
                .socketTimeoutMillis(cfg.socketTimeoutMillis())
                .password(cfg.password().isEmpty() ? null : cfg.password())
                .database(cfg.database())
                .clientName("ErsaRedis")
                .build();
        this.pool = new JedisPool(poolConfig, new HostAndPort(cfg.host(), cfg.port()), clientConfig);

        this.publisher = new ThreadPoolExecutor(
                1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(cfg.publishQueueSize()),
                runnable -> {
                    Thread thread = new Thread(runnable, "ErsaRedis-Publisher");
                    thread.setDaemon(true);
                    return thread;
                },
                (runnable, executor) -> {
                    dropped.incrementAndGet();
                    warnThrottled("Redis publish queue is full; alert dropped");
                });

        Thread thread = new Thread(() -> subscribeLoop(cfg), "ErsaRedis-Subscriber");
        thread.setDaemon(true);
        this.subscriberThread = thread;
        thread.start();
    }

    public synchronized void restart(RedisConfig cfg) {
        stop();
        start(cfg);
    }

    public synchronized void stop() {
        running = false;
        connected = false;

        ExecutorService executor = this.publisher;
        this.publisher = null;
        if (executor != null) {
            executor.shutdownNow();
        }

        Jedis currentSubscriber = this.subscriberJedis;
        if (currentSubscriber != null) {
            try {
                currentSubscriber.close();
            } catch (Throwable ignored) {
            }
        }

        Thread thread = this.subscriberThread;
        this.subscriberThread = null;
        if (thread != null && thread != Thread.currentThread()) {
            thread.interrupt();
            try {
                thread.join(2000L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }

        JedisPool currentPool = this.pool;
        this.pool = null;
        if (currentPool != null) {
            try {
                currentPool.close();
            } catch (Throwable ignored) {
            }
        }

        this.pubSub = null;
        this.subscriberJedis = null;
    }

    public void publish(AlertPayload payload) {
        RedisConfig cfg = this.config;
        ExecutorService executor = this.publisher;
        if (payload == null || cfg == null || !running || executor == null || executor.isShutdown()) return;

        String json = payload.toJson();
        try {
            executor.execute(() -> publishNow(cfg, json));
        } catch (RejectedExecutionException exception) {
            dropped.incrementAndGet();
            warnThrottled("Redis publish queue is full; alert dropped");
        }
    }

    private void publishNow(RedisConfig cfg, String json) {
        JedisPool currentPool = this.pool;
        if (currentPool == null) return;
        try (Jedis jedis = currentPool.getResource()) {
            jedis.publish(cfg.channel(), json);
            published.incrementAndGet();
        } catch (Exception exception) {
            lastError = describe(exception);
            warnThrottled("Failed to publish Redis alert: " + lastError);
        }
    }

    private void subscribeLoop(RedisConfig cfg) {
        while (running && config == cfg) {
            Jedis jedis = null;
            try {
                DefaultJedisClientConfig subscriberConfig = DefaultJedisClientConfig.builder()
                        .connectionTimeoutMillis(cfg.connectionTimeoutMillis())
                        .socketTimeoutMillis(0)
                        .password(cfg.password().isEmpty() ? null : cfg.password())
                        .database(cfg.database())
                        .clientName("ErsaRedis-Sub")
                        .build();

                jedis = new Jedis(new HostAndPort(cfg.host(), cfg.port()), subscriberConfig);
                subscriberJedis = jedis;
                jedis.ping();

                JedisPubSub listener = new JedisPubSub() {
                    @Override
                    public void onSubscribe(String channel, int subscribedChannels) {
                        if (!cfg.channel().equals(channel)) return;
                        connected = true;
                        lastError = null;
                        logger.info("Connected to Redis at " + cfg.host() + ":" + cfg.port()
                                + ", listening on channel '" + cfg.channel() + "'");
                    }

                    @Override
                    public void onMessage(String channel, String message) {
                        if (!cfg.channel().equals(channel)) return;
                        handleMessage(message);
                    }
                };
                pubSub = listener;
                if (!running) break;
                jedis.subscribe(listener, cfg.channel());
            } catch (Exception exception) {
                if (running) {
                    connected = false;
                    lastError = describe(exception);
                    logger.warning("Redis subscriber disconnected (" + lastError + "), retrying in "
                            + cfg.reconnectDelayMillis() + " ms");
                }
            } finally {
                connected = false;
                subscriberJedis = null;
                pubSub = null;
                if (jedis != null) {
                    try {
                        jedis.close();
                    } catch (Exception ignored) {
                    }
                }
            }

            if (!running || config != cfg) break;
            try {
                Thread.sleep(cfg.reconnectDelayMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleMessage(String message) {
        AlertPayload payload = AlertPayload.fromJson(message);
        if (payload == null) {
            warnThrottled("Received malformed Redis alert payload");
            return;
        }
        received.incrementAndGet();
        try {
            onAlert.accept(payload);
        } catch (Exception exception) {
            logger.warning("Failed to deliver Redis alert: " + exception.getMessage());
        }
    }

    private void warnThrottled(String message) {
        long now = System.currentTimeMillis();
        if (now - lastWarnAt >= 5000L) {
            lastWarnAt = now;
            logger.warning(message);
        }
    }

    private static String describe(Exception exception) {
        String message = exception.getMessage();
        return exception.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isConnected() {
        return connected;
    }

    public RedisConfig config() {
        return config;
    }

    public long publishedCount() {
        return published.get();
    }

    public long receivedCount() {
        return received.get();
    }

    public long droppedCount() {
        return dropped.get();
    }

    public String statusLine() {
        RedisConfig cfg = this.config;
        if (cfg == null || !cfg.enabled()) return "disabled";
        String state;
        if (connected) {
            state = "connected";
        } else if (running) {
            state = "reconnecting" + (lastError == null ? "" : " (" + lastError + ")");
        } else {
            state = "stopped";
        }
        return state + ", " + cfg.host() + ":" + cfg.port() + ", channel=" + cfg.channel()
                + ", published=" + published.get()
                + ", received=" + received.get()
                + ", dropped=" + dropped.get();
    }
}
