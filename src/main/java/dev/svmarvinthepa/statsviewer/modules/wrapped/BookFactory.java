package dev.svmarvinthepa.statsviewer.modules.wrapped;

import dev.svmarvinthepa.statsviewer.modules.wrapped.Slide.Row;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Turns slides into a signed (written) book: a keepsake that cannot be edited. A slide is one
 * page; a slide with many lines continues on a second page. The book is marked as tattered,
 * so it cannot be copied either.
 */
public final class BookFactory {

    private static final int ROWS_PER_PAGE = 4;
    private static final int MAX_PAGES = 100;

    private static final Map<String, NamedTextColor> COLOURS = Map.ofEntries(
            Map.entry("intro", NamedTextColor.DARK_PURPLE),
            Map.entry("time", NamedTextColor.GOLD),
            Map.entry("travel", NamedTextColor.DARK_AQUA),
            Map.entry("combat", NamedTextColor.DARK_RED),
            Map.entry("pvp", NamedTextColor.DARK_RED),
            Map.entry("death", NamedTextColor.DARK_GRAY),
            Map.entry("mining", NamedTextColor.DARK_GRAY),
            Map.entry("farming", NamedTextColor.DARK_GREEN),
            Map.entry("wood", NamedTextColor.GOLD),
            Map.entry("fishing", NamedTextColor.DARK_BLUE),
            Map.entry("enchant", NamedTextColor.DARK_PURPLE),
            Map.entry("brew", NamedTextColor.DARK_PURPLE),
            Map.entry("cook", NamedTextColor.GOLD),
            Map.entry("trade", NamedTextColor.DARK_GREEN),
            Map.entry("client", NamedTextColor.DARK_BLUE),
            Map.entry("plugin", NamedTextColor.DARK_AQUA),
            Map.entry("persona", NamedTextColor.GOLD),
            Map.entry("outro", NamedTextColor.DARK_AQUA)
    );

    private BookFactory() {}

    /**
     * @param title  at most 32 characters, as the game allows
     * @param author shown under the title
     */
    public static ItemStack create(String title, String author, List<Slide> slides, Lang lang) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();

        meta.title(Component.text(title.length() > 32 ? title.substring(0, 32) : title));
        meta.author(Component.text(author));
        meta.setGeneration(BookMeta.Generation.TATTERED);

        List<Component> pages = new ArrayList<>();
        for (Slide slide : slides) {
            pages.addAll(pagesOf(slide, lang));
            if (pages.size() >= MAX_PAGES) break;
        }
        meta.addPages(pages.subList(0, Math.min(MAX_PAGES, pages.size())).toArray(new Component[0]));

        book.setItemMeta(meta);
        return book;
    }

    private static List<Component> pagesOf(Slide slide, Lang lang) {
        NamedTextColor colour = COLOURS.getOrDefault(slide.theme(), NamedTextColor.DARK_GRAY);
        List<Component> pages = new ArrayList<>();

        Component first = Component.text(slide.kicker().toUpperCase(java.util.Locale.ROOT), NamedTextColor.DARK_GRAY)
                .append(Component.newline()).append(Component.newline())
                .append(Component.text(slide.big(), colour, TextDecoration.BOLD));

        if (slide.caption() != null && !slide.caption().isBlank()) {
            first = first.append(Component.newline())
                    .append(Component.text(slide.caption(), NamedTextColor.BLACK));
        }

        List<Row> rows = slide.rows();
        first = first.append(Component.newline());
        for (int i = 0; i < Math.min(ROWS_PER_PAGE, rows.size()); i++) {
            first = first.append(Component.newline()).append(row(rows.get(i)));
        }
        pages.add(first);

        // Remaining lines continue on extra pages.
        for (int from = ROWS_PER_PAGE; from < rows.size(); from += 6) {
            Component more = Component.text(slide.kicker().toUpperCase(java.util.Locale.ROOT) + " (" + lang.get("book.continued") + ")", NamedTextColor.DARK_GRAY)
                    .append(Component.newline());
            for (int i = from; i < Math.min(from + 6, rows.size()); i++) {
                more = more.append(Component.newline()).append(row(rows.get(i)));
            }
            pages.add(more);
        }
        return pages;
    }

    private static Component row(Row row) {
        return Component.text(row.label() + ": ", NamedTextColor.DARK_GRAY)
                .append(Component.text(row.value(), NamedTextColor.BLACK, TextDecoration.BOLD));
    }
}
