package dev.ersa.redis;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.function.Consumer;

final class SchedulerUtil {
    private static final boolean FOLIA = detectFolia();

    private SchedulerUtil() {
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isFolia() {
        return FOLIA;
    }

    static void runGlobal(Plugin plugin, Runnable task) {
        if (FOLIA) {
            try {
                Object scheduler = Bukkit.getServer().getClass()
                        .getMethod("getGlobalRegionScheduler")
                        .invoke(Bukkit.getServer());
                Class<?> schedulerInterface = Class.forName("io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler");
                Method run = schedulerInterface.getMethod("run", Plugin.class, Consumer.class);
                run.invoke(scheduler, plugin, (Consumer<Object>) ignored -> task.run());
                return;
            } catch (Throwable ignored) {
                // Fall through to the Bukkit scheduler below.
            }
        }
        try {
            Bukkit.getScheduler().runTask(plugin, task);
        } catch (Throwable ignored) {
            task.run();
        }
    }

    static void runForPlayer(Plugin plugin, Player player, Runnable task) {
        if (!FOLIA) {
            task.run();
            return;
        }
        try {
            Object scheduler = player.getClass().getMethod("getScheduler").invoke(player);
            Class<?> schedulerInterface = Class.forName("io.papermc.paper.threadedregions.scheduler.EntityScheduler");
            Method run = schedulerInterface.getMethod("run", Plugin.class, Consumer.class, Runnable.class);
            Object scheduled = run.invoke(scheduler, plugin, (Consumer<Object>) ignored -> task.run(), null);
            if (scheduled != null) return;
        } catch (Throwable ignored) {
            // Fall back to the global region scheduler below.
        }
        runGlobal(plugin, task);
    }
}
