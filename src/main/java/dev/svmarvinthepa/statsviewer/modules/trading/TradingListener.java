package dev.svmarvinthepa.statsviewer.modules.trading;

import dev.svmarvinthepa.statsviewer.core.repository.TradingRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import dev.svmarvinthepa.statsviewer.core.util.EventConditions;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Registers completed trades with villagers and wandering traders.
 * <p>
 * <b>Event:</b> {@link PlayerTradeEvent} is called when a player trades with a villager or
 * wandering trader, once per executed trade (shift-clicking several trades at once gives one
 * event per trade, each a real transaction). Opening the trade screen or selecting a trade
 * does not call it. Its parent {@code PlayerPurchaseEvent} is for plugin-made merchant
 * screens and also receives this event, so it is deliberately <i>not</i> handled: that would
 * register every trade twice. Cancelled trades are ignored.
 * <p>
 * <b>Prices:</b> the first input is read with {@code getAdjustedIngredient1()}, which is the
 * amount the player actually paid after demand, reputation and discounts. The second input
 * has no adjustment. Vanilla trades have at most two inputs.
 * <p>
 * <b>Emeralds:</b> only the item {@code EMERALD} is counted (not emerald blocks): spent when
 * it is an input, received when it is the result.
 */
public class TradingListener implements Listener {

    private final TradingRepository repository;

    public TradingListener(TradingRepository repository) {
        this.repository = repository;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        try {
            Player player = event.getPlayer();
            AbstractVillager merchant = event.getMerchant();
            MerchantRecipe trade = event.getTrade();

            ItemStack result = trade.getResult();
            if (result.getType().isAir()) return;

            // Inputs: the first as actually paid, the second as listed.
            List<ItemStack> ingredients = trade.getIngredients();
            ItemStack first = ingredients.size() > 0 ? ingredients.get(0) : null;
            ItemStack second = ingredients.size() > 1 ? ingredients.get(1) : null;
            ItemStack paidFirst = trade.getAdjustedIngredient1();

            Integer amountFirst = null;
            if (!isEmpty(first)) {
                amountFirst = paidFirst != null ? paidFirst.getAmount() : first.getAmount();
            }
            Integer amountSecond = isEmpty(second) ? null : second.getAmount();

            int emeraldsSpent = 0;
            if (!isEmpty(first) && first.getType() == Material.EMERALD && amountFirst != null) {
                emeraldsSpent += amountFirst;
            }
            if (!isEmpty(second) && second.getType() == Material.EMERALD && amountSecond != null) {
                emeraldsSpent += amountSecond;
            }
            int emeraldsReceived = result.getType() == Material.EMERALD ? result.getAmount() : 0;

            // Profession and level at the moment of trading (a wandering trader has neither).
            String merchantType = "VILLAGER";
            String profession = null;
            Integer level = null;
            if (merchant instanceof Villager villager) {
                profession = villager.getProfession().getKey().getKey();
                level = villager.getVillagerLevel();
            } else if (merchant instanceof WanderingTrader) {
                merchantType = "WANDERING_TRADER";
            }

            Location where = merchant.getLocation();
            EventConditions conditions = EventConditions.capture(player, where);

            repository.insert(new TradingRepository.Entry(
                    player.getUniqueId().toString(), player.getName(), merchantType,
                    merchant.getUniqueId().toString(), profession, level,
                    isEmpty(first) ? null : first.getType().name(), amountFirst,
                    isEmpty(second) ? null : second.getType().name(), amountSecond,
                    result.getType().name(), Math.max(1, result.getAmount()), enchantmentsOf(result),
                    emeraldsSpent, emeraldsReceived,
                    conditions.world(), conditions.gamemode(), conditions.biome(),
                    conditions.weather(), conditions.timeOfDay(),
                    where.getBlockX(), where.getBlockY(), where.getBlockZ(),
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            DebugLogger.error("Trading registration failed", e);
        }
    }

    /** "mending:1;unbreaking:3" for an enchanted item or book, null when it has none. */
    private static String enchantmentsOf(ItemStack item) {
        Map<Enchantment, Integer> source = item.getEnchantments();
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof EnchantmentStorageMeta storage) {
            source = storage.getStoredEnchants();
        }
        if (source.isEmpty()) return null;

        Map<String, Integer> sorted = new TreeMap<>();
        for (Map.Entry<Enchantment, Integer> e : source.entrySet()) {
            var key = e.getKey().getKey();
            sorted.put("minecraft".equals(key.getNamespace()) ? key.getKey() : key.toString(), e.getValue());
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : sorted.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }
}
