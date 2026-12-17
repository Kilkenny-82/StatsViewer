package dev.svmarvinthepa.statsviewer.modules.pluginstats;

import dev.svmarvinthepa.statsviewer.api.PluginStatsAPI;
import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.PluginStatsRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;

/**
 * Statistics that other plugins hand in through {@link PluginStatsAPI}: races, games and loose
 * numbers. It has no listeners of its own; bridge plugins and minigames call the API.
 */
public class PluginStatsModule implements StatsModule {

    private final StatsViewerPlugin plugin;

    public PluginStatsModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "plugin_stats";
    }

    @Override
    public void onEnable() {
        PluginStatsRepository repository = new PluginStatsRepository(plugin.getDatabaseManager());
        if (!repository.ensureTables()) {
            DebugLogger.warn("PluginStatsModule not started: its tables are unavailable");
            return;
        }
        PluginStatsAPI.init(repository);
        DebugLogger.info("PluginStatsModule enabled");
    }

    @Override
    public void onDisable() {
        PluginStatsAPI.init(null);
        DebugLogger.info("PluginStatsModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
