package dev.svmarvinthepa.statsviewer.modules.wrapped;

import java.util.Locale;
import java.util.Map;

/**
 * Text formatting for a Wrapped: numbers, durations, distances and readable names.
 * All texts are Dutch. No Bukkit dependency.
 */
public final class Fmt {

    private static final String[] MONTHS = {
            "januari", "februari", "maart", "april", "mei", "juni",
            "juli", "augustus", "september", "oktober", "november", "december"
    };

    private static final Map<String, String> MOVEMENT = Map.ofEntries(
            Map.entry("walk_one_cm", "Lopen"),
            Map.entry("sprint_one_cm", "Rennen"),
            Map.entry("crouch_one_cm", "Sluipen"),
            Map.entry("swim_one_cm", "Zwemmen"),
            Map.entry("fly_one_cm", "Vliegen"),
            Map.entry("aviate_one_cm", "Elytra"),
            Map.entry("boat_one_cm", "Varen"),
            Map.entry("horse_one_cm", "Paardrijden"),
            Map.entry("minecart_one_cm", "Mijnkarren"),
            Map.entry("pig_one_cm", "Varkensrijden"),
            Map.entry("strider_one_cm", "Striderrijden"),
            Map.entry("climb_one_cm", "Klimmen"),
            Map.entry("walk_on_water_one_cm", "Over water lopen"),
            Map.entry("walk_under_water_one_cm", "Onder water lopen")
    );

    private Fmt() {}

    /** 1234567 becomes "1.234.567". */
    public static String number(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) sb.append('.');
            sb.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + sb;
    }

    /** Seconds as "3 u 20 min", "45 min" or "30 sec". */
    public static String duration(long seconds) {
        if (seconds < 60) return seconds + " sec";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + " min";
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " u" : hours + " u " + rest + " min";
    }

    /** Hours with one decimal when small: "12,5 uur", "128 uur". */
    public static String hours(long seconds) {
        double h = seconds / 3600.0;
        if (h >= 10) return Math.round(h) + " uur";
        return String.format(Locale.ROOT, "%.1f", h).replace('.', ',') + " uur";
    }

    /** Centimetres as "12,3 km" or "850 m". */
    public static String distance(long centimetres) {
        double metres = centimetres / 100.0;
        if (metres < 1000) return Math.round(metres) + " m";
        return String.format(Locale.ROOT, "%.1f", metres / 1000.0).replace('.', ',') + " km";
    }

    /** "minecraft:diamond_pickaxe" or "DIAMOND_PICKAXE" becomes "Diamond Pickaxe". */
    public static String pretty(String raw) {
        if (raw == null || raw.isBlank()) return "Onbekend";
        String name = raw;
        int colon = name.indexOf(':');
        if (colon >= 0 && name.startsWith("minecraft:")) name = name.substring(colon + 1);

        StringBuilder sb = new StringBuilder();
        for (String part : name.toLowerCase(Locale.ROOT).split("[_\\s]+")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.length() == 0 ? "Onbekend" : sb.toString();
    }

    /** A way of moving, from a statistic name such as "walk_one_cm". */
    public static String movement(String stat) {
        String label = MOVEMENT.get(stat);
        return label != null ? label : pretty(stat.replace("_one_cm", ""));
    }

    /** "01" becomes "januari". */
    public static String month(String twoDigits) {
        try {
            int m = Integer.parseInt(twoDigits);
            return m >= 1 && m <= 12 ? MONTHS[m - 1] : twoDigits;
        } catch (NumberFormatException e) {
            return twoDigits;
        }
    }

    /** "21" becomes "21:00 uur". */
    public static String hourOfDay(String twoDigits) {
        return twoDigits + ":00 uur";
    }

    /** "#2 van 14". */
    public static String rank(int rank, int of) {
        return "#" + rank + " van " + of;
    }
}
