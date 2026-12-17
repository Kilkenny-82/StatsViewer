package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything of one year, as numbers: for each <i>metric</i> (for instance "mob_type"), each
 * player and each <i>key</i> (for instance "zombie"), one value. The totals, tops, ranks and
 * leaderboards that a Wrapped shows are all derived from this.
 * <p>
 * Players are identified by UUID string. No Bukkit and no database dependency.
 */
public final class YearData {

    /** A key with its value. */
    public record Top(String key, long value) {}

    /** A player with a total. */
    /** How a plugin stat is shown: aggregate (SUM, MAX, MIN), unit text and labels per language. */
    public record StatMeta(String aggregate, String unit, Map<String, String> labels) {
        public String label(String language) {
            String text = labels.get(language);
            return text != null ? text : labels.get("en");
        }
    }

    public record Ranked(String uuid, String name, long value) {}

    private final int year;
    private final Map<String, Map<String, Map<String, Long>>> metrics = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();

    public YearData(int year) {
        this.year = year;
    }

    private final Map<String, StatMeta> statMeta = new java.util.HashMap<>();

    /** Registered meta of a plugin stat, or null. */
    public StatMeta statMeta(String plugin, String key) {
        return statMeta.get(plugin + "|" + key);
    }

    public void putStatMeta(String plugin, String key, String aggregate, String unit, String labels) {
        Map<String, String> map = new java.util.HashMap<>();
        if (labels != null) {
            for (String line : labels.split("\\n")) {
                int eq = line.indexOf('=');
                if (eq > 0) map.put(line.substring(0, eq).strip().toLowerCase(), line.substring(eq + 1).strip());
            }
        }
        statMeta.put(plugin + "|" + key, new StatMeta(aggregate == null ? "SUM" : aggregate,
                unit == null ? "" : unit, map));
    }

    public int year() {
        return year;
    }

    // ---- filling ----

    public void put(String metric, String uuid, String key, long value) {
        metrics.computeIfAbsent(metric, m -> new HashMap<>())
               .computeIfAbsent(uuid, u -> new LinkedHashMap<>())
               .merge(key == null ? "unknown" : key, value, Long::sum);
    }

    /**
     * Fills {@code target} from the keys of {@code source} that pass the filter, for every player.
     * Used for totals that are spread over many keys, such as all kinds of distance.
     */
    public void derive(String source, String target, java.util.function.Predicate<String> filter) {
        Map<String, Map<String, Long>> perPlayer = metrics.get(source);
        if (perPlayer == null) return;

        for (Map.Entry<String, Map<String, Long>> player : new ArrayList<>(perPlayer.entrySet())) {
            for (Map.Entry<String, Long> e : player.getValue().entrySet()) {
                if (filter.test(e.getKey())) put(target, player.getKey(), e.getKey(), e.getValue());
            }
        }
    }

    public void setName(String uuid, String name) {
        if (uuid != null && name != null && !name.isBlank()) names.put(uuid, name);
    }

    // ---- reading ----

    public String name(String uuid) {
        String name = names.get(uuid);
        return name != null ? name : uuid.substring(0, Math.min(8, uuid.length()));
    }

    /** All keys and values of one player in one metric (empty when none). */
    public Map<String, Long> of(String metric, String uuid) {
        Map<String, Map<String, Long>> perPlayer = metrics.get(metric);
        Map<String, Long> values = perPlayer == null ? null : perPlayer.get(uuid);
        return values == null ? Map.of() : Collections.unmodifiableMap(values);
    }

    public long get(String metric, String uuid, String key) {
        return of(metric, uuid).getOrDefault(key, 0L);
    }

    /** Sum over the keys of one player. */
    public long total(String metric, String uuid) {
        long sum = 0;
        for (long v : of(metric, uuid).values()) sum += v;
        return sum;
    }

    /** The {@code n} largest keys of one player, largest first (ties by name). */
    public List<Top> top(String metric, String uuid, int n) {
        return topOf(of(metric, uuid), n);
    }

    /** The largest key of one player, or null. */
    public Top top1(String metric, String uuid) {
        List<Top> top = top(metric, uuid, 1);
        return top.isEmpty() ? null : top.get(0);
    }

    /** Players that have anything in this metric. */
    public Set<String> players(String metric) {
        Map<String, Map<String, Long>> perPlayer = metrics.get(metric);
        return perPlayer == null ? Set.of() : Collections.unmodifiableSet(perPlayer.keySet());
    }

    /** All players with a positive total, largest total first. */
    public List<Ranked> leaderboard(String metric, int n) {
        List<Ranked> all = new ArrayList<>();
        for (String uuid : players(metric)) {
            long total = total(metric, uuid);
            if (total > 0) all.add(new Ranked(uuid, name(uuid), total));
        }
        all.sort(Comparator.comparingLong(Ranked::value).reversed().thenComparing(Ranked::name));
        return n >= all.size() ? all : new ArrayList<>(all.subList(0, n));
    }

    /** Place of a player (1 = largest total) among players with a positive total; 0 when absent. */
    public int rank(String metric, String uuid) {
        List<Ranked> board = leaderboard(metric, Integer.MAX_VALUE);
        for (int i = 0; i < board.size(); i++) {
            if (board.get(i).uuid().equals(uuid)) return i + 1;
        }
        return 0;
    }

    /** Number of players with a positive total. */
    public int playerCount(String metric) {
        return leaderboard(metric, Integer.MAX_VALUE).size();
    }

    /** Sum over all players. */
    public long serverTotal(String metric) {
        long sum = 0;
        for (String uuid : players(metric)) sum += total(metric, uuid);
        return sum;
    }

    /** Per key, summed over all players, largest first. */
    public List<Top> serverTop(String metric, int n) {
        Map<String, Long> sums = new HashMap<>();
        for (String uuid : players(metric)) {
            of(metric, uuid).forEach((k, v) -> sums.merge(k, v, Long::sum));
        }
        return topOf(sums, n);
    }

    /** The player with the largest single value in a metric: key "max" style metrics. */
    public Ranked recordHolder(String metric, String key) {
        Ranked best = null;
        for (String uuid : players(metric)) {
            long v = get(metric, uuid, key);
            if (v > 0 && (best == null || v > best.value())) best = new Ranked(uuid, name(uuid), v);
        }
        return best;
    }

    private static List<Top> topOf(Map<String, Long> values, int n) {
        List<Top> list = new ArrayList<>();
        values.forEach((k, v) -> {
            if (v > 0) list.add(new Top(k, v));
        });
        list.sort(Comparator.comparingLong(Top::value).reversed().thenComparing(Top::key));
        return n >= list.size() ? list : new ArrayList<>(list.subList(0, n));
    }
}
