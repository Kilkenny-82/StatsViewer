package dev.svmarvinthepa.statsviewer.modules.clientinfo;

import dev.svmarvinthepa.statsviewer.core.repository.ClientInfoRepository;
import dev.svmarvinthepa.statsviewer.core.util.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Registers what a player connects with and what is active on the client while playing.
 * <p>
 * <b>What a server can see</b> (and nothing more): the client brand ({@code vanilla},
 * {@code fabric}, {@code forge}, ...), the plugin channels the client listens on (mods and
 * client-side plugins that talk to servers register these), client settings such as language
 * and view distance, and, with Floodgate, the Bedrock device. The exact version is only known
 * with ViaVersion; otherwise it is the server's own version, since the server accepts no other.
 * Not visible: shaders, resource packs and mods that do not use a plugin channel, and which
 * launcher (official, Prism, ...) started the game.
 * <p>
 * <b>When:</b> the brand arrives a moment after joining, so the state of the client is
 * written a few seconds after the join ({@code login-delay-ticks}), or at quit if the player
 * leaves before that. Afterwards only changes are registered: a channel that is registered
 * or unregistered while playing. At quit, the time each thing was active is written.
 * <p>
 * Everything is tied to a {@code session_uuid} made here, so rows can be completed later
 * without waiting for a database id.
 */
public class ClientInfoListener implements Listener {

    private static final String MINECRAFT_NAMESPACE = "minecraft";

    private final Plugin plugin;
    private final ClientInfoRepository repository;
    private final ClientFlags flags;
    private final long loginDelayTicks;

    private final Map<UUID, Tracked> tracked = new HashMap<>();

    public ClientInfoListener(Plugin plugin, ClientInfoRepository repository,
                              List<String> flagPatterns, long loginDelayTicks) {
        this.plugin = plugin;
        this.repository = repository;
        this.flags = new ClientFlags(flagPatterns);
        this.loginDelayTicks = Math.max(1L, loginDelayTicks);
    }

    /** One connection that is being followed. */
    private static final class Tracked {
        final String sessionUuid = UUID.randomUUID().toString();
        final LocalDateTime joinedAt = LocalDateTime.now();
        final long joinedMs = System.currentTimeMillis();
        final ComponentClock clock = new ComponentClock();
        boolean written;
        BukkitTask task;
    }

    // ----------------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        try {
            Player player = event.getPlayer();
            Tracked state = new Tracked();
            tracked.put(player.getUniqueId(), state);

            state.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                try {
                    Tracked current = tracked.get(player.getUniqueId());
                    if (current == state && player.isOnline()) writeSession(player, state);
                } catch (Exception e) {
                    DebugLogger.error("Client info registration failed", e);
                }
            }, loginDelayTicks);
        } catch (Exception e) {
            DebugLogger.error("Client info registration failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRegister(PlayerRegisterChannelEvent event) {
        try {
            Player player = event.getPlayer();
            Tracked state = tracked.get(player.getUniqueId());
            if (state == null || !state.written) return; // before the first write, it is in that snapshot

            String channel = event.getChannel();
            if (isVanilla(channel) || !state.clock.start(channel, System.currentTimeMillis())) return;

            boolean flagged = !flags.matches(channel).isEmpty();
            repository.insertComponent(component(state, player, channel, flagged, LocalDateTime.now()));

            if (flagged) {
                repository.flagSession(state.sessionUuid, "channel " + channel);
            }
        } catch (Exception e) {
            DebugLogger.error("Client info registration failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onUnregister(PlayerUnregisterChannelEvent event) {
        try {
            Tracked state = tracked.get(event.getPlayer().getUniqueId());
            if (state == null || !state.written) return;

            Long seconds = state.clock.stop(event.getChannel(), System.currentTimeMillis());
            if (seconds != null) {
                repository.closeComponent(state.sessionUuid,
                        new ClientInfoRepository.ComponentEnd(event.getChannel(), LocalDateTime.now(), seconds));
            }
        } catch (Exception e) {
            DebugLogger.error("Client info registration failed", e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        try {
            Player player = event.getPlayer();
            Tracked state = tracked.remove(player.getUniqueId());
            if (state == null) return;
            if (state.task != null) state.task.cancel();

            // Left before the delay passed: take the state now, the client is still known.
            if (!state.written) writeSession(player, state);

            end(state, false);
        } catch (Exception e) {
            DebugLogger.error("Client info registration failed", e);
        }
    }

    /** Completes the sessions of everyone online. Called when the module is switched off. */
    public void shutdown() {
        for (Tracked state : tracked.values()) {
            try {
                if (state.task != null) state.task.cancel();
                if (state.written) end(state, true);
            } catch (Exception e) {
                DebugLogger.error("Client info shutdown failed", e);
            }
        }
        tracked.clear();
    }

    // ----------------------------------------------------------------------------------

    /** Reads what the client is and writes the session with everything that is active now. */
    private void writeSession(Player player, Tracked state) {
        state.written = true;

        UUID uuid = player.getUniqueId();
        String brand = player.getClientBrandName();

        ClientEnvironment.Platform platform = ClientEnvironment.platformOf(uuid);
        ClientEnvironment.Protocol via = ClientEnvironment.viaProtocolOf(uuid);

        String version;
        String source;
        Integer protocol = null;
        if (ClientEnvironment.BEDROCK.equals(platform.type()) && platform.bedrockVersion() != null) {
            version = platform.bedrockVersion();
            source = "BEDROCK";
        } else if (via != null) {
            version = via.name();
            source = "VIA";
            protocol = via.number();
        } else {
            version = Bukkit.getMinecraftVersion();
            source = "SERVER";
        }

        long now = System.currentTimeMillis();
        LocalDateTime when = LocalDateTime.now();

        // Everything the client listens on, except vanilla's own channels.
        List<ClientInfoRepository.Component> components = new ArrayList<>();
        List<String> reasons = new ArrayList<>();

        for (String match : flags.matches(brand)) reasons.add("brand " + match);

        for (String channel : player.getListeningPluginChannels()) {
            if (isVanilla(channel) || !state.clock.start(channel, now)) continue;

            boolean flagged = !flags.matches(channel).isEmpty();
            if (flagged) reasons.add("channel " + channel);
            components.add(component(state, player, channel, flagged, when));
        }

        repository.insertSession(new ClientInfoRepository.Session(
                state.sessionUuid, uuid.toString(), player.getName(),
                platform.type(), brand, version, source, protocol,
                platform.deviceOs(), platform.inputMode(),
                player.locale().toString(), player.getClientViewDistance(),
                !reasons.isEmpty(), reasons.isEmpty() ? null : String.join(", ", reasons),
                state.joinedAt
        ), components);
    }

    /** Writes the time of leaving and how long each active thing was active. */
    private void end(Tracked state, boolean blocking) {
        long now = System.currentTimeMillis();
        LocalDateTime when = LocalDateTime.now();

        List<ClientInfoRepository.ComponentEnd> ends = new ArrayList<>();
        for (Map.Entry<String, Long> e : state.clock.stopAll(now).entrySet()) {
            ends.add(new ClientInfoRepository.ComponentEnd(e.getKey(), when, e.getValue()));
        }
        long duration = ComponentClock.seconds(state.joinedMs, now);

        if (blocking) {
            repository.closeSessionBlocking(state.sessionUuid, when, duration, ends);
        } else {
            repository.closeSession(state.sessionUuid, when, duration, ends);
        }
    }

    private static ClientInfoRepository.Component component(Tracked state, Player player, String channel,
                                                             boolean flagged, LocalDateTime startedAt) {
        return new ClientInfoRepository.Component(
                state.sessionUuid, player.getUniqueId().toString(),
                ClientInfoRepository.CHANNEL, channel, ClientFlags.modIdOf(channel), flagged, startedAt);
    }

    private static boolean isVanilla(String channel) {
        return ClientFlags.modIdOf(channel).equals(MINECRAFT_NAMESPACE)
                || channel.toLowerCase(Locale.ROOT).startsWith(MINECRAFT_NAMESPACE + ":");
    }
}
