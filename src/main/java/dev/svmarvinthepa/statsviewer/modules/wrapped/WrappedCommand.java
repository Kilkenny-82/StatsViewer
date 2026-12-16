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
        Locale clientLocale = sender instanceof Player p ? p.locale() : null;
        boolean admin = sender.hasPermission(ADMIN);

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "book";

        // After the subcommand: a year (4 digits) and/or a language code, in any order.
        Integer yearArg = null;
        String languageArg = null;
        for (int i = 1; i < args.length; i++) {
            Integer y = parseYear(args[i]);
            if (y != null) yearArg = y;
            else if (service.isLanguage(args[i])) languageArg = args[i].toLowerCase(Locale.ROOT);
            else {
                msg(sender, service.lang(service.resolveLanguage(null, clientLocale)).get("msg.invalid_argument", args[i]),
                        NamedTextColor.RED);
                return true;
            }
        }
        // "/wrapped en" is a language, not a subcommand
        if (service.isLanguage(sub) && !List.of("book", "web", "server", "serverweb", "generate", "reload").contains(sub)) {
            languageArg = sub;
            sub = "book";
        }

        String language = service.resolveLanguage(languageArg, clientLocale);
        Lang lang = service.lang(language);
        int year = yearArg != null ? yearArg : defaultYear();

        if (sub.equals("reload")) {
            if (!admin) {
                msg(sender, lang.get("msg.admin_only"), NamedTextColor.RED);
                return true;
            }
            service.reloadLanguages();
            msg(sender, lang.get("msg.reloaded"), NamedTextColor.GREEN);
            return true;
        }

        if (sub.equals("generate")) {
            if (!admin) {
                msg(sender, lang.get("msg.admin_only"), NamedTextColor.RED);
                return true;
            }
            msg(sender, lang.get("msg.generating", year), NamedTextColor.GRAY);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    int n = service.writeAll(year);
                    msg(sender, lang.get("msg.generated", n), NamedTextColor.GREEN);
                } catch (Exception e) {
                    DebugLogger.error("Wrapped generate failed", e);
                    msg(sender, lang.get("msg.generate_failed"), NamedTextColor.RED);
                }
            });
            return true;
        }

        if (!List.of("book", "web", "server", "serverweb").contains(sub)) {
            msg(sender, lang.get("msg.usage", String.join(", ", service.availableLanguages())), NamedTextColor.YELLOW);
            return true;
        }

        if (!(sender instanceof Player player)) {
            msg(sender, lang.get("msg.players_only"), NamedTextColor.RED);
            return true;
        }

        if (!admin && !available(year)) {
            msg(sender, lang.get("msg.not_yet", year, plugin.getConfig().getString("wrapped.available-from", "12-01")),
                    NamedTextColor.YELLOW);
            return true;
        }

        msg(sender, lang.get("msg.building"), NamedTextColor.GRAY);
        String uuid = player.getUniqueId().toString();
        boolean server = sub.startsWith("server");
        boolean web = sub.equals("web") || sub.equals("serverweb");

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                if (web) {
                    String token = service.writePage(year, server ? WrappedRepository.SERVER_OWNER : uuid, language);
                    String link = service.linkFor(token, language);
                    Bukkit.getScheduler().runTask(plugin, () -> sendLink(player, link, lang));
                    return;
                }

                List<Slide> slides = server ? service.serverSlides(year, language) : service.playerSlides(year, uuid, language);
                if (slides.size() <= 2 && !server) {
                    msg(player, lang.get("msg.too_little", year), NamedTextColor.YELLOW);
                    return;
                }
                String title = lang.get(server ? "book.title.server" : "book.title.player", year);
                // Items must be created and given on the main thread.
                Bukkit.getScheduler().runTask(plugin, () -> give(player, BookFactory.create(title, "StatsViewer", slides, lang), lang));
            } catch (Exception e) {
                DebugLogger.error("Wrapped failed", e);
                msg(player, lang.get("msg.error"), NamedTextColor.RED);
            }
        });
        return true;
    }

    private void give(Player player, ItemStack book, Lang lang) {
        var leftover = player.getInventory().addItem(book);
        leftover.values().forEach(i -> player.getWorld().dropItem(player.getLocation(), i));
        msg(player, lang.get(leftover.isEmpty() ? "msg.book_given" : "msg.book_dropped"), NamedTextColor.GREEN);
    }

    private void sendLink(Player player, String link, Lang lang) {
        if (link == null) {
            player.sendMessage(Component.text(lang.get("msg.no_public_url"), NamedTextColor.YELLOW));
            return;
        }
        player.sendMessage(Component.text(lang.get("msg.link"), NamedTextColor.GREEN)
                .append(Component.text(link, NamedTextColor.AQUA).clickEvent(ClickEvent.openUrl(link))));
        player.sendMessage(Component.text(lang.get("msg.link_warning"), NamedTextColor.GRAY));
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
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("book", "web", "server", "serverweb"));
            if (sender.hasPermission(ADMIN)) options.addAll(List.of("generate", "reload"));
        }
        options.addAll(service.availableLanguages());
        return options.stream().filter(o -> o.startsWith(prefix)).toList();
    }
}
