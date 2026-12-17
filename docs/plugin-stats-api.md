# Plugin stats API

Other plugins (minigames, race plugins, bridges) can hand their own statistics to StatsViewer
with `PluginStatsAPI`. They end up in the tables `plugin_races`, `plugin_matches` and
`plugin_values` and show up in the Wrapped as one slide per plugin.

Add StatsViewer as `softdepend` and call the static methods. Everything is queued and written
asynchronously, so calling from the main thread is fine. If the `plugin_stats` module is off,
the calls do nothing.

```java
import dev.svmarvinthepa.statsviewer.api.PluginStatsAPI;
import dev.svmarvinthepa.statsviewer.api.PluginStatsAPI.Result;

// a game ended: one call per player
PluginStatsAPI.recordMatch("TNTRun", "tntrun_player", "arena1", player, Result.WIN);

// a run on a track (finished = false for an abandoned run)
PluginStatsAPI.recordRace("Parkour", "parkour", "Track A", player, timeMs, true);

// something happened
PluginStatsAPI.addValue("MP_Hardcore", "mphardcore", uuid, name, "revives", 1);

// a plugin that only keeps totals: call on join/quit. The first call only remembers the total,
// later calls store what it grew by (dated), so a year can be summed.
PluginStatsAPI.recordTotal("OneBlock", "oneblock", uuid, name, "breaks", totalBreaks);

// a best result; only stored when it beats the best so far
PluginStatsAPI.recordBest("TargetRange", "range", uuid, name, "best_score", 92, true);

// optional: how a stat is shown (labels per language, unit, how values combine)
PluginStatsAPI.registerStat("TargetRange", "best_score", PluginStatsAPI.Aggregate.MAX, "pts",
        Map.of("nl", "Beste score", "en", "Best score"));
```

`plugin` is the plugin name, `gametype` the kind of game (use the same name as the StatsViewer
gamemode where there is one, for instance `tntrun_player`). Times are in milliseconds.
Without `registerStat`, a key is shown readable and summed. Use `MIN` for times, `MAX` for scores.
