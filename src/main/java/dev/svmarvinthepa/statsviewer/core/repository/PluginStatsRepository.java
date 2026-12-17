package dev.svmarvinthepa.statsviewer.core.repository;

import dev.svmarvinthepa.statsviewer.core.database.DatabaseManager;
import dev.svmarvinthepa.statsviewer.core.database.SqlSupport;
import dev.svmarvinthepa.statsviewer.core.database.write.DbWriteQueue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tables for the statistics of other plugins (minigames, races, ...):
 * <ul>
 *   <li>{@code plugin_races}: one row per run on a track (time, finished or not)</li>
 *   <li>{@code plugin_matches}: one row per player per game (win, loss or draw)</li>
 *   <li>{@code plugin_values}: loose numbers per player. {@code EVENT} rows are what happened
 *       (they are summed or maximised per period), {@code BASE} rows are the last known total or
 *       best, kept only to work out what is new</li>
 *   <li>{@code plugin_stat_meta}: how a stat is shown (labels per language, unit, aggregate)</li>
 * </ul>
 * Writes go through the write queue; reads are blocking.
 */
public class PluginStatsRepository {

    public static final String RACES = "plugin_races";
    public static final String MATCHES = "plugin_matches";
    public static final String VALUES = "plugin_values";
    public static final String META = "plugin_stat_meta";

    public static final String KIND_EVENT = "EVENT";
    public static final String KIND_BASE = "BASE";

    private static final String RACES_SQLITE = """
        CREATE TABLE IF NOT EXISTS plugin_races (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            plugin TEXT,
            gametype TEXT,
            track TEXT,
            player_uuid TEXT,
            player_name TEXT,
            time_ms INTEGER,
            finished INTEGER,
            timestamp TEXT
        );
    """;
    private static final String RACES_MARIADB = """
        CREATE TABLE IF NOT EXISTS plugin_races (
            id INT AUTO_INCREMENT PRIMARY KEY,
            plugin VARCHAR(48),
            gametype VARCHAR(48),
            track VARCHAR(64),
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            time_ms BIGINT,
            finished TINYINT(1),
            timestamp DATETIME
        );
    """;

    private static final String MATCHES_SQLITE = """
        CREATE TABLE IF NOT EXISTS plugin_matches (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            plugin TEXT,
            gametype TEXT,
            arena TEXT,
            player_uuid TEXT,
            player_name TEXT,
            result TEXT,
            score INTEGER,
            player_count INTEGER,
            duration_ms INTEGER,
            timestamp TEXT
        );
    """;
    private static final String MATCHES_MARIADB = """
        CREATE TABLE IF NOT EXISTS plugin_matches (
            id INT AUTO_INCREMENT PRIMARY KEY,
            plugin VARCHAR(48),
            gametype VARCHAR(48),
            arena VARCHAR(64),
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            result VARCHAR(8),
            score BIGINT,
            player_count INT,
            duration_ms BIGINT,
            timestamp DATETIME
        );
    """;

    private static final String VALUES_SQLITE = """
        CREATE TABLE IF NOT EXISTS plugin_values (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            plugin TEXT,
            gametype TEXT,
            player_uuid TEXT,
            player_name TEXT,
            stat_key TEXT,
            value INTEGER,
            kind TEXT,
            timestamp TEXT
        );
    """;
    private static final String VALUES_MARIADB = """
        CREATE TABLE IF NOT EXISTS plugin_values (
            id INT AUTO_INCREMENT PRIMARY KEY,
            plugin VARCHAR(48),
            gametype VARCHAR(48),
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            stat_key VARCHAR(64),
            value BIGINT,
            kind VARCHAR(8),
            timestamp DATETIME
        );
    """;

    private static final String META_SQLITE = """
        CREATE TABLE IF NOT EXISTS plugin_stat_meta (
            plugin TEXT,
            stat_key TEXT,
            aggregate TEXT,
            unit TEXT,
            labels TEXT,
            PRIMARY KEY (plugin, stat_key)
        );
    """;
    private static final String META_MARIADB = """
        CREATE TABLE IF NOT EXISTS plugin_stat_meta (
            plugin VARCHAR(48),
            stat_key VARCHAR(64),
            aggregate VARCHAR(8),
            unit VARCHAR(16),
            labels VARCHAR(512),
            PRIMARY KEY (plugin, stat_key)
        );
    """;

    /** How a stat is shown: labels per language code, unit text and how rows are combined. */
    public record Meta(String plugin, String statKey, String aggregate, String unit, String labels) {}

    private final DatabaseManager databaseManager;

    public PluginStatsRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public boolean ensureTables() {
        return SqlSupport.createTable(databaseManager, RACES, RACES_SQLITE, RACES_MARIADB,
                        "plugin", "player_uuid", "timestamp")
                && SqlSupport.createTable(databaseManager, MATCHES, MATCHES_SQLITE, MATCHES_MARIADB,
                        "plugin", "player_uuid", "timestamp")
                && SqlSupport.createTable(databaseManager, VALUES, VALUES_SQLITE, VALUES_MARIADB,
                        "plugin", "player_uuid", "timestamp")
                && SqlSupport.createTable(databaseManager, META, META_SQLITE, META_MARIADB);
    }

    // ------------------------------------------------------------------ writes

    public void insertRace(String plugin, String gametype, String track, String uuid, String name,
                           long timeMs, boolean finished, LocalDateTime when) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection();
                 PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO plugin_races (plugin, gametype, track, player_uuid, player_name,
                                               time_ms, finished, timestamp)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")) {
                SqlSupport.setString(ps, 1, plugin, 48);
                SqlSupport.setString(ps, 2, gametype, 48);
                SqlSupport.setString(ps, 3, track, 64);
                SqlSupport.setString(ps, 4, uuid, 36);
                SqlSupport.setString(ps, 5, name, 16);
                ps.setLong(6, timeMs);
                ps.setInt(7, finished ? 1 : 0);
                ps.setString(8, when.toString());
                ps.executeUpdate();
            }
        });
    }

    public void insertMatch(String plugin, String gametype, String arena, String uuid, String name,
                            String result, Long score, Integer playerCount, Long durationMs, LocalDateTime when) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection();
                 PreparedStatement ps = c.prepareStatement("""
                     INSERT INTO plugin_matches (plugin, gametype, arena, player_uuid, player_name,
                                                 result, score, player_count, duration_ms, timestamp)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")) {
                SqlSupport.setString(ps, 1, plugin, 48);
                SqlSupport.setString(ps, 2, gametype, 48);
                SqlSupport.setString(ps, 3, arena, 64);
                SqlSupport.setString(ps, 4, uuid, 36);
                SqlSupport.setString(ps, 5, name, 16);
                SqlSupport.setString(ps, 6, result, 8);
                SqlSupport.setLong(ps, 7, score);
                SqlSupport.setInt(ps, 8, playerCount);
                SqlSupport.setLong(ps, 9, durationMs);
                ps.setString(10, when.toString());
                ps.executeUpdate();
            }
        });
    }

    /** Something that happened: {@code amount} is added to what the player has. */
    public void addValue(String plugin, String gametype, String uuid, String name, String key,
                         long amount, LocalDateTime when) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {
                insertValue(c, plugin, gametype, uuid, name, key, amount, KIND_EVENT, when);
            }
        });
    }

    /**
     * A total as a plugin keeps it (wins so far, level...). The first time only the total is
     * remembered; after that, whatever the total grew by is stored as an event at that moment.
     * A total that dropped (a reset) just becomes the new starting point.
     */
    public void recordTotal(String plugin, String gametype, String uuid, String name, String key,
                            long total, LocalDateTime when) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {
                Long base = readBase(c, plugin, gametype, uuid, key);
                if (base == null) {
                    insertValue(c, plugin, gametype, uuid, name, key, total, KIND_BASE, when);
                } else if (total > base) {
                    insertValue(c, plugin, gametype, uuid, name, key, total - base, KIND_EVENT, when);
                    updateBase(c, plugin, gametype, uuid, key, total, when);
                } else if (total < base) {
                    updateBase(c, plugin, gametype, uuid, key, total, when);
                }
            }
        });
    }

    /**
     * A best result (highest score, fastest time...). Stored as an event only when it beats the
     * best known so far, so a period shows the best it brought.
     */
    public void recordBest(String plugin, String gametype, String uuid, String name, String key,
                           long value, boolean higherIsBetter, LocalDateTime when) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {
                Long best = readBase(c, plugin, gametype, uuid, key);
                if (best == null) {
                    insertValue(c, plugin, gametype, uuid, name, key, value, KIND_BASE, when);
                    insertValue(c, plugin, gametype, uuid, name, key, value, KIND_EVENT, when);
                } else if (higherIsBetter ? value > best : value < best) {
                    updateBase(c, plugin, gametype, uuid, key, value, when);
                    insertValue(c, plugin, gametype, uuid, name, key, value, KIND_EVENT, when);
                }
            }
        });
    }

    /** Stores how a stat is shown. {@code labels} is "nl=Wins\nen=Wins". */
    public void upsertMeta(String plugin, String key, String aggregate, String unit, String labels) {
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {
                try (PreparedStatement del = c.prepareStatement(
                        "DELETE FROM plugin_stat_meta WHERE plugin = ? AND stat_key = ?")) {
                    SqlSupport.setString(del, 1, plugin, 48);
                    SqlSupport.setString(del, 2, key, 64);
                    del.executeUpdate();
                }
                try (PreparedStatement ins = c.prepareStatement(
                        "INSERT INTO plugin_stat_meta (plugin, stat_key, aggregate, unit, labels) VALUES (?, ?, ?, ?, ?)")) {
                    SqlSupport.setString(ins, 1, plugin, 48);
                    SqlSupport.setString(ins, 2, key, 64);
                    SqlSupport.setString(ins, 3, aggregate, 8);
                    SqlSupport.setString(ins, 4, unit, 16);
                    SqlSupport.setString(ins, 5, labels, 512);
                    ins.executeUpdate();
                }
            }
        });
    }

    // ------------------------------------------------------------------ reads

    /** Blocking: never call from the main thread. */
    public List<Meta> readMeta() throws SQLException {
        List<Meta> list = new ArrayList<>();
        try (Connection c = databaseManager.getDatabase().getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT plugin, stat_key, aggregate, unit, labels FROM plugin_stat_meta")) {
            while (rs.next()) {
                list.add(new Meta(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5)));
            }
        }
        return list;
    }

    // ------------------------------------------------------------------ helpers

    private Long readBase(Connection c, String plugin, String gametype, String uuid, String key) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT value FROM plugin_values
                WHERE plugin = ? AND gametype = ? AND player_uuid = ? AND stat_key = ? AND kind = 'BASE'""")) {
            SqlSupport.setString(ps, 1, plugin, 48);
            SqlSupport.setString(ps, 2, gametype, 48);
            SqlSupport.setString(ps, 3, uuid, 36);
            SqlSupport.setString(ps, 4, key, 64);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }

    private void updateBase(Connection c, String plugin, String gametype, String uuid, String key,
                            long value, LocalDateTime when) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE plugin_values SET value = ?, timestamp = ?
                WHERE plugin = ? AND gametype = ? AND player_uuid = ? AND stat_key = ? AND kind = 'BASE'""")) {
            ps.setLong(1, value);
            ps.setString(2, when.toString());
            SqlSupport.setString(ps, 3, plugin, 48);
            SqlSupport.setString(ps, 4, gametype, 48);
            SqlSupport.setString(ps, 5, uuid, 36);
            SqlSupport.setString(ps, 6, key, 64);
            ps.executeUpdate();
        }
    }

    private void insertValue(Connection c, String plugin, String gametype, String uuid, String name,
                             String key, long value, String kind, LocalDateTime when) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO plugin_values (plugin, gametype, player_uuid, player_name, stat_key, value, kind, timestamp)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")) {
            SqlSupport.setString(ps, 1, plugin, 48);
            SqlSupport.setString(ps, 2, gametype, 48);
            SqlSupport.setString(ps, 3, uuid, 36);
            SqlSupport.setString(ps, 4, name, 16);
            SqlSupport.setString(ps, 5, key, 64);
            ps.setLong(6, value);
            SqlSupport.setString(ps, 7, kind, 8);
            ps.setString(8, when.toString());
            ps.executeUpdate();
        }
    }
}
