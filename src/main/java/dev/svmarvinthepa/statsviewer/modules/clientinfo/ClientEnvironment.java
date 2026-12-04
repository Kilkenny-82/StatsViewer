package dev.svmarvinthepa.statsviewer.modules.clientinfo;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * What can only be known through other plugins: whether a player is on Bedrock (Floodgate)
 * and which exact client version a player uses when ViaVersion lets other versions in.
 * <p>
 * Both are read by reflection, so StatsViewer neither needs them at build time nor at runtime.
 * When a plugin is absent or its API differs, the result is simply "unknown" and nothing fails.
 * <p>
 * No Bukkit dependency.
 */
public final class ClientEnvironment {

    public static final String JAVA = "JAVA";
    public static final String BEDROCK = "BEDROCK";

    /** @param type JAVA or BEDROCK; the rest is only known for Bedrock players (and may be null) */
    public record Platform(String type, String deviceOs, String inputMode, String bedrockVersion) {}

    /** @param number protocol number; @param name version name, e.g. "1.21.4", may be null */
    public record Protocol(int number, String name) {}

    private static final Platform ASSUMED_JAVA = new Platform(JAVA, null, null, null);

    private ClientEnvironment() {}

    /** BEDROCK with device details when Floodgate knows this player, otherwise JAVA. */
    public static Platform platformOf(UUID uuid) {
        try {
            Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            if (api == null) return ASSUMED_JAVA;

            Object player = apiClass.getMethod("getPlayer", UUID.class).invoke(api, uuid);
            if (player == null) return ASSUMED_JAVA;

            Class<?> playerClass = Class.forName("org.geysermc.floodgate.api.player.FloodgatePlayer");
            return new Platform(
                    BEDROCK,
                    text(playerClass, player, "getDeviceOs"),
                    text(playerClass, player, "getInputMode"),
                    text(playerClass, player, "getVersion")
            );
        } catch (Throwable ignored) {
            return ASSUMED_JAVA;
        }
    }

    /** The protocol a player connected with according to ViaVersion, or null without ViaVersion. */
    public static Protocol viaProtocolOf(UUID uuid) {
        try {
            Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
            Object api = via.getMethod("getAPI").invoke(null);
            if (api == null) return null;

            Class<?> apiClass = Class.forName("com.viaversion.viaversion.api.ViaAPI");
            int number = (Integer) apiClass.getMethod("getPlayerVersion", UUID.class).invoke(api, uuid);
            if (number < 0) return null;

            String name = null;
            try {
                Class<?> versions = Class.forName("com.viaversion.viaversion.api.protocol.version.ProtocolVersion");
                Object version = versions.getMethod("getProtocol", int.class).invoke(null, number);
                name = text(versions, version, "getName");
            } catch (Throwable ignored) {
                // the number alone is still useful
            }
            return new Protocol(number, name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String text(Class<?> type, Object target, String method) throws Exception {
        Method m = type.getMethod(method);
        Object value = m.invoke(target);
        return value == null ? null : value.toString();
    }
}
