package dev.svmarvinthepa.statsviewer.modules.brewing;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.BrewingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.event.HandlerList;

/**
 * Brewing statistics: completed brewing cycles with ingredients, input potions and
 * resulting potions. Self-contained: it creates its own tables and registers its own
 * Bukkit listener.
 */
public class BrewingModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private BrewingRepository repository;
    private BrewingListener listener;

    public BrewingModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "brewing";
    }

    @Override
    public void onEnable() {
        repository = new BrewingRepository(plugin.getDatabaseManager());

        if (!repository.ensureTables()) {
            DebugLogger.warn("BrewingModule not started: its tables are unavailable");
            return;
        }

        listener = new BrewingListener(repository,
                plugin.getConfig().getBoolean("brewing.require-player", true));
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        DebugLogger.info("BrewingModule enabled");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        DebugLogger.info("BrewingModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
