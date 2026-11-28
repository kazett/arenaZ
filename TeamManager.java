package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public class TeamManager {
    private static final Pattern NAME_OK = Pattern.compile("[A-Za-z0-9_]{2,16}");

    private final ArenaZ plugin;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, Team> byPlayer = new HashMap<>();

    public TeamManager(ArenaZ plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "teams.yml");
        load();
    }

    public Team get(String name) {
        return name == null ? null : teams.get(name.toLowerCase());
    }

    public Team of(UUID id) {
        return byPlayer.get(id);
    }

    public Team of(Player p) {
        return of(p.getUniqueId());
    }

    public List<Team> all() {
        List<Team> l = new ArrayList<>(teams.values());
        l.sort(Comparator.comparing(Team::getName, String.CASE_INSENSITIVE_ORDER));
        return l;
    }

    public List<Player> onlineMembers(Team t) {
        List<Player> out = new ArrayList<>();
        for (UUID id : t.getMembers().keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    public void broadcast(Team t, Component c) {
        for (Player p : onlineMembers(t)) p.sendMessage(c);
    }

    /** null = sukses, else pesan error. */
    public String create(Player leader, String rawName) {
        if (of(leader) != null) return "Lu udah punya team.";
        String name = rawName == null ? "" : rawName.trim();
        if (!NAME_OK.matcher(name).matches()) {
            return "Nama team 2-16 karakter (huruf, angka, _).";
        }
        if (teams.containsKey(name.toLowerCase())) return "Nama team udah dipakai.";
        Team t = new Team(name, leader.getUniqueId(), leader.getName());
        teams.put(t.getKey(), t);
        byPlayer.put(leader.getUniqueId(), t);
        save();
        tagsRefresh(t);
        return null;
    }

    public String disband(Player p) {
        Team t = of(p);
        if (t == null) return "Lu gak punya team.";
        if (!t.isLeader(p.getUniqueId())) return "Cuma ketua yang bisa bubarin team.";
        List<String> names = new ArrayList<>();
        for (UUID id : new ArrayList<>(t.getMembers().keySet())) {
            names.add(t.nameOf(id));
            byPlayer.remove(id);
            tagsClear(t.nameOf(id));
        }
        teams.remove(t.getKey());
        save();
        tagsRemove(t);
        broadcastAll(t, Component.text("Team " + t.getName() + " dibubarkan.", NamedTextColor.GRAY));
        return null;
    }

    public String leave(Player p) {
        Team t = of(p);
        if (t == null) return "Lu gak punya team.";
        if (t.isLeader(p.getUniqueId())) {
            return "Ketua gak bisa leave. Bubarin team atau transfer dulu.";
        }
        t.getMembers().remove(p.getUniqueId());
        byPlayer.remove(p.getUniqueId());
        save();
        tagsClear(p.getName());
        tagsRefresh(t);
        broadcast(t, Component.text(p.getName() + " keluar dari team.", NamedTextColor.GRAY));
        return null;
    }

    public String kick(Player leader, UUID target) {
        Team t = of(leader);
        if (t == null) return "Lu gak punya team.";
        if (!t.isLeader(leader.getUniqueId())) return "Cuma ketua yang bisa kick.";
        if (target.equals(leader.getUniqueId())) return "Gak bisa kick diri sendiri.";
        if (!t.isMember(target)) return "Player itu bukan member team lu.";
        String name = t.nameOf(target);
        t.getMembers().remove(target);
        byPlayer.remove(target);
        save();
        tagsClear(name);
        tagsRefresh(t);
        broadcast(t, Component.text(name + " di-kick dari team.", NamedTextColor.GRAY));
        Player tp = Bukkit.getPlayer(target);
        if (tp != null) tp.sendMessage(Component.text("Lu di-kick dari team " + t.getName() + ".", NamedTextColor.RED));
        return null;
    }

    public String transfer(Player leader, UUID newLeaderId) {
        Team t = of(leader);
        if (t == null) return "Lu gak punya team.";
        if (!t.isLeader(leader.getUniqueId())) return "Cuma ketua yang bisa transfer.";
        if (newLeaderId.equals(leader.getUniqueId())) return "Udah ketua.";
        if (!t.isMember(newLeaderId)) return "Target bukan member team.";
        t.setLeader(newLeaderId);
        save();
        String nn = t.nameOf(newLeaderId);
        broadcast(t, Component.text("Ketua diganti ke " + nn + ".", NamedTextColor.YELLOW));
        tagsRefresh(t);
        return null;
    }

    public String addMember(Team t, UUID id, String name) {
        if (t.size() >= Team.MAX_MEMBERS) return "Team penuh (max " + Team.MAX_MEMBERS + ").";
        if (byPlayer.containsKey(id)) return "Player itu udah di team lain.";
        t.getMembers().put(id, name);
        byPlayer.put(id, t);
        save();
        tagsRefresh(t);
        return null;
    }

    public String setColor(Player p, NamedTextColor color) {
        Team t = of(p);
        if (t == null) return "Lu gak punya team.";
        if (!t.isLeader(p.getUniqueId())) return "Cuma ketua yang bisa ganti warna.";
        t.setColor(color);
        save();
        tagsRefresh(t);
        return null;
    }

    public String rename(Player p, String rawName) {
        Team t = of(p);
        if (t == null) return "Lu gak punya team.";
        if (!t.isLeader(p.getUniqueId())) return "Cuma ketua yang bisa ganti nama.";
        String name = rawName == null ? "" : rawName.trim();
        if (!NAME_OK.matcher(name).matches()) {
            return "Nama team 2-16 karakter (huruf, angka, _).";
        }
        if (teams.containsKey(name.toLowerCase()) && !name.equalsIgnoreCase(t.getName())) {
            return "Nama team udah dipakai.";
        }
        teams.remove(t.getKey());
        // rebuild with new name (name is final)
        Team neu = new Team(name, t.getLeader(), t.nameOf(t.getLeader()));
        neu.setColor(t.getColor());
        for (Map.Entry<UUID, String> e : t.getMembers().entrySet()) {
            neu.getMembers().put(e.getKey(), e.getValue());
            byPlayer.put(e.getKey(), neu);
        }
        teams.put(neu.getKey(), neu);
        save();
        tagsRemove(t);
        tagsRefresh(neu);
        return null;
    }

    private void tagsRefresh(Team t) {
        if (plugin.teamTags() != null) plugin.teamTags().refresh(t);
    }

    private void tagsClear(String name) {
        if (plugin.teamTags() != null) plugin.teamTags().clear(name);
    }

    private void tagsRemove(Team t) {
        if (plugin.teamTags() != null) plugin.teamTags().removeTeam(t);
    }

    private void broadcastAll(Team t, Component c) {
        for (UUID id : t.getMembers().keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(c);
        }
    }

    public void load() {
        teams.clear();
        byPlayer.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = y.getConfigurationSection("teams");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            String name = s.getString("name", key);
            String leaderStr = s.getString("leader");
            if (leaderStr == null) continue;
            UUID leader;
            try {
                leader = UUID.fromString(leaderStr);
            } catch (IllegalArgumentException e) {
                continue;
            }
            String leaderName = s.getString("members." + leaderStr, "?");
            Team t = new Team(name, leader, leaderName);
            String colorName = s.getString("color", "aqua");
            NamedTextColor col = NamedTextColor.NAMES.value(colorName.toLowerCase());
            t.setColor(col != null ? col : NamedTextColor.AQUA);
            ConfigurationSection mem = s.getConfigurationSection("members");
            if (mem != null) {
                for (String idStr : mem.getKeys(false)) {
                    try {
                        UUID id = UUID.fromString(idStr);
                        t.getMembers().put(id, mem.getString(idStr, "?"));
                        byPlayer.put(id, t);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            byPlayer.put(leader, t);
            teams.put(t.getKey(), t);
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Team t : teams.values()) {
            String path = "teams." + t.getKey();
            y.set(path + ".name", t.getName());
            y.set(path + ".leader", t.getLeader().toString());
            String colorKey = NamedTextColor.NAMES.key(t.getColor());
            y.set(path + ".color", colorKey != null ? colorKey : "aqua");
            for (Map.Entry<UUID, String> e : t.getMembers().entrySet()) {
                y.set(path + ".members." + e.getKey(), e.getValue());
            }
        }
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Gagal simpan teams.yml: " + e.getMessage());
        }
    }
}
