package dev.svmarvinthepa.statsviewer.core.repository;

import dev.svmarvinthepa.statsviewer.core.database.DatabaseManager;
import dev.svmarvinthepa.statsviewer.core.database.SqlSupport;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads for the Wrapped, and the one table it owns.
 * <p>
 * {@code player_wrapped_links} holds one secret token per player (and one for the server)
 * per year. The web page of a player is stored under that token, so a page cannot be found
 * by guessing a name or UUID, only by someone who was given the link.
 * <p>
 * Everything here runs on the calling thread and must not be called from the main thread.
 */
public class WrappedRepository {

    public static final String TABLE = "player_wrapped_links";
    public static final String SERVER_OWNER = "server";

    private static final String SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_wrapped_links (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            owner TEXT,
            year INTEGER,
            token TEXT,
            created_at TEXT
        );
    """;

    private static final String MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_wrapped_links (
            id INT AUTO_INCREMENT PRIMARY KEY,
            owner VARCHAR(36),
            year INT,
            token VARCHAR(40),
            created_at DATETIME
        );
    """;

    private static final String TOKEN_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int TOKEN_LENGTH = 20;
    private static final Pattern NAMED = Pattern.compile(":(from|to|year)\\b");

    private final DatabaseManager databaseManager;
    private final SecureRandom random = new SecureRandom();

    public WrappedRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /** Receives the rows of a query that returns (player, key, value). */
    @FunctionalInterface
    public interface RowSink {
        void row(String player, String key, long value);
    }

    public boolean ensureTable() {
        return SqlSupport.createTable(databaseManager, TABLE, SQLITE_DDL, MARIADB_DDL, "owner", "token");
    }

    /**
     * Runs a query that returns three columns: player, key and value. {@code :from}, {@code :to}
     * and {@code :year} in the SQL are replaced by the values in {@code named}.
     */
    public void query(String sql, Map<String, Object> named, RowSink sink) throws SQLException {
        List<Object> values = new ArrayList<>();
        Matcher m = NAMED.matcher(sql);
        while (m.find()) values.add(named.get(m.group(1)));
        String prepared = NAMED.matcher(sql).replaceAll("?");

        try (Connection c = databaseManager.getDatabase().getConnection();
             PreparedStatement ps = c.prepareStatement(prepared)) {

            for (int i = 0; i < values.size(); i++) {
                Object v = values.get(i);
                if (v instanceof Integer n) ps.setInt(i + 1, n);
                else ps.setString(i + 1, String.valueOf(v));
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String player = rs.getString(1);
                    if (player == null) continue;
                    sink.row(player, rs.getString(2), rs.getLong(3));
                }
            }
        }
    }

    /** Receives the rows of a query with several key columns: (player, key1, key2..., value). */
    @FunctionalInterface
    public interface KeyedSink {
        void row(String player, String[] keys, long value);
    }

    /**
     * Like {@link #query}, but the first column is the player, the last column the value and
     * every column in between a key (null keys become "unknown").
     */
    public void queryKeyed(String sql, Map<String, Object> named, KeyedSink sink) throws SQLException {
        List<Object> values = new ArrayList<>();
        Matcher m = NAMED.matcher(sql);
        while (m.find()) values.add(named.get(m.group(1)));
        String prepared = NAMED.matcher(sql).replaceAll("?");

        try (Connection c = databaseManager.getDatabase().getConnection();
             PreparedStatement ps = c.prepareStatement(prepared)) {

            for (int i = 0; i < values.size(); i++) {
                Object v = values.get(i);
                if (v instanceof Integer n) ps.setInt(i + 1, n);
                else ps.setString(i + 1, String.valueOf(v));
            }

            try (ResultSet rs = ps.executeQuery()) {
                int columns = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    String player = rs.getString(1);
                    if (player == null) continue;
                    String[] keys = new String[columns - 2];
                    for (int i = 0; i < keys.length; i++) {
                        String key = rs.getString(i + 2);
                        keys[i] = key == null ? "unknown" : key;
                    }
                    sink.row(player, keys, rs.getLong(columns));
                }
            }
        }
    }

    /** (plugin, key, aggregate, unit, labels) of every registered plugin stat. */
    public List<String[]> readStatMeta() throws SQLException {
        List<String[]> list = new ArrayList<>();
        try (Connection c = databaseManager.getDatabase().getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT plugin, stat_key, aggregate, unit, labels FROM plugin_stat_meta");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new String[]{rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5)});
            }
        }
        return list;
    }

    /** The token of an owner (a player UUID or {@link #SERVER_OWNER}) for a year; made when missing. */
    public synchronized String tokenFor(String owner, int year) throws SQLException {
        try (Connection c = databaseManager.getDatabase().getConnection()) {

            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT token FROM player_wrapped_links WHERE owner = ? AND year = ?")) {
                ps.setString(1, owner);
                ps.setInt(2, year);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getString(1);
                }
            }

            String token = newToken();
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO player_wrapped_links (owner, year, token, created_at) VALUES (?, ?, ?, ?)")) {
                ps.setString(1, owner);
                ps.setInt(2, year);
                ps.setString(3, token);
                ps.setString(4, LocalDateTime.now().toString());
                ps.executeUpdate();
            }
            return token;
        }
    }

    private String newToken() {
        StringBuilder sb = new StringBuilder(TOKEN_LENGTH);
        for (int i = 0; i < TOKEN_LENGTH; i++) {
            sb.append(TOKEN_ALPHABET.charAt(random.nextInt(TOKEN_ALPHABET.length())));
        }
        return sb.toString();
    }
}
