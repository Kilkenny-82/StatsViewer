package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.Locale;

/**
 * Text formatting for a Wrapped: numbers, durations, distances and readable names, in the
 * language of a {@link Lang}. No Bukkit dependency.
 */
public final class Fmt {

    private final Lang lang;
    private final String thousands;
    private final String decimal;

    public Fmt(Lang lang) {
        this.lang = lang;
        this.thousands = lang.get("fmt.thousands");
        this.decimal = lang.get("fmt.decimal");
    }

    public Lang lang() {
        return lang;
    }

    /** 1234567 becomes "1.234.567" (Dutch) or "1,234,567" (English). */
    public String number(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) sb.append(thousands);
            sb.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + sb;
    }

    private String decimal1(double value) {
        return String.format(Locale.ROOT, "%.1f", value).replace(".", decimal);
    }

    /** Seconds as "3 u 20 min", "45 min" or "30 sec". */
    public String duration(long seconds) {
        String h = lang.get("unit.h"), min = lang.get("unit.min"), sec = lang.get("unit.sec");
        if (seconds < 60) return seconds + " " + sec;
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + " " + min;
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " " + h : hours + " " + h + " " + rest + " " + min;
    }

    /** Hours with one decimal when small: "12,5 uur", "128 uur". */
    public String hours(long seconds) {
        double h = seconds / 3600.0;
        if (h >= 10) return Math.round(h) + lang.get("unit.hours");
        return decimal1(h) + lang.get("unit.hours");
    }

    /** Centimetres as "12,3 km" or "850 m". */
    public String distance(long centimetres) {
        double metres = centimetres / 100.0;
        if (metres < 1000) return Math.round(metres) + " m";
        return decimal1(metres / 1000.0) + " km";
    }

    /** A time in milliseconds as "1:23,456" (or "23,456 s" under a minute). */
    public String raceTime(long millis) {
        long minutes = millis / 60_000;
        double seconds = (millis % 60_000) / 1000.0;
        String s = String.format(Locale.ROOT, "%06.3f", seconds).replace(".", decimal);
        if (minutes == 0) return s.replaceFirst("^0", "") + " s";
        return minutes + ":" + s;
    }

    /** "minecraft:diamond_pickaxe" or "DIAMOND_PICKAXE" becomes "Diamond Pickaxe". */
    public String pretty(String raw) {
        if (raw == null || raw.isBlank()) return lang.get("unknown");
        String name = raw;
        int colon = name.indexOf(':');
        if (colon >= 0 && name.startsWith("minecraft:")) name = name.substring(colon + 1);

        StringBuilder sb = new StringBuilder();
        for (String part : name.toLowerCase(Locale.ROOT).split("[_\\s]+")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.length() == 0 ? lang.get("unknown") : sb.toString();
    }

    /** A way of moving, from a statistic name such as "walk_one_cm". */
    public String movement(String stat) {
        String key = "movement." + stat;
        return lang.has(key) ? lang.get(key) : pretty(stat.replace("_one_cm", ""));
    }

    /** "01" becomes "januari" / "January". */
    public String month(String twoDigits) {
        try {
            int m = Integer.parseInt(twoDigits);
            return m >= 1 && m <= 12 ? lang.get("month." + m) : twoDigits;
        } catch (NumberFormatException e) {
            return twoDigits;
        }
    }

    /** "21" becomes "21:00 uur" / "21:00". */
    public String hourOfDay(String twoDigits) {
        return lang.get("fmt.hourOfDay", twoDigits);
    }

    /** "#2 van 14" / "#2 of 14". */
    public String rank(int rank, int of) {
        return lang.get("fmt.rank", rank, of);
    }
}
