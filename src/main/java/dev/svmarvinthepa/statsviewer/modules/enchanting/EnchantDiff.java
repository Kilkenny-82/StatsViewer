package dev.svmarvinthepa.statsviewer.modules.enchanting;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Compares the enchantments of an item before and after an action. This is what tells
 * enchanting apart from renaming, repairing and combining: only an action that adds an
 * enchantment or raises its level counts as enchanting.
 * <p>
 * Enchantments are plain names ("sharpness", "mending"), as stored in the database.
 * This class deliberately has no Bukkit dependency.
 */
public final class EnchantDiff {

    /** @param previousLevel level before the action, 0 when the enchantment is new */
    public record Change(String type, int level, int previousLevel) {}

    private EnchantDiff() {}

    /** True when {@code after} has an enchantment that {@code before} lacks, or at a higher level. */
    public static boolean addsEnchantment(Map<String, Integer> before, Map<String, Integer> after) {
        if (after == null) return false;

        for (Map.Entry<String, Integer> e : after.entrySet()) {
            int previous = before == null ? 0 : before.getOrDefault(e.getKey(), 0);
            if (e.getValue() > previous) return true;
        }
        return false;
    }

    /** Every enchantment of the result, sorted by name, with the level it had before. */
    public static List<Change> changes(Map<String, Integer> before, Map<String, Integer> after) {
        List<Change> result = new ArrayList<>();
        if (after == null) return result;

        for (Map.Entry<String, Integer> e : new TreeMap<>(after).entrySet()) {
            int previous = before == null ? 0 : before.getOrDefault(e.getKey(), 0);
            result.add(new Change(e.getKey(), e.getValue(), previous));
        }
        return result;
    }
}
