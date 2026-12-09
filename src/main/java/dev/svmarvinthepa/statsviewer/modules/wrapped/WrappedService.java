package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.repository.WrappedRepository;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    public List<Slide> playerSlides(int year, String uuid) {
        return SlideBuilder.forPlayer(data(year), uuid);
    }

    public List<Slide> serverSlides(int year) {
        return SlideBuilder.forServer(data(year));
    }

    /** Writes the page of a player (or of the server) and returns its secret token. */
    public String writePage(int year, String owner) throws SQLException, IOException {
        YearData data = data(year);
        boolean server = WrappedRepository.SERVER_OWNER.equals(owner);
        List<Slide> slides = server ? SlideBuilder.forServer(data) : SlideBuilder.forPlayer(data, owner);
        String title = server ? "Server Wrapped " + year : data.name(owner) + " - Wrapped " + year;

        String token = repository.tokenFor(owner, year);
        Files.createDirectories(webDir.toPath());
        Files.writeString(new File(webDir, token + ".html").toPath(),
                HtmlRenderer.render(title, slides), StandardCharsets.UTF_8);
        return token;
    }

    /** The public link for a token, or null when no public-url is configured. */
    public String linkFor(String token) {
        String base = plugin.getConfig().getString("wrapped.web.public-url", "");
        if (base == null || base.isBlank()) return null;
        return base.replaceAll("/+$", "") + "/" + token + ".html";
    }

    /** Writes the pages of all players with data plus the server page. Returns the number of pages. */
    public int writeAll(int year) throws SQLException, IOException {
        YearData data = data(year);
        int count = 0;
        for (String uuid : data.players(WrappedMetrics.PLAY_SECONDS)) {
            writePage(year, uuid);
            count++;
        }
        writePage(year, WrappedRepository.SERVER_OWNER);
        return count + 1;
    }
}
