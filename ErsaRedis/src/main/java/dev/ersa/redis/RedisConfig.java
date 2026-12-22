package dev.ersa.redis;

import org.bukkit.configuration.file.FileConfiguration;

public final class RedisConfig {
    private final boolean enabled;
    private final String serverName;
    private final String host;
    private final int port;
    private final String password;
    private final int database;
    private final String channel;
    private final int connectionTimeoutMillis;
    private final int socketTimeoutMillis;
    private final long reconnectDelayMillis;
    private final int publishQueueSize;
    private final String commandMarker;
    private final boolean skipOwn;
    private final boolean console;
    private final String permission;
    private final String prefix;
    private final String alertFormat;
    private final String msgReloadSuccess;
    private final String msgReloadFailed;
    private final String msgStatus;
    private final String msgStatusDetails;
    private final String msgTestDisabled;
    private final String msgTestSent;
    private final String msgUsage;

    private RedisConfig(FileConfiguration cfg) {
        this.enabled = cfg.getBoolean("enabled", true);
        this.serverName = nonBlank(cfg.getString("server-name"), "default");
        this.host = nonBlank(cfg.getString("host"), "localhost");
        this.port = clamp(cfg.getInt("port", 6379), 1, 65535);
        this.password = cfg.getString("password", "");
        this.database = Math.max(0, cfg.getInt("database", 0));
        this.channel = nonBlank(cfg.getString("channel"), "ersa:alerts");
        this.connectionTimeoutMillis = Math.max(100, cfg.getInt("connection-timeout-ms", 5000));
        this.socketTimeoutMillis = Math.max(100, cfg.getInt("socket-timeout-ms", 5000));
        this.reconnectDelayMillis = Math.max(100L, cfg.getLong("reconnect-delay-ms", 5000L));
        this.publishQueueSize = Math.max(1, cfg.getInt("publish-queue-size", 512));
        this.commandMarker = nonBlank(cfg.getString("command-marker"), "[redis]");
        this.skipOwn = cfg.getBoolean("skip-own", true);
        this.console = cfg.getBoolean("console", true);
        this.permission = nonBlank(cfg.getString("permission"), "ersa.redis.alerts");
        this.prefix = cfg.getString("prefix", "&b&lErsa &7»");
        this.alertFormat = nonBlank(cfg.getString("alert-format"),
                "%prefix% &8[&b%server%&8] &f%player% &7failed &b%check% &7(&fx&b%vl%&7) &8- &f%verbose%");
        this.msgReloadSuccess = nonBlank(cfg.getString("messages.reload-success"),
                "%prefix% &7Config &areloaded&7. Redis: &b%status%");
        this.msgReloadFailed = nonBlank(cfg.getString("messages.reload-failed"),
                "%prefix% &cFailed to reload config, see console.");
        this.msgStatus = nonBlank(cfg.getString("messages.status"),
                "%prefix% %status%");
        this.msgStatusDetails = nonBlank(cfg.getString("messages.status-details"),
                "%prefix% &7server: &b%server% &8| &7skip-own: &b%skip_own% &8| &7console: &b%console% &8| &7permission: &b%permission%");
        this.msgTestDisabled = nonBlank(cfg.getString("messages.test-disabled"),
                "%prefix% &cRedis alerts are disabled.");
        this.msgTestSent = nonBlank(cfg.getString("messages.test-sent"),
                "%prefix% &7Test alert published to channel &b%channel%");
        this.msgUsage = nonBlank(cfg.getString("messages.usage"),
                "%prefix% &7Usage: &b%usage%");
    }

    public static RedisConfig from(FileConfiguration cfg) {
        return new RedisConfig(cfg);
    }

    private static String nonBlank(String value, String fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        return Math.min(value, max);
    }

    public boolean enabled() { return enabled; }
    public String serverName() { return serverName; }
    public String host() { return host; }
    public int port() { return port; }
    public String password() { return password == null ? "" : password; }
    public int database() { return database; }
    public String channel() { return channel; }
    public int connectionTimeoutMillis() { return connectionTimeoutMillis; }
    public int socketTimeoutMillis() { return socketTimeoutMillis; }
    public long reconnectDelayMillis() { return reconnectDelayMillis; }
    public int publishQueueSize() { return publishQueueSize; }
    public String commandMarker() { return commandMarker; }
    public boolean skipOwn() { return skipOwn; }
    public boolean console() { return console; }
    public String permission() { return permission; }
    public String prefix() { return prefix == null ? "" : prefix; }
    public String alertFormat() { return alertFormat; }
    public String msgReloadSuccess() { return msgReloadSuccess; }
    public String msgReloadFailed() { return msgReloadFailed; }
    public String msgStatus() { return msgStatus; }
    public String msgStatusDetails() { return msgStatusDetails; }
    public String msgTestDisabled() { return msgTestDisabled; }
    public String msgTestSent() { return msgTestSent; }
    public String msgUsage() { return msgUsage; }
}
