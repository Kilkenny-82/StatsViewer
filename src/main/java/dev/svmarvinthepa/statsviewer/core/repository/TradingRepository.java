package dev.svmarvinthepa.statsviewer.core.repository;

import dev.svmarvinthepa.statsviewer.core.database.DatabaseManager;
import dev.svmarvinthepa.statsviewer.core.database.SqlSupport;
import dev.svmarvinthepa.statsviewer.core.database.write.DbWriteQueue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;

/**
 * Table {@code player_trading}: one row per completed trade with a villager or wandering
 * trader (one trade = one row, also when a player shift-clicks several trades at once).
 */
public class TradingRepository {

    public static final String TABLE = "player_trading";

    private static final String SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_trading (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            player_uuid TEXT,
            player_name TEXT,
            merchant_type TEXT,
            villager_uuid TEXT,
            villager_profession TEXT,
            villager_level INTEGER,
            item_given TEXT,
            amount_given INTEGER,
            item_given_2 TEXT,
            amount_given_2 INTEGER,
            item_received TEXT,
            amount_received INTEGER,
            received_enchantments TEXT,
            emeralds_spent INTEGER,
            emeralds_received INTEGER,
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

    private static final String MARIADB_DDL = """
        CREATE TABLE IF NOT EXISTS player_trading (
            id INT AUTO_INCREMENT PRIMARY KEY,
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            merchant_type VARCHAR(16),
            villager_uuid VARCHAR(36),
            villager_profession VARCHAR(32),
            villager_level INT,
            item_given VARCHAR(64),
            amount_given INT,
            item_given_2 VARCHAR(64),
            amount_given_2 INT,
            item_received VARCHAR(64),
            amount_received INT,
            received_enchantments VARCHAR(255),
            emeralds_spent INT,
            emeralds_received INT,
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

    private static final String INSERT_SQL = """
        INSERT INTO player_trading (
            player_uuid, player_name, merchant_type,
            villager_uuid, villager_profession, villager_level,
            item_given, amount_given, item_given_2, amount_given_2,
            item_received, amount_received, received_enchantments,
            emeralds_spent, emeralds_received,
            world, gamemode, biome, weather, time_of_day,
            x, y, z, timestamp
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    """;

    private final DatabaseManager databaseManager;

    public TradingRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * One completed trade.
     * <p>
     * {@code villagerProfession} and {@code villagerLevel} are null for a wandering trader.
     * {@code itemGiven2}/{@code amountGiven2} are null when the trade has one input item.
     * {@code receivedEnchantments} is {@code name:level;...} for enchanted items and books.
     */
    public record Entry(
            String playerUuid,
            String playerName,
            String merchantType,
            String villagerUuid,
            String villagerProfession,
            Integer villagerLevel,
            String itemGiven,
            Integer amountGiven,
            String itemGiven2,
            Integer amountGiven2,
            String itemReceived,
            int amountReceived,
            String receivedEnchantments,
            int emeraldsSpent,
            int emeraldsReceived,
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

    public boolean ensureTable() {
        return SqlSupport.createTable(
                databaseManager, TABLE, SQLITE_DDL, MARIADB_DDL,
                "player_uuid", "villager_uuid", "villager_profession", "item_received", "timestamp"
        );
    }

    public void insert(Entry e) {

        // 🔵 enqueue write task
        DbWriteQueue.submit(() -> {
            try (Connection c = databaseManager.getDatabase().getConnection();
                 PreparedStatement ps = c.prepareStatement(INSERT_SQL)) {

                int i = 1;
                SqlSupport.setString(ps, i++, e.playerUuid(), 36);
                SqlSupport.setString(ps, i++, e.playerName(), 16);
                SqlSupport.setString(ps, i++, e.merchantType(), 16);
                SqlSupport.setString(ps, i++, e.villagerUuid(), 36);
                SqlSupport.setString(ps, i++, e.villagerProfession(), 32);
                SqlSupport.setInt(ps, i++, e.villagerLevel());
                SqlSupport.setString(ps, i++, e.itemGiven(), 64);
                SqlSupport.setInt(ps, i++, e.amountGiven());
                SqlSupport.setString(ps, i++, e.itemGiven2(), 64);
                SqlSupport.setInt(ps, i++, e.amountGiven2());
                SqlSupport.setString(ps, i++, e.itemReceived(), 64);
                ps.setInt(i++, e.amountReceived());
                SqlSupport.setString(ps, i++, e.receivedEnchantments(), 255);
                ps.setInt(i++, e.emeraldsSpent());
                ps.setInt(i++, e.emeraldsReceived());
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

            } catch (Exception ex) {
                // ⚠️ NO rethrow of the raw exception — worker must stay alive
                throw new RuntimeException("Failed to insert trading record", ex);
            }
        });
    }
}
