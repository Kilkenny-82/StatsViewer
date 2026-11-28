package dev.svmarvinthepa.statsviewer.modules.brewing;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Works out which player is responsible for a brewing cycle, without tracking inventories.
 * <p>
 * Bukkit has no "who brews" information, and the last player to open a stand is often not
 * the one who started the brew. What the API does give is a moment: a brewing stand fires
 * a start event when a cycle begins, and a cycle begins because something was put into
 * the stand. So:
 * <ol>
 *   <li>{@link #placed}: a player puts an item into a stand; remember who and when;</li>
 *   <li>{@link #started}: the stand starts a cycle; the player is responsible only if
 *       they placed something less than {@value #WINDOW_MS} ms before. Otherwise the cycle
 *       was started by something else (a hopper, redstone) and nobody is responsible;</li>
 *   <li>{@link #finished}: the cycle completes; hand over the player of that cycle.</li>
 * </ol>
 * Only the last placement per stand is kept, in two small bounded maps (oldest dropped
 * beyond {@value #MAX_ENTRIES}). Nothing is persisted: a restart during a cycle leaves
 * that one cycle without a player.
 * <p>
 * No Bukkit dependency. Main thread only.
 *
 * @param <K> stand identifier (any value with equals/hashCode)
 */
public final class BrewResponsibility<K> {

    /** Longest time between placing an item and the cycle starting. */
    public static final long WINDOW_MS = 5_000L;
    public static final int MAX_ENTRIES = 512;

    public record Actor(String uuid, String name, String gamemode) {}

    private record Stamp(Actor actor, long at) {}

    private final Map<K, Stamp> placements = bounded();
    private final Map<K, Actor> cycles = bounded();

    public void placed(K stand, Actor actor, long nowMs) {
        placements.remove(stand); // re-insert so the newest entry is last
        placements.put(stand, new Stamp(actor, nowMs));
    }

    /** A cycle started: decide who is responsible (or nobody). */
    public void started(K stand, long nowMs) {
        Stamp stamp = placements.remove(stand);
        cycles.remove(stand);

        if (stamp != null && nowMs - stamp.at() <= WINDOW_MS) {
            cycles.put(stand, stamp.actor());
        }
    }

    /** A cycle completed. @return the responsible player, or null when unknown */
    public Actor finished(K stand) {
        return cycles.remove(stand);
    }

    /** The stand is gone. */
    public void forget(K stand) {
        placements.remove(stand);
        cycles.remove(stand);
    }

    private static <T, V> Map<T, V> bounded() {
        return new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<T, V> eldest) {
                return size() > MAX_ENTRIES;
            }
        };
    }
}
