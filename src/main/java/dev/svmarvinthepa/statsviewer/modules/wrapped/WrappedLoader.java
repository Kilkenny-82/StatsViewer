package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.core.repository.WrappedRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * Fills a {@link YearData} for one year by running all queries. Blocking: call it from an
 * asynchronous task, never from the main thread.
 */
public final class WrappedLoader {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private WrappedLoader() {}

    public static YearData load(WrappedRepository repository, int year) {
        YearData data = new YearData(year);

        Map<String, Object> named = Map.of(
                "from", LocalDateTime.of(year, 1, 1, 0, 0, 0).format(STAMP),
                "to", LocalDateTime.of(year + 1, 1, 1, 0, 0, 0).format(STAMP),
                "year", year
        );

        try {
            repository.query(WrappedQueries.NAMES, named, (uuid, name, ignored) -> data.setName(uuid, name));
        } catch (Exception e) {
            DebugLogger.warn("Wrapped: could not read player names: " + e.getMessage());
        }

        for (WrappedQueries.Query query : WrappedQueries.ALL) {
            try {
                repository.query(query.sql(), named, (uuid, key, value) -> data.put(query.metric(), uuid, key, value));
            } catch (Exception e) {
                // A module without a table, or a table without data, is simply left out.
                DebugLogger.debug("Wrapped: skipped " + query.metric() + ": " + e.getMessage());
            }
        }

        // Statistics that other plugins handed in (see PluginStatsAPI); tables may not exist.
        for (WrappedQueries.Query query : WrappedQueries.PLUGIN) {
            try {
                repository.queryKeyed(query.sql(), named,
                        (uuid, keys, value) -> data.put(query.metric(), uuid, String.join("|", keys), value));
            } catch (Exception e) {
                DebugLogger.debug("Wrapped: skipped " + query.metric() + ": " + e.getMessage());
            }
        }
        try {
            for (String[] m : repository.readStatMeta()) data.putStatMeta(m[0], m[1], m[2], m[3], m[4]);
        } catch (Exception e) {
            DebugLogger.debug("Wrapped: no plugin stat meta: " + e.getMessage());
        }

        // All kinds of distance in one total (falling is not travelling).
        data.derive(WrappedMetrics.MC_CUSTOM, WrappedMetrics.TRAVEL,
                key -> key.endsWith("_one_cm") && !key.equals("fall_one_cm"));
        return data;
    }
}
