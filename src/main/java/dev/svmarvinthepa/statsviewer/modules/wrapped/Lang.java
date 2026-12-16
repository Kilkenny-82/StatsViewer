package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.HashMap;
import java.util.Map;

/**
 * The texts of a Wrapped in one language. A text is looked up by key; {0}, {1}... in the text
 * are replaced by the arguments. A missing key falls back to the fallback language, and
 * when that is missing too the key itself is returned, so a gap is visible but never fatal.
 * <p>
 * The files are flat YAML ({@code key: "text"}), parsed here so that this class (and everything
 * that formats text) works without Bukkit.
 */
public final class Lang {

    private final String code;
    private final Map<String, String> texts;
    private final Lang fallback;

    public Lang(String code, Map<String, String> texts, Lang fallback) {
        this.code = code;
        this.texts = texts;
        this.fallback = fallback;
    }

    public String code() {
        return code;
    }

    public boolean has(String key) {
        return texts.containsKey(key) || (fallback != null && fallback.has(key));
    }

    public String get(String key, Object... args) {
        String text = texts.get(key);
        if (text == null) {
            if (fallback != null) return fallback.get(key, args);
            return key;
        }
        for (int i = 0; i < args.length; i++) {
            text = text.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return text;
    }

    /** Parses {@code key: "text"} lines. Comments (#) and blank lines are skipped. */
    public static Map<String, String> parse(String yaml) {
        Map<String, String> map = new HashMap<>();
        for (String line : yaml.split("\\r?\\n")) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            int colon = trimmed.indexOf(':');
            if (colon <= 0) continue;

            String key = trimmed.substring(0, colon).strip();
            String value = trimmed.substring(colon + 1).strip();
            map.put(key, unquote(value));
        }
        return map;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            StringBuilder sb = new StringBuilder();
            String inner = value.substring(1, value.length() - 1);
            for (int i = 0; i < inner.length(); i++) {
                char c = inner.charAt(i);
                if (c == '\\' && i + 1 < inner.length()) {
                    char n = inner.charAt(++i);
                    sb.append(n == 'n' ? '\n' : n);
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }
        if (value.length() >= 2 && value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1).replace("''", "'");
        }
        return value;
    }
}
