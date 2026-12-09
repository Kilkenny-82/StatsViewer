package dev.svmarvinthepa.statsviewer.modules.wrapped;

/** Names of the metrics in {@link YearData}. Each is filled by one query in the repository. */
public final class WrappedMetrics {

    private WrappedMetrics() {}

    // playtime (key: world / gamemode / month / hour)
    public static final String PLAY_SECONDS = "play_seconds";
    public static final String PLAY_SESSIONS = "play_sessions";
    public static final String PLAY_GAMEMODE = "play_gamemode";
    public static final String PLAY_MONTH = "play_month";
    public static final String PLAY_HOUR = "play_hour";
    public static final String PLAY_LONGEST = "play_longest";   // key "longest"

    // vanilla statistics (key: statistic name)
    public static final String MC_CUSTOM = "mc_custom";
    public static final String MC_MINED = "mc_mined";
    public static final String TRAVEL = "travel";               // derived from MC_CUSTOM, centimetres

    // combat
    public static final String MOB_TYPE = "mob_type";
    public static final String MOB_WEAPON = "mob_weapon";
    public static final String PVP_VICTIM = "pvp_victim";
    public static final String PVP_KILLED_BY = "pvp_killed_by";
    public static final String PVP_WEAPON = "pvp_weapon";
    public static final String DEATH_CAUSE = "death_cause";
    public static final String DEATH_KILLER = "death_killer";
    public static final String DEATH_BIOME = "death_biome";

    // new modules
    public static final String FISH_RESULT = "fish_result";
    public static final String FISH_ITEM = "fish_item";
    public static final String FISH_CATEGORY = "fish_category";
    public static final String MINE_MINERAL = "mine_mineral";
    public static final String MINE_LOWEST = "mine_lowest";     // key "lowest"
    public static final String FARM_CROP = "farm_crop";
    public static final String FARM_ACTION = "farm_action";
    public static final String WOOD_TYPE = "wood_type";
    public static final String WOOD_PLANTED = "wood_planted";
    public static final String WOOD_TREES = "wood_trees";
    public static final String TREE_BIGGEST = "tree_biggest";   // key "biggest"
    public static final String ENCH_METHOD = "ench_method";
    public static final String ENCH_ENCHANTMENT = "ench_enchantment";
    public static final String ENCH_MAX = "ench_max";
    public static final String ENCH_LEVELS = "ench_levels";
    public static final String BREW_TOTAL = "brew_total";       // key "potions"
    public static final String BREW_RESULT = "brew_result";
    public static final String BREW_FORM = "brew_form";
    public static final String BREW_INGREDIENT = "brew_ingredient";
    public static final String COOK_OUTPUT = "cook_output";
    public static final String COOK_METHOD = "cook_method";
    public static final String COOK_KIND = "cook_kind";         // food / other
    public static final String TRADE_PROFESSION = "trade_profession";
    public static final String TRADE_ITEM = "trade_item";
    public static final String TRADE_SPENT = "trade_spent";     // key "spent"
    public static final String TRADE_RECEIVED = "trade_received"; // key "received"
    public static final String TRADE_PARTNERS = "trade_partners"; // key "partners"
    public static final String CLIENT_BRAND = "client_brand";
    public static final String CLIENT_PLATFORM = "client_platform";
    public static final String CLIENT_VERSION = "client_version";
    public static final String CLIENT_MODS = "client_mods";
}
