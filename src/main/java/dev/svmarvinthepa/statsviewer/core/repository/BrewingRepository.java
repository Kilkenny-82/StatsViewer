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
import java.util.List;

/**
 * Two tables:
 * <ul>
 *   <li>{@code player_brewing}: one row per completed brewing cycle;</li>
 *   <li>{@code player_brewing_items}: what went in and came out of that cycle, one row per
 *       kind of item and role, pointing to the first table through {@code brewing_event_id}.</li>
 * </ul>
 * Both are written in one transaction.
 */
public class BrewingRepository {

    public static final String EVENT_TABLE = "player_brewing";
    public static final String ITEM_TABLE = "player_brewing_items";

    private static final String EVENT_SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_brewing (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            player_uuid TEXT,
            player_name TEXT,
            brewing_stand_id TEXT,
            world TEXT,
            gamemode TEXT,
            biome TEXT,
            weather TEXT,
            time_of_day TEXT,
            x INTEGER,
            y INTEGER,
            z INTEGER,
            potions_produced INTEGER,
            timestamp TEXT
        );
    """;

    private static final String EVENT_MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_brewing (
            id INT AUTO_INCREMENT PRIMARY KEY,
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            brewing_stand_id VARCHAR(96),
            world VARCHAR(64),
            gamemode VARCHAR(32),
            biome VARCHAR(64),
            weather VARCHAR(16),
            time_of_day VARCHAR(16),
            x INT,
            y INT,
            z INT,
            potions_produced INT,
            timestamp DATETIME
        );
    """;

    private static final String EVENT_INSERT_SQL = """
        INSERT INTO player_brewing (
            player_uuid, player_name, brewing_stand_id,
            world, gamemode, biome, weather, time_of_day,
            x, y, z, potions_produced, timestamp
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    """;

    private static final String ITEM_SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_brewing_items (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            brewing_event_id INTEGER,
            item_type TEXT,
            amount INTEGER,
            item_role TEXT,
            potion_type TEXT,
            potion_effects TEXT
        );
    """;

    private static final String ITEM_MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_brewing_items (
            id INT AUTO_INCREMENT PRIMARY KEY,
            brewing_event_id INT,
            item_type VARCHAR(64),
            amount INT,
            item_role VARCHAR(16),
            potion_type VARCHAR(64),
            potion_effects VARCHAR(512)
        );
    """;

    private static final String ITEM_INSERT_SQL = """
        INSERT INTO player_brewing_items (
            brewing_event_id, item_type, amount, item_role, potion_type, potion_effects
        )
        VALUES (?, ?, ?, ?, ?, ?)
    """;

    public static final String INGREDIENT = "INGREDIENT";
    public static final String INPUT_POTION = "INPUT_POTION";
    public static final String RESULT_POTION = "RESULT_POTION";

    private final DatabaseManager databaseManager;

    public BrewingRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * One completed cycle. {@code playerUuid}, {@code playerName} and {@code gamemode}
     * are null when no player could be identified (automation, or unknown).
     */
    public record Entry(
            String playerUuid,
            String playerName,
            String brewingStandId,
            String world,
            String gamemode,
            String biome,
            String weather,
            String timeOfDay,
            int x,
            int y,
            int z,
            int potionsProduced,
            LocalDateTime timestamp
    ) {}

    /**
     * One kind of item in a cycle.
     *
     * @param itemType      material: NETHER_WART, POTION, SPLASH_POTION, LINGERING_POTION, ...
     * @param role          INGREDIENT, INPUT_POTION or RESULT_POTION
     * @param potionType    base potion ("awkward", "strong_healing"), null for non-potions
     * @param potionEffects effects as {@code key:durationTicks:amplifier;...}, null when none
     */
    public record Item(String itemType, int amount, String role, String potionType, String potionEffects) {}

    public boolean ensureTables() {
        boolean events = SqlSupport.createTable(
                databaseManager, EVENT_TABLE, EVENT_SQLITE_DDL, EVENT_MARIADB_DDL,
                "player_uuid", "world", "timestamp"
        );
        boolean items = SqlSupport.createTable(
                databaseManager, ITEM_TABLE, ITEM_SQLITE_DDL, ITEM_MARIADB_DDL,
                "brewing_event_id", "item_role", "item_type"
        );
        return events && items;
    }

    public void insert(Entry e, List<Item> items) {

        // 🔵 enqueue write task
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {

                boolean autoCommit = c.getAutoCommit();
                c.setAutoCommit(false);

                try {
                    long eventId = insertEvent(c, e);
                    insertItems(c, eventId, items);
                    c.commit();

                } catch (Exception ex) {
                    c.rollback();
                    throw ex;
                } finally {
                    c.setAutoCommit(autoCommit);
                }

            } catch (Exception ex) {
                // ⚠️ NO rethrow of the raw exception — worker must stay alive
                throw new RuntimeException("Failed to insert brewing record", ex);
            }
        });
    }

    private long insertEvent(Connection c, Entry e) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(EVENT_INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {

            int i = 1;
            SqlSupport.setString(ps, i++, e.playerUuid(), 36);
            SqlSupport.setString(ps, i++, e.playerName(), 16);
            SqlSupport.setString(ps, i++, e.brewingStandId(), 96);
            SqlSupport.setString(ps, i++, e.world(), 64);
            SqlSupport.setString(ps, i++, e.gamemode(), 32);
            SqlSupport.setString(ps, i++, e.biome(), 64);
            SqlSupport.setString(ps, i++, e.weather(), 16);
            SqlSupport.setString(ps, i++, e.timeOfDay(), 16);
            ps.setInt(i++, e.x());
            ps.setInt(i++, e.y());
            ps.setInt(i++, e.z());
            ps.setInt(i++, e.potionsProduced());
            ps.setString(i, e.timestamp().toString());

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated id for the brewing event");
                }
                return keys.getLong(1);
            }
        }
    }

    private void insertItems(Connection c, long eventId, List<Item> items) throws SQLException {
        if (items.isEmpty()) return;

        try (PreparedStatement ps = c.prepareStatement(ITEM_INSERT_SQL)) {
            for (Item item : items) {
                ps.setLong(1, eventId);
                SqlSupport.setString(ps, 2, item.itemType(), 64);
                ps.setInt(3, item.amount());
                SqlSupport.setString(ps, 4, item.role(), 16);
                SqlSupport.setString(ps, 5, item.potionType(), 64);
                SqlSupport.setString(ps, 6, item.potionEffects(), 512);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
