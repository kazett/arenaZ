package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Prefix nametag [TEAM] warna team. Satu baris, rapi tournament. */
public class TeamNametag {
    private final ArenaZ plugin;

    public TeamNametag(ArenaZ plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("team.nametag-enabled", true);
    }

    private Scoreboard board() {
        return Bukkit.getScoreboardManager().getMainScoreboard();
    }

    private String sbName(Team t) {
        String n = "zm_" + t.getKey();
        if (n.length() > 16 || !n.matches("[a-zA-Z0-9_]+")) {
            n = "zm_" + Integer.toHexString(t.getKey().hashCode());
        }
        if (n.length() > 16) n = n.substring(0, 16);
        return n;
    }

    public void refresh(Team t) {
        if (!enabled() || t == null) return;
        Scoreboard b = board();
        org.bukkit.scoreboard.Team st = b.getTeam(sbName(t));
        if (st == null) st = b.registerNewTeam(sbName(t));
        // pure nama team, tanpa rank
        st.prefix(Component.text("[" + t.getName() + "] ", t.getColor()));
        st.color(t.getColor());
        st.setCanSeeFriendlyInvisibles(true);
        st.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);
        st.setOption(org.bukkit.scoreboard.Team.Option.COLLISION_RULE,
                org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);

        List<String> names = new ArrayList<>();
        for (UUID id : t.getMembers().keySet()) {
            String n = t.nameOf(id);
            if (!n.equals("?")) names.add(n);
        }
        for (String e : new ArrayList<>(st.getEntries())) {
            if (!names.contains(e)) st.removeEntry(e);
        }
        for (String n : names) {
            if (!st.hasEntry(n)) st.addEntry(n);
        }
    }

    public void clear(String playerName) {
        if (!enabled() || playerName == null) return;
        Scoreboard b = board();
        org.bukkit.scoreboard.Team st = b.getEntryTeam(playerName);
        if (st != null && st.getName().startsWith("zm_")) {
            st.removeEntry(playerName);
            if (st.getEntries().isEmpty()) st.unregister();
        }
    }

    public void removeTeam(Team t) {
        if (t == null) return;
        Scoreboard b = board();
        org.bukkit.scoreboard.Team st = b.getTeam(sbName(t));
        if (st != null) st.unregister();
    }

    public void refreshAll() {
        for (Team t : plugin.teams().all()) refresh(t);
    }
}
