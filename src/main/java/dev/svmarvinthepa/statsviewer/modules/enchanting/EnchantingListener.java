package dev.svmarvinthepa.statsviewer.modules.enchanting;

import dev.svmarvinthepa.statsviewer.core.repository.EnchantingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import dev.svmarvinthepa.statsviewer.core.util.EventConditions;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Registers enchanting through the enchanting table and the anvil.
 * <p>
 * Experience is measured, not read from the offer: the level shown on an enchanting
 * table button is a requirement, while the levels actually taken are 1, 2 or 3 (plus
 * lapis). The server deducts experience after the event, so the player is compared
 * before the action and one tick later.
 * <p>
 * An anvil action only counts when the result has an enchantment the first item lacks
 * (or at a higher level). Renaming, repairing and merging without a new enchantment
 * are ignored.
 */
public class EnchantingListener implements Listener {

    private static final int ANVIL_RESULT_SLOT = 2;

    private final Plugin plugin;
    private final EnchantingRepository repository;

    public EnchantingListener(Plugin plugin, EnchantingRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    // ----------------------------------------------------------------------------------
    // Enchanting table
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTable(EnchantItemEvent event) {
        try {
            Player player = event.getEnchanter();
            Map<String, Integer> added = new HashMap<>();
            for (Map.Entry<Enchantment, Integer> e : event.getEnchantsToAdd().entrySet()) {
                added.put(keyOf(e.getKey()), e.getValue());
            }
            if (added.isEmpty()) return;

            Material material = event.getItem().getType();
            String itemType = (material == Material.BOOK ? Material.ENCHANTED_BOOK : material).name();

            int slot = event.whichButton() + 1;
            int offer = event.getExpLevelCost();
            Location where = event.getEnchantBlock().getLocation().add(0.5, 0.5, 0.5);
            EventConditions conditions = EventConditions.capture(player, where);

            int levelBefore = player.getLevel();
            float progressBefore = player.getExp();
            boolean creative = player.getGameMode() == GameMode.CREATIVE;
            int fallback = creative ? 0 : slot;
            LocalDateTime now = LocalDateTime.now();

            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    XpMath.Spent spent = measure(player, levelBefore, progressBefore, fallback);

                    repository.insert(new EnchantingRepository.Entry(
                            player.getUniqueId().toString(), player.getName(),
                            "TABLE", itemType, slot, offer, null, null,
                            spent.levelBefore(), spent.levelAfter(), spent.levels(), spent.points(),
                            conditions.world(), conditions.gamemode(), conditions.biome(),
                            conditions.weather(), conditions.timeOfDay(),
                            where.getBlockX(), where.getBlockY(), where.getBlockZ(), now
                    ), toEntries(EnchantDiff.changes(Map.of(), added)));
                } catch (Exception e) {
                    DebugLogger.error("Enchanting registration failed", e);
                }
            });
        } catch (Exception e) {
            DebugLogger.error("Enchanting registration failed", e);
        }
    }

    // ----------------------------------------------------------------------------------
    // Anvil
    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnvil(InventoryClickEvent event) {
        try {
            if (event.getRawSlot() != ANVIL_RESULT_SLOT) return;
            if (!(event.getView().getTopInventory() instanceof AnvilInventory anvil)) return;
            HumanEntity clicker = event.getWhoClicked();
            if (!(clicker instanceof Player player)) return;

            ItemStack first = anvil.getItem(0);
            ItemStack second = anvil.getItem(1);
            ItemStack result = anvil.getItem(ANVIL_RESULT_SLOT);
            if (isEmpty(first) || isEmpty(result)) return;

            Map<String, Integer> before = enchantmentsOf(first);
            Map<String, Integer> after = enchantmentsOf(result);
            if (!EnchantDiff.addsEnchantment(before, after)) return;

            String itemType = result.getType().name();
            String secondType = isEmpty(second) ? null : second.getType().name();
            boolean renamed = !Objects.equals(nameOf(first), nameOf(result));

            Location where = anvil.getLocation() != null ? anvil.getLocation() : player.getLocation();
            EventConditions conditions = EventConditions.capture(player, where);

            int levelBefore = player.getLevel();
            float progressBefore = player.getExp();
            boolean creative = player.getGameMode() == GameMode.CREATIVE;
            LocalDateTime now = LocalDateTime.now();
            List<EnchantDiff.Change> changes = EnchantDiff.changes(before, after);

            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    if (!player.isOnline()) return;

                    XpMath.Spent spent = measure(player, levelBefore, progressBefore, 0);

                    // The click only counts when the result was really taken.
                    boolean taken = creative ? isEmpty(anvil.getItem(0)) : spent.points() > 0;
                    if (!taken) return;

                    repository.insert(new EnchantingRepository.Entry(
                            player.getUniqueId().toString(), player.getName(),
                            "ANVIL", itemType, null, null, secondType, renamed,
                            spent.levelBefore(), spent.levelAfter(), spent.levels(), spent.points(),
                            conditions.world(), conditions.gamemode(), conditions.biome(),
                            conditions.weather(), conditions.timeOfDay(),
                            where.getBlockX(), where.getBlockY(), where.getBlockZ(), now
                    ), toEntries(changes));
                } catch (Exception e) {
                    DebugLogger.error("Enchanting registration failed", e);
                }
            });
        } catch (Exception e) {
            DebugLogger.error("Enchanting registration failed", e);
        }
    }

    // ----------------------------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------------------------

    private static XpMath.Spent measure(Player player, int levelBefore, float progressBefore, int fallback) {
        // Offline: nothing to compare with, so report what was known before.
        if (!player.isOnline()) {
            return new XpMath.Spent(levelBefore, levelBefore, fallback, 0);
        }
        return XpMath.measure(levelBefore, progressBefore, player.getLevel(), player.getExp(), fallback);
    }

    private static List<EnchantingRepository.EnchantmentEntry> toEntries(List<EnchantDiff.Change> changes) {
        List<EnchantingRepository.EnchantmentEntry> entries = new ArrayList<>();
        for (EnchantDiff.Change c : changes) {
            entries.add(new EnchantingRepository.EnchantmentEntry(c.type(), c.level(), c.previousLevel()));
        }
        return entries;
    }

    /** Enchantments of an item; books keep theirs as stored enchantments. */
    private static Map<String, Integer> enchantmentsOf(ItemStack item) {
        Map<String, Integer> result = new HashMap<>();
        if (isEmpty(item)) return result;

        Map<Enchantment, Integer> source = item.getEnchantments();
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof EnchantmentStorageMeta storage) {
            source = storage.getStoredEnchants();
        }
        for (Map.Entry<Enchantment, Integer> e : source.entrySet()) {
            result.put(keyOf(e.getKey()), e.getValue());
        }
        return result;
    }

    private static Object nameOf(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta == null ? null : meta.displayName();
    }

    /** "sharpness" for vanilla, the full key ("namespace:name") for enchantments from other plugins. */
    private static String keyOf(Enchantment enchantment) {
        var key = enchantment.getKey();
        return "minecraft".equals(key.getNamespace()) ? key.getKey() : key.toString();
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
