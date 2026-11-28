package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class TeamListener implements Listener {
    private final ArenaZ plugin;

    public TeamListener(ArenaZ plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Team t = plugin.teams().of(e.getPlayer());
        if (t != null) {
            // update last known name
            t.getMembers().put(e.getPlayer().getUniqueId(), e.getPlayer().getName());
            plugin.teams().save();
            plugin.teamTags().refresh(t);
            plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> plugin.teamHud().refresh(e.getPlayer()), 20L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.teamHud().detach(e.getPlayer().getUniqueId());
        plugin.teamInvites().clear(e.getPlayer().getUniqueId());
    }
}
