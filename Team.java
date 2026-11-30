package id.zetminigames.team;

import net.kyori.adventure.text.format.NamedTextColor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Team pure: nama, warna, leader, member. Tanpa rank / vault / perm. Jumlah member bebas (roster BR yang milih pemain main). */
public class Team {
    private final String name;
    private UUID leader;
    private final Map<UUID, String> members = new LinkedHashMap<>();
    private NamedTextColor color = NamedTextColor.AQUA;
    private final long created = System.currentTimeMillis();

    public Team(String name, UUID leader, String leaderName) {
        this.name = name;
        this.leader = leader;
        members.put(leader, leaderName);
    }

    public String getName() { return name; }
    public String getKey() { return name.toLowerCase(); }
    public UUID getLeader() { return leader; }
    public void setLeader(UUID leader) { this.leader = leader; }
    public Map<UUID, String> getMembers() { return members; }
    public NamedTextColor getColor() { return color; }
    public void setColor(NamedTextColor color) { this.color = color; }
    public long getCreated() { return created; }
    public int size() { return members.size(); }

    public boolean isLeader(UUID id) { return leader.equals(id); }
    public boolean isMember(UUID id) { return members.containsKey(id); }

    public String nameOf(UUID id) {
        String n = members.get(id);
        return n != null ? n : "?";
    }
}
