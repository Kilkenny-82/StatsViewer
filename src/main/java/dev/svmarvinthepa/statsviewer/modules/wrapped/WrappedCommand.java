package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.core.StatsViewerPlugin;
import dev.svmarvinthepa.statsviewer.core.repository.WrappedRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /wrapped [book|web|server|serverweb] [jaar]  and  /wrapped generate [jaar] (admin).
 * Database work runs asynchronously; items and messages are handed back on the main thread.
 */
public class WrappedCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN = "statsviewer.wrapped.admin";

    private final StatsViewerPlugin plugin;
    private final WrappedService service;

    public WrappedCommand(StatsViewerPlugin plugin, WrappedService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "book";
        Integer yearArg = args.length > 1 ? parseYear(args[1]) : null;
        if (args.length > 1 && yearArg == null) {
            msg(sender, "Ongeldig jaar: " + args[1], NamedTextColor.RED);
            return true;
        }
        int year = yearArg != null ? yearArg : defaultYear();
        boolean admin = sender.hasPermission(ADMIN);

        if (sub.equals("generate")) {
            if (!admin) {
                msg(sender, "Dit mag alleen een beheerder.", NamedTextColor.RED);
                return true;
            }
            msg(sender, "Wrapped " + year + " wordt gemaakt...", NamedTextColor.GRAY);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    int n = service.writeAll(year);
                    msg(sender, n + " pagina's geschreven naar plugins/StatsViewer/wrapped/", NamedTextColor.GREEN);
                } catch (Exception e) {
                    DebugLogger.error("Wrapped generate failed", e);
                    msg(sender, "Maken mislukt, zie de console.", NamedTextColor.RED);
                }
            });
            return true;
        }

        if (!List.of("book", "web", "server", "serverweb").contains(sub)) {
            msg(sender, "Gebruik: /wrapped [book|web|server|serverweb] [jaar]", NamedTextColor.YELLOW);
            return true;
        }

        if (!(sender instanceof Player player)) {
            msg(sender, "Dit commando is voor spelers.", NamedTextColor.RED);
            return true;
        }

        if (!admin && !available(year)) {
            msg(sender, "Wrapped " + year + " is nog niet beschikbaar, kom terug vanaf "
                    + plugin.getConfig().getString("wrapped.available-from", "12-01") + ".", NamedTextColor.YELLOW);
            return true;
        }

        msg(sender, "Je Wrapped wordt samengesteld...", NamedTextColor.GRAY);
        String uuid = player.getUniqueId().toString();
        boolean server = sub.startsWith("server");
        boolean web = sub.equals("web") || sub.equals("serverweb");

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (web) {
                    String token = service.writePage(year, server ? WrappedRepository.SERVER_OWNER : uuid);
                    String link = service.linkFor(token);
                    Bukkit.getScheduler().runTask(plugin, () -> sendLink(player, link));
                    return;
                }

                List<Slide> slides = server ? service.serverSlides(year) : service.playerSlides(year, uuid);
                if (slides.size() <= 2 && !server) {
                    msg(player, "Er is (nog) te weinig data voor " + year + " om een Wrapped te maken.", NamedTextColor.YELLOW);
                    return;
                }
                String title = (server ? "Server Wrapped " : "Wrapped ") + year;
                // Items must be created and given on the main thread.
                Bukkit.getScheduler().runTask(plugin, () -> give(player, BookFactory.create(title, "StatsViewer", slides)));
            } catch (Exception e) {
                DebugLogger.error("Wrapped failed", e);
                msg(player, "Er ging iets mis bij het maken van je Wrapped.", NamedTextColor.RED);
            }
        });
        return true;
    }

    private void give(Player player, ItemStack book) {
        var leftover = player.getInventory().addItem(book);
        leftover.values().forEach(i -> player.getWorld().dropItem(player.getLocation(), i));
        msg(player, leftover.isEmpty() ? "Je Wrapped-boek zit in je inventory." : "Inventory vol: je boek ligt op de grond.",
                NamedTextColor.GREEN);
    }

    private void sendLink(Player player, String link) {
        if (link == null) {
            player.sendMessage(Component.text("De webpagina is gemaakt, maar de beheerder heeft nog geen "
                    + "wrapped.web.public-url ingesteld.", NamedTextColor.YELLOW));
            return;
        }
        player.sendMessage(Component.text("Jouw Wrapped: ", NamedTextColor.GREEN)
                .append(Component.text(link, NamedTextColor.AQUA)
                        .clickEvent(ClickEvent.openUrl(link))));
        player.sendMessage(Component.text("Deel de link alleen met wie hem mag zien.", NamedTextColor.GRAY));
    }

    private void msg(CommandSender to, String text, NamedTextColor colour) {
        to.sendMessage(Component.text(text, colour));
    }

    private int defaultYear() {
        int configured = plugin.getConfig().getInt("wrapped.year", 0);
        return configured > 0 ? configured : LocalDate.now().getYear();
    }

    /** Past years are always available; the current year from the configured date. */
    private boolean available(int year) {
        if (year < LocalDate.now().getYear()) return true;
        String from = plugin.getConfig().getString("wrapped.available-from", "12-01");
        try {
            LocalDate start = LocalDate.parse(year + "-" + from);
            return !LocalDate.now().isBefore(start);
        } catch (Exception e) {
            return true;
        }
    }

    private Integer parseYear(String text) {
        try {
            int y = Integer.parseInt(text);
            return y >= 2000 && y <= 2200 ? y : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) return List.of();
        List<String> options = new ArrayList<>(List.of("book", "web", "server", "serverweb"));
        if (sender.hasPermission(ADMIN)) options.add("generate");
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(prefix)).toList();
    }
}
