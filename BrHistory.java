package id.zetminigames.battleroyale;

import id.zetminigames.ArenaZ;
import id.zetminigames.core.MatchHistory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * History Battle Royale — satu match = satu file: history/br/br_yyyy-MM-dd_HH-mm-ss.yml
 *
 * Isi: host, mode, winner, duration-sec, teams.{name}.players, teams.{name}.kills
 */
public final class BrHistory {
    private BrHistory() {}

    public static void append(
            ArenaZ plugin,
            String hostName,
            String modeLabel,
            String winnerTeamOrPlayer,
            Map<String, List<String>> teamPlayers,
            Map<String, Integer> teamKills,
            int durationSec
    ) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("host", hostName == null ? "?" : hostName);
        entry.put("mode", modeLabel == null ? "?" : modeLabel);
        entry.put("winner", winnerTeamOrPlayer == null ? "-" : winnerTeamOrPlayer);
        entry.put("duration-sec", Math.max(0, durationSec));

        Map<String, Object> teams = new LinkedHashMap<>();
        if (teamPlayers != null) {
            for (Map.Entry<String, List<String>> e : teamPlayers.entrySet()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("players", new ArrayList<>(e.getValue()));
                row.put("kills", teamKills != null ? teamKills.getOrDefault(e.getKey(), 0) : 0);
                teams.put(e.getKey(), row);
            }
        }
        entry.put("teams", teams);
        MatchHistory.write(plugin, MatchHistory.BR, entry);
    }
}
