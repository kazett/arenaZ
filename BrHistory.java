package id.zetminigames.battleroyale;

import id.zetminigames.ArenaZ;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * history.yml — rekap tiap match BR.
 *
 * Format per entry:
 *   host, mode, winner, teams.{name}.players, teams.{name}.kills
 */
public final class BrHistory {
    private BrHistory() {}

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    public static void append(
            ArenaZ plugin,
            String hostName,
            String modeLabel,
            String winnerTeamOrPlayer,
            Map<String, List<String>> teamPlayers,
            Map<String, Integer> teamKills
    ) {
        File file = new File(plugin.getDataFolder(), "history.yml");
        YamlConfiguration y = file.exists()
                ? YamlConfiguration.loadConfiguration(file)
                : new YamlConfiguration();

        List<?> raw = y.getList("games");
        List<Map<String, Object>> games = new ArrayList<>();
        if (raw != null) {
            for (Object o : raw) {
                if (o instanceof Map<?, ?> m) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> cast = (Map<String, Object>) m;
                    games.add(cast);
                }
            }
        }

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("time", FMT.format(Instant.now()));
        entry.put("host", hostName == null ? "?" : hostName);
        entry.put("mode", modeLabel == null ? "?" : modeLabel);
        entry.put("winner", winnerTeamOrPlayer == null ? "-" : winnerTeamOrPlayer);

        Map<String, Object> teams = new LinkedHashMap<>();
        if (teamPlayers != null) {
            for (Map.Entry<String, List<String>> e : teamPlayers.entrySet()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("players", new ArrayList<>(e.getValue()));
                int k = teamKills != null ? teamKills.getOrDefault(e.getKey(), 0) : 0;
                row.put("kills", k);
                teams.put(e.getKey(), row);
            }
        }
        entry.put("teams", teams);
        games.add(entry);

        // keep last 200
        if (games.size() > 200) {
            games = new ArrayList<>(games.subList(games.size() - 200, games.size()));
        }
        y.set("games", games);
        try {
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Gagal simpan history.yml: " + ex.getMessage());
        }
    }
}
