package dev.svmarvinthepa.statsviewer.modules.clientinfo;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.ClientInfoRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.event.HandlerList;

/**
 * Client statistics: which client, version and platform players connect with, and which
 * client-side mods (plugin channels) are active and for how long. Self-contained: it
 * creates its own tables and registers its own Bukkit listener.
 */
public class ClientInfoModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private ClientInfoRepository repository;
    private ClientInfoListener listener;

    public ClientInfoModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "client_info";
    }

    @Override
    public void onEnable() {
        repository = new ClientInfoRepository(plugin.getDatabaseManager());

        if (!repository.ensureTables()) {
            DebugLogger.warn("ClientInfoModule not started: its tables are unavailable");
            return;
        }

        listener = new ClientInfoListener(
                plugin,
                repository,
                plugin.getConfig().getStringList("client_info.flag-patterns"),
                plugin.getConfig().getLong("client_info.login-delay-ticks", 100L)
        );
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        DebugLogger.info("ClientInfoModule enabled");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener.shutdown();
            listener = null;
        }
        DebugLogger.info("ClientInfoModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
