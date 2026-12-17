package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.modules.wrapped.Slide.Row;
import dev.svmarvinthepa.statsviewer.modules.wrapped.YearData.Ranked;
import dev.svmarvinthepa.statsviewer.modules.wrapped.YearData.Top;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static dev.svmarvinthepa.statsviewer.modules.wrapped.WrappedMetrics.*;

/**
 * Turns the numbers of a year into slides: one list for a player, one for the whole server.
 * A slide is only made when there is something to show, so a player who never fished gets
 * no fishing slide. Texts come from a {@link Lang}. No Bukkit dependency.
 */
public final class SlideBuilder {

    private final YearData d;
    private final Fmt f;

    private SlideBuilder(YearData d, Lang lang) {
        this.d = d;
        this.f = new Fmt(lang);
    }

    /** A text in the language of this Wrapped. */
    private String t(String key, Object... args) {
        return f.lang().get(key, args);
    }

    public static List<Slide> forPlayer(YearData data, String uuid, Lang lang) {
        SlideBuilder b = new SlideBuilder(data, lang);
        List<Slide> slides = new ArrayList<>();

        add(slides, b.intro(uuid));
        add(slides, b.playtime(uuid));
        add(slides, b.gametypes(uuid));
        add(slides, b.travel(uuid));
        add(slides, b.mobs(uuid));
        add(slides, b.pvp(uuid));
        add(slides, b.deaths(uuid));
        add(slides, b.mining(uuid));
        add(slides, b.farming(uuid));
        add(slides, b.woodcutting(uuid));
        add(slides, b.fishing(uuid));
        add(slides, b.enchanting(uuid));
        add(slides, b.brewing(uuid));
        add(slides, b.cooking(uuid));
        add(slides, b.trading(uuid));
        for (Slide plugin : b.pluginSlides(uuid)) add(slides, plugin);
        add(slides, b.client(uuid));
        add(slides, b.persona(uuid));
        add(slides, b.outro());
        return slides;
    }

    public static List<Slide> forServer(YearData data, Lang lang) {
        return new SlideBuilder(data, lang).server();
    }

    /** A slide whose big number counts up on the web page. */
    private Slide num(String theme, String icon, String kicker, long value, String suffix,
                      String caption, List<Row> rows) {
        return new Slide(theme, icon, kicker, f.number(value) + suffix, value, suffix, caption, rows);
    }

    private static void add(List<Slide> slides, Slide slide) {
        if (slide != null) slides.add(slide);
    }

    // ----------------------------------------------------------------------------------
    // Player
    // ----------------------------------------------------------------------------------

    private Slide intro(String u) {
        return Slide.text("intro", "★", "StatsViewer Wrapped", String.valueOf(d.year()),
                t("intro.player", d.name(u)), List.of());
    }

    private Slide playtime(String u) {
        long total = d.total(PLAY_SECONDS, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        rows.add(new Row(t("s.sessions"), f.number(d.total(PLAY_SESSIONS, u))));

        long longest = d.get(PLAY_LONGEST, u, "longest");
        if (longest > 0) rows.add(new Row(t("s.longest_session"), f.duration(longest)));

        Top month = d.top1(PLAY_MONTH, u);
        if (month != null) rows.add(new Row(t("s.busiest_month"), f.month(month.key())));

        Top hour = d.top1(PLAY_HOUR, u);
        if (hour != null) rows.add(new Row(t("s.most_active_around"), f.hourOfDay(hour.key())));

        Top world = d.top1(PLAY_SECONDS, u);
        if (world != null) rows.add(new Row(t("s.favourite_world"), f.pretty(world.key())));

        Top mode = d.top1(PLAY_GAMEMODE, u);
        if (mode != null) rows.add(new Row(t("s.favourite_gamemode"), f.pretty(mode.key())));

        addRank(rows, PLAY_SECONDS, u, t("s.playtime_rank"));

        long hours = Math.round(total / 3600.0);
        if (hours >= 10) {
            return num("time", "⏱", t("s.playtime"), hours, t("unit.hours"), t("time.caption", d.year()), rows);
        }
        return Slide.text("time", "⏱", t("s.playtime"), f.hours(total), t("time.caption", d.year()), rows);
    }

    private Slide travel(String u) {
        long total = d.total(TRAVEL, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        List<Top> ways = d.top(TRAVEL, u, 3);
        for (Top way : ways) {
            rows.add(new Row(f.movement(way.key()), f.distance(way.value()),
                    (double) way.value() / ways.get(0).value()));
        }
        long jumps = d.get(MC_CUSTOM, u, "jump");
        if (jumps > 0) rows.add(new Row(t("s.times_jumped"), f.number(jumps)));
        addRank(rows, TRAVEL, u, t("s.distance_rank"));

        return Slide.text("travel", "🧭", t("s.distance_travelled"), f.distance(total),
                t("s.on_foot_by_boat_horse_and_more"), rows);
    }

    private Slide mobs(String u) {
        long total = d.total(MOB_TYPE, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, MOB_TYPE, u, 3);
        Top weapon = firstKnown(MOB_WEAPON, u);
        if (weapon != null) rows.add(new Row(t("s.favourite_weapon"), f.pretty(weapon.key())));
        addRank(rows, MOB_TYPE, u, t("s.mob_hunter_rank"));

        return num("combat", "⚔", t("s.mobs_defeated"), total, "", t("s.monsters_and_animals"), rows);
    }

    private Slide pvp(String u) {
        long kills = d.total(PVP_VICTIM, u);
        long lost = d.total(PVP_KILLED_BY, u);
        if (kills <= 0 && lost <= 0) return null;

        List<Row> rows = new ArrayList<>();
        rows.add(new Row(t("s.defeated_by_players"), f.number(lost)));

        Top victim = d.top1(PVP_VICTIM, u);
        if (victim != null) rows.add(new Row(t("s.favourite_victim"), victim.key() + " (" + victim.value() + "x)"));

        Top nemesis = d.top1(PVP_KILLED_BY, u);
        if (nemesis != null) rows.add(new Row(t("s.nemesis"), nemesis.key() + " (" + nemesis.value() + "x)"));

        Top weapon = firstKnown(PVP_WEAPON, u);
        if (weapon != null) rows.add(new Row(t("s.favourite_weapon"), f.pretty(weapon.key())));
        addRank(rows, PVP_VICTIM, u, t("s.pvp_rank"));

        return num("pvp", "🗡", t("s.pvp"), kills, "", t("s.players_defeated"), rows);
    }

    private Slide deaths(String u) {
        long total = d.total(DEATH_CAUSE, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        Top cause = d.top1(DEATH_CAUSE, u);
        if (cause != null) rows.add(new Row(t("s.most_common_cause"), f.pretty(cause.key())));

        Top killer = d.top1(DEATH_KILLER, u);
        if (killer != null) rows.add(new Row(t("s.most_dangerous_opponent"), f.pretty(killer.key())));

        Top biome = d.top1(DEATH_BIOME, u);
        if (biome != null) rows.add(new Row(t("s.most_dangerous_biome"), f.pretty(biome.key())));
        addRank(rows, DEATH_CAUSE, u, t("s.deaths_rank"));

        return num("death", "💀", t("s.deaths"), total, "", t("deaths.caption"), rows);
    }

    private Slide mining(String u) {
        long blocks = d.total(MINE_MINERAL, u);
        if (blocks <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, MINE_MINERAL, u, 3);

        long lowest = d.get(MINE_LOWEST, u, "lowest");
        if (d.of(MINE_LOWEST, u).containsKey("lowest")) rows.add(new Row(t("s.deepest_point"), "Y " + lowest));

        long allBlocks = d.total(MC_MINED, u);
        if (allBlocks > 0) rows.add(new Row(t("s.blocks_broken_total"), f.number(allBlocks)));
        addRank(rows, MINE_MINERAL, u, t("s.miner_rank"));

        return num("mining", "⛏", t("s.mining"), blocks, "", t("s.minerals_mined_caption"), rows);
    }

    private Slide farming(String u) {
        long harvest = d.total(FARM_CROP, u);
        long bred = d.get(FARM_ACTION, u, "BREED");
        long sheared = d.get(FARM_ACTION, u, "SHEAR");
        long milked = d.get(FARM_ACTION, u, "MILK");
        if (harvest <= 0 && bred + sheared + milked <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, FARM_CROP, u, 3);
        if (bred > 0) rows.add(new Row(t("s.animals_bred"), f.number(bred)));
        if (sheared > 0) rows.add(new Row(t("s.sheep_sheared"), f.number(sheared)));
        if (milked > 0) rows.add(new Row(t("s.times_milked"), f.number(milked)));
        addRank(rows, FARM_CROP, u, t("s.farmer_rank"));

        return num("farming", "🌾", t("s.farming"), harvest, "", t("s.crops_harvested"), rows);
    }

    private Slide woodcutting(String u) {
        long logs = d.total(WOOD_TYPE, u);
        long trees = d.total(WOOD_TREES, u);
        if (logs <= 0 && trees <= 0) return null;

        List<Row> rows = new ArrayList<>();
        Top wood = d.top1(WOOD_TYPE, u);
        if (wood != null) rows.add(new Row(t("s.favourite_wood"), f.pretty(wood.key())));
        if (trees > 0) rows.add(new Row(t("s.trees_felled"), f.number(trees)));

        long biggest = d.get(TREE_BIGGEST, u, "biggest");
        if (biggest > 0) rows.add(new Row(t("s.biggest_tree"), t("wood.trunks", biggest)));

        long planted = d.total(WOOD_PLANTED, u);
        if (planted > 0) rows.add(new Row(t("s.saplings_planted"), f.number(planted)));
        addRank(rows, WOOD_TYPE, u, t("s.lumberjack_rank"));

        return num("wood", "🪓", t("s.woodcutting"), logs, "", t("s.logs_chopped"), rows);
    }

    private Slide fishing(String u) {
        long casts = d.get(FISH_RESULT, u, "CAST");
        long caught = d.total(FISH_ITEM, u);
        if (casts <= 0 && caught <= 0) return null;

        List<Row> rows = new ArrayList<>();
        if (casts > 0) rows.add(new Row(t("s.casts"), f.number(casts)));

        Top favourite = d.top1(FISH_ITEM, u);
        if (favourite != null) rows.add(new Row(t("s.favourite_catch"), f.pretty(favourite.key())));

        long treasure = d.get(FISH_CATEGORY, u, "TREASURE");
        if (treasure > 0) rows.add(new Row(t("s.treasures_caught"), f.number(treasure)));

        long junk = d.get(FISH_CATEGORY, u, "JUNK");
        if (junk > 0) rows.add(new Row(t("s.junk_fished_up"), f.number(junk)));
        addRank(rows, FISH_ITEM, u, t("s.angler_rank"));

        return num("fishing", "🎣", t("s.fishing"), caught, "", t("s.catches_caption"), rows);
    }

    private Slide enchanting(String u) {
        long items = d.total(ENCH_METHOD, u);
        if (items <= 0) return null;

        List<Row> rows = new ArrayList<>();
        long table = d.get(ENCH_METHOD, u, "TABLE");
        long anvil = d.get(ENCH_METHOD, u, "ANVIL");
        rows.add(new Row(t("s.via_enchanting_table"), f.number(table)));
        rows.add(new Row(t("s.via_anvil"), f.number(anvil)));

        Top favourite = d.top1(ENCH_ENCHANTMENT, u);
        if (favourite != null) rows.add(new Row(t("s.favourite_enchantment"), f.pretty(favourite.key())));

        Top highest = d.top1(ENCH_MAX, u);
        if (highest != null) rows.add(new Row(t("s.highest_level"), f.pretty(highest.key()) + " " + highest.value()));

        long levels = d.total(ENCH_LEVELS, u);
        if (levels > 0) rows.add(new Row(t("s.xp_levels_spent"), f.number(levels)));
        addRank(rows, ENCH_METHOD, u, t("s.wizard_rank"));

        return num("enchant", "✨", t("s.enchanting"), items, "", t("s.items_enchanted"), rows);
    }

    private Slide brewing(String u) {
        long potions = d.get(BREW_TOTAL, u, "potions");
        if (potions <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, BREW_RESULT, u, 3);

        long splash = d.get(BREW_FORM, u, "SPLASH_POTION");
        long lingering = d.get(BREW_FORM, u, "LINGERING_POTION");
        if (splash > 0) rows.add(new Row(t("s.splash_potions"), f.number(splash)));
        if (lingering > 0) rows.add(new Row(t("s.lingering_potions"), f.number(lingering)));

        Top ingredient = d.top1(BREW_INGREDIENT, u);
        if (ingredient != null) rows.add(new Row(t("s.most_used_ingredient"), f.pretty(ingredient.key())));
        addRank(rows, BREW_TOTAL, u, t("s.alchemist_rank"));

        return num("brew", "⚗", t("s.brewing"), potions, "", t("s.potions_brewed"), rows);
    }

    private Slide cooking(String u) {
        long items = d.total(COOK_OUTPUT, u);
        if (items <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, COOK_OUTPUT, u, 3);

        long food = d.get(COOK_KIND, u, "food");
        long other = d.get(COOK_KIND, u, "other");
        if (food > 0) rows.add(new Row(t("s.food"), f.number(food)));
        if (other > 0) rows.add(new Row(t("s.other_ore_glass"), f.number(other)));

        Top method = d.top1(COOK_METHOD, u);
        if (method != null) rows.add(new Row(t("s.favourite_furnace"), f.pretty(method.key())));
        addRank(rows, COOK_OUTPUT, u, t("s.chef_rank"));

        return num("cook", "🍳", t("s.cooking"), items, "", t("s.items_prepared"), rows);
    }

    private Slide trading(String u) {
        long trades = d.total(TRADE_PROFESSION, u);
        if (trades <= 0) return null;

        List<Row> rows = new ArrayList<>();
        long spent = d.get(TRADE_SPENT, u, "spent");
        long received = d.get(TRADE_RECEIVED, u, "received");
        if (spent > 0) rows.add(new Row(t("s.emeralds_spent"), f.number(spent)));
        if (received > 0) rows.add(new Row(t("s.emeralds_received"), f.number(received)));

        Top profession = d.top1(TRADE_PROFESSION, u);
        if (profession != null) rows.add(new Row(t("s.favourite_profession"), f.pretty(profession.key())));

        Top item = d.top1(TRADE_ITEM, u);
        if (item != null) rows.add(new Row(t("s.most_bought"), f.pretty(item.key())));

        long partners = d.get(TRADE_PARTNERS, u, "partners");
        if (partners > 0) rows.add(new Row(t("s.different_traders"), f.number(partners)));
        addRank(rows, TRADE_PROFESSION, u, t("s.merchant_rank"));

        return num("trade", "💎", t("s.trading"), trades, "", t("s.trades_with_villagers"), rows);
    }

    private Slide client(String u) {
        Top brand = d.top1(CLIENT_BRAND, u);
        if (brand == null) return null;

        List<Row> rows = new ArrayList<>();
        Top platform = d.top1(CLIENT_PLATFORM, u);
        if (platform != null) rows.add(new Row(t("s.platform"), f.pretty(platform.key())));

        Top version = d.top1(CLIENT_VERSION, u);
        if (version != null) rows.add(new Row(t("s.version"), version.key()));

        List<Top> mods = d.top(CLIENT_MODS, u, 3);
        for (Top mod : mods) {
            rows.add(new Row(t("client.mod", f.pretty(mod.key())), f.duration(mod.value()),
                    (double) mod.value() / mods.get(0).value()));
        }

        return Slide.text("client", "💻", t("s.you_play_with"), f.pretty(brand.key()),
                t("client.logins", d.total(CLIENT_BRAND, u)), rows);
    }

    // ---- title ----

    private record Category(String metric, String id) {
        String labelKey() {
            return "cat." + id + ".label";
        }

        String titleKey() {
            return "cat." + id + ".title";
        }
    }

    private static final List<Category> CATEGORIES = List.of(
            new Category(PLAY_SECONDS, "playtime"),
            new Category(TRAVEL, "travel"),
            new Category(MOB_TYPE, "mobs"),
            new Category(PVP_VICTIM, "pvp"),
            new Category(DEATH_CAUSE, "deaths"),
            new Category(MINE_MINERAL, "mining"),
            new Category(FARM_CROP, "farming"),
            new Category(WOOD_TYPE, "woodcutting"),
            new Category(FISH_ITEM, "fishing"),
            new Category(ENCH_METHOD, "enchanting"),
            new Category(BREW_TOTAL, "brewing"),
            new Category(COOK_OUTPUT, "cooking"),
            new Category(TRADE_PROFESSION, "trading")
    );

    private record Standing(Category category, int rank, int of) {
        double score() {
            return (double) rank / of;
        }
    }

    private Slide persona(String u) {
        List<Standing> standings = new ArrayList<>();
        for (Category c : CATEGORIES) {
            int of = d.playerCount(c.metric());
            int rank = d.rank(c.metric(), u);
            if (rank > 0 && of >= 2) standings.add(new Standing(c, rank, of));
        }
        if (standings.isEmpty()) return null;

        // Best relative place first; on a tie the bigger field counts more.
        standings.sort(Comparator.comparingDouble(Standing::score)
                .thenComparing(Comparator.comparingInt(Standing::of).reversed()));

        Standing best = standings.get(0);
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < Math.min(4, standings.size()); i++) {
            Standing s = standings.get(i);
            rows.add(new Row(t(s.category().labelKey()), f.rank(s.rank(), s.of())));
        }

        String caption = best.rank() == 1
                ? t("persona.first", t(best.category().labelKey()).toLowerCase())
                : t("persona.best", t(best.category().labelKey()).toLowerCase());
        return Slide.text("persona", "🏆", t("s.your_title_this_year"), t(best.category().titleKey()), caption, rows);
    }

    private Slide outro() {
        return Slide.text("outro", "🎉", t("s.see_you_next_year"), t("outro.big", d.year()),
                t("s.see_you_on_the_server"), List.of());
    }

    // ----------------------------------------------------------------------------------
    // Server
    // ----------------------------------------------------------------------------------

    private List<Slide> server() {
        List<Slide> slides = new ArrayList<>();
        slides.add(Slide.text("intro", "★", "StatsViewer Wrapped", String.valueOf(d.year()),
                t("intro.server"), List.of()));

        int players = d.playerCount(PLAY_SECONDS);
        if (players > 0) {
            List<Row> rows = new ArrayList<>();
            sumRow(rows, t("s.playtime_together"), d.serverTotal(PLAY_SECONDS), true);
            long travel = d.serverTotal(TRAVEL);
            if (travel > 0) rows.add(new Row(t("s.travelled_together"), f.distance(travel)));
            countRow(rows, t("s.minerals_mined"), d.serverTotal(MINE_MINERAL));
            countRow(rows, t("s.mobs_defeated"), d.serverTotal(MOB_TYPE));
            countRow(rows, t("s.times_died"), d.serverTotal(DEATH_CAUSE));
            countRow(rows, t("s.catches"), d.serverTotal(FISH_ITEM));
            countRow(rows, t("s.trades"), d.serverTotal(TRADE_PROFESSION));
            slides.add(num("time", "👥", t("s.players_this_year"), players, "",
                    t("s.players_showed_up"), rows));
        }

        board(slides, PLAY_SECONDS, "time", "⏱", t("s.most_playtime"), true);
        board(slides, TRAVEL, "travel", "🧭", t("s.longest_distance"), false);
        board(slides, MOB_TYPE, "combat", "⚔", t("s.most_mobs_defeated"), false);
        board(slides, PVP_VICTIM, "pvp", "🗡", t("s.most_pvp_kills"), false);
        board(slides, DEATH_CAUSE, "death", "💀", t("s.most_deaths"), false);
        board(slides, MINE_MINERAL, "mining", "⛏", t("s.biggest_miner"), false);
        board(slides, FARM_CROP, "farming", "🌾", t("s.best_farmer"), false);
        board(slides, WOOD_TYPE, "wood", "🪓", t("s.biggest_lumberjack"), false);
        board(slides, FISH_ITEM, "fishing", "🎣", t("s.best_angler"), false);
        board(slides, ENCH_METHOD, "enchant", "✨", t("s.most_items_enchanted"), false);
        board(slides, BREW_TOTAL, "brew", "⚗", t("s.most_potions_brewed"), false);
        board(slides, COOK_OUTPUT, "cook", "🍳", t("s.best_cook"), false);
        board(slides, TRADE_PROFESSION, "trade", "💎", t("s.most_trades"), false);

        pluginServer(slides);
        records(slides);
        favourites(slides);

        slides.add(Slide.text("outro", "🎉", t("s.see_you_next_year"), t("outro.big", d.year()),
                t("s.see_you_on_the_server"), List.of()));
        return slides;
    }

    private void records(List<Slide> slides) {
        List<Row> rows = new ArrayList<>();

        Ranked session = d.recordHolder(PLAY_LONGEST, "longest");
        if (session != null) rows.add(new Row(t("s.longest_session"), session.name() + " (" + f.duration(session.value()) + ")"));

        Ranked tree = d.recordHolder(TREE_BIGGEST, "biggest");
        if (tree != null) rows.add(new Row(t("s.biggest_tree"), tree.name() + " (" + t("wood.trunks", tree.value()) + ")"));

        Ranked spender = d.recordHolder(TRADE_SPENT, "spent");
        if (spender != null) rows.add(new Row(t("s.most_emeralds_spent"), spender.name() + " (" + f.number(spender.value()) + ")"));

        if (!rows.isEmpty()) {
            slides.add(Slide.text("persona", "🏅", t("s.records"), rows.get(0).value().split(" \\(")[0],
                    rows.get(0).label(), rows));
        }
    }

    private void favourites(List<Slide> slides) {
        List<Row> rows = new ArrayList<>();
        serverTopRow(rows, DEATH_CAUSE, t("s.most_common_cause_of_death"));
        serverTopRow(rows, MINE_MINERAL, t("s.most_mined"));
        serverTopRow(rows, FISH_ITEM, t("s.most_caught"));
        serverTopRow(rows, ENCH_ENCHANTMENT, t("s.most_popular_enchantment"));
        serverTopRow(rows, COOK_OUTPUT, t("s.most_cooked"));
        serverTopRow(rows, TRADE_PROFESSION, t("s.most_popular_trader"));
        if (!rows.isEmpty()) {
            slides.add(Slide.text("farming", "❤", t("s.server_favourites"),
                    rows.get(0).value(), rows.get(0).label(), rows));
        }

        List<Top> brands = d.serverTop(CLIENT_BRAND, 4);
        if (!brands.isEmpty()) {
            long total = brands.stream().mapToLong(Top::value).sum();
            List<Row> clients = new ArrayList<>();
            for (Top b : brands) {
                clients.add(new Row(f.pretty(b.key()), f.number(b.value()) + "x", (double) b.value() / brands.get(0).value()));
            }
            List<Top> platforms = d.serverTop(CLIENT_PLATFORM, 3);
            for (Top p : platforms) {
                clients.add(new Row(t("client.platformN", f.pretty(p.key())), f.number(p.value()) + "x"));
            }
            slides.add(Slide.text("client", "💻", t("s.most_popular_client"),
                    f.pretty(brands.get(0).key()), t("client.share", Math.round(100.0 * brands.get(0).value() / total)),
                    clients));
        }

        List<Top> mods = d.serverTop(CLIENT_MODS, 5);
        if (!mods.isEmpty()) {
            List<Row> rows2 = new ArrayList<>();
            for (Top m : mods) {
                rows2.add(new Row(f.pretty(m.key()), f.duration(m.value()), (double) m.value() / mods.get(0).value()));
            }
            slides.add(Slide.text("client", "🧩", t("s.most_popular_mod"),
                    f.pretty(mods.get(0).key()), t("s.most_active_on_the_server"), rows2));
        }
    }

    private void board(List<Slide> slides, String metric, String theme, String icon, String title, boolean seconds) {
        List<Ranked> top = d.leaderboard(metric, 5);
        if (top.isEmpty()) return;

        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < top.size(); i++) {
            Ranked r = top.get(i);
            rows.add(new Row((i + 1) + ". " + r.name(), value(metric, r.value(), seconds),
                    (double) r.value() / top.get(0).value()));
        }
        slides.add(Slide.text(theme, icon, title, top.get(0).name(),
                value(metric, top.get(0).value(), seconds), rows));
    }

    private String value(String metric, long value, boolean seconds) {
        if (seconds) return f.hours(value);
        if (TRAVEL.equals(metric)) return f.distance(value);
        return f.number(value);
    }

    private void sumRow(List<Row> rows, String label, long value, boolean seconds) {
        if (value > 0) rows.add(new Row(label, seconds ? f.hours(value) : f.number(value)));
    }

    private void countRow(List<Row> rows, String label, long value) {
        if (value > 0) rows.add(new Row(label, f.number(value)));
    }

    private void serverTopRow(List<Row> rows, String metric, String label) {
        List<Top> top = d.serverTop(metric, 1);
        if (!top.isEmpty()) rows.add(new Row(label, f.pretty(top.get(0).key())));
    }

    // ----------------------------------------------------------------------------------
    // Game types and statistics of other plugins (PluginStatsAPI)
    // ----------------------------------------------------------------------------------

    private static final int MAX_PLUGIN_SLIDES = 5;

    private static String[] parts(String key) {
        return key.split("\\|", -1);
    }

    private static String part(String key, int index) {
        String[] p = parts(key);
        return index < p.length ? p[index] : "unknown";
    }

    /** Time per game mode, when a player used more than one. */
    private Slide gametypes(String u) {
        List<Top> modes = d.top(PLAY_GAMEMODE, u, 5);
        if (modes.size() < 2) return null;

        List<Row> rows = new ArrayList<>();
        for (Top m : modes) {
            rows.add(new Row(f.pretty(m.key()), f.duration(m.value()), (double) m.value() / modes.get(0).value()));
        }
        return Slide.text("plugin", "🎮", t("gametypes.kicker"), f.pretty(modes.get(0).key()),
                t("gametypes.caption"), rows);
    }

    /** The plugins a player has statistics for, the most active first. */
    private List<String> pluginsOf(String u) {
        Map<String, Long> activity = new HashMap<>();
        for (String metric : List.of(PS_MATCHES, PS_RACE_RUNS)) {
            d.of(metric, u).forEach((key, value) -> activity.merge(part(key, 0), value, Long::sum));
        }
        for (String metric : List.of(PS_VALUE_SUM, PS_VALUE_MAX, PS_VALUE_MIN)) {
            d.of(metric, u).forEach((key, value) -> activity.merge(part(key, 0), 1L, Long::sum));
        }
        return activity.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_PLUGIN_SLIDES)
                .map(Map.Entry::getKey)
                .toList();
    }

    private List<Slide> pluginSlides(String u) {
        List<Slide> slides = new ArrayList<>();
        for (String plugin : pluginsOf(u)) add(slides, pluginSlide(u, plugin));
        return slides;
    }

    /** Sum of a metric over all keys that belong to one plugin. */
    private long sumPlugin(String metric, String u, String plugin) {
        long sum = 0;
        for (Map.Entry<String, Long> e : d.of(metric, u).entrySet()) {
            if (part(e.getKey(), 0).equals(plugin)) sum += e.getValue();
        }
        return sum;
    }

    /** Values of a metric of one plugin, combined per part {@code index} of the key. */
    private Map<String, Long> groupPlugin(String metric, String u, String plugin, int index) {
        Map<String, Long> grouped = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : d.of(metric, u).entrySet()) {
            if (part(e.getKey(), 0).equals(plugin)) grouped.merge(part(e.getKey(), index), e.getValue(), Long::sum);
        }
        return grouped;
    }

    private static String plainName(String plugin) {
        return plugin.replace('_', ' ');
    }

    private Slide pluginSlide(String u, String plugin) {
        long games = sumPlugin(PS_MATCHES, u, plugin);
        long wins = sumPlugin(PS_WINS, u, plugin);
        long losses = sumPlugin(PS_LOSSES, u, plugin);
        long runs = sumPlugin(PS_RACE_RUNS, u, plugin);
        long finished = sumPlugin(PS_RACE_FINISHED, u, plugin);

        List<Row> rows = new ArrayList<>();

        if (games > 0) {
            String rate = games > 0 ? " (" + Math.round(100.0 * wins / games) + "%)" : "";
            rows.add(new Row(t("plugin.wins"), f.number(wins) + rate));
            if (losses > 0) rows.add(new Row(t("plugin.losses"), f.number(losses)));

            Map<String, Long> byType = groupPlugin(PS_MATCHES, u, plugin, 1);
            if (byType.size() > 1) {
                List<Map.Entry<String, Long>> sorted = byType.entrySet().stream()
                        .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(3).toList();
                for (Map.Entry<String, Long> e : sorted) {
                    rows.add(new Row(f.pretty(e.getKey()), f.number(e.getValue()),
                            (double) e.getValue() / sorted.get(0).getValue()));
                }
            }

            Map<String, Long> arenas = groupPlugin(PS_ARENA, u, plugin, 2);
            if (arenas.size() > 1) {
                arenas.entrySet().stream().max(Map.Entry.comparingByValue())
                        .ifPresent(e -> rows.add(new Row(t("plugin.favourite_arena"), f.pretty(e.getKey()))));
            }
        }

        if (runs > 0) {
            rows.add(new Row(t("plugin.runs"), f.number(runs) + (finished > 0 ? " / " + f.number(finished) + " " + t("plugin.finished") : "")));

            // The three most driven tracks with their best time.
            Map<String, Long> perTrack = new LinkedHashMap<>();
            Map<String, Long> best = new HashMap<>();
            for (Map.Entry<String, Long> e : d.of(PS_RACE_RUNS, u).entrySet()) {
                if (part(e.getKey(), 0).equals(plugin)) perTrack.merge(part(e.getKey(), 2) + "\u0000" + part(e.getKey(), 1), e.getValue(), Long::sum);
            }
            for (Map.Entry<String, Long> e : d.of(PS_RACE_BEST, u).entrySet()) {
                if (part(e.getKey(), 0).equals(plugin)) {
                    best.merge(part(e.getKey(), 2) + "\u0000" + part(e.getKey(), 1), e.getValue(), Math::min);
                }
            }
            perTrack.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .limit(3)
                    .forEach(e -> {
                        String track = e.getKey().split("\u0000", -1)[0];
                        Long time = best.get(e.getKey());
                        rows.add(new Row(f.pretty(track), time != null ? f.raceTime(time) : f.number(e.getValue()) + "x"));
                    });
        }

        // Loose numbers: summed, best (max) and fastest (min) per stat over all game types.
        addValueRows(rows, u, plugin, PS_VALUE_SUM, "SUM");
        addValueRows(rows, u, plugin, PS_VALUE_MAX, "MAX");
        addValueRows(rows, u, plugin, PS_VALUE_MIN, "MIN");

        // Place among the players of this plugin.
        if (games > 0) {
            int of = 0, rank = 1;
            for (String other : d.players(PS_MATCHES)) {
                long theirs = sumPlugin(PS_MATCHES, other, plugin);
                if (theirs <= 0) continue;
                of++;
                if (theirs > games) rank++;
            }
            if (of >= 2) rows.add(new Row(t("plugin.rank", plainName(plugin)), f.rank(rank, of)));
        }

        if (rows.isEmpty()) return null;
        List<Row> shown = new ArrayList<>(rows.subList(0, Math.min(8, rows.size())));

        if (games > 0) {
            return num("plugin", "🎮", plainName(plugin), games, "", t("plugin.games_caption"), shown);
        }
        if (runs > 0) {
            return num("plugin", "🏁", plainName(plugin), runs, "", t("plugin.runs_caption"), shown);
        }
        Row first = shown.get(0);
        return Slide.text("plugin", "🎮", plainName(plugin), first.value(), first.label(), shown.subList(1, shown.size()));
    }

    private void addValueRows(List<Row> rows, String u, String plugin, String metric, String aggregate) {
        Map<String, Long> perStat = new LinkedHashMap<>();
        for (Map.Entry<String, Long> e : d.of(metric, u).entrySet()) {
            if (!part(e.getKey(), 0).equals(plugin)) continue;
            perStat.merge(part(e.getKey(), 2), e.getValue(),
                    aggregate.equals("MIN") ? Math::min : aggregate.equals("MAX") ? Math::max : Long::sum);
        }
        perStat.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(3)
                .forEach(e -> rows.add(new Row(statLabel(plugin, e.getKey()), statValue(plugin, e.getKey(), e.getValue()))));
    }

    private String statLabel(String plugin, String key) {
        YearData.StatMeta meta = d.statMeta(plugin, key);
        String label = meta == null ? null : meta.label(f.lang().code());
        return label != null && !label.isBlank() ? label : f.pretty(key);
    }

    private String statValue(String plugin, String key, long value) {
        YearData.StatMeta meta = d.statMeta(plugin, key);
        String unit = meta == null ? "" : meta.unit();
        if ("ms".equals(unit)) return f.raceTime(value);
        return f.number(value) + (unit.isBlank() ? "" : " " + unit);
    }

    /** Server: which games are played most, who wins most and the fastest times. */
    private void pluginServer(List<Slide> slides) {
        // popularity: games + runs per plugin over all players
        Map<String, Long> popularity = new HashMap<>();
        Map<String, Map<String, Long>> winsByPlugin = new HashMap<>();
        for (String u : d.players(PS_MATCHES)) {
            d.of(PS_MATCHES, u).forEach((k, v) -> popularity.merge(part(k, 0), v, Long::sum));
            d.of(PS_WINS, u).forEach((k, v) -> winsByPlugin.computeIfAbsent(part(k, 0), x -> new HashMap<>()).merge(u, v, Long::sum));
        }
        for (String u : d.players(PS_RACE_RUNS)) {
            d.of(PS_RACE_RUNS, u).forEach((k, v) -> popularity.merge(part(k, 0), v, Long::sum));
        }

        List<Map.Entry<String, Long>> popular = popularity.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(5).toList();
        if (!popular.isEmpty()) {
            List<Row> rows = new ArrayList<>();
            for (Map.Entry<String, Long> e : popular) {
                rows.add(new Row(plainName(e.getKey()), f.number(e.getValue()), (double) e.getValue() / popular.get(0).getValue()));
            }
            slides.add(Slide.text("plugin", "🎮", t("popular.kicker"), plainName(popular.get(0).getKey()),
                    t("popular.caption"), rows));
        }

        List<Row> champions = new ArrayList<>();
        winsByPlugin.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            entry.getValue().entrySet().stream().filter(e -> e.getValue() > 0)
                    .max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                    .ifPresent(best -> champions.add(new Row(plainName(entry.getKey()),
                            d.name(best.getKey()) + " (" + f.number(best.getValue()) + ")")));
        });
        if (!champions.isEmpty()) {
            List<Row> shown = champions.size() > 7 ? champions.subList(0, 7) : champions;
            slides.add(Slide.text("plugin", "🏆", t("champions.kicker"), shown.get(0).value().replaceAll(" \\(.*", ""),
                    t("champions.caption"), shown));
        }

        // fastest times on the most driven tracks: track -> runs, best time and holder
        Map<String, Long> runsPerTrack = new HashMap<>();
        Map<String, Long> bestTime = new HashMap<>();
        Map<String, String> holder = new HashMap<>();
        for (String u : d.players(PS_RACE_RUNS)) {
            d.of(PS_RACE_RUNS, u).forEach((k, v) -> runsPerTrack.merge(k, v, Long::sum));
        }
        for (String u : d.players(PS_RACE_BEST)) {
            d.of(PS_RACE_BEST, u).forEach((k, v) -> {
                Long current = bestTime.get(k);
                if (current == null || v < current) {
                    bestTime.put(k, v);
                    holder.put(k, u);
                }
            });
        }
        List<Row> times = new ArrayList<>();
        runsPerTrack.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .filter(e -> bestTime.containsKey(e.getKey()))
                .limit(5)
                .forEach(e -> times.add(new Row(f.pretty(part(e.getKey(), 2)),
                        f.raceTime(bestTime.get(e.getKey())) + " - " + d.name(holder.get(e.getKey())))));
        if (!times.isEmpty()) {
            String firstKey = runsPerTrack.entrySet().stream()
                    .filter(e -> bestTime.containsKey(e.getKey()))
                    .max(Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey())).get().getKey();
            slides.add(Slide.text("plugin", "🏁", t("fastest.kicker"), f.raceTime(bestTime.get(firstKey)),
                    f.pretty(part(firstKey, 2)) + " - " + d.name(holder.get(firstKey)), times));
        }
    }


    // ----------------------------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------------------------

    /** The top {@code n} keys of a metric as rows with a bar. */
    private void topRows(List<Row> rows, String metric, String uuid, int n) {
        List<Top> top = d.top(metric, uuid, n);
        for (Top t : top) {
            rows.add(new Row(f.pretty(t.key()), f.number(t.value()), (double) t.value() / top.get(0).value()));
        }
    }

    /** The biggest key that is not "unknown" (a missing weapon is stored as unknown). */
    private Top firstKnown(String metric, String uuid) {
        for (Top t : d.top(metric, uuid, 5)) {
            if (!"unknown".equalsIgnoreCase(t.key())) return t;
        }
        return null;
    }

    /** "Plaats ...: #2 van 14", only when there is a field to compare with. */
    private void addRank(List<Row> rows, String metric, String uuid, String label) {
        int of = d.playerCount(metric);
        int rank = d.rank(metric, uuid);
        if (rank > 0 && of >= 2) rows.add(new Row(label, f.rank(rank, of)));
    }
}
