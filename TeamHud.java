package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * HUD team 1 baris — nama + online count.
 * Bossbar full-width = flex di semua resolusi tanpa numpuk.
 * Auto-off saat match minigame.
 */
public class TeamHud {
    private final ArenaZ plugin;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private BukkitTask task;
    private boolean pausedForMatch;

    public TeamHud(ArenaZ plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 40L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (UUID id : new ArrayList<>(bars.keySet())) detach(id);
    }

    public void setPaused(boolean paused) {
        this.pausedForMatch = paused;
        if (paused) {
            for (UUID id : new ArrayList<>(bars.keySet())) detach(id);
        }
    }

    public void refresh(Player p) {
        if (p == null || !p.isOnline()) return;
        if (pausedForMatch || !plugin.getConfig().getBoolean("team.hud-enabled", true)) {
            detach(p.getUniqueId());
            return;
        }
        if (plugin.manager() != null && plugin.manager().gameOf(p.getUniqueId()) != null) {
            detach(p.getUniqueId());
            return;
        }
        Team t = plugin.teams().of(p);
        if (t == null) {
            detach(p.getUniqueId());
            return;
        }
        int online = plugin.teams().onlineMembers(t).size();
        boolean leader = t.isLeader(p.getUniqueId());

        Component name = Component.empty()
                .append(Component.text(t.getName(), t.getColor(), TextDecoration.BOLD))
                .append(Component.text("  ", NamedTextColor.DARK_GRAY))
                .append(Component.text(online + "/" + t.size(), NamedTextColor.GRAY));
        if (leader) {
            name = name.append(Component.text("  ·  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("KETUA", NamedTextColor.GOLD));
        }

        BossBar bar = bars.get(p.getUniqueId());
        if (bar == null) {
            bar = BossBar.bossBar(name, 1f, bossColor(t.getColor()), BossBar.Overlay.PROGRESS);
            bars.put(p.getUniqueId(), bar);
            p.showBossBar(bar);
        } else {
            bar.name(name);
            bar.color(bossColor(t.getColor()));
        }
    }

    private static BossBar.Color bossColor(NamedTextColor c) {
        if (c == null) return BossBar.Color.WHITE;
        if (c.equals(NamedTextColor.RED) || c.equals(NamedTextColor.DARK_RED)) return BossBar.Color.RED;
        if (c.equals(NamedTextColor.GOLD) || c.equals(NamedTextColor.YELLOW)) return BossBar.Color.YELLOW;
        if (c.equals(NamedTextColor.GREEN) || c.equals(NamedTextColor.DARK_GREEN)) return BossBar.Color.GREEN;
        if (c.equals(NamedTextColor.AQUA) || c.equals(NamedTextColor.BLUE) || c.equals(NamedTextColor.DARK_AQUA))
            return BossBar.Color.BLUE;
        if (c.equals(NamedTextColor.LIGHT_PURPLE) || c.equals(NamedTextColor.DARK_PURPLE)) return BossBar.Color.PURPLE;
        return BossBar.Color.WHITE;
    }

    public void detach(UUID id) {
        BossBar bar = bars.remove(id);
        if (bar == null) return;
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.hideBossBar(bar);
    }

    private void tick() {
        if (pausedForMatch) return;
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }
}
