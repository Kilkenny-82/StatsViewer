package dev.svmarvinthepa.statsviewer.modules.cooking;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.CookingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.event.HandlerList;

/**
 * Cooking statistics: finished cooks in furnaces, smokers, blast furnaces and campfires.
 * Self-contained: it creates its own table and registers its own Bukkit listener.
 */
public class CookingModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private CookingRepository repository;
    private CookingListener listener;

    public CookingModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "cooking";
    }

    @Override
    public void onEnable() {
        repository = new CookingRepository(plugin.getDatabaseManager());

        if (!repository.ensureTable()) {
            DebugLogger.warn("CookingModule not started: its table is unavailable");
            return;
        }

        listener = new CookingListener(repository,
                plugin.getConfig().getBoolean("cooking.require-player", true));
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        DebugLogger.info("CookingModule enabled");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        DebugLogger.info("CookingModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
