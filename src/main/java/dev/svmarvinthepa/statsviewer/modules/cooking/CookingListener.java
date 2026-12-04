package dev.svmarvinthepa.statsviewer.modules.cooking;

import dev.svmarvinthepa.statsviewer.core.repository.CookingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import dev.svmarvinthepa.statsviewer.core.util.EventConditions;
import dev.svmarvinthepa.statsviewer.modules.cooking.CookingTracker.Actor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CampfireStartEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.FurnaceInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.CookingRecipe;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Registers finished cooking in furnaces, smokers, blast furnaces, campfires and soul
 * campfires.
 * <p>
 * <b>Which event:</b> {@link BlockCookEvent} is called when an item is cooked successfully in
 * a block. {@code FurnaceSmeltEvent} is a subclass of it, so a single handler on
 * {@code BlockCookEvent} receives furnace, smoker and blast furnace cooks and campfire cooks
 * alike, exactly once each. Listening to both would register furnace cooks twice, so this
 * class deliberately handles only the parent event. It fires once per finished item, not per
 * tick, and cancelled cooks are ignored.
 * <p>
 * <b>Who:</b> see {@link CookingTracker}. <b>Fuel:</b> the fuel item of the last
 * {@link FurnaceBurnEvent} of that stand (one event per fuel item burned, so cheap).
 * <b>Duration:</b> the cooking time of the recipe that was used.
 */
public class CookingListener implements Listener {

    private static final int FURNACE_INPUT_SLOT = 0;

    private final CookingRepository repository;
    private final boolean requirePlayer;
    private final CookingTracker<StandKey> tracker = new CookingTracker<>();

    /**
     * @param requirePlayer when true, a cook that cannot be linked to a player (hopper,
     *                      unknown, started before a restart) is not registered
     */
    public CookingListener(CookingRepository repository, boolean requirePlayer) {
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

    /** FURNACE, SMOKER, BLAST_FURNACE, CAMPFIRE or SOUL_CAMPFIRE; null for anything else. */
    private static String methodOf(Material type) {
        return switch (type) {
            case FURNACE -> "FURNACE";
            case SMOKER -> "SMOKER";
            case BLAST_FURNACE -> "BLAST_FURNACE";
            case CAMPFIRE -> "CAMPFIRE";
            case SOUL_CAMPFIRE -> "SOUL_CAMPFIRE";
            default -> null;
        };
    }

    private static boolean isCampfire(Material type) {
        return type == Material.CAMPFIRE || type == Material.SOUL_CAMPFIRE;
    }

    // ----------------------------------------------------------------------------------
    // Who: furnace-like stands
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        try {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (!(event.getView().getTopInventory() instanceof FurnaceInventory furnace)) return;

            Material placed = switch (event.getAction()) {
                case PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR ->
                        event.getRawSlot() == FURNACE_INPUT_SLOT ? typeOf(event.getCursor()) : null;

                // Shift-click from the player's own inventory: it ends up in the input or fuel slot.
                case MOVE_TO_OTHER_INVENTORY ->
                        event.getClickedInventory() != null && event.getClickedInventory() != furnace
                                ? typeOf(event.getCurrentItem()) : null;

                case HOTBAR_SWAP -> {
                    if (event.getRawSlot() != FURNACE_INPUT_SLOT) yield null;
                    int button = event.getHotbarButton();
                    yield typeOf(button >= 0
                            ? player.getInventory().getItem(button)
                            : player.getInventory().getItemInOffHand());
                }
                default -> null;
            };
            if (placed != null) claim(furnace, player, placed);

        } catch (Exception e) {
            DebugLogger.error("Cooking responsibility failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        try {
            if (!(event.getWhoClicked() instanceof Player player)) return;
            if (!(event.getView().getTopInventory() instanceof FurnaceInventory furnace)) return;
            if (!event.getRawSlots().contains(FURNACE_INPUT_SLOT)) return;

            Material placed = typeOf(event.getOldCursor());
            if (placed != null) claim(furnace, player, placed);

        } catch (Exception e) {
            DebugLogger.error("Cooking responsibility failed", e);
        }
    }

    private void claim(FurnaceInventory furnace, Player player, Material item) {
        Location location = furnace.getLocation();
        if (location == null || location.getWorld() == null) return;

        tracker.claimInput(StandKey.of(location), item.name(), actorOf(player), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFuel(FurnaceBurnEvent event) {
        try {
            ItemStack fuel = event.getFuel();
            if (fuel == null || fuel.getType().isAir()) return;

            tracker.fuelBurned(StandKey.of(event.getBlock()), fuel.getType().name());
        } catch (Exception e) {
            DebugLogger.error("Cooking fuel tracking failed", e);
        }
    }

    // ----------------------------------------------------------------------------------
    // Who: campfires
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        try {
            if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            if (event.useInteractedBlock() == Event.Result.DENY) return;

            Block block = event.getClickedBlock();
            ItemStack item = event.getItem();
            if (block == null || !isCampfire(block.getType()) || item == null || item.getType().isAir()) return;

            tracker.interacted(StandKey.of(block), item.getType().name(),
                    actorOf(event.getPlayer()), System.currentTimeMillis());
        } catch (Exception e) {
            DebugLogger.error("Cooking responsibility failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCampfireStart(CampfireStartEvent event) {
        try {
            tracker.cookStarted(StandKey.of(event.getBlock()),
                    event.getSource().getType().name(), System.currentTimeMillis());
        } catch (Exception e) {
            DebugLogger.error("Cooking responsibility failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStandBroken(BlockBreakEvent event) {
        if (methodOf(event.getBlock().getType()) != null) {
            tracker.forget(StandKey.of(event.getBlock()));
        }
    }

    // ----------------------------------------------------------------------------------
    // What: a finished cook
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCook(BlockCookEvent event) {
        try {
            Block block = event.getBlock();
            String method = methodOf(block.getType());
            if (method == null) return;

            ItemStack source = event.getSource();
            ItemStack result = event.getResult();
            if (source.getType().isAir() || result.getType().isAir()) return;

            StandKey key = StandKey.of(block);
            String input = source.getType().name();
            long now = System.currentTimeMillis();

            Actor actor;
            String fuel = null;
            if (isCampfire(block.getType())) {
                actor = tracker.campfireFinished(key, input, now);
            } else {
                actor = tracker.inputOwner(key, input, now);
                fuel = tracker.fuelOf(key);
            }

            if (actor == null && requirePlayer) return;

            CookingRecipe<?> recipe = event.getRecipe();
            Integer cookTime = recipe != null ? recipe.getCookingTime() : null;

            Location where = block.getLocation();
            EventConditions conditions = EventConditions.capture(where, actor != null ? actor.gamemode() : null);

            repository.insert(new CookingRepository.Entry(
                    actor != null ? actor.uuid() : null,
                    actor != null ? actor.name() : null,
                    method,
                    input, 1,                       // a cook always consumes one input item
                    result.getType().name(), Math.max(1, result.getAmount()),
                    result.getType().isEdible(),
                    fuel, cookTime,
                    conditions.world(), conditions.gamemode(), conditions.biome(),
                    conditions.weather(), conditions.timeOfDay(),
                    block.getX(), block.getY(), block.getZ(),
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            DebugLogger.error("Cooking registration failed", e);
        }
    }

    private static Actor actorOf(Player player) {
        return new Actor(player.getUniqueId().toString(), player.getName(), EventConditions.gamemodeOf(player));
    }

    private static Material typeOf(ItemStack item) {
        return item == null || item.getType().isAir() ? null : item.getType();
    }
}
