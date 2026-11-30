package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Prefix nametag [TEAM] warna team. Satu baris, rapi tournament. */
public class TeamNametag {
    private final ArenaZ plugin;
    private final Set<UUID> suspended = new HashSet<>();

    public TeamNametag(ArenaZ plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("team.nametag-enabled", true);
    }

    private Scoreboard board() {
        return Bukkit.getScoreboardManager().getMainScoreboard();
    }

    /** Board utama + semua board pribadi sidebar (biar nametag team tetap kelihatan pas sidebar aktif). */
    private List<Scoreboard> boards() {
        List<Scoreboard> l = new ArrayList<>();
        l.add(board());
        if (plugin.sideHud() != null) l.addAll(plugin.sideHud().boards());
        return l;
    }

    /** Salin semua team nametag ke board baru. */
    public void sync(Scoreboard b) {
        if (!enabled()) return;
        for (Team t : plugin.teams().all()) apply(b, t);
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
        for (Scoreboard b : boards()) apply(b, t);
    }

    private void apply(Scoreboard b, Team t) {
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
            if (suspended.contains(id)) continue;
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
        for (Scoreboard b : boards()) {
            org.bukkit.scoreboard.Team st = b.getEntryTeam(playerName);
            if (st != null && st.getName().startsWith("zm_")) {
                st.removeEntry(playerName);
                if (st.getEntries().isEmpty()) st.unregister();
            }
        }
    }

    public void suspend(Collection<UUID> ids) {
        for (UUID id : ids) {
            suspended.add(id);
            Team t = plugin.teams().of(id);
            if (t != null) clear(t.nameOf(id));
        }
    }

    public void resume(Collection<UUID> ids) {
        for (UUID id : ids) suspended.remove(id);
        for (UUID id : ids) {
            Team t = plugin.teams().of(id);
            if (t != null) refresh(t);
        }
    }

    public void removeTeam(Team t) {
        if (t == null) return;
        for (Scoreboard b : boards()) {
            org.bukkit.scoreboard.Team st = b.getTeam(sbName(t));
            if (st != null) st.unregister();
        }
    }

    public void refreshAll() {
        for (Team t : plugin.teams().all()) refresh(t);
    }
}
