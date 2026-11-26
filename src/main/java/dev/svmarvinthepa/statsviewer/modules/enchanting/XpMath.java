package dev.svmarvinthepa.statsviewer.modules.enchanting;

/**
 * Experience arithmetic with Minecraft's level formulas.
 * <p>
 * A player's experience is a level plus a progress fraction towards the next level.
 * Bukkit's "total experience" is not reliable for this, so XP points are derived from
 * level and progress, which are exact.
 * <p>
 * This class deliberately has no Bukkit dependency.
 */
public final class XpMath {

    /**
     * @param levelBefore level before the action
     * @param levelAfter  level after the action
     * @param levels      levels spent (never negative)
     * @param points      XP points spent (never negative)
     */
    public record Spent(int levelBefore, int levelAfter, int levels, int points) {}

    private XpMath() {}

    /** XP points needed to reach the start of this level from level 0. */
    public static int pointsForLevel(int level) {
        if (level <= 16) return level * level + 6 * level;
        if (level <= 31) return (int) Math.round(2.5 * level * level - 40.5 * level + 360);
        return (int) Math.round(4.5 * level * level - 162.5 * level + 2220);
    }

    /** XP points between this level and the next. */
    public static int pointsToNextLevel(int level) {
        if (level <= 15) return 2 * level + 7;
        if (level <= 30) return 5 * level - 38;
        return 9 * level - 158;
    }

    /** All XP points of a player at this level and progress (0.0 to 1.0). */
    public static int totalPoints(int level, float progress) {
        return pointsForLevel(level) + Math.round(progress * pointsToNextLevel(level));
    }

    /**
     * What an action cost, measured from the player's state before and after it.
     * <p>
     * When nothing could be measured but the action is known to cost {@code fallbackLevels}
     * (an enchanting table in survival), the levels are assumed to have been taken already
     * when "before" was read, and "before" is rebuilt from "after". Pass 0 when nothing is
     * known (creative mode, anvil): a cost of 0 is then reported as it is.
     */
    public static Spent measure(
            int levelBefore, float progressBefore,
            int levelAfter, float progressAfter,
            int fallbackLevels
    ) {
        int pointsBefore = totalPoints(levelBefore, progressBefore);
        int pointsAfter = totalPoints(levelAfter, progressAfter);

        int levels = levelBefore - levelAfter;
        int points = pointsBefore - pointsAfter;

        if (levels <= 0 && points <= 0 && fallbackLevels > 0) {
            int rebuilt = levelAfter + fallbackLevels;
            return new Spent(rebuilt, levelAfter, fallbackLevels,
                    Math.max(0, totalPoints(rebuilt, progressAfter) - pointsAfter));
        }
        return new Spent(levelBefore, levelAfter, Math.max(0, levels), Math.max(0, points));
    }
}
