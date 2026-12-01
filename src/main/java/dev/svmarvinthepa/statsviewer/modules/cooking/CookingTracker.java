package dev.svmarvinthepa.statsviewer.modules.cooking;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Light bookkeeping that links a finished cook to the player who put the item in, plus the
 * fuel a furnace was burning. Nothing here watches inventories: it only remembers a few
 * facts per stand, in memory, bounded, and forgets them after a while.
 * <p>
 * <b>Furnace, smoker, blast furnace</b> cook a whole stack from one input slot, so the
 * owner is <i>sticky</i>: the last player who put that item type into the stand
 * ({@link #claimInput}) owns the cooks of that item for {@value #INPUT_TTL_MS} ms (longer
 * than a full stack takes). When a different player adds to the stack, they become the
 * owner. A hopper adds no owner.
 * <p>
 * <b>Campfires</b> cook up to four separate items, each started by one right-click. A click
 * is only a <i>pending</i> claim ({@link #interacted}); it becomes real when the campfire
 * actually starts cooking that item ({@link #cookStarted}), so a click on a full campfire
 * claims nothing. Every started item enters a first-in-first-out queue per item type (with
 * "nobody" when no player claim was pending), and each finished cook takes the oldest
 * entry ({@link #campfireFinished}). All items of a campfire take equally long, so first in
 * is first out.
 * <p>
 * Nothing is persisted: after a restart cooks that were already under way have no player.
 * <p>
 * No Bukkit dependency. Main thread only.
 *
 * @param <K> stand identifier (any value with equals/hashCode)
 */
public final class CookingTracker<K> {

    public static final long INPUT_TTL_MS = 20 * 60_000L;
    public static final long CAMPFIRE_TTL_MS = 5 * 60_000L;
    public static final long PENDING_WINDOW_MS = 5_000L;
    public static final int MAX_STANDS = 1024;
    private static final int MAX_ITEMS_PER_STAND = 4;

    public record Actor(String uuid, String name, String gamemode) {}

    private record Stamp(Actor actor, long at) {}

    private static final class State {
        final Map<String, Stamp> sticky = limited(MAX_ITEMS_PER_STAND);
        final Map<String, Stamp> pending = limited(2);
        final Map<String, ArrayDeque<Stamp>> queues = limited(MAX_ITEMS_PER_STAND);
        String fuel;
    }

    private final Map<K, State> stands = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<K, State> eldest) {
            return size() > MAX_STANDS;
        }
    };

    // ---- furnace-like ----

    public void claimInput(K stand, String item, Actor actor, long nowMs) {
        Map<String, Stamp> sticky = state(stand).sticky;
        sticky.remove(item);
        sticky.put(item, new Stamp(actor, nowMs));
    }

    /** @return the player who put this item in, or null when unknown or too long ago */
    public Actor inputOwner(K stand, String item, long nowMs) {
        State state = stands.get(stand);
        if (state == null) return null;

        Stamp stamp = state.sticky.get(item);
        return stamp != null && nowMs - stamp.at() <= INPUT_TTL_MS ? stamp.actor() : null;
    }

    public void fuelBurned(K stand, String fuel) {
        state(stand).fuel = fuel;
    }

    /** The fuel item most recently burned in this stand, or null when unknown. */
    public String fuelOf(K stand) {
        State state = stands.get(stand);
        return state == null ? null : state.fuel;
    }

    // ---- campfire ----

    /** A player right-clicked the campfire holding {@code item}; not yet known to be accepted. */
    public void interacted(K stand, String item, Actor actor, long nowMs) {
        Map<String, Stamp> pending = state(stand).pending;
        pending.remove(item);
        pending.put(item, new Stamp(actor, nowMs));
    }

    /** The campfire started cooking {@code item}: queue the player who just placed it (or nobody). */
    public void cookStarted(K stand, String item, long nowMs) {
        State state = state(stand);

        Stamp claim = state.pending.remove(item);
        Actor actor = claim != null && nowMs - claim.at() <= PENDING_WINDOW_MS ? claim.actor() : null;

        ArrayDeque<Stamp> queue = state.queues.computeIfAbsent(item, k -> new ArrayDeque<>());
        if (queue.size() >= MAX_ITEMS_PER_STAND) queue.pollFirst();
        queue.addLast(new Stamp(actor, nowMs));
    }

    /** A campfire finished {@code item}. @return the player of the oldest started item, or null */
    public Actor campfireFinished(K stand, String item, long nowMs) {
        State state = stands.get(stand);
        if (state == null) return null;

        ArrayDeque<Stamp> queue = state.queues.get(item);
        if (queue == null) return null;

        Stamp stamp = queue.pollFirst();
        if (queue.isEmpty()) state.queues.remove(item);

        return stamp != null && nowMs - stamp.at() <= CAMPFIRE_TTL_MS ? stamp.actor() : null;
    }

    public void forget(K stand) {
        stands.remove(stand);
    }

    private State state(K stand) {
        State state = stands.remove(stand); // re-insert so the newest entry is last
        if (state == null) state = new State();
        stands.put(stand, state);
        return state;
    }

    private static <V> Map<String, V> limited(int max) {
        return new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > max;
            }
        };
    }
}
