package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.modules.wrapped.Slide.Row;
import dev.svmarvinthepa.statsviewer.modules.wrapped.YearData.Ranked;
import dev.svmarvinthepa.statsviewer.modules.wrapped.YearData.Top;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static dev.svmarvinthepa.statsviewer.modules.wrapped.WrappedMetrics.*;

/**
 * Turns the numbers of a year into slides: one list for a player, one for the whole server.
 * A slide is only made when there is something to show, so a player who never fished gets
 * no fishing slide. All texts are Dutch. No Bukkit dependency.
 */
public final class SlideBuilder {

    private final YearData d;

    private SlideBuilder(YearData d) {
        this.d = d;
    }

    public static List<Slide> forPlayer(YearData data, String uuid) {
        SlideBuilder b = new SlideBuilder(data);
        List<Slide> slides = new ArrayList<>();

        add(slides, b.intro(uuid));
        add(slides, b.playtime(uuid));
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
        add(slides, b.client(uuid));
        add(slides, b.persona(uuid));
        add(slides, b.outro());
        return slides;
    }

    public static List<Slide> forServer(YearData data) {
        return new SlideBuilder(data).server();
    }

    private static void add(List<Slide> slides, Slide slide) {
        if (slide != null) slides.add(slide);
    }

    // ----------------------------------------------------------------------------------
    // Player
    // ----------------------------------------------------------------------------------

    private Slide intro(String u) {
        return Slide.text("intro", "★", "StatsViewer Wrapped", String.valueOf(d.year()),
                "Het jaar van " + d.name(u), List.of());
    }

    private Slide playtime(String u) {
        long total = d.total(PLAY_SECONDS, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Sessies", Fmt.number(d.total(PLAY_SESSIONS, u))));

        long longest = d.get(PLAY_LONGEST, u, "longest");
        if (longest > 0) rows.add(new Row("Langste sessie", Fmt.duration(longest)));

        Top month = d.top1(PLAY_MONTH, u);
        if (month != null) rows.add(new Row("Drukste maand", Fmt.month(month.key())));

        Top hour = d.top1(PLAY_HOUR, u);
        if (hour != null) rows.add(new Row("Meest actief rond", Fmt.hourOfDay(hour.key())));

        Top world = d.top1(PLAY_SECONDS, u);
        if (world != null) rows.add(new Row("Favoriete wereld", Fmt.pretty(world.key())));

        Top mode = d.top1(PLAY_GAMEMODE, u);
        if (mode != null) rows.add(new Row("Favoriete gamemode", Fmt.pretty(mode.key())));

        addRank(rows, PLAY_SECONDS, u, "Plaats speeltijd");

        long hours = Math.round(total / 3600.0);
        if (hours >= 10) {
            return Slide.number("time", "⏱", "Speeltijd", hours, " uur", "op de server in " + d.year(), rows);
        }
        return Slide.text("time", "⏱", "Speeltijd", Fmt.hours(total), "op de server in " + d.year(), rows);
    }

    private Slide travel(String u) {
        long total = d.total(TRAVEL, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        List<Top> ways = d.top(TRAVEL, u, 3);
        for (Top way : ways) {
            rows.add(new Row(Fmt.movement(way.key()), Fmt.distance(way.value()),
                    (double) way.value() / ways.get(0).value()));
        }
        long jumps = d.get(MC_CUSTOM, u, "jump");
        if (jumps > 0) rows.add(new Row("Keer gesprongen", Fmt.number(jumps)));
        addRank(rows, TRAVEL, u, "Plaats afstand");

        return Slide.text("travel", "🧭", "Afstand afgelegd", Fmt.distance(total),
                "te voet, per boot, paard en meer", rows);
    }

    private Slide mobs(String u) {
        long total = d.total(MOB_TYPE, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, MOB_TYPE, u, 3);
        Top weapon = firstKnown(MOB_WEAPON, u);
        if (weapon != null) rows.add(new Row("Favoriet wapen", Fmt.pretty(weapon.key())));
        addRank(rows, MOB_TYPE, u, "Plaats mobjager");

        return Slide.number("combat", "⚔", "Mobs verslagen", total, "", "monsters en dieren", rows);
    }

    private Slide pvp(String u) {
        long kills = d.total(PVP_VICTIM, u);
        long lost = d.total(PVP_KILLED_BY, u);
        if (kills <= 0 && lost <= 0) return null;

        List<Row> rows = new ArrayList<>();
        rows.add(new Row("Verslagen door spelers", Fmt.number(lost)));

        Top victim = d.top1(PVP_VICTIM, u);
        if (victim != null) rows.add(new Row("Favoriet slachtoffer", victim.key() + " (" + victim.value() + "x)"));

        Top nemesis = d.top1(PVP_KILLED_BY, u);
        if (nemesis != null) rows.add(new Row("Aartsvijand", nemesis.key() + " (" + nemesis.value() + "x)"));

        Top weapon = firstKnown(PVP_WEAPON, u);
        if (weapon != null) rows.add(new Row("Favoriet wapen", Fmt.pretty(weapon.key())));
        addRank(rows, PVP_VICTIM, u, "Plaats PvP");

        return Slide.number("pvp", "🗡", "PvP", kills, "", "spelers verslagen", rows);
    }

    private Slide deaths(String u) {
        long total = d.total(DEATH_CAUSE, u);
        if (total <= 0) return null;

        List<Row> rows = new ArrayList<>();
        Top cause = d.top1(DEATH_CAUSE, u);
        if (cause != null) rows.add(new Row("Meest voorkomende oorzaak", Fmt.pretty(cause.key())));

        Top killer = d.top1(DEATH_KILLER, u);
        if (killer != null) rows.add(new Row("Gevaarlijkste tegenstander", Fmt.pretty(killer.key())));

        Top biome = d.top1(DEATH_BIOME, u);
        if (biome != null) rows.add(new Row("Gevaarlijkste biome", Fmt.pretty(biome.key())));
        addRank(rows, DEATH_CAUSE, u, "Plaats meeste doden");

        return Slide.number("death", "💀", "Doden", total, "", total == 1 ? "keer gestorven" : "keer gestorven", rows);
    }

    private Slide mining(String u) {
        long blocks = d.total(MINE_MINERAL, u);
        if (blocks <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, MINE_MINERAL, u, 3);

        long lowest = d.get(MINE_LOWEST, u, "lowest");
        if (d.of(MINE_LOWEST, u).containsKey("lowest")) rows.add(new Row("Diepste punt", "Y " + lowest));

        long allBlocks = d.total(MC_MINED, u);
        if (allBlocks > 0) rows.add(new Row("Blokken gebroken (totaal)", Fmt.number(allBlocks)));
        addRank(rows, MINE_MINERAL, u, "Plaats mijnwerker");

        return Slide.number("mining", "⛏", "Mijnbouw", blocks, "", "mineralen gedolven", rows);
    }

    private Slide farming(String u) {
        long harvest = d.total(FARM_CROP, u);
        long bred = d.get(FARM_ACTION, u, "BREED");
        long sheared = d.get(FARM_ACTION, u, "SHEAR");
        long milked = d.get(FARM_ACTION, u, "MILK");
        if (harvest <= 0 && bred + sheared + milked <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, FARM_CROP, u, 3);
        if (bred > 0) rows.add(new Row("Dieren gefokt", Fmt.number(bred)));
        if (sheared > 0) rows.add(new Row("Schapen geschoren", Fmt.number(sheared)));
        if (milked > 0) rows.add(new Row("Keer gemolken", Fmt.number(milked)));
        addRank(rows, FARM_CROP, u, "Plaats boer");

        return Slide.number("farming", "🌾", "Landbouw", harvest, "", "gewassen geoogst", rows);
    }

    private Slide woodcutting(String u) {
        long logs = d.total(WOOD_TYPE, u);
        long trees = d.total(WOOD_TREES, u);
        if (logs <= 0 && trees <= 0) return null;

        List<Row> rows = new ArrayList<>();
        Top wood = d.top1(WOOD_TYPE, u);
        if (wood != null) rows.add(new Row("Favoriet hout", Fmt.pretty(wood.key())));
        if (trees > 0) rows.add(new Row("Bomen geveld", Fmt.number(trees)));

        long biggest = d.get(TREE_BIGGEST, u, "biggest");
        if (biggest > 0) rows.add(new Row("Grootste boom", biggest + " stammen"));

        long planted = d.total(WOOD_PLANTED, u);
        if (planted > 0) rows.add(new Row("Boompjes geplant", Fmt.number(planted)));
        addRank(rows, WOOD_TYPE, u, "Plaats houthakker");

        return Slide.number("wood", "🪓", "Houthakken", logs, "", "stammen gehakt", rows);
    }

    private Slide fishing(String u) {
        long casts = d.get(FISH_RESULT, u, "CAST");
        long caught = d.total(FISH_ITEM, u);
        if (casts <= 0 && caught <= 0) return null;

        List<Row> rows = new ArrayList<>();
        if (casts > 0) rows.add(new Row("Worpen", Fmt.number(casts)));

        Top favourite = d.top1(FISH_ITEM, u);
        if (favourite != null) rows.add(new Row("Favoriete vangst", Fmt.pretty(favourite.key())));

        long treasure = d.get(FISH_CATEGORY, u, "TREASURE");
        if (treasure > 0) rows.add(new Row("Schatten gevangen", Fmt.number(treasure)));

        long junk = d.get(FISH_CATEGORY, u, "JUNK");
        if (junk > 0) rows.add(new Row("Rommel opgevist", Fmt.number(junk)));
        addRank(rows, FISH_ITEM, u, "Plaats visser");

        return Slide.number("fishing", "🎣", "Vissen", caught, "", "vangsten", rows);
    }

    private Slide enchanting(String u) {
        long items = d.total(ENCH_METHOD, u);
        if (items <= 0) return null;

        List<Row> rows = new ArrayList<>();
        long table = d.get(ENCH_METHOD, u, "TABLE");
        long anvil = d.get(ENCH_METHOD, u, "ANVIL");
        rows.add(new Row("Via enchanting table", Fmt.number(table)));
        rows.add(new Row("Via aambeeld", Fmt.number(anvil)));

        Top favourite = d.top1(ENCH_ENCHANTMENT, u);
        if (favourite != null) rows.add(new Row("Favoriete enchantment", Fmt.pretty(favourite.key())));

        Top highest = d.top1(ENCH_MAX, u);
        if (highest != null) rows.add(new Row("Hoogste level", Fmt.pretty(highest.key()) + " " + highest.value()));

        long levels = d.total(ENCH_LEVELS, u);
        if (levels > 0) rows.add(new Row("XP-levels uitgegeven", Fmt.number(levels)));
        addRank(rows, ENCH_METHOD, u, "Plaats tovenaar");

        return Slide.number("enchant", "✨", "Enchanting", items, "", "items betoverd", rows);
    }

    private Slide brewing(String u) {
        long potions = d.get(BREW_TOTAL, u, "potions");
        if (potions <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, BREW_RESULT, u, 3);

        long splash = d.get(BREW_FORM, u, "SPLASH_POTION");
        long lingering = d.get(BREW_FORM, u, "LINGERING_POTION");
        if (splash > 0) rows.add(new Row("Splash potions", Fmt.number(splash)));
        if (lingering > 0) rows.add(new Row("Lingering potions", Fmt.number(lingering)));

        Top ingredient = d.top1(BREW_INGREDIENT, u);
        if (ingredient != null) rows.add(new Row("Meest gebruikt ingrediënt", Fmt.pretty(ingredient.key())));
        addRank(rows, BREW_TOTAL, u, "Plaats alchemist");

        return Slide.number("brew", "⚗", "Brouwen", potions, "", "potions gebrouwen", rows);
    }

    private Slide cooking(String u) {
        long items = d.total(COOK_OUTPUT, u);
        if (items <= 0) return null;

        List<Row> rows = new ArrayList<>();
        topRows(rows, COOK_OUTPUT, u, 3);

        long food = d.get(COOK_KIND, u, "food");
        long other = d.get(COOK_KIND, u, "other");
        if (food > 0) rows.add(new Row("Eten", Fmt.number(food)));
        if (other > 0) rows.add(new Row("Overig (erts, glas, ...)", Fmt.number(other)));

        Top method = d.top1(COOK_METHOD, u);
        if (method != null) rows.add(new Row("Favoriete oven", Fmt.pretty(method.key())));
        addRank(rows, COOK_OUTPUT, u, "Plaats kok");

        return Slide.number("cook", "🍳", "Koken", items, "", "items bereid", rows);
    }

    private Slide trading(String u) {
        long trades = d.total(TRADE_PROFESSION, u);
        if (trades <= 0) return null;

        List<Row> rows = new ArrayList<>();
        long spent = d.get(TRADE_SPENT, u, "spent");
        long received = d.get(TRADE_RECEIVED, u, "received");
        if (spent > 0) rows.add(new Row("Emeralds uitgegeven", Fmt.number(spent)));
        if (received > 0) rows.add(new Row("Emeralds ontvangen", Fmt.number(received)));

        Top profession = d.top1(TRADE_PROFESSION, u);
        if (profession != null) rows.add(new Row("Favoriet beroep", Fmt.pretty(profession.key())));

        Top item = d.top1(TRADE_ITEM, u);
        if (item != null) rows.add(new Row("Meest gekocht", Fmt.pretty(item.key())));

        long partners = d.get(TRADE_PARTNERS, u, "partners");
        if (partners > 0) rows.add(new Row("Verschillende handelaren", Fmt.number(partners)));
        addRank(rows, TRADE_PROFESSION, u, "Plaats handelaar");

        return Slide.number("trade", "💎", "Handel", trades, "", "trades met villagers", rows);
    }

    private Slide client(String u) {
        Top brand = d.top1(CLIENT_BRAND, u);
        if (brand == null) return null;

        List<Row> rows = new ArrayList<>();
        Top platform = d.top1(CLIENT_PLATFORM, u);
        if (platform != null) rows.add(new Row("Platform", Fmt.pretty(platform.key())));

        Top version = d.top1(CLIENT_VERSION, u);
        if (version != null) rows.add(new Row("Versie", version.key()));

        List<Top> mods = d.top(CLIENT_MODS, u, 3);
        for (Top mod : mods) {
            rows.add(new Row("Mod: " + Fmt.pretty(mod.key()), Fmt.duration(mod.value()),
                    (double) mod.value() / mods.get(0).value()));
        }

        return Slide.text("client", "💻", "Je speelt met", Fmt.pretty(brand.key()),
                d.total(CLIENT_BRAND, u) + "x ingelogd", rows);
    }

    // ---- title ----

    private record Category(String metric, String label, String title) {}

    private static final List<Category> CATEGORIES = List.of(
            new Category(PLAY_SECONDS, "Speeltijd", "De Marathonspeler"),
            new Category(TRAVEL, "Afstand", "De Wereldreiziger"),
            new Category(MOB_TYPE, "Mobs verslagen", "De Monsterjager"),
            new Category(PVP_VICTIM, "PvP", "De Duelleerder"),
            new Category(DEATH_CAUSE, "Doden", "De Feniks"),
            new Category(MINE_MINERAL, "Mijnbouw", "De Mijnwerker"),
            new Category(FARM_CROP, "Landbouw", "De Boer"),
            new Category(WOOD_TYPE, "Houthakken", "De Houthakker"),
            new Category(FISH_ITEM, "Vissen", "De Visser"),
            new Category(ENCH_METHOD, "Enchanting", "De Tovenaar"),
            new Category(BREW_TOTAL, "Brouwen", "De Alchemist"),
            new Category(COOK_OUTPUT, "Koken", "De Kok"),
            new Category(TRADE_PROFESSION, "Handel", "De Handelaar")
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
            rows.add(new Row(s.category().label(), Fmt.rank(s.rank(), s.of())));
        }

        String caption = best.rank() == 1
                ? "Nummer 1 van de server in " + best.category().label().toLowerCase()
                : "Je beste categorie: " + best.category().label().toLowerCase();
        return Slide.text("persona", "🏆", "Jouw titel dit jaar", best.category().title(), caption, rows);
    }

    private Slide outro() {
        return Slide.text("outro", "🎉", "Tot volgend jaar", "Bedankt voor " + d.year(),
                "Zie je op de server!", List.of());
    }

    // ----------------------------------------------------------------------------------
    // Server
    // ----------------------------------------------------------------------------------

    private List<Slide> server() {
        List<Slide> slides = new ArrayList<>();
        slides.add(Slide.text("intro", "★", "StatsViewer Wrapped", String.valueOf(d.year()),
                "Het jaar van de hele server", List.of()));

        int players = d.playerCount(PLAY_SECONDS);
        if (players > 0) {
            List<Row> rows = new ArrayList<>();
            sumRow(rows, "Speeltijd samen", d.serverTotal(PLAY_SECONDS), true);
            long travel = d.serverTotal(TRAVEL);
            if (travel > 0) rows.add(new Row("Samen afgelegd", Fmt.distance(travel)));
            countRow(rows, "Mineralen gedolven", d.serverTotal(MINE_MINERAL));
            countRow(rows, "Mobs verslagen", d.serverTotal(MOB_TYPE));
            countRow(rows, "Keer gestorven", d.serverTotal(DEATH_CAUSE));
            countRow(rows, "Vangsten", d.serverTotal(FISH_ITEM));
            countRow(rows, "Trades", d.serverTotal(TRADE_PROFESSION));
            slides.add(Slide.number("time", "👥", "Spelers dit jaar", players, "",
                    "spelers lieten zich zien", rows));
        }

        board(slides, PLAY_SECONDS, "time", "⏱", "Meeste speeltijd", true);
        board(slides, TRAVEL, "travel", "🧭", "Grootste afstand", false);
        board(slides, MOB_TYPE, "combat", "⚔", "Meeste mobs verslagen", false);
        board(slides, PVP_VICTIM, "pvp", "🗡", "Meeste PvP-kills", false);
        board(slides, DEATH_CAUSE, "death", "💀", "Meeste doden", false);
        board(slides, MINE_MINERAL, "mining", "⛏", "Grootste mijnwerker", false);
        board(slides, FARM_CROP, "farming", "🌾", "Beste boer", false);
        board(slides, WOOD_TYPE, "wood", "🪓", "Grootste houthakker", false);
        board(slides, FISH_ITEM, "fishing", "🎣", "Beste visser", false);
        board(slides, ENCH_METHOD, "enchant", "✨", "Meeste items betoverd", false);
        board(slides, BREW_TOTAL, "brew", "⚗", "Meeste potions gebrouwen", false);
        board(slides, COOK_OUTPUT, "cook", "🍳", "Beste kok", false);
        board(slides, TRADE_PROFESSION, "trade", "💎", "Meeste trades", false);

        records(slides);
        favourites(slides);

        slides.add(Slide.text("outro", "🎉", "Tot volgend jaar", "Bedankt voor " + d.year(),
                "Zie je op de server!", List.of()));
        return slides;
    }

    private void records(List<Slide> slides) {
        List<Row> rows = new ArrayList<>();

        Ranked session = d.recordHolder(PLAY_LONGEST, "longest");
        if (session != null) rows.add(new Row("Langste sessie", session.name() + " (" + Fmt.duration(session.value()) + ")"));

        Ranked tree = d.recordHolder(TREE_BIGGEST, "biggest");
        if (tree != null) rows.add(new Row("Grootste boom", tree.name() + " (" + tree.value() + " stammen)"));

        Ranked spender = d.recordHolder(TRADE_SPENT, "spent");
        if (spender != null) rows.add(new Row("Meeste emeralds uitgegeven", spender.name() + " (" + Fmt.number(spender.value()) + ")"));

        if (!rows.isEmpty()) {
            slides.add(Slide.text("persona", "🏅", "Records", rows.get(0).value().split(" \\(")[0],
                    rows.get(0).label(), rows));
        }
    }

    private void favourites(List<Slide> slides) {
        List<Row> rows = new ArrayList<>();
        serverTopRow(rows, DEATH_CAUSE, "Meest voorkomende doodsoorzaak");
        serverTopRow(rows, MINE_MINERAL, "Meest gedolven");
        serverTopRow(rows, FISH_ITEM, "Meest gevangen");
        serverTopRow(rows, ENCH_ENCHANTMENT, "Populairste enchantment");
        serverTopRow(rows, COOK_OUTPUT, "Meest gekookt");
        serverTopRow(rows, TRADE_PROFESSION, "Populairste handelaar");
        if (!rows.isEmpty()) {
            slides.add(Slide.text("farming", "❤", "Favorieten van de server",
                    rows.get(0).value(), rows.get(0).label(), rows));
        }

        List<Top> brands = d.serverTop(CLIENT_BRAND, 4);
        if (!brands.isEmpty()) {
            long total = brands.stream().mapToLong(Top::value).sum();
            List<Row> clients = new ArrayList<>();
            for (Top b : brands) {
                clients.add(new Row(Fmt.pretty(b.key()), Fmt.number(b.value()) + "x", (double) b.value() / brands.get(0).value()));
            }
            List<Top> platforms = d.serverTop(CLIENT_PLATFORM, 3);
            for (Top p : platforms) {
                clients.add(new Row("Platform " + Fmt.pretty(p.key()), Fmt.number(p.value()) + "x"));
            }
            slides.add(Slide.text("client", "💻", "Populairste client",
                    Fmt.pretty(brands.get(0).key()), Math.round(100.0 * brands.get(0).value() / total) + "% van de logins",
                    clients));
        }

        List<Top> mods = d.serverTop(CLIENT_MODS, 5);
        if (!mods.isEmpty()) {
            List<Row> rows2 = new ArrayList<>();
            for (Top m : mods) {
                rows2.add(new Row(Fmt.pretty(m.key()), Fmt.duration(m.value()), (double) m.value() / mods.get(0).value()));
            }
            slides.add(Slide.text("client", "🧩", "Populairste mod",
                    Fmt.pretty(mods.get(0).key()), "meest actief op de server", rows2));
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

    private static String value(String metric, long value, boolean seconds) {
        if (seconds) return Fmt.hours(value);
        if (TRAVEL.equals(metric)) return Fmt.distance(value);
        return Fmt.number(value);
    }

    private static void sumRow(List<Row> rows, String label, long value, boolean seconds) {
        if (value > 0) rows.add(new Row(label, seconds ? Fmt.hours(value) : Fmt.number(value)));
    }

    private static void countRow(List<Row> rows, String label, long value) {
        if (value > 0) rows.add(new Row(label, Fmt.number(value)));
    }

    private void serverTopRow(List<Row> rows, String metric, String label) {
        List<Top> top = d.serverTop(metric, 1);
        if (!top.isEmpty()) rows.add(new Row(label, Fmt.pretty(top.get(0).key())));
    }

    // ----------------------------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------------------------

    /** The top {@code n} keys of a metric as rows with a bar. */
    private void topRows(List<Row> rows, String metric, String uuid, int n) {
        List<Top> top = d.top(metric, uuid, n);
        for (Top t : top) {
            rows.add(new Row(Fmt.pretty(t.key()), Fmt.number(t.value()), (double) t.value() / top.get(0).value()));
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
        if (rank > 0 && of >= 2) rows.add(new Row(label, Fmt.rank(rank, of)));
    }
}
