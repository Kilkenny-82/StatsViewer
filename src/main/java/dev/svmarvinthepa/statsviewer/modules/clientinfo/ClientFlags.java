package dev.svmarvinthepa.statsviewer.modules.clientinfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Matches client names (brand, channel names) against a configurable list of words, to flag
 * players worth a closer look. A match is a case-insensitive "contains".
 * <p>
 * This is a hint, not proof: a client chooses what it reports and can lie. No Bukkit dependency.
 */
public final class ClientFlags {

    private final List<String> patterns;

    public ClientFlags(List<String> patterns) {
        List<String> clean = new ArrayList<>();
        if (patterns != null) {
            for (String p : patterns) {
                if (p != null && !p.isBlank()) clean.add(p.trim().toLowerCase(Locale.ROOT));
            }
        }
        this.patterns = clean;
    }

    /** @return the patterns that occur in the text (empty when none or text is null) */
    public List<String> matches(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) return found;

        String lower = text.toLowerCase(Locale.ROOT);
        for (String pattern : patterns) {
            if (lower.contains(pattern)) found.add(pattern);
        }
        return found;
    }

    /** The mod a plugin channel belongs to: its namespace ("xaerominimap" in "xaerominimap:main"). */
    public static String modIdOf(String channel) {
        if (channel == null) return null;
        int colon = channel.indexOf(':');
        String id = colon > 0 ? channel.substring(0, colon) : channel;
        return id.toLowerCase(Locale.ROOT);
    }
}
