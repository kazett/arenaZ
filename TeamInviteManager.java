package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Invite permanent team membership (bukan BR match invite). */
public class TeamInviteManager {
    private record Invite(String teamKey, UUID inviter, long expires) {}

    private final ArenaZ plugin;
    private final Map<UUID, Invite> invites = new ConcurrentHashMap<>();
    private static final long TTL_MS = 60_000L;

    public TeamInviteManager(ArenaZ plugin) {
        this.plugin = plugin;
    }

    public String invite(Player inviter, Player target) {
        TeamManager tm = plugin.teams();
        Team team = tm.of(inviter);
        if (team == null) return "Lu gak punya team.";
        if (!team.isLeader(inviter.getUniqueId())) return "Cuma ketua yang bisa invite.";
        if (target.equals(inviter)) return "Gak bisa invite diri sendiri.";
        if (tm.of(target) != null) return target.getName() + " udah punya team.";
        if (team.size() >= Team.MAX_MEMBERS) return "Team penuh.";
        invites.put(target.getUniqueId(),
                new Invite(team.getKey(), inviter.getUniqueId(), System.currentTimeMillis() + TTL_MS));

        Component accept = Component.text("[TERIMA]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/teamup accept"))
                .hoverEvent(HoverEvent.showText(Component.text("Gabung team " + team.getName())));
        Component deny = Component.text("[TOLAK]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/teamup deny"))
                .hoverEvent(HoverEvent.showText(Component.text("Tolak undangan")));
        target.sendMessage(Component.text("─────────────────", NamedTextColor.DARK_GRAY));
        target.sendMessage(Component.text(inviter.getName(), NamedTextColor.YELLOW)
                .append(Component.text(" ngundang lu ke team ", NamedTextColor.GRAY))
                .append(Component.text(team.getName(), team.getColor())));
        target.sendMessage(accept.append(Component.text("  ")).append(deny));
        target.sendMessage(Component.text("─────────────────", NamedTextColor.DARK_GRAY));
        return null;
    }

    public void accept(Player p) {
        Invite inv = invites.remove(p.getUniqueId());
        if (inv == null || inv.expires() < System.currentTimeMillis()) {
            p.sendMessage(Component.text("Gak ada undangan aktif.", NamedTextColor.RED));
            return;
        }
        Team team = plugin.teams().get(inv.teamKey());
        if (team == null) {
            p.sendMessage(Component.text("Team udah gak ada.", NamedTextColor.RED));
            return;
        }
        String err = plugin.teams().addMember(team, p.getUniqueId(), p.getName());
        if (err != null) {
            p.sendMessage(Component.text(err, NamedTextColor.RED));
            return;
        }
        plugin.teams().broadcast(team, Component.text(p.getName() + " gabung ke team!", NamedTextColor.GREEN));
        plugin.teamHud().refresh(p);
    }

    public void deny(Player p) {
        Invite inv = invites.remove(p.getUniqueId());
        if (inv == null) {
            p.sendMessage(Component.text("Gak ada undangan aktif.", NamedTextColor.RED));
            return;
        }
        p.sendMessage(Component.text("Undangan ditolak.", NamedTextColor.GRAY));
        Player inviter = plugin.getServer().getPlayer(inv.inviter());
        if (inviter != null) {
            inviter.sendMessage(Component.text(p.getName() + " nolak undangan.", NamedTextColor.GRAY));
        }
    }

    public void clear(UUID id) {
        invites.remove(id);
    }
}
