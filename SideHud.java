package id.zetminigames.hud;

import id.zetminigames.ArenaZ;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * HUD samping (sidebar scoreboard) per pemain.
 *
 * Kenapa sidebar: posisinya dipasang vanilla di KANAN-TENGAH layar dan ikut GUI scale pemain, jadi otomatis
 * rapi di HP / laptop / PC / resolusi apa pun, gak numpuk sama HUD tengah. Angka merah bawaan disembunyiin
 * (number format blank), tiap baris pakai custom name (Component) jadi bisa warna / font / ikon pack.
 *
 * Tiap pemain dikasih scoreboard pribadi selama sidebar tampil; nametag team di-mirror ke board itu
 * oleh TeamNametag, jadi [TEAM] di atas kepala tetap muncul.
 */
public final class SideHud implements Listener {
    /** Font ikon sidebar (hud_side.json): shield team, ascent 7 supaya lurus sama teks biasa. */
    public static final Key FONT = Key.key("zetminigames", "hud_side");
    public static final String ICON = "";
    private static final int MAX_LINES = 15;

    private final ArenaZ plugin;
    private final Map<UUID, Slot> slots = new HashMap<>();

    private static final class Slot {
        String owner;
        Scoreboard board;
        Objective obj;
        Component title;
        List<Component> lines = new ArrayList<>();
    }

    public SideHud(ArenaZ plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("hud.sidebar-enabled", true);
    }

    public int lift() {
        return Math.max(0, plugin.getConfig().getInt("hud.sidebar-lift", 3));
    }

    /** Logo server (butuh pack), fallback ◆ kalau pack belum ke-load. */
    public static Component logoMark(boolean pack, TextColor color) {
        if (pack) return Component.text(LOGO, color).font(FONT);
        return Component.text("\u25C6", color);
    }

    /** Semua board pribadi yang lagi aktif (buat mirror nametag team). */
    public Collection<Scoreboard> boards() {
        List<Scoreboard> l = new ArrayList<>();
        for (Slot s : slots.values()) l.add(s.board);
        return l;
    }

    /**
     * Tampilkan / update sidebar. owner = siapa yang punya ("team", "br", ...), supaya HUD lobby gak
     * ngehapus sidebar milik match dan sebaliknya.
     */
    public void show(Player p, String owner, Component title, List<Component> content) {
        if (p == null || !p.isOnline() || !enabled()) return;
        // Sidebar vanilla selalu rata tengah vertikal. Baris kosong di bawah = isi naik ke atas (tiap baris ~4.5px).
        List<Component> lines = new ArrayList<>(content);
        for (int i = 0; i < lift() && lines.size() < LIFT_CAP; i++) lines.add(Component.empty());
        Slot s = slots.get(p.getUniqueId());
        if (s == null) {
            s = new Slot();
            s.board = Bukkit.getScoreboardManager().getNewScoreboard();
            s.obj = s.board.registerNewObjective("zm_side", Criteria.DUMMY, title, RenderType.INTEGER);
            s.obj.numberFormat(NumberFormat.blank());
            s.obj.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
            slots.put(p.getUniqueId(), s);
            if (plugin.teamTags() != null) plugin.teamTags().sync(s.board);
            p.setScoreboard(s.board);
        } else if (p.getScoreboard() != s.board) {
            p.setScoreboard(s.board);
        }
        s.owner = owner;

        if (!title.equals(s.title)) {
            s.obj.displayName(title);
            s.title = title;
        }
        int n = Math.min(lines.size(), MAX_LINES);
        for (int i = 0; i < n; i++) {
            Component line = lines.get(i);
            if (i < s.lines.size() && s.lines.get(i).equals(line)) continue;
            var score = s.obj.getScore(entry(i));
            score.customName(line);
            score.numberFormat(NumberFormat.blank());
            score.setScore(n - i);        // baris pertama = skor paling besar = paling atas
        }
        for (int i = n; i < s.lines.size(); i++) s.board.resetScores(entry(i));
        // skor harus disusun ulang kalau jumlah baris berubah
        if (s.lines.size() != n) {
            for (int i = 0; i < n; i++) s.obj.getScore(entry(i)).setScore(n - i);
        }
        s.lines = new ArrayList<>(lines.subList(0, n));
    }

    /** Sembunyikan sidebar kalau owner-nya cocok. */
    public void hide(Player p, String owner) {
        if (p == null) return;
        Slot s = slots.get(p.getUniqueId());
        if (s == null || (owner != null && !owner.equals(s.owner))) return;
        slots.remove(p.getUniqueId());
        if (p.isOnline()) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        try {
            s.obj.unregister();
        } catch (IllegalStateException ignored) {
        }
    }

    public void hide(UUID id, String owner) {
        hide(Bukkit.getPlayer(id), owner);
        Slot s = slots.get(id);
        if (s != null && (owner == null || owner.equals(s.owner)) && Bukkit.getPlayer(id) == null) slots.remove(id);
    }

    public void hideAll() {
        for (UUID id : new ArrayList<>(slots.keySet())) hide(id, null);
    }

    public boolean has(UUID id, String owner) {
        Slot s = slots.get(id);
        return s != null && owner.equals(s.owner);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        slots.remove(e.getPlayer().getUniqueId());
    }

    private static String entry(int i) {
        return "§" + Integer.toHexString(i);
    }

    // ================= BAHAN KOMPONEN (biar semua HUD satu gaya) =================

    /** Ikon shield warna team (butuh pack), fallback kotak kecil kalau pack belum ke-load. */
    public static Component logo(boolean pack, TextColor color) {
        if (pack) return Component.text(ICON, color).font(FONT);
        return Component.text("■", color);
    }

    /** Satu baris roster: [LOGO] P1 NamaPlayer. */
    public static Component rosterLine(boolean pack, TextColor teamColor, int slot, String name,
                                       boolean online, boolean me, String tail) {
        Component c = logo(pack, online ? teamColor : NamedTextColor.DARK_GRAY)
                .append(Component.text(" P" + slot + " ", online ? teamColor : NamedTextColor.DARK_GRAY,
                        TextDecoration.BOLD));
        Component n = Component.text(name, online ? (me ? NamedTextColor.WHITE : NamedTextColor.GRAY)
                : NamedTextColor.DARK_GRAY);
        if (me) n = n.decoration(TextDecoration.BOLD, true);
        if (!online) n = n.decoration(TextDecoration.STRIKETHROUGH, true);
        c = c.append(n);
        if (tail != null && !tail.isEmpty()) c = c.append(Component.text(" " + tail, NamedTextColor.DARK_GRAY));
        return c;
    }

    /** Baris "LABEL  nilai" (label abu-abu kecil, nilai berwarna). */
    public static Component stat(String label, String value, TextColor valueColor) {
        return Component.text(label + " ", NamedTextColor.GRAY)
                .append(Component.text(value, valueColor, TextDecoration.BOLD));
    }
}
