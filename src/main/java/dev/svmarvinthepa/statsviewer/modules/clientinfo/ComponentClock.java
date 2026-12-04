package dev.svmarvinthepa.statsviewer.modules.clientinfo;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Keeps track of what is active for one player and since when, so the time something was
 * active can be reported when it stops or when the player leaves.
 * <p>
 * The number of tracked names is capped, so a client that registers an absurd number of
 * channels cannot grow memory or the database without bound.
 * <p>
 * No Bukkit dependency. Main thread only.
 */
public final class ComponentClock {

    public static final int MAX_ACTIVE = 200;

    private final Map<String, Long> active = new LinkedHashMap<>();

    /** @return true when it was not active yet and was started; false when already active or over the cap */
    public boolean start(String name, long nowMs) {
        if (active.containsKey(name) || active.size() >= MAX_ACTIVE) return false;
        active.put(name, nowMs);
        return true;
    }

    /** @return seconds it was active, or null when it was not active */
    public Long stop(String name, long nowMs) {
        Long since = active.remove(name);
        return since == null ? null : seconds(since, nowMs);
    }

    /** Stops everything. @return name -> seconds active, in the order they were started */
    public Map<String, Long> stopAll(long nowMs) {
        Map<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : active.entrySet()) {
            result.put(e.getKey(), seconds(e.getValue(), nowMs));
        }
        active.clear();
        return result;
    }

    public boolean isActive(String name) {
        return active.containsKey(name);
    }

    public Set<String> names() {
        return active.keySet();
    }

    /** Whole seconds between two moments, rounded, never negative. */
    public static long seconds(long fromMs, long toMs) {
        return Math.max(0L, Math.round((toMs - fromMs) / 1000.0));
    }
}
