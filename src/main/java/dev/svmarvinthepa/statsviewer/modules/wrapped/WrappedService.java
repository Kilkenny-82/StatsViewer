package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.repository.WrappedRepository;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/**
 * Loads year data (cached for a few minutes) and produces slides and web pages.
 * Every method that touches the database blocks: call them from an asynchronous task only.
 */
public class WrappedService {

    private record Cached(YearData data, long loadedAt) {}

    private final StatsViewerPlugin plugin;
    private final WrappedRepository repository;
    private final File webDir;
    private final Map<Integer, Cached> cache = new HashMap<>();

    public WrappedService(StatsViewerPlugin plugin, WrappedRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.webDir = new File(plugin.getDataFolder(), "wrapped");
    }

    public File webDirectory() {
        return webDir;
    }

    public synchronized YearData data(int year) {
        long maxAge = plugin.getConfig().getLong("wrapped.cache-minutes", 10L) * 60_000L;
        Cached cached = cache.get(year);
        long now = System.currentTimeMillis();
        if (cached != null && now - cached.loadedAt() < maxAge) return cached.data();

        YearData data = WrappedLoader.load(repository, year);
        cache.put(year, new Cached(data, now));
        return data;
    }

    // ---- languages ----

    /** Codes of the languages that ship with the plugin. */
    private static final List<String> BUNDLED = List.of("nl", "en");
    private static final String FALLBACK_LANGUAGE = "en";

    private final Map<String, Lang> languages = new HashMap<>();

    /** Writes the language files to the plugin folder (never overwrites), so admins can edit them. */
    public void saveDefaultLanguages() {
        for (String code : BUNDLED) {
            File target = new File(plugin.getDataFolder(), "lang/" + code + ".yml");
            if (!target.exists()) plugin.saveResource("lang/" + code + ".yml", false);
        }
    }

    /** All usable language codes: the bundled ones plus every lang/xx.yml an admin added. */
    public synchronized List<String> availableLanguages() {
        TreeSet<String> codes = new TreeSet<>(BUNDLED);
        File[] files = new File(plugin.getDataFolder(), "lang").listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) {
            for (File f : files) {
                String code = f.getName().substring(0, f.getName().length() - 4).toLowerCase(Locale.ROOT);
                if (code.matches("[a-z]{2,8}")) codes.add(code);
            }
        }
        return List.copyOf(codes);
    }

    /**
     * The best language for a request: the one asked for ({@code requested}), else the client
     * language of the player, else the language from the config.
     */
    public String resolveLanguage(String requested, java.util.Locale clientLocale) {
        List<String> available = availableLanguages();
        if (requested != null && available.contains(requested.toLowerCase(Locale.ROOT))) {
            return requested.toLowerCase(Locale.ROOT);
        }
        if (clientLocale != null && available.contains(clientLocale.getLanguage())) {
            return clientLocale.getLanguage();
        }
        String configured = plugin.getConfig().getString("wrapped.language", "nl");
        return available.contains(configured) ? configured : FALLBACK_LANGUAGE;
    }

    public boolean isLanguage(String code) {
        return code != null && availableLanguages().contains(code.toLowerCase(Locale.ROOT));
    }

    /** Edited file first, then the bundled text, then English. */
    public synchronized Lang lang(String code) {
        return languages.computeIfAbsent(code, c -> {
            Lang english = new Lang(FALLBACK_LANGUAGE, bundled(FALLBACK_LANGUAGE), null);
            Lang base = c.equals(FALLBACK_LANGUAGE) ? english : new Lang(c, bundled(c), english);

            File file = new File(plugin.getDataFolder(), "lang/" + c + ".yml");
            if (file.isFile()) {
                try {
                    return new Lang(c, Lang.parse(Files.readString(file.toPath(), StandardCharsets.UTF_8)), base);
                } catch (IOException e) {
                    plugin.getLogger().warning("Could not read " + file.getName() + ": " + e.getMessage());
                }
            }
            return base;
        });
    }

    /** Forget loaded language files, so edits are picked up (used by /wrapped reload). */
    public synchronized void reloadLanguages() {
        languages.clear();
    }

    private Map<String, String> bundled(String code) {
        try (InputStream in = plugin.getResource("lang/" + code + ".yml")) {
            if (in == null) return Map.of();
            return Lang.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return Map.of();
        }
    }

    // ---- slides and pages ----

    public List<Slide> playerSlides(int year, String uuid, String language) {
        return SlideBuilder.forPlayer(data(year), uuid, lang(language));
    }

    public List<Slide> serverSlides(int year, String language) {
        return SlideBuilder.forServer(data(year), lang(language));
    }

    /** Writes the page of a player (or of the server) in one language and returns its secret token. */
    public String writePage(int year, String owner, String language) throws SQLException, IOException {
        YearData data = data(year);
        Lang lang = lang(language);
        boolean server = WrappedRepository.SERVER_OWNER.equals(owner);
        List<Slide> slides = server ? SlideBuilder.forServer(data, lang) : SlideBuilder.forPlayer(data, owner, lang);
        String title = server ? lang.get("web.title.server", year) : lang.get("web.title.player", data.name(owner), year);

        String token = repository.tokenFor(owner, year);
        Files.createDirectories(webDir.toPath());
        Files.writeString(new File(webDir, token + "-" + language + ".html").toPath(),
                HtmlRenderer.render(title, slides, lang), StandardCharsets.UTF_8);
        return token;
    }

    /** The public link for a token, or null when no public-url is configured. */
    public String linkFor(String token, String language) {
        String base = plugin.getConfig().getString("wrapped.web.public-url", "");
        if (base == null || base.isBlank()) return null;
        return base.replaceAll("/+$", "") + "/" + token + "-" + language + ".html";
    }

    /** Writes the pages of all players with data plus the server page, in every language. Returns the number of files. */
    public int writeAll(int year) throws SQLException, IOException {
        YearData data = data(year);
        int count = 0;
        for (String language : availableLanguages()) {
            for (String uuid : data.players(WrappedMetrics.PLAY_SECONDS)) {
                writePage(year, uuid, language);
                count++;
            }
            writePage(year, WrappedRepository.SERVER_OWNER, language);
            count++;
        }
        return count;
    }
}
