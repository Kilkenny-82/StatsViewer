package dev.svmarvinthepa.statsviewer.modules.trading;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.TradingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.event.HandlerList;

/**
 * Trading statistics: completed trades with villagers and wandering traders. Self-contained:
 * it creates its own table and registers its own Bukkit listener.
 */
public class TradingModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private TradingRepository repository;
    private TradingListener listener;

    public TradingModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "trading";
    }

    @Override
    public void onEnable() {
        repository = new TradingRepository(plugin.getDatabaseManager());

        if (!repository.ensureTable()) {
            DebugLogger.warn("TradingModule not started: its table is unavailable");
            return;
        }

        listener = new TradingListener(repository);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        DebugLogger.info("TradingModule enabled");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        DebugLogger.info("TradingModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
