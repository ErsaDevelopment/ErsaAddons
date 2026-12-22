package dev.ersa.redis;

import dev.ersa.api.commands.base.ErsaCommand;
import dev.ersa.api.commands.base.context.CommandContext;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class RedisCommand extends ErsaCommand {
    private final Main plugin;

    public RedisCommand(Main plugin) {
        super("redis");
        this.plugin = plugin;
    }

    @Override
    public String getDescription() {
        return "Manage ErsaRedis cross-server alerts";
    }

    @Override
    public String getUsage() {
        return "/ersa redis <reload|status|test> [message]";
    }

    @Override
    public int getMinArgs() {
        return 1;
    }

    @Override
    public int getMaxArgs() {
        return 64;
    }

    @Override
    public boolean noConsole() {
        return false;
    }

    @Override
    public boolean onCommand(CommandContext context) {
        CommandSender sender = context.getCommandSender();
        String subcommand = context.getString(0).toLowerCase(Locale.ROOT);
        RedisConfig cfg = plugin.config();

        switch (subcommand) {
            case "reload" -> {
                boolean ok = plugin.reloadPlugin();
                RedisConfig updated = plugin.config();
                if (ok) {
                    sender.sendMessage(format(updated, updated.msgReloadSuccess(),
                            "status", plugin.redis().statusLine()));
                } else {
                    sender.sendMessage(format(updated, updated.msgReloadFailed()));
                }
            }
            case "status" -> {
                sender.sendMessage(format(cfg, cfg.msgStatus(),
                        "status", plugin.redis().statusLine()));
                sender.sendMessage(format(cfg, cfg.msgStatusDetails(),
                        "server", cfg.serverName(),
                        "skip_own", String.valueOf(cfg.skipOwn()),
                        "console", String.valueOf(cfg.console()),
                        "permission", cfg.permission()));
            }
            case "test" -> {
                if (!cfg.enabled()) {
                    sender.sendMessage(format(cfg, cfg.msgTestDisabled()));
                    return true;
                }
                String verbose = context.getArgs().length > 1
                        ? context.getFullStringFrom(1)
                        : "Test alert from " + cfg.serverName();
                UUID uuid = sender instanceof Player player
                        ? player.getUniqueId()
                        : new UUID(0L, 0L);
                AlertPayload payload = new AlertPayload(
                        cfg.serverName(),
                        sender.getName(),
                        uuid.toString(),
                        "TestCheck",
                        1.0,
                        verbose,
                        "test",
                        "test",
                        100,
                        100,
                        0,
                        System.currentTimeMillis()
                );
                plugin.redis().publish(payload);
                sender.sendMessage(format(cfg, cfg.msgTestSent(),
                        "channel", cfg.channel()));
            }
            default -> sender.sendMessage(format(cfg, cfg.msgUsage(),
                    "usage", getUsage()));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandContext context) {
        if (context.getArgs().length == 1) {
            String prefix = context.getString(0).toLowerCase(Locale.ROOT);
            return List.of("reload", "status", "test").stream()
                    .filter(value -> value.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }

    private static String format(RedisConfig cfg, String template, String... placeholders) {
        java.util.Map<String, String> values = new java.util.HashMap<>();
        values.put("prefix", cfg.prefix());
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            values.put(placeholders[i], placeholders[i + 1]);
        }
        return ColorUtil.colorize(Placeholders.apply(template, values));
    }
}
