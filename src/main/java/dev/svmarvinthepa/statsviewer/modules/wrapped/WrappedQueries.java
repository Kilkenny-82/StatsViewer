package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.List;

import static dev.svmarvinthepa.statsviewer.modules.wrapped.WrappedMetrics.*;

/**
 * The questions a Wrapped asks the database: one aggregate query per metric, each returning
 * (player, key, value) for the year. Only standard SQL that SQLite and MariaDB share is used;
 * dates are compared as text, which is how the tables store them.
 * <p>
 * {@code :from} and {@code :to} are the start and end of the year, {@code :year} the year.
 * A query that fails (for example because a module was never enabled and has no table) is
 * skipped; that part of the Wrapped is then simply left out.
 */
public final class WrappedQueries {

    /** @param metric the metric it fills */
    public record Query(String metric, String sql) {}

    private WrappedQueries() {}

    private static final String RANGE_TS = " timestamp >= :from AND timestamp < :to ";

    private static Query q(String metric, String sql) {
        return new Query(metric, sql);
    }

    /** Who is who: a name for every UUID seen in the playtime table. */
    public static final String NAMES =
            "SELECT player_uuid, MAX(player_name), 0 FROM playtime GROUP BY player_uuid";

    public static final List<Query> ALL = List.of(

            // ---- playtime ----
            q(PLAY_SECONDS, "SELECT player_uuid, COALESCE(world, 'unknown'), SUM(duration) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid, world"),
            q(PLAY_SESSIONS, "SELECT player_uuid, 'sessions', COUNT(*) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid"),
            q(PLAY_GAMEMODE, "SELECT player_uuid, COALESCE(gamemode, 'unknown'), SUM(duration) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid, gamemode"),
            q(PLAY_MONTH, "SELECT player_uuid, SUBSTR(start_time, 6, 2), SUM(duration) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid, SUBSTR(start_time, 6, 2)"),
            q(PLAY_HOUR, "SELECT player_uuid, SUBSTR(start_time, 12, 2), SUM(duration) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid, SUBSTR(start_time, 12, 2)"),
            q(PLAY_LONGEST, "SELECT player_uuid, 'longest', MAX(duration) FROM playtime"
                    + " WHERE start_time >= :from AND start_time < :to GROUP BY player_uuid"),

            // ---- vanilla statistics (already stored per year) ----
            q(MC_CUSTOM, "SELECT player_uuid, stat_name, SUM(stat_count) FROM stats_custom"
                    + " WHERE year = :year GROUP BY player_uuid, stat_name"),
            q(MC_MINED, "SELECT player_uuid, stat_name, SUM(stat_count) FROM stats_mined"
                    + " WHERE year = :year GROUP BY player_uuid, stat_name"),

            // ---- combat ----
            q(MOB_TYPE, "SELECT player_uuid, COALESCE(mob_type, 'unknown'), COUNT(*) FROM mob_kills WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, mob_type"),
            q(MOB_WEAPON, "SELECT player_uuid, COALESCE(weapon, 'unknown'), COUNT(*) FROM mob_kills WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, weapon"),
            q(PVP_VICTIM, "SELECT killer_uuid, COALESCE(victim_name, 'unknown'), COUNT(*) FROM pvp_kills WHERE"
                    + RANGE_TS + "GROUP BY killer_uuid, victim_name"),
            q(PVP_KILLED_BY, "SELECT victim_uuid, COALESCE(killer_name, 'unknown'), COUNT(*) FROM pvp_kills WHERE"
                    + RANGE_TS + "GROUP BY victim_uuid, killer_name"),
            q(PVP_WEAPON, "SELECT killer_uuid, COALESCE(weapon, 'unknown'), COUNT(*) FROM pvp_kills WHERE"
                    + RANGE_TS + "GROUP BY killer_uuid, weapon"),
            q(DEATH_CAUSE, "SELECT player_uuid, COALESCE(cause, 'unknown'), COUNT(*) FROM player_deaths WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, cause"),
            q(DEATH_KILLER, "SELECT player_uuid, COALESCE(killer_name, killer_type), COUNT(*) FROM player_deaths WHERE"
                    + " COALESCE(killer_name, killer_type) IS NOT NULL AND" + RANGE_TS
                    + "GROUP BY player_uuid, COALESCE(killer_name, killer_type)"),
            q(DEATH_BIOME, "SELECT player_uuid, COALESCE(biome, 'unknown'), COUNT(*) FROM player_deaths WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, biome"),

            // ---- fishing ----
            q(FISH_RESULT, "SELECT player_uuid, COALESCE(result, 'unknown'), COUNT(*) FROM player_fishing WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, result"),
            q(FISH_ITEM, "SELECT player_uuid, COALESCE(item_type, 'unknown'), SUM(COALESCE(amount, 1)) FROM player_fishing"
                    + " WHERE result = 'CAUGHT' AND" + RANGE_TS + "GROUP BY player_uuid, item_type"),
            q(FISH_CATEGORY, "SELECT player_uuid, COALESCE(catch_category, 'unknown'), SUM(COALESCE(amount, 1)) FROM player_fishing"
                    + " WHERE result = 'CAUGHT' AND" + RANGE_TS + "GROUP BY player_uuid, catch_category"),

            // ---- mining ----
            q(MINE_MINERAL, "SELECT player_uuid, COALESCE(mineral_type, 'unknown'), COUNT(*) FROM player_mining WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, mineral_type"),
            q(MINE_LOWEST, "SELECT player_uuid, 'lowest', MIN(y) FROM player_mining WHERE"
                    + RANGE_TS + "GROUP BY player_uuid"),

            // ---- farming ----
            q(FARM_CROP, "SELECT player_uuid, COALESCE(crop_type, 'unknown'), SUM(COALESCE(harvested_amount, 1)) FROM player_farming"
                    + " WHERE action = 'HARVEST' AND" + RANGE_TS + "GROUP BY player_uuid, crop_type"),
            q(FARM_ACTION, "SELECT player_uuid, COALESCE(action, 'unknown'), COUNT(*) FROM player_farming WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, action"),

            // ---- woodcutting ----
            q(WOOD_TYPE, "SELECT player_uuid, COALESCE(wood_type, 'unknown'), COUNT(*) FROM player_woodcutting"
                    + " WHERE action = 'CUT' AND" + RANGE_TS + "GROUP BY player_uuid, wood_type"),
            q(WOOD_PLANTED, "SELECT player_uuid, COALESCE(wood_type, 'unknown'), COUNT(*) FROM player_woodcutting"
                    + " WHERE action = 'PLANT' AND" + RANGE_TS + "GROUP BY player_uuid, wood_type"),
            q(WOOD_TREES, "SELECT player_uuid, COALESCE(wood_type, 'unknown'), COUNT(*) FROM player_trees WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, wood_type"),
            q(TREE_BIGGEST, "SELECT player_uuid, 'biggest', MAX(tree_logs) FROM player_trees WHERE"
                    + RANGE_TS + "GROUP BY player_uuid"),

            // ---- enchanting ----
            q(ENCH_METHOD, "SELECT player_uuid, COALESCE(enchantment_method, 'unknown'), COUNT(*) FROM player_enchanting WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, enchantment_method"),
            q(ENCH_LEVELS, "SELECT player_uuid, COALESCE(enchantment_method, 'unknown'), SUM(COALESCE(xp_levels_spent, 0)) FROM player_enchanting"
                    + " WHERE" + RANGE_TS + "GROUP BY player_uuid, enchantment_method"),
            q(ENCH_ENCHANTMENT, "SELECT e.player_uuid, c.enchantment_type, COUNT(*) FROM player_enchanting_enchantments c"
                    + " JOIN player_enchanting e ON c.enchanted_item_id = e.id"
                    + " WHERE c.enchantment_level > c.previous_level AND e.timestamp >= :from AND e.timestamp < :to"
                    + " GROUP BY e.player_uuid, c.enchantment_type"),
            q(ENCH_MAX, "SELECT e.player_uuid, c.enchantment_type, MAX(c.enchantment_level) FROM player_enchanting_enchantments c"
                    + " JOIN player_enchanting e ON c.enchanted_item_id = e.id"
                    + " WHERE e.timestamp >= :from AND e.timestamp < :to"
                    + " GROUP BY e.player_uuid, c.enchantment_type"),

            // ---- brewing (only cycles with a player) ----
            q(BREW_TOTAL, "SELECT player_uuid, 'potions', SUM(COALESCE(potions_produced, 0)) FROM player_brewing"
                    + " WHERE player_uuid IS NOT NULL AND" + RANGE_TS + "GROUP BY player_uuid"),
            q(BREW_RESULT, "SELECT b.player_uuid, COALESCE(i.potion_type, i.item_type), SUM(i.amount) FROM player_brewing_items i"
                    + " JOIN player_brewing b ON i.brewing_event_id = b.id"
                    + " WHERE i.item_role = 'RESULT_POTION' AND b.player_uuid IS NOT NULL"
                    + " AND b.timestamp >= :from AND b.timestamp < :to"
                    + " GROUP BY b.player_uuid, COALESCE(i.potion_type, i.item_type)"),
            q(BREW_FORM, "SELECT b.player_uuid, i.item_type, SUM(i.amount) FROM player_brewing_items i"
                    + " JOIN player_brewing b ON i.brewing_event_id = b.id"
                    + " WHERE i.item_role = 'RESULT_POTION' AND b.player_uuid IS NOT NULL"
                    + " AND b.timestamp >= :from AND b.timestamp < :to"
                    + " GROUP BY b.player_uuid, i.item_type"),
            q(BREW_INGREDIENT, "SELECT b.player_uuid, i.item_type, SUM(i.amount) FROM player_brewing_items i"
                    + " JOIN player_brewing b ON i.brewing_event_id = b.id"
                    + " WHERE i.item_role = 'INGREDIENT' AND b.player_uuid IS NOT NULL"
                    + " AND b.timestamp >= :from AND b.timestamp < :to"
                    + " GROUP BY b.player_uuid, i.item_type"),

            // ---- cooking (only cooks with a player) ----
            q(COOK_OUTPUT, "SELECT player_uuid, COALESCE(output_item, 'unknown'), SUM(COALESCE(output_amount, 1)) FROM player_cooking"
                    + " WHERE player_uuid IS NOT NULL AND" + RANGE_TS + "GROUP BY player_uuid, output_item"),
            q(COOK_METHOD, "SELECT player_uuid, COALESCE(cooking_method, 'unknown'), COUNT(*) FROM player_cooking"
                    + " WHERE player_uuid IS NOT NULL AND" + RANGE_TS + "GROUP BY player_uuid, cooking_method"),
            q(COOK_KIND, "SELECT player_uuid, CASE WHEN output_is_food = 1 THEN 'food' ELSE 'other' END, COUNT(*) FROM player_cooking"
                    + " WHERE player_uuid IS NOT NULL AND" + RANGE_TS
                    + "GROUP BY player_uuid, CASE WHEN output_is_food = 1 THEN 'food' ELSE 'other' END"),

            // ---- trading ----
            q(TRADE_PROFESSION, "SELECT player_uuid, COALESCE(villager_profession, 'wandering_trader'), COUNT(*) FROM player_trading WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, villager_profession"),
            q(TRADE_ITEM, "SELECT player_uuid, COALESCE(item_received, 'unknown'), SUM(COALESCE(amount_received, 1)) FROM player_trading WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, item_received"),
            q(TRADE_SPENT, "SELECT player_uuid, 'spent', SUM(COALESCE(emeralds_spent, 0)) FROM player_trading WHERE"
                    + RANGE_TS + "GROUP BY player_uuid"),
            q(TRADE_RECEIVED, "SELECT player_uuid, 'received', SUM(COALESCE(emeralds_received, 0)) FROM player_trading WHERE"
                    + RANGE_TS + "GROUP BY player_uuid"),
            q(TRADE_PARTNERS, "SELECT player_uuid, 'partners', COUNT(DISTINCT villager_uuid) FROM player_trading WHERE"
                    + RANGE_TS + "GROUP BY player_uuid"),

            // ---- client ----
            q(CLIENT_BRAND, "SELECT player_uuid, COALESCE(client_brand, 'unknown'), COUNT(*) FROM player_client_sessions"
                    + " WHERE joined_at >= :from AND joined_at < :to GROUP BY player_uuid, client_brand"),
            q(CLIENT_PLATFORM, "SELECT player_uuid, COALESCE(platform, 'unknown'), COUNT(*) FROM player_client_sessions"
                    + " WHERE joined_at >= :from AND joined_at < :to GROUP BY player_uuid, platform"),
            q(CLIENT_VERSION, "SELECT player_uuid, COALESCE(client_version, 'unknown'), COUNT(*) FROM player_client_sessions"
                    + " WHERE joined_at >= :from AND joined_at < :to GROUP BY player_uuid, client_version"),
            q(CLIENT_MODS, "SELECT player_uuid, COALESCE(mod_id, 'unknown'), SUM(COALESCE(active_seconds, 0)) FROM player_client_components"
                    + " WHERE started_at >= :from AND started_at < :to GROUP BY player_uuid, mod_id")
    );

    /** Queries with several key columns (plugin, gametype, ...): see PluginStatsAPI. */
    public static final List<Query> PLUGIN = List.of(
            q(PS_RACE_RUNS, "SELECT player_uuid, plugin, gametype, track, COUNT(*) FROM plugin_races WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype, track"),
            q(PS_RACE_FINISHED, "SELECT player_uuid, plugin, gametype, track, COUNT(*) FROM plugin_races WHERE finished = 1 AND"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype, track"),
            q(PS_RACE_BEST, "SELECT player_uuid, plugin, gametype, track, MIN(time_ms) FROM plugin_races WHERE finished = 1 AND time_ms > 0 AND"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype, track"),
            q(PS_MATCHES, "SELECT player_uuid, plugin, gametype, COUNT(*) FROM plugin_matches WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype"),
            q(PS_WINS, "SELECT player_uuid, plugin, gametype, COUNT(*) FROM plugin_matches WHERE result = 'WIN' AND"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype"),
            q(PS_LOSSES, "SELECT player_uuid, plugin, gametype, COUNT(*) FROM plugin_matches WHERE result = 'LOSS' AND"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype"),
            q(PS_ARENA, "SELECT player_uuid, plugin, gametype, COALESCE(arena, 'unknown'), COUNT(*) FROM plugin_matches WHERE"
                    + RANGE_TS + "GROUP BY player_uuid, plugin, gametype, arena"),
            q(PS_VALUE_SUM, valueSql("SUM", "(m.aggregate IS NULL OR m.aggregate = 'SUM')")),
            q(PS_VALUE_MAX, valueSql("MAX", "m.aggregate = 'MAX'")),
            q(PS_VALUE_MIN, valueSql("MIN", "m.aggregate = 'MIN'"))
    );

    private static String valueSql(String function, String aggregateCondition) {
        return "SELECT v.player_uuid, v.plugin, v.gametype, v.stat_key, " + function + "(v.value)"
                + " FROM plugin_values v LEFT JOIN plugin_stat_meta m ON m.plugin = v.plugin AND m.stat_key = v.stat_key"
                + " WHERE v.kind = 'EVENT' AND v.timestamp >= :from AND v.timestamp < :to AND " + aggregateCondition
                + " GROUP BY v.player_uuid, v.plugin, v.gametype, v.stat_key";
    }
}
