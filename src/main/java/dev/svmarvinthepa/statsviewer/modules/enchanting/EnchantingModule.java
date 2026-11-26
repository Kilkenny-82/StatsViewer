package dev.svmarvinthepa.statsviewer.modules.enchanting;

import dev.svmarvinthepa.statsviewer.api.context.SessionSnapshot;
import dev.svmarvinthepa.statsviewer.api.context.StatsContext;
import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.module.StatsModule;
import dev.svmarvinthepa.statsviewer.core.repository.EnchantingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.event.HandlerList;

/**
 * Enchanting statistics: items enchanted at the enchanting table or the anvil, the
 * enchantments they got and the experience it cost. Self-contained: it creates its
 * own tables and registers its own Bukkit listener.
 */
public class EnchantingModule implements StatsModule {

    private final StatsViewerPlugin plugin;
    private EnchantingRepository repository;
    private EnchantingListener listener;

    public EnchantingModule(StatsViewerPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getName() {
        return "enchanting";
    }

    @Override
    public void onEnable() {
        repository = new EnchantingRepository(plugin.getDatabaseManager());

        if (!repository.ensureTables()) {
            DebugLogger.warn("EnchantingModule not started: its tables are unavailable");
            return;
        }

        listener = new EnchantingListener(plugin, repository);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);

        DebugLogger.info("EnchantingModule enabled");
    }

    @Override
    public void onDisable() {
        if (listener != null) {
            HandlerList.unregisterAll(listener);
            listener = null;
        }
        DebugLogger.info("EnchantingModule disabled");
    }

    @Override
    public void onSessionStart(StatsContext ctx) {}

    @Override
    public void onSessionEnd(SessionSnapshot snapshot) {}
}
