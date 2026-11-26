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
 *   <li>{@code player_enchanting}: one row per item a player enchanted, with the method,
 *       the experience it cost and where it happened;</li>
 *   <li>{@code player_enchanting_enchantments}: the enchantments that item ended up with,
 *       one row each, pointing to the first table through {@code enchanted_item_id}.</li>
 * </ul>
 * Both are written in one transaction, so a row never exists without its enchantments.
 */
public class EnchantingRepository {

    public static final String ITEM_TABLE = "player_enchanting";
    public static final String ENCHANTMENT_TABLE = "player_enchanting_enchantments";

    private static final String ITEM_SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_enchanting (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            player_uuid TEXT,
            player_name TEXT,
            enchantment_method TEXT,
            item_type TEXT,
            table_slot INTEGER,
            level_offer INTEGER,
            anvil_second_item TEXT,
            renamed INTEGER,
            xp_level_before INTEGER,
            xp_level_after INTEGER,
            xp_levels_spent INTEGER,
            xp_points_spent INTEGER,
            world TEXT,
            gamemode TEXT,
            biome TEXT,
            weather TEXT,
            time_of_day TEXT,
            x INTEGER,
            y INTEGER,
            z INTEGER,
            timestamp TEXT
        );
    """;

    private static final String ITEM_MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_enchanting (
            id INT AUTO_INCREMENT PRIMARY KEY,
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            enchantment_method VARCHAR(16),
            item_type VARCHAR(64),
            table_slot INT,
            level_offer INT,
            anvil_second_item VARCHAR(64),
            renamed TINYINT(1),
            xp_level_before INT,
            xp_level_after INT,
            xp_levels_spent INT,
            xp_points_spent INT,
            world VARCHAR(64),
            gamemode VARCHAR(32),
            biome VARCHAR(64),
            weather VARCHAR(16),
            time_of_day VARCHAR(16),
            x INT,
            y INT,
            z INT,
            timestamp DATETIME
        );
    """;

    private static final String ITEM_INSERT_SQL = """
        INSERT INTO player_enchanting (
            player_uuid, player_name, enchantment_method, item_type,
            table_slot, level_offer, anvil_second_item, renamed,
            xp_level_before, xp_level_after, xp_levels_spent, xp_points_spent,
            world, gamemode, biome, weather, time_of_day,
            x, y, z, timestamp
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    """;

    private static final String ENCHANTMENT_SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_enchanting_enchantments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            enchanted_item_id INTEGER,
            enchantment_type TEXT,
            enchantment_level INTEGER,
            previous_level INTEGER
        );
    """;

    private static final String ENCHANTMENT_MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_enchanting_enchantments (
            id INT AUTO_INCREMENT PRIMARY KEY,
            enchanted_item_id INT,
            enchantment_type VARCHAR(64),
            enchantment_level INT,
            previous_level INT
        );
    """;

    private static final String ENCHANTMENT_INSERT_SQL = """
        INSERT INTO player_enchanting_enchantments (
            enchanted_item_id, enchantment_type, enchantment_level, previous_level
        )
        VALUES (?, ?, ?, ?)
    """;

    private final DatabaseManager databaseManager;

    public EnchantingRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * One enchanted item. Fields that do not apply to the method are null:
     * table_slot and level_offer for ANVIL, anvil_second_item and renamed for TABLE.
     * {@code xpLevelsSpent} and {@code xpPointsSpent} are measured, not the offered level.
     */
    public record Entry(
            String playerUuid,
            String playerName,
            String method,
            String itemType,
            Integer tableSlot,
            Integer levelOffer,
            String anvilSecondItem,
            Boolean renamed,
            int xpLevelBefore,
            int xpLevelAfter,
            int xpLevelsSpent,
            int xpPointsSpent,
            String world,
            String gamemode,
            String biome,
            String weather,
            String timeOfDay,
            int x,
            int y,
            int z,
            LocalDateTime timestamp
    ) {}

    /**
     * One enchantment on the resulting item.
     *
     * @param previousLevel the level the item had before (0 when the enchantment is new),
     *                      so "added" is {@code enchantment_level > previous_level}
     */
    public record EnchantmentEntry(String type, int level, int previousLevel) {}

    /** Creates both tables when they do not exist yet. */
    public boolean ensureTables() {
        boolean items = SqlSupport.createTable(
                databaseManager, ITEM_TABLE, ITEM_SQLITE_DDL, ITEM_MARIADB_DDL,
                "player_uuid", "enchantment_method", "timestamp"
        );
        boolean enchantments = SqlSupport.createTable(
                databaseManager, ENCHANTMENT_TABLE, ENCHANTMENT_SQLITE_DDL, ENCHANTMENT_MARIADB_DDL,
                "enchanted_item_id", "enchantment_type"
        );
        return items && enchantments;
    }

    public void insert(Entry e, List<EnchantmentEntry> enchantments) {

        // 🔵 enqueue write task
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection()) {

                boolean autoCommit = c.getAutoCommit();
                c.setAutoCommit(false);

                try {
                    long itemId = insertItem(c, e);
                    insertEnchantments(c, itemId, enchantments);
                    c.commit();

                } catch (Exception ex) {
                    c.rollback();
                    throw ex;
                } finally {
                    c.setAutoCommit(autoCommit);
                }

            } catch (Exception ex) {
                // ⚠️ NO rethrow of the raw exception — worker must stay alive
                throw new RuntimeException("Failed to insert enchanting record", ex);
            }
        });
    }

    private long insertItem(Connection c, Entry e) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(ITEM_INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {

            int i = 1;
            SqlSupport.setString(ps, i++, e.playerUuid(), 36);
            SqlSupport.setString(ps, i++, e.playerName(), 16);
            SqlSupport.setString(ps, i++, e.method(), 16);
            SqlSupport.setString(ps, i++, e.itemType(), 64);
            SqlSupport.setInt(ps, i++, e.tableSlot());
            SqlSupport.setInt(ps, i++, e.levelOffer());
            SqlSupport.setString(ps, i++, e.anvilSecondItem(), 64);
            SqlSupport.setBool(ps, i++, e.renamed());
            ps.setInt(i++, e.xpLevelBefore());
            ps.setInt(i++, e.xpLevelAfter());
            ps.setInt(i++, e.xpLevelsSpent());
            ps.setInt(i++, e.xpPointsSpent());
            SqlSupport.setString(ps, i++, e.world(), 64);
            SqlSupport.setString(ps, i++, e.gamemode(), 32);
            SqlSupport.setString(ps, i++, e.biome(), 64);
            SqlSupport.setString(ps, i++, e.weather(), 16);
            SqlSupport.setString(ps, i++, e.timeOfDay(), 16);
            ps.setInt(i++, e.x());
            ps.setInt(i++, e.y());
            ps.setInt(i++, e.z());
            ps.setString(i, e.timestamp().toString());

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated id for the enchanted item");
                }
                return keys.getLong(1);
            }
        }
    }

    private void insertEnchantments(Connection c, long itemId, List<EnchantmentEntry> enchantments)
            throws SQLException {
        if (enchantments.isEmpty()) return;

        try (PreparedStatement ps = c.prepareStatement(ENCHANTMENT_INSERT_SQL)) {
            for (EnchantmentEntry enchantment : enchantments) {
                ps.setLong(1, itemId);
                SqlSupport.setString(ps, 2, enchantment.type(), 64);
                ps.setInt(3, enchantment.level());
                ps.setInt(4, enchantment.previousLevel());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
