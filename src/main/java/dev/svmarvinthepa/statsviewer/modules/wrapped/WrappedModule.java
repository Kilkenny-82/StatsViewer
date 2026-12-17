package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.WrappedRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.command.PluginCommand;

/**
 * Year review ("Wrapped") built from the data of all other modules: a signed book in-game and
 * a web page per player. It only reads; whatever module has no data is left out.
 */
public class WrappedModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private WebServer webServer;

    public WrappedModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "wrapped";
    }

    @Override
    public void onEnable() {
        WrappedRepository repository = new WrappedRepository(plugin.getDatabaseManager());
        if (!repository.ensureTable()) {
            DebugLogger.warn("WrappedModule not started: its table is unavailable");
            return;
        }

        WrappedService service = new WrappedService(plugin, repository);
        service.saveDefaultLanguages();

        PluginCommand command = plugin.getCommand("wrapped");
        if (command != null) {
            WrappedCommand handler = new WrappedCommand(plugin, service);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        } else {
            DebugLogger.warn("Command /wrapped is missing from plugin.yml");
        }

        if (plugin.getConfig().getBoolean("wrapped.web.enabled", false)) {
            try {
                webServer = new WebServer(service.webDirectory());
                webServer.start(plugin.getConfig().getString("wrapped.web.bind", "0.0.0.0"),
                        plugin.getConfig().getInt("wrapped.web.port", 8765));
                DebugLogger.info("Wrapped web server on port " + plugin.getConfig().getInt("wrapped.web.port", 8765));
            } catch (Exception e) {
                webServer = null;
                DebugLogger.error("Wrapped web server could not start", e);
            }
        }
        DebugLogger.info("WrappedModule enabled");
    }

    @Override
    public void onDisable() {
        if (webServer != null) {
            webServer.stop();
            webServer = null;
        }
        PluginCommand command = plugin.getCommand("wrapped");
        if (command != null) {
            command.setExecutor(null);
            command.setTabCompleter(null);
        }
        DebugLogger.info("WrappedModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
