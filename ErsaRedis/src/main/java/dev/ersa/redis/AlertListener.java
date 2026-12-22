package dev.ersa.redis;

import dev.ersa.api.check.ICheck;
import dev.ersa.api.events.impl.ErsaCommandExecuteEvent;
import dev.ersa.api.user.ErsaUser;
import dev.onix.EventHandler;

public final class AlertListener {
    private final Main plugin;

    public AlertListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onCommand(ErsaCommandExecuteEvent event) {
        RedisConfig cfg = plugin.config();
        if (cfg == null) return;

        String command = event.command();
        if (command == null || !cfg.commandMarker().equalsIgnoreCase(command.trim())) return;

        // The marker is not a real console command, so never let ErsaAC dispatch it.
        event.cancel();
        if (!cfg.enabled()) return;

        ICheck check = event.check();
        ErsaUser player = event.player();
        if (check == null || player == null) return;

        AlertPayload payload = new AlertPayload(
                cfg.serverName(),
                player.getName(),
                String.valueOf(player.uuid()),
                check.getName(),
                check.getViolations(),
                event.verbose(),
                String.valueOf(player.brand()),
                String.valueOf(player.version()),
                player.getHumanSensitivityX(),
                player.getHumanSensitivityY(),
                player.ping(),
                System.currentTimeMillis()
        );
        plugin.redis().publish(payload);
    }
}
