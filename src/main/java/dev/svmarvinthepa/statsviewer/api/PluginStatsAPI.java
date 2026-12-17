package dev.svmarvinthepa.statsviewer.api;

import dev.svmarvinthepa.statsviewer.core.repository.PluginStatsRepository;
import org.bukkit.entity.Player;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * For other plugins (and bridge plugins) that want their own statistics in StatsViewer and in the
 * Wrapped: races, finished games and loose numbers. Everything is queued and written
 * asynchronously, so it is safe to call from the main thread. When the {@code plugin_stats}
 * module is off, every call does nothing.
 * <p>
 * Use your plugin name as {@code plugin} and the kind of game as {@code gametype}
 * (for instance "TNTRun" and "tntrun_normal"). Names are case sensitive.
 */
public final class PluginStatsAPI {

    /** How values of one stat are combined over a period. */
    public enum Aggregate { SUM, MAX, MIN }

    public enum Result { WIN, LOSS, DRAW }

    private static volatile PluginStatsRepository repository;

    private PluginStatsAPI() {}

    /** Called by the module. */
    public static void init(PluginStatsRepository repo) {
        repository = repo;
    }

    public static boolean isAvailable() {
        return repository != null;
    }

    // ---------------------------------------------------------------- races

    /** A run on a track. {@code finished} false for a run that was abandoned or failed. */
    public static void recordRace(String plugin, String gametype, String track, UUID player, String name,
                                  long timeMs, boolean finished) {
        PluginStatsRepository repo = repository;
        if (repo == null || player == null) return;
        repo.insertRace(plugin, gametype, track, player.toString(), name, timeMs, finished, LocalDateTime.now());
    }

    public static void recordRace(String plugin, String gametype, String track, Player player,
                                  long timeMs, boolean finished) {
        recordRace(plugin, gametype, track, player.getUniqueId(), player.getName(), timeMs, finished);
    }

    // -------------------------------------------------------------- matches

    /** One player's result in one game. Call it once per player when the game ends. */
    public static void recordMatch(String plugin, String gametype, String arena, UUID player, String name,
                                   Result result) {
        recordMatch(plugin, gametype, arena, player, name, result, null, null, null);
    }

    /** As above, with optional score, number of players and duration (null when unknown). */
    public static void recordMatch(String plugin, String gametype, String arena, UUID player, String name,
                                   Result result, Long score, Integer playerCount, Long durationMs) {
        PluginStatsRepository repo = repository;
        if (repo == null || player == null || result == null) return;
        repo.insertMatch(plugin, gametype, arena, player.toString(), name, result.name(),
                score, playerCount, durationMs, LocalDateTime.now());
    }

    public static void recordMatch(String plugin, String gametype, String arena, Player player, Result result) {
        recordMatch(plugin, gametype, arena, player.getUniqueId(), player.getName(), result);
    }

    // --------------------------------------------------------------- values

    /** Something happened {@code amount} times (a chest placed, a revive...). */
    public static void addValue(String plugin, String gametype, UUID player, String name, String key, long amount) {
        PluginStatsRepository repo = repository;
        if (repo == null || player == null || amount == 0) return;
        repo.addValue(plugin, gametype, player.toString(), name, key, amount, LocalDateTime.now());
    }

    /**
     * The total a plugin keeps for a player (wins, level, breaks). Call it whenever convenient,
     * for instance when the player joins or leaves. The first call only remembers the total; later
     * calls store what the total grew by, dated at that moment, so a year can be summed.
     */
    public static void recordTotal(String plugin, String gametype, UUID player, String name, String key, long total) {
        PluginStatsRepository repo = repository;
        if (repo == null || player == null) return;
        repo.recordTotal(plugin, gametype, player.toString(), name, key, total, LocalDateTime.now());
    }

    /** A best result; only stored when it beats the best known so far. */
    public static void recordBest(String plugin, String gametype, UUID player, String name, String key,
                                  long value, boolean higherIsBetter) {
        PluginStatsRepository repo = repository;
        if (repo == null || player == null) return;
        repo.recordBest(plugin, gametype, player.toString(), name, key, value, higherIsBetter, LocalDateTime.now());
    }

    // ----------------------------------------------------------------- meta

    /**
     * Says how a stat is shown in the Wrapped: labels per language code ("nl", "en"), a unit
     * text (may be empty) and how values combine (SUM for counts, MAX for best scores, MIN for
     * best times). Not needed: an unregistered key is shown readable and summed.
     */
    public static void registerStat(String plugin, String key, Aggregate aggregate, String unit,
                                    Map<String, String> labels) {
        PluginStatsRepository repo = repository;
        if (repo == null) return;
        StringBuilder sb = new StringBuilder();
        if (labels != null) {
            labels.forEach((code, label) -> {
                if (sb.length() > 0) sb.append('\n');
                sb.append(code).append('=').append(label.replace("\n", " "));
            });
        }
        repo.upsertMeta(plugin, key, aggregate == null ? "SUM" : aggregate.name(), unit == null ? "" : unit, sb.toString());
    }
}
