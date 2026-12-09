package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.List;

/**
 * One screen of a Wrapped: a headline number with a few supporting lines. The same slide is
 * shown as a page of a book and as a section of a web page.
 *
 * @param theme      colour theme and kind, e.g. "mining"
 * @param icon       a symbol, used by the web page only
 * @param kicker     small heading above the number
 * @param big        the headline, already formatted ("128 uur")
 * @param bigNumber  the number inside {@code big} to count up to on the web page, or null
 * @param bigSuffix  the text after the number inside {@code big} (" uur"), may be empty
 * @param caption    one line under the headline
 * @param rows       supporting lines
 */
public record Slide(
        String theme,
        String icon,
        String kicker,
        String big,
        Long bigNumber,
        String bigSuffix,
        String caption,
        List<Row> rows
) {

    /**
     * @param share a value from 0 to 1 for a bar on the web page, or -1 for none
     */
    public record Row(String label, String value, double share) {
        public Row(String label, String value) {
            this(label, value, -1);
        }
    }

    /** A slide whose headline is a plain text. */
    public static Slide text(String theme, String icon, String kicker, String big, String caption, List<Row> rows) {
        return new Slide(theme, icon, kicker, big, null, "", caption, rows);
    }

    /** A slide whose headline is a number with an optional unit text ("sessies"). */
    public static Slide number(String theme, String icon, String kicker, long value, String suffix,
                               String caption, List<Row> rows) {
        return new Slide(theme, icon, kicker, Fmt.number(value) + suffix, value, suffix, caption, rows);
    }
}
