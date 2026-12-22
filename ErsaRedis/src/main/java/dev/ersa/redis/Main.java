package dev.ersa.redis;

import dev.ersa.api.ErsaAC;
import dev.ersa.api.ErsaAPI;
import dev.ersa.api.events.impl.ErsaLoadedEvent;
import dev.ersa.api.exception.ErsaNotInitializedException;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class Main extends JavaPlugin implements Listener {
    private ErsaAPI ersaAPI;
    private AlertListener alertListener;
    private RedisService redisService;
    private volatile RedisConfig config;
    private volatile boolean hooked;

    @Override
    public void onEnable() {
        try {
            startPlugin();
        } catch (LinkageError error) {
            getLogger().severe("ErsaAC API is not available (" + error + "); ErsaRedis will not start.");
            if (redisService != null) {
                redisService.stop();
            }
        }
    }

    private void startPlugin() {
        saveDefaultConfig();
        this.config = RedisConfig.from(getConfig());
        this.redisService = new RedisService(getLogger(), this::deliverAlert);
        this.redisService.start(this.config);

        if (ErsaAC.isInitialized()) {
            hookErsa();
        } else {
            Bukkit.getPluginManager().registerEvents(this, this);
        }
    }

    @Override
    public void onDisable() {
        try {
            if (ersaAPI != null) {
                try {
                    ersaAPI.commandManager().unregisterCommand("redis");
                } catch (Throwable ignored) {
                }
                if (alertListener != null) {
                    try {
                        ersaAPI.eventManager().unregisterEvent(alertListener);
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (LinkageError ignored) {
        } finally {
            if (redisService != null) {
                redisService.stop();
            }
        }
    }

    @EventHandler
    public void onErsaLoaded(ErsaLoadedEvent event) {
        hookErsa();
    }

    private void hookErsa() {
        if (hooked) return;
        try {
            ersaAPI = ErsaAC.get();
        } catch (ErsaNotInitializedException exception) {
            getLogger().severe("ErsaAC is not initialized: " + exception.getMessage());
            return;
        }
        hooked = true;
        alertListener = new AlertListener(this);
        ersaAPI.eventManager().registerEvent(alertListener);
        ersaAPI.commandManager().registerCommand(new RedisCommand(this));
        getLogger().info("Hooked into ErsaAC.");
    }

    public RedisConfig config() {
        return config;
    }

    public RedisService redis() {
        return redisService;
    }

    public synchronized boolean reloadPlugin() {
        try {
            reloadConfig();
            RedisConfig newConfig = RedisConfig.from(getConfig());
            this.config = newConfig;
            this.redisService.restart(newConfig);
            return true;
        } catch (Exception exception) {
            getLogger().severe("Failed to reload ErsaRedis config: " + exception.getMessage());
            return false;
        }
    }

    public void deliverAlert(AlertPayload payload) {
        RedisConfig cfg = this.config;
        if (!AlertFormatter.shouldDisplay(cfg, payload)) return;

        String message = ColorUtil.colorize(AlertFormatter.format(cfg, payload));
        SchedulerUtil.runGlobal(this, () -> {
            if (!isEnabled()) return;
            if (cfg.console()) {
                Bukkit.getConsoleSender().sendMessage(message);
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!player.hasPermission(cfg.permission())) continue;
                if (SchedulerUtil.isFolia()) {
                    SchedulerUtil.runForPlayer(this, player, () -> {
                        if (player.isOnline()) player.sendMessage(message);
                    });
                } else {
                    player.sendMessage(message);
                }
            }
        });
    }
}
