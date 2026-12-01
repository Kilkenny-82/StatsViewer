package dev.svmarvinthepa.statsviewer.core.repository;

import dev.svmarvinthepa.statsviewer.core.database.DatabaseManager;
import dev.svmarvinthepa.statsviewer.core.database.SqlSupport;
import dev.svmarvinthepa.statsviewer.core.database.write.DbWriteQueue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDateTime;

/**
 * Table {@code player_cooking}: one row per finished cook (one input item turned into its
 * result) in a furnace, smoker, blast furnace, campfire or soul campfire.
 */
public class CookingRepository {

    public static final String TABLE = "player_cooking";

    private static final String SQLITE_DDL = """
        CREATE TABLE IF NOT EXISTS player_cooking (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            player_uuid TEXT,
            player_name TEXT,
            cooking_method TEXT,
            input_item TEXT,
            input_amount INTEGER,
            output_item TEXT,
            output_amount INTEGER,
            output_is_food INTEGER,
            fuel_item TEXT,
            cook_time_ticks INTEGER,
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
        CREATE TABLE IF NOT EXISTS player_cooking (
            id INT AUTO_INCREMENT PRIMARY KEY,
            player_uuid VARCHAR(36),
            player_name VARCHAR(16),
            cooking_method VARCHAR(16),
            input_item VARCHAR(64),
            input_amount INT,
            output_item VARCHAR(64),
            output_amount INT,
            output_is_food TINYINT(1),
            fuel_item VARCHAR(64),
            cook_time_ticks INT,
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
        INSERT INTO player_cooking (
            player_uuid, player_name, cooking_method,
            input_item, input_amount, output_item, output_amount, output_is_food,
            fuel_item, cook_time_ticks,
            world, gamemode, biome, weather, time_of_day,
            x, y, z, timestamp
        )
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    """;

    private final DatabaseManager databaseManager;

    public CookingRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * One finished cook.
     * <p>
     * {@code playerUuid}, {@code playerName} and {@code gamemode} are null when no player could
     * be identified (hopper, unknown). {@code fuelItem} is null for campfires and when unknown.
     * {@code cookTimeTicks} is the recipe's cooking time, null when the recipe is unknown.
     */
    public record Entry(
            String playerUuid,
            String playerName,
            String cookingMethod,
            String inputItem,
            int inputAmount,
            String outputItem,
            int outputAmount,
            boolean outputIsFood,
            String fuelItem,
            Integer cookTimeTicks,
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
                "player_uuid", "cooking_method", "output_item", "timestamp"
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
                SqlSupport.setString(ps, i++, e.cookingMethod(), 16);
                SqlSupport.setString(ps, i++, e.inputItem(), 64);
                ps.setInt(i++, e.inputAmount());
                SqlSupport.setString(ps, i++, e.outputItem(), 64);
                ps.setInt(i++, e.outputAmount());
                SqlSupport.setBool(ps, i++, e.outputIsFood());
                SqlSupport.setString(ps, i++, e.fuelItem(), 64);
                SqlSupport.setInt(ps, i++, e.cookTimeTicks());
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
                throw new RuntimeException("Failed to insert cooking record", ex);
            }
        });
    }
}
