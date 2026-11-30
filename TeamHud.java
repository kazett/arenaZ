package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import id.zetminigames.hud.SideHud;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;

/**
 * HUD lobby: satu sidebar KANAN (agak atas dari tengah) yang isinya tersusun rapi:
 *
 *   [LOGO] ARENAZ              <- judul = logo server
 *   JAM  14:05 WIB             <- kalender
 *   TGL  Sen, 30 Nov 2026
 *
 *   [LOGO] NAMATEAM            <- team (kalau punya)
 *   [LOGO] P1 Ketua ★
 *   [LOGO] P2 Member
 *   ONLINE 2/3
 *
 * Posisi dipegang vanilla (anchor kanan) dan ukuran ikut GUI scale pemain, jadi rapi di HP / laptop / PC
 * dan gak mungkin geser/ketimpa HUD tengah. Auto-off buat pemain yang lagi di dalam match
 * (match punya sidebar sendiri). Tiap pemain bisa matiin sendiri lewat /teamup hud.
 */
public class TeamHud {
    static final String OWNER = "team";
    /** Maks member yang digambar; sisanya jadi "+N lagi" (jaga tinggi sidebar aman di layar kecil). */
    private static final int MAX_SHOWN = 6;

    private static final String[] DAYS = {"Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"};
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"};
    private static final TextColor CYAN = TextColor.color(0x5AD2FF);

    private final ArenaZ plugin;
    private final Set<UUID> off = new HashSet<>();
    private BukkitTask task;

    public TeamHud(ArenaZ plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player p : Bukkit.getOnlinePlayers()) detach(p.getUniqueId());
    }

    /** Dipanggil game pas mulai/selesai. HUD lobby sendiri sudah per-pemain (cek gameOf), jadi cukup bersihin yang lagi main. */
    public void setPaused(boolean paused) {
        if (!paused || plugin.manager() == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.manager().gameOf(p.getUniqueId()) != null) detach(p.getUniqueId());
        }
    }

    /** /teamup hud — nyalain/matiin HUD buat diri sendiri. Return true kalau sekarang ON. */
    public boolean toggle(Player p) {
        boolean nowOn;
        if (off.remove(p.getUniqueId())) {
            nowOn = true;
        } else {
            off.add(p.getUniqueId());
            nowOn = false;
        }
        if (nowOn) refresh(p);
        else detach(p.getUniqueId());
        return nowOn;
    }

    public void refresh(Player p) {
        if (p == null || !p.isOnline()) return;
        SideHud side = plugin.sideHud();
        if (side == null) return;
        if (!plugin.getConfig().getBoolean("team.hud-enabled", true) || off.contains(p.getUniqueId())) {
            detach(p.getUniqueId());
            return;
        }
        if (plugin.manager() != null && plugin.manager().gameOf(p.getUniqueId()) != null) {
            detach(p.getUniqueId());
            return;
        }
        boolean pack = plugin.packReady(p);

        String name = plugin.getConfig().getString("hud.server-name", "ARENAZ");
        Component title = SideHud.logoMark(pack, CYAN)
                .append(Component.text(" " + name, CYAN, TextDecoration.BOLD));

        List<Component> lines = new ArrayList<>();
        addClock(lines);
        lines.add(Component.empty());

        Team t = plugin.teams().of(p);
        if (t == null) {
            lines.add(Component.text("Belum punya team", NamedTextColor.GRAY));
            lines.add(Component.text("/teamup buat bikin", NamedTextColor.DARK_GRAY));
        } else {
            addTeam(lines, t, p, pack);
        }
        side.show(p, OWNER, title, lines);
    }

    private void addClock(List<Component> lines) {
        ZoneId zone;
        try {
            zone = ZoneId.of(plugin.getConfig().getString("hud.timezone", "Asia/Jakarta"));
        } catch (Exception e) {
            zone = ZoneId.systemDefault();
        }
        ZonedDateTime now = ZonedDateTime.now(zone);
        boolean secs = plugin.getConfig().getBoolean("hud.clock-seconds", false);
        String time = String.format("%02d:%02d", now.getHour(), now.getMinute())
                + (secs ? String.format(":%02d", now.getSecond()) : "");
        String date = DAYS[now.getDayOfWeek().getValue() % 7] + ", " + now.getDayOfMonth() + " "
                + MONTHS[now.getMonthValue() - 1] + " " + now.getYear();
        lines.add(SideHud.stat("JAM", time, NamedTextColor.WHITE)
                .append(Component.text(" " + zoneLabel(zone, now), NamedTextColor.DARK_GRAY)));
        lines.add(SideHud.stat("TGL", date, NamedTextColor.WHITE));
    }

    private static String zoneLabel(ZoneId zone, ZonedDateTime now) {
        String id = zone.getId();
        if (id.equals("Asia/Jakarta") || id.equals("Asia/Pontianak")) return "WIB";
        if (id.equals("Asia/Makassar")) return "WITA";
        if (id.equals("Asia/Jayapura")) return "WIT";
        TimeZone tz = TimeZone.getTimeZone(zone);
        return tz.getDisplayName(tz.inDaylightTime(java.util.Date.from(now.toInstant())), TimeZone.SHORT, Locale.ENGLISH);
    }

    private void addTeam(List<Component> lines, Team t, Player viewer, boolean pack) {
        TextColor tc = t.getColor();
        lines.add(SideHud.logo(pack, tc).append(
                Component.text(" " + t.getName().toUpperCase(Locale.ROOT), tc, TextDecoration.BOLD)));

        List<UUID> ids = new ArrayList<>(t.getMembers().keySet());
        int online = 0;
        for (UUID id : ids) if (Bukkit.getPlayer(id) != null) online++;

        // kalau member kebanyakan: tampil MAX_SHOWN-1 pertama + diri sendiri (kalau belum kebagian) + "+N lagi"
        List<Integer> show = new ArrayList<>();
        if (ids.size() <= MAX_SHOWN) {
            for (int i = 0; i < ids.size(); i++) show.add(i);
        } else {
            for (int i = 0; i < MAX_SHOWN - 1; i++) show.add(i);
            int me = ids.indexOf(viewer.getUniqueId());
            if (me >= MAX_SHOWN - 1) show.set(MAX_SHOWN - 2, me);
        }
        for (int i : show) {
            UUID id = ids.get(i);
            lines.add(SideHud.rosterLine(pack, tc, i + 1, t.nameOf(id), Bukkit.getPlayer(id) != null,
                    id.equals(viewer.getUniqueId()), t.isLeader(id) ? "★" : null));
        }
        if (ids.size() > MAX_SHOWN) {
            lines.add(Component.text("+" + (ids.size() - show.size()) + " lagi", NamedTextColor.DARK_GRAY));
        }
        lines.add(SideHud.stat("ONLINE", online + "/" + ids.size(), NamedTextColor.WHITE));
    }

    public void detach(UUID id) {
        if (plugin.sideHud() != null) plugin.sideHud().hide(id, OWNER);
    }

    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) refresh(p);
    }
}
