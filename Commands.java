package id.zetminigames.core;

import id.zetminigames.panel.Panels;
import id.zetminigames.team.TeamPanels;
import id.zetminigames.ArenaZ;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public class Commands implements CommandExecutor, TabCompleter {
    private final ArenaZ plugin;

    public Commands(ArenaZ plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Cuma buat player.");
            return true;
        }
        String name = cmd.getName().toLowerCase();
        if (name.equals("pause") || name.equals("unpause")) {
            return handlePause(p, name.equals("unpause"));
        }
        if (name.equals("teamup") || name.equals("tu") || name.equals("team")) {
            return handleTeamup(p, args);
        }
        if (name.equals("teamroster") || name.equals("roster") || name.equals("tr")) {
            if (!Panels.hasPendingTeamInvite(plugin, p)) {
                p.sendMessage(Component.text("Gak ada undangan roster BR aktif.", NamedTextColor.RED));
                p.sendMessage(Component.text("Kalau baru diundang, tunggu host undang team dulu.", NamedTextColor.GRAY));
                return true;
            }
            Panels.openBrPickRoster(plugin, p, false, null);
            return true;
        }
        GameManager m = plugin.manager();
        if (name.equals("panel")) {
            // 1) lagi main
            if (m.gameOf(p.getUniqueId()) != null) {
                Panels.openInGame(plugin, p);
                return true;
            }
            // 2) lagi di lobby (host / member) — termasuk host reconnect
            if (m.lobbyOf(p.getUniqueId()) != null) {
                Panels.openLobby(plugin, p);
                return true;
            }
            // 3) admin → panel games (buat lobby). Admin yg diundang roster: pakai /teamroster
            if (p.hasPermission("pof.admin")) {
                Panels.openMain(plugin, p);
                return true;
            }
            // 4) player biasa
            Panels.openPlayer(plugin, p);
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "ready" -> m.ready(p);
            case "leave" -> m.leave(p);
            case "cancel" -> m.cancel(p);
            default -> p.sendMessage(Component.text("Pakai /panel", NamedTextColor.YELLOW));
        }
        return true;
    }

    private boolean handlePause(Player p, boolean unpause) {
        var g = plugin.manager().gameOf(p.getUniqueId());
        if (!(g instanceof id.zetminigames.battleroyale.BattleRoyaleGame br)) {
            p.sendMessage(Component.text("/pause dan /unpause cuma di Battle Royale.", NamedTextColor.RED));
            return true;
        }
        String err = unpause ? br.unpause(p) : br.pause(p);
        if (err != null) p.sendMessage(Component.text(err, NamedTextColor.RED));
        return true;
    }

    private boolean handleTeamup(Player p, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        switch (sub) {
            case "accept" -> plugin.teamInvites().accept(p);
            case "deny", "tolak" -> plugin.teamInvites().deny(p);
            case "leave" -> {
                String err = plugin.teams().leave(p);
                p.sendMessage(Component.text(err == null ? "Keluar dari team." : err,
                        err == null ? NamedTextColor.GRAY : NamedTextColor.RED));
                if (err == null) plugin.teamHud().detach(p.getUniqueId());
            }
            case "hud" -> {
                boolean on = plugin.getConfig().getBoolean("team.hud-enabled", true);
                plugin.getConfig().set("team.hud-enabled", !on);
                plugin.saveConfig();
                if (on) plugin.teamHud().detach(p.getUniqueId());
                else plugin.teamHud().refresh(p);
                p.sendMessage(Component.text("Team HUD: " + (!on ? "ON" : "OFF"), NamedTextColor.YELLOW));
            }
            default -> TeamPanels.open(plugin, p);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        String name = cmd.getName().toLowerCase();
        if (name.equals("pof") && args.length == 1) {
            return List.of("ready", "leave", "cancel");
        }
        if ((name.equals("teamup") || name.equals("tu") || name.equals("team")) && args.length == 1) {
            return List.of("accept", "deny", "leave", "hud");
        }
        return List.of();
    }
}
