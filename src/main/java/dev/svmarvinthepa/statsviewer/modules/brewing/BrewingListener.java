package dev.svmarvinthepa.statsviewer.modules.brewing;

import dev.svmarvinthepa.statsviewer.core.repository.BrewingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import dev.svmarvinthepa.statsviewer.core.util.EventConditions;
import dev.svmarvinthepa.statsviewer.modules.brewing.BrewResponsibility.Actor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.BrewerInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Registers completed brewing cycles.
 * <p>
 * <b>When:</b> {@link BrewEvent} fires once per completed cycle, before the result is put
 * in the stand. At that moment the bottle slots still hold the input potions and
 * {@code getResults()} holds what they become, so both sides are available in one event.
 * One event per cycle also means no double registration. Cancelled brews are ignored.
 * There is no scanning of stands: everything hangs off events.
 * <p>
 * <b>Who:</b> see {@link BrewResponsibility}. A player is only linked to a cycle when they
 * put something into the stand just before that cycle started; hoppers and redstone give
 * no player (null). Only the last placement per stand is remembered, in memory, bounded.
 * <p>
 * <b>What:</b> only bottles that were actually brewed count. A bottle the ingredient did
 * not change stays in the stand unchanged and is left out. The ingredient is stored with
 * amount 1: a cycle consumes one.
 */
public class BrewingListener implements Listener {

    private static final int BOTTLE_SLOTS = 3;

    private final BrewingRepository repository;
    private final boolean requirePlayer;
    private final BrewResponsibility<StandKey> responsibility = new BrewResponsibility<>();

    /**
     * @param requirePlayer when true, a cycle that cannot be linked to a player (hopper,
     *                      unknown, started before a restart) is not registered
     */
    public BrewingListener(BrewingRepository repository, boolean requirePlayer) {
        this.repository = repository;
        this.requirePlayer = requirePlayer;
    }

    private record StandKey(UUID world, int x, int y, int z) {
        static StandKey of(Block block) {
            return new StandKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        static StandKey of(Location location) {
            return new StandKey(location.getWorld().getUID(),
                    location.getBlockX(), location.getBlockY(), location.getBlockZ());
        }
    }

    // ----------------------------------------------------------------------------------
    // Who: remember the last player who put something in a stand
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        try {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (!(event.getView().getTopInventory() instanceof BrewerInventory stand)) return;
            if (!placesIntoStand(event, player, stand)) return;

            remember(player, stand);
        } catch (Exception e) {
            DebugLogger.error("Brewing responsibility failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        try {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (!(event.getView().getTopInventory() instanceof BrewerInventory stand)) return;

            int size = stand.getSize();
            for (int slot : event.getRawSlots()) {
                if (slot < size) {
                    remember(player, stand);
                    return;
                }
            }
        } catch (Exception e) {
            DebugLogger.error("Brewing responsibility failed", e);
        }
    }

    /** True for clicks that move an item into the stand; taking items out does not count. */
    private static boolean placesIntoStand(InventoryClickEvent event, Player player, BrewerInventory stand) {
        int size = stand.getSize();

        return switch (event.getAction()) {
            case PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR ->
                    event.getRawSlot() >= 0 && event.getRawSlot() < size;

            // Shift-click from the player's own inventory into the stand.
            case MOVE_TO_OTHER_INVENTORY ->
                    event.getClickedInventory() != null && event.getClickedInventory() != stand
                            && !isEmpty(event.getCurrentItem());

            // Number key or offhand swap onto a stand slot, with something in that hand slot.
            case HOTBAR_SWAP -> {
                if (event.getRawSlot() < 0 || event.getRawSlot() >= size) yield false;
                int button = event.getHotbarButton();
                ItemStack held = button >= 0
                        ? player.getInventory().getItem(button)
                        : player.getInventory().getItemInOffHand();
                yield !isEmpty(held);
            }
            default -> false;
        };
    }

    private void remember(Player player, BrewerInventory stand) {
        Location location = stand.getLocation();
        if (location == null || location.getWorld() == null) return;

        responsibility.placed(
                StandKey.of(location),
                new Actor(player.getUniqueId().toString(), player.getName(), EventConditions.gamemodeOf(player)),
                System.currentTimeMillis()
        );
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStart(BrewingStartEvent event) {
        try {
            responsibility.started(StandKey.of(event.getBlock()), System.currentTimeMillis());
        } catch (Exception e) {
            DebugLogger.error("Brewing responsibility failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStandBroken(BlockBreakEvent event) {
        if (event.getBlock().getType() == Material.BREWING_STAND) {
            responsibility.forget(StandKey.of(event.getBlock()));
        }
    }

    // ----------------------------------------------------------------------------------
    // What: a completed cycle
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        try {
            Block block = event.getBlock();
            BrewerInventory contents = event.getContents();
            List<ItemStack> results = event.getResults();

            Map<String, BrewingRepository.Item> items = new LinkedHashMap<>();
            int produced = 0;

            for (int slot = 0; slot < BOTTLE_SLOTS && slot < results.size(); slot++) {
                ItemStack input = contents.getItem(slot);
                ItemStack result = results.get(slot);

                if (isEmpty(input) || isEmpty(result)) continue;
                if (input.isSimilar(result)) continue; // not changed by this ingredient

                add(items, describe(input, BrewingRepository.INPUT_POTION));
                add(items, describe(result, BrewingRepository.RESULT_POTION));
                produced += Math.max(1, result.getAmount());
            }
            if (produced == 0) return;

            ItemStack ingredient = contents.getIngredient();
            if (!isEmpty(ingredient)) {
                add(items, new BrewingRepository.Item(
                        ingredient.getType().name(), 1, BrewingRepository.INGREDIENT, null, null));
            }

            Actor actor = responsibility.finished(StandKey.of(block));
            if (actor == null && requirePlayer) return;

            Location where = block.getLocation();
            EventConditions conditions = EventConditions.capture(where, actor != null ? actor.gamemode() : null);

            repository.insert(new BrewingRepository.Entry(
                    actor != null ? actor.uuid() : null,
                    actor != null ? actor.name() : null,
                    standId(block),
                    conditions.world(), conditions.gamemode(), conditions.biome(),
                    conditions.weather(), conditions.timeOfDay(),
                    block.getX(), block.getY(), block.getZ(),
                    produced, LocalDateTime.now()
            ), new ArrayList<>(items.values()));

        } catch (Exception e) {
            DebugLogger.error("Brewing registration failed", e);
        }
    }

    /** A stand has no id of its own; its position is stable for as long as the stand exists. */
    private static String standId(Block block) {
        return block.getWorld().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    /** One potion (or the like) as stored: material, base potion type and effects. */
    private static BrewingRepository.Item describe(ItemStack item, String role) {
        String potionType = null;
        String effects = null;

        ItemMeta meta = item.getItemMeta();
        if (meta instanceof PotionMeta potion) {
            PotionType base = potion.getBasePotionType();
            if (base != null) potionType = base.getKey().getKey();

            List<PotionEffect> all = potion.getAllEffects();
            if (!all.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (PotionEffect effect : all) {
                    if (sb.length() > 0) sb.append(';');
                    sb.append(effect.getType().getKey().getKey())
                      .append(':').append(effect.getDuration())
                      .append(':').append(effect.getAmplifier());
                }
                effects = sb.toString();
            }
        }
        return new BrewingRepository.Item(item.getType().name(), Math.max(1, item.getAmount()), role, potionType, effects);
    }

    /** Identical items of the same role are added together into one row. */
    private static void add(Map<String, BrewingRepository.Item> items, BrewingRepository.Item item) {
        String key = item.role() + '|' + item.itemType() + '|' + item.potionType() + '|' + item.potionEffects();
        items.merge(key, item, (a, b) -> new BrewingRepository.Item(
                a.itemType(), a.amount() + b.amount(), a.role(), a.potionType(), a.potionEffects()));
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
