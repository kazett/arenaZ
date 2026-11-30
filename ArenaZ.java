package id.zetminigames;

import id.zetminigames.core.Commands;
import id.zetminigames.core.GameListener;
import id.zetminigames.core.GameManager;
import id.zetminigames.core.SecretKit;
import id.zetminigames.hud.PackListener;
import id.zetminigames.hud.SideHud;
import id.zetminigames.core.MatchHistory;
import id.zetminigames.team.TeamHud;
import id.zetminigames.team.TeamInviteManager;
import id.zetminigames.team.TeamListener;
import id.zetminigames.team.TeamManager;
import id.zetminigames.team.TeamNametag;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class ArenaZ extends JavaPlugin {
    private GameManager manager;
    private TeamManager teams;
    private TeamInviteManager teamInvites;
    private TeamHud teamHud;
    private TeamNametag teamTags;
    private SideHud sideHud;
    private final Set<UUID> packReady = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        migrateConfig();
        teams = new TeamManager(this);
        teamInvites = new TeamInviteManager(this);
        MatchHistory.migrateLegacy(this);
        sideHud = new SideHud(this);
        teamTags = new TeamNametag(this);
        teamHud = new TeamHud(this);
        teamHud.start();
        manager = new GameManager(this);
        cleanupStaleWorlds();
        Bukkit.getPluginManager().registerEvents(new GameListener(manager), this);
        Bukkit.getPluginManager().registerEvents(new PackListener(this), this);
        Bukkit.getPluginManager().registerEvents(sideHud, this);
        Bukkit.getPluginManager().registerEvents(new SecretKit(this), this);
        Bukkit.getPluginManager().registerEvents(new id.zetminigames.panel.PofGui.Events(this), this);
        Bukkit.getPluginManager().registerEvents(new TeamListener(this), this);
        teamTags.refreshAll();

        Commands commands = new Commands(this);
        for (String name : new String[]{"panel", "pof", "teamup", "teamroster", "pause", "unpause"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(commands);
                c.setTabCompleter(commands);
            }
        }
        getLogger().info("ArenaZ aktif (team + BR team mode).");
    }

    private void migrateConfig() {
        int rev = getConfig().getInt("battleroyale.rev", 0);
        if (rev < 2) {
            getConfig().set("battleroyale.sky.y", 300);
            getConfig().set("battleroyale.sky.radius", 24);
            getConfig().set("battleroyale.pvp-delay-seconds", 30);
        }
        if (rev < 3) {
            getConfig().set("battleroyale.zone.start-size", 1000);
            getConfig().set("battleroyale.zone.stages", null);
            getConfig().set("battleroyale.zone.min-stages", 8);
            getConfig().set("battleroyale.zone.max-stages", 12);
            getConfig().set("battleroyale.center.auto", true);
        }
        if (rev < 4) {
            getConfig().set("team.hud-enabled", true);
            getConfig().set("team.nametag-enabled", true);
        }
        if (rev < 5) {
            getConfig().set("battleroyale.zone.start-size", 5000);
            getConfig().set("battleroyale.zone.total-seconds", 2100);
            getConfig().set("battleroyale.zone.force-gap-seconds", 600);
            getConfig().set("battleroyale.sky.team-radius", 16);
            getConfig().set("battleroyale.sky.team-spacing", 100);
            getConfig().set("battleroyale.rev", 5);
            saveConfig();
        }
        if (!getConfig().contains("team.nametag-enabled")) {
            getConfig().set("team.nametag-enabled", true);
            saveConfig();
        }
    }

    @Override
    public void onDisable() {
        if (teamHud != null) teamHud.stop();
        if (sideHud != null) sideHud.hideAll();
        if (manager != null) manager.shutdown();
        if (teams != null) teams.save();
    }

    public GameManager manager() {
        return manager;
    }

    public TeamManager teams() {
        return teams;
    }

    public TeamInviteManager teamInvites() {
        return teamInvites;
    }

    public TeamHud teamHud() {
        return teamHud;
    }

    public SideHud sideHud() {
        return sideHud;
    }

    public TeamNametag teamTags() {
        return teamTags;
    }

    // ===== Resource pack / HUD =====

    public boolean hudEnabled() {
        return !getConfig().getString("resource-pack.url", "").isBlank();
    }

    public boolean packReady(Player p) {
        return hudEnabled() && packReady.contains(p.getUniqueId());
    }

    public void setPackReady(UUID id, boolean ok) {
        if (ok) packReady.add(id);
        else packReady.remove(id);
    }

    public int headAdvance() {
        return getConfig().getInt("hud.head-advance", 8);
    }

    public int slotWidth() {
        return getConfig().getInt("hud.slot-width", 10);
    }

    public void sendPack(Player p) {
        String url = getConfig().getString("resource-pack.url", "");
        if (url.isBlank()) return;
        byte[] hash = hexToBytes(getConfig().getString("resource-pack.sha1", ""));
        boolean required = getConfig().getBoolean("resource-pack.required", true);
        String prompt = getConfig().getString("resource-pack.prompt", "");
        p.setResourcePack(url, hash, prompt.isBlank() ? null : Component.text(prompt), required);
    }

    private static byte[] hexToBytes(String hex) {
        if (hex == null) return null;
        hex = hex.trim();
        if (hex.length() != 40) return null;
        try {
            byte[] out = new byte[20];
            for (int i = 0; i < 20; i++) {
                out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
            }
            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Hapus sisa world pof_* kalau server sempat crash. */
    private void cleanupStaleWorlds() {
        File[] dirs = Bukkit.getWorldContainer().listFiles();
        if (dirs == null) return;
        for (File d : dirs) {
            if (d.isDirectory() && d.getName().startsWith("pof_") && Bukkit.getWorld(d.getName()) == null) {
                GameManager.deleteRecursive(d);
            }
        }
    }
}
