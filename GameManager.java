package id.zetminigames.core;

import id.zetminigames.battleroyale.BattleRoyaleGame;
import id.zetminigames.deathswap.DeathSwapGame;
import id.zetminigames.mace.MaceGame;
import id.zetminigames.pof.PofGame;
import id.zetminigames.ArenaZ;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public class GameManager {
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 10;

    private final ArenaZ plugin;
    private final Map<UUID, Lobby> lobbies = new HashMap<>();
    private final Map<UUID, Match> games = new HashMap<>();
    private final Set<Match> active = new HashSet<>();
    private final Map<Match, List<UUID>> tagSuspended = new HashMap<>();

    public GameManager(ArenaZ plugin) {
        this.plugin = plugin;
    }

    public boolean busy(UUID id) { return lobbies.containsKey(id) || games.containsKey(id); }
    public Match gameOf(UUID id) { return games.get(id); }
    public Lobby lobbyOf(UUID id) { return lobbies.get(id); }

    /** Cari pending undangan team BR buat ketua (host online/offline tetap ketemu). */
    public Lobby.PendingTeamInvite findPendingTeamInvite(UUID leaderId) {
        for (Lobby l : new HashSet<>(lobbies.values())) {
            Lobby.PendingTeamInvite pend = l.pendingTeamInvites.get(leaderId);
            if (pend != null && pend.expiresAt >= System.currentTimeMillis()) return pend;
        }
        return null;
    }

    /** Lobby yang nunggu ketua ini (buat buka panel roster). */
    public Lobby lobbyPendingFor(UUID leaderId) {
        for (Lobby l : new HashSet<>(lobbies.values())) {
            Lobby.PendingTeamInvite pend = l.pendingTeamInvites.get(leaderId);
            if (pend != null && pend.expiresAt >= System.currentTimeMillis()) return l;
        }
        return null;
    }

    // ===================== LOBBY =====================

    /** Return null kalau sukses, atau pesan error. */
    public String createLobby(Player host, List<Player> invited, GameSettings settings) {
        int total = invited.size() + 1;
        if (settings.testMode && total > 1) return "Mode tes cuma buat sendiri.";
        int min = settings.type.min;
        int max = settings.type.max;
        int lowest = settings.testMode ? settings.type.testMin : min;
        if (settings.type != GameType.BATTLEROYALE && (total < lowest || total > max)) {
            return "Pemain harus " + lowest + "-" + max;
        }
        if (busy(host.getUniqueId())) return "Lu lagi di lobby/game lain.";
        for (Player p : invited) {
            if (!p.isOnline()) return p.getName() + " udah offline.";
            if (busy(p.getUniqueId())) return p.getName() + " lagi di lobby/game lain.";
        }

        Lobby lobby = new Lobby(host.getUniqueId(), settings);
        lobby.invited.add(host.getUniqueId());
        lobby.ready.add(host.getUniqueId());
        lobbies.put(host.getUniqueId(), lobby);
        for (Player p : invited) {
            lobby.invited.add(p.getUniqueId());
            lobbies.put(p.getUniqueId(), lobby);
        }

        String detail = settings.type == GameType.BATTLEROYALE
                ? settings.brModeLabel() + " | " + settings.type.min + "-" + settings.type.max + " pemain"
                : settings.type == GameType.MACE ? "Timer " + GameSettings.fmt(settings.maceSec) + " | Ronde " + settings.rounds
                : settings.type == GameType.DEATHSWAP
                ? "TP " + GameSettings.fmt(settings.swapIntervalSec) + " | Ronde " + settings.rounds
                : "Item " + GameSettings.fmt(settings.itemIntervalSec)
                + " | Border " + GameSettings.fmt(settings.shrinkStartSec)
                + " | " + settings.speed.label
                + " | " + (settings.map == null ? "Random" : settings.map.label);
        Component info = Component.text(detail, NamedTextColor.GRAY);

        host.sendMessage(prefix(settings.type).append(Component.text("Lobby dibuat.", NamedTextColor.YELLOW)));
        host.sendMessage(prefix(settings.type).append(info));
        host.sendMessage(prefix(settings.type).append(button("[BATAL]", NamedTextColor.RED, this::cancel, "Batal")));

        for (Player p : invited) {
            p.sendMessage(prefix(settings.type).append(Component.text(host.getName() + " ngajak main " + settings.type.label, NamedTextColor.YELLOW)));
            p.sendMessage(prefix(settings.type).append(info));
            p.sendMessage(prefix(settings.type)
                    .append(button("[READY]", NamedTextColor.GREEN, this::ready, "Ready"))
                    .append(Component.text("  ", NamedTextColor.GRAY))
                    .append(button("[TOLAK]", NamedTextColor.RED, this::leave, "Tolak")));
        }
        if (settings.type != GameType.BATTLEROYALE && lobby.ready.size() == lobby.invited.size()) startGame(lobby);
        return null;
    }

    public void ready(Player p) {
        Lobby lobby = lobbies.get(p.getUniqueId());
        if (lobby == null) {
            p.sendMessage(prefix().append(Component.text("Gak ada lobby.", NamedTextColor.RED)));
            return;
        }
        if (!lobby.ready.add(p.getUniqueId())) {
            p.sendMessage(prefix(lobby.settings.type).append(Component.text("Lu udah ready.", NamedTextColor.GRAY)));
            return;
        }
        lobbyMsg(lobby, Component.text(p.getName() + " ready (" + lobby.ready.size() + "/" + lobby.invited.size() + ")",
                NamedTextColor.GREEN));
        if (lobby.settings.type != GameType.BATTLEROYALE && lobby.ready.size() == lobby.invited.size()) startGame(lobby);
    }

    /** Tolak lobby / keluar lobby / menyerah di game. */
    public void leave(Player p) {
        Match g = games.get(p.getUniqueId());
        if (g != null) {
            g.forfeit(p);
            return;
        }
        Lobby lobby = lobbies.get(p.getUniqueId());
        if (lobby == null) {
            p.sendMessage(prefix().append(Component.text("Gak ada lobby/game.", NamedTextColor.RED)));
            return;
        }
        if (lobby.settings.type == GameType.BATTLEROYALE) {
            if (!lobby.host.equals(p.getUniqueId())) {
                removeFromLobby(lobby, p.getUniqueId(), p.getName() + " keluar dari lobby.");
                p.sendMessage(prefix(lobby.settings.type).append(Component.text("Keluar lobby.", NamedTextColor.GRAY)));
                return;
            }
            // Host BR: leave gak nutup lobby (biar gak fatal). Nutup cuma lewat Batal.
            p.sendMessage(prefix(lobby.settings.type).append(Component.text(
                    "Host gak bisa leave. Pakai tombol Batal di panel buat nutup lobby.", NamedTextColor.YELLOW)));
            return;
        }
        cancelLobby(lobby, p.getName() + " keluar, lobby batal.");
    }

    public void cancel(Player p) {
        Lobby lobby = lobbies.get(p.getUniqueId());
        if (lobby == null) {
            p.sendMessage(prefix().append(Component.text("Gak ada lobby.", NamedTextColor.RED)));
            return;
        }
        if (!lobby.host.equals(p.getUniqueId())) {
            p.sendMessage(prefix(lobby.settings.type).append(Component.text("Cuma host.", NamedTextColor.RED)));
            return;
        }
        cancelLobby(lobby, "Lobby dibatal.");
    }

    private void cancelLobby(Lobby lobby, String reason) {
        Component c = prefix(lobby.settings.type).append(Component.text(reason, NamedTextColor.RED));
        for (UUID id : lobby.invited) {
            lobbies.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(c);
        }
        for (UUID id : new ArrayList<>(lobby.spectators)) {
            lobbies.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(c);
        }
        lobby.spectators.clear();
    }

    private void startGame(Lobby lobby) {
        List<Player> players = new ArrayList<>();
        for (UUID id : lobby.invited) {
            lobbies.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null) players.add(p);
        }
        if (players.size() < (lobby.settings.testMode ? lobby.settings.type.testMin : lobby.settings.type.min)) {
            for (Player p : players) {
                p.sendMessage(prefix(lobby.settings.type).append(Component.text("Ada yang offline, batal.", NamedTextColor.RED)));
            }
            return;
        }
        Collections.shuffle(players);
        List<Player> specs = new ArrayList<>();
        if (lobby.settings.type == GameType.BATTLEROYALE) {
            for (UUID id : new ArrayList<>(lobby.spectators)) {
                lobbies.remove(id);
                Player sp = Bukkit.getPlayer(id);
                if (sp != null && sp.isOnline()) specs.add(sp);
            }
            lobby.spectators.clear();
        }
        Match g = switch (lobby.settings.type) {
            case DEATHSWAP -> new DeathSwapGame(plugin, this, players, lobby.settings);
            case MACE -> new MaceGame(plugin, this, players, lobby.settings);
            case BATTLEROYALE -> new BattleRoyaleGame(plugin, this, players, lobby.settings,
                    Map.copyOf(lobby.matchTeam), lobby.host, specs);
            default -> new PofGame(plugin, this, players, lobby.settings);
        };
        active.add(g);
        for (Player p : players) games.put(p.getUniqueId(), g);
        for (Player p : specs) games.put(p.getUniqueId(), g);
        if (!(lobby.settings.type == GameType.BATTLEROYALE && lobby.settings.brTeamMode)) {
            List<UUID> tagged = new ArrayList<>(g.playerIds());
            tagSuspended.put(g, tagged);
            plugin.teamTags().suspend(tagged);
        }
        plugin.teamHud().setPaused(true);
        if (!g.begin()) {
            plugin.teamHud().setPaused(false);
            for (Player p : players) {
                p.sendMessage(prefix(lobby.settings.type).append(Component.text("Gagal bikin world.", NamedTextColor.RED)));
            }
            unregister(g);
        }
    }


    /** Undang spectator BR (per player). Return null = sukses. */
    public String inviteSpectator(Player host, List<Player> picked) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (lobby.settings.type != GameType.BATTLEROYALE) return "Spectator cuma buat Battle Royale.";
        if (picked == null || picked.isEmpty()) return "Pilih minimal 1 player.";
        for (Player p : picked) {
            if (!p.isOnline()) return p.getName() + " offline.";
            if (lobby.invited.contains(p.getUniqueId())) return p.getName() + " udah di roster/invite play.";
            if (lobby.spectators.contains(p.getUniqueId())) return p.getName() + " udah spectator.";
            if (busy(p.getUniqueId()) && lobbyOf(p.getUniqueId()) != lobby) {
                return p.getName() + " lagi di lobby/game lain.";
            }
        }
        for (Player p : picked) {
            lobby.spectators.add(p.getUniqueId());
            lobbies.put(p.getUniqueId(), lobby);
            p.sendMessage(prefix(lobby.settings.type).append(Component.text(host.getName()
                    + " ngundang lu jadi SPECTATOR BR.", NamedTextColor.AQUA)));
            p.sendMessage(prefix(lobby.settings.type).append(Component.text(
                    "Di game: /pause buat jeda, /unpause (cuma yang pause).", NamedTextColor.GRAY)));
        }
        return null;
    }

    public String invite(Player host, List<Player> picked) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (lobby.settings.testMode) return "Matiin MODE TES dulu buat ngundang pemain.";
        if (picked.isEmpty()) return "Pilih minimal 1 pemain.";
        int max = lobby.settings.type.max;
        if (lobby.invited.size() + picked.size() > max) return "Maksimal " + max + " pemain.";
        for (Player p : picked) {
            if (!p.isOnline()) return p.getName() + " udah offline.";
            if (busy(p.getUniqueId())) return p.getName() + " lagi di lobby/game lain.";
        }
        Component info = Component.text(lobby.settings.brModeLabel() + " | " + lobby.settings.type.min + "-" + max + " pemain", NamedTextColor.GRAY);
        for (Player p : picked) {
            lobby.invited.add(p.getUniqueId());
            lobbies.put(p.getUniqueId(), lobby);
            p.sendMessage(prefix(lobby.settings.type).append(Component.text(host.getName() + " ngajak main " + lobby.settings.type.label, NamedTextColor.YELLOW)));
            p.sendMessage(prefix(lobby.settings.type).append(info));
            p.sendMessage(prefix(lobby.settings.type)
                    .append(button("[READY]", NamedTextColor.GREEN, this::ready, "Ready"))
                    .append(Component.text("  ", NamedTextColor.GRAY))
                    .append(button("[TOLAK]", NamedTextColor.RED, this::leave, "Tolak")));
        }
        return null;
    }

    public String startLobby(Player host) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        boolean test = lobby.settings.testMode;
        if (test && lobby.invited.size() > 1) return "Mode tes cuma buat sendiri. Matiin MODE TES atau batalin undangan.";
        int min = test ? lobby.settings.type.testMin : lobby.settings.type.min;
        if (lobby.ready.size() < min) return "Minimal " + min + " pemain READY (sekarang " + lobby.ready.size() + ").";
        if (lobby.settings.brTeamMode && !test) {
            // setiap ready player harus punya matchTeam; host wajib Host Join dulu
            for (UUID id : lobby.ready) {
                if (!lobby.matchTeam.containsKey(id)) {
                    Player pp = Bukkit.getPlayer(id);
                    String n = pp != null ? pp.getName() : "Player";
                    return n + " belum terdaftar di roster team (Host Join / Undang Team).";
                }
            }
            // jumlah player per team harus = brTeamSize
            Map<String, Integer> counts = new HashMap<>();
            for (UUID id : lobby.ready) {
                String tk = lobby.matchTeam.get(id);
                counts.merge(tk, 1, Integer::sum);
            }
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                if (e.getValue() != lobby.settings.brTeamSize) {
                    return "Team " + e.getKey() + " roster-nya " + e.getValue()
                            + ", harus " + lobby.settings.brTeamSize + ".";
                }
            }
        }
        for (UUID id : new ArrayList<>(lobby.invited)) {
            if (lobby.ready.contains(id)) continue;
            lobby.invited.remove(id);
            lobbies.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(prefix(lobby.settings.type).append(Component.text("Game udah mulai.", NamedTextColor.GRAY)));
        }
        startGame(lobby);
        return null;
    }

    /** Host Battle Royale: nyalain / matiin MODE TES. Return null kalau sukses, atau pesan error. */
    public String toggleTestMode(Player host) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (lobby.settings.type != GameType.BATTLEROYALE) return "Cuma buat Battle Royale.";
        if (!lobby.settings.testMode && lobby.invited.size() > 1) {
            return "Mode tes cuma buat sendiri. Keluarin pemain lain dulu (atau batalin lobby).";
        }
        lobby.settings.testMode = !lobby.settings.testMode;
        return null;
    }

    private void removeFromLobby(Lobby lobby, UUID id, String note) {
        lobby.invited.remove(id);
        lobby.ready.remove(id);
        lobby.matchTeam.remove(id);
        lobby.spectators.remove(id);
        lobby.pendingTeamInvites.remove(id);
        lobbies.remove(id);
        Player host = Bukkit.getPlayer(lobby.host);
        if (host != null) host.sendMessage(prefix(lobby.settings.type).append(Component.text(note, NamedTextColor.GRAY)));
    }


    // ===================== BR TEAM LOBBY =====================

    /** Host join sebagai roster team-nya (brTeamMode). Roster dipilih ketua (bisa host). */
    public String hostJoinTeam(Player host, List<Player> roster) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (!lobby.settings.brTeamMode) return "Host Join cuma buat mode Team.";
        if (lobby.settings.testMode) return "Matiin MODE TES dulu.";
        return addTeamRoster(lobby, host, roster);
    }

    /** Kirim undangan team ke ketua. Ketua nanti pilih roster. */
    public String inviteTeam(Player host, String teamKey) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (!lobby.settings.brTeamMode) return "Undang Team cuma buat mode Team.";
        if (lobby.settings.testMode) return "Matiin MODE TES dulu.";
        var team = plugin.teams().get(teamKey);
        if (team == null) return "Team gak ketemu.";
        Player leader = Bukkit.getPlayer(team.getLeader());
        if (leader == null || !leader.isOnline()) return "Ketua team offline.";
        if (busy(leader.getUniqueId()) && lobbyOf(leader.getUniqueId()) != lobby) {
            return leader.getName() + " lagi di lobby/game lain.";
        }
        // sudah ada member team ini di lobby?
        for (Map.Entry<UUID, String> e : lobby.matchTeam.entrySet()) {
            if (team.getKey().equals(e.getValue()) && lobby.invited.contains(e.getKey())) {
                return "Team " + team.getName() + " udah di lobby.";
            }
        }
        long exp = System.currentTimeMillis() + 90_000L;
        lobby.pendingTeamInvites.put(leader.getUniqueId(), new Lobby.PendingTeamInvite(team.getKey(), exp));
        int need = lobby.settings.brTeamSize;
        leader.sendMessage(prefix(lobby.settings.type).append(Component.text(host.getName() + " ngundang team " + team.getName()
                + " (mode " + lobby.settings.brModeLabel() + ", pilih " + need + " player).", NamedTextColor.YELLOW)));
        leader.sendMessage(prefix(lobby.settings.type).append(Component.text("Pakai /teamroster buat pilih roster & terima.", NamedTextColor.GRAY)));
        // kalau leader belum di map lobby (pending only), track lightly via pending map only
        return null;
    }

    /** Ketua konfirmasi roster untuk pending invite / host join. */
    public String acceptTeamRoster(Player leader, List<Player> roster) {
        Lobby lobby = null;
        // cari lobby yang nunggu ketua ini
        for (Lobby l : new HashSet<>(lobbies.values())) {
            Lobby.PendingTeamInvite pend = l.pendingTeamInvites.get(leader.getUniqueId());
            if (pend != null) {
                lobby = l;
                break;
            }
        }
        // host join path: host is leader and already owns lobby without pending
        if (lobby == null) {
            Lobby own = lobbies.get(leader.getUniqueId());
            if (own != null && own.host.equals(leader.getUniqueId()) && own.settings.brTeamMode) {
                return addTeamRoster(own, leader, roster);
            }
            return "Gak ada undangan team aktif.";
        }
        Lobby.PendingTeamInvite pend = lobby.pendingTeamInvites.get(leader.getUniqueId());
        if (pend == null) return "Gak ada undangan team aktif.";
        if (pend.expiresAt < System.currentTimeMillis()) {
            lobby.pendingTeamInvites.remove(leader.getUniqueId());
            return "Undangan kadaluarsa.";
        }
        var team = plugin.teams().get(pend.teamKey);
        if (team == null || !team.isLeader(leader.getUniqueId())) {
            lobby.pendingTeamInvites.remove(leader.getUniqueId());
            return "Lu bukan ketua team itu.";
        }
        String err = addTeamRoster(lobby, leader, roster);
        if (err == null) lobby.pendingTeamInvites.remove(leader.getUniqueId());
        return err;
    }

    private String addTeamRoster(Lobby lobby, Player leader, List<Player> roster) {
        int need = lobby.settings.brTeamSize;
        if (roster == null || roster.size() != need) {
            return "Pilih tepat " + need + " player (mode " + lobby.settings.brModeLabel() + ").";
        }
        var team = plugin.teams().of(leader);
        if (team == null) return "Lu gak punya team.";
        if (!team.isLeader(leader.getUniqueId())) return "Cuma ketua yang pilih roster.";
        // validasi semua online, 1 team, belum busy
        Set<UUID> seen = new HashSet<>();
        for (Player p : roster) {
            if (p == null || !p.isOnline()) return "Ada player offline.";
            if (!seen.add(p.getUniqueId())) return "Player duplikat.";
            if (!team.isMember(p.getUniqueId())) return p.getName() + " bukan member team " + team.getName() + ".";
            Lobby other = lobbies.get(p.getUniqueId());
            if (other != null && other != lobby) return p.getName() + " lagi di lobby lain.";
            if (gameOf(p.getUniqueId()) != null) return p.getName() + " lagi main.";
        }
        // ganti roster: buang member lama team yang sama yang gak ikut roster baru
        for (UUID id : new ArrayList<>(lobby.invited)) {
            if (!team.getKey().equals(lobby.matchTeam.get(id))) continue;
            if (seen.contains(id)) continue;
            if (id.equals(lobby.host)) {
                lobby.matchTeam.remove(id);
                lobby.ready.remove(id);
                continue;
            }
            lobby.invited.remove(id);
            lobby.ready.remove(id);
            lobby.matchTeam.remove(id);
            lobbies.remove(id);
            Player op = Bukkit.getPlayer(id);
            if (op != null) op.sendMessage(prefix(lobby.settings.type).append(Component.text(
                    "Roster team diganti, lu dikeluarkan dari lobby.", NamedTextColor.GRAY)));
        }
        if (lobby.invited.size() + roster.size() > lobby.settings.type.max) {
            // host mungkin sudah di invited tanpa matchTeam
            int add = 0;
            for (Player p : roster) {
                if (!lobby.invited.contains(p.getUniqueId())) add++;
            }
            if (lobby.invited.size() + add > lobby.settings.type.max) {
                return "Lobby penuh (max " + lobby.settings.type.max + ").";
            }
        }
        Component info = Component.text(lobby.settings.brModeLabel() + " · team " + team.getName(), NamedTextColor.GRAY);
        Player hostP = Bukkit.getPlayer(lobby.host);
        for (Player p : roster) {
            UUID id = p.getUniqueId();
            boolean wasIn = lobby.invited.contains(id);
            lobby.invited.add(id);
            lobby.matchTeam.put(id, team.getKey());
            lobbies.put(id, lobby);
            if (!wasIn && !id.equals(lobby.host)) {
                p.sendMessage(prefix(lobby.settings.type).append(Component.text("Team " + team.getName() + " masuk lobby BR ("
                        + lobby.settings.brModeLabel() + ").", NamedTextColor.YELLOW)));
                p.sendMessage(prefix(lobby.settings.type).append(info));
                p.sendMessage(prefix(lobby.settings.type)
                        .append(button("[READY]", NamedTextColor.GREEN, this::ready, "Ready"))
                        .append(Component.text("  ", NamedTextColor.GRAY))
                        .append(button("[TOLAK]", NamedTextColor.RED, this::leave, "Tolak")));
            }
        }
        // host yang join lewat Host Join: auto ready
        if (roster.stream().anyMatch(p -> p.getUniqueId().equals(lobby.host))) {
            lobby.ready.add(lobby.host);
        }
        if (hostP != null) {
            hostP.sendMessage(prefix(lobby.settings.type).append(Component.text("Team " + team.getName() + " join: "
                    + roster.stream().map(Player::getName).reduce((a, b) -> a + ", " + b).orElse(""), NamedTextColor.GREEN)));
        }
        return null;
    }

    public String setBrMode(Player host, boolean teamMode, int teamSize) {
        Lobby lobby = lobbies.get(host.getUniqueId());
        if (lobby == null || !lobby.host.equals(host.getUniqueId())) return "Lu bukan host lobby.";
        if (lobby.settings.type != GameType.BATTLEROYALE) return "Cuma Battle Royale.";
        if (lobby.settings.brTeamMode != teamMode || (teamMode && lobby.settings.brTeamSize != teamSize)) {
            for (UUID id : new ArrayList<>(lobby.invited)) {
                if (id.equals(lobby.host)) continue;
                lobby.invited.remove(id);
                lobby.ready.remove(id);
                lobby.matchTeam.remove(id);
                lobbies.remove(id);
                Player p = Bukkit.getPlayer(id);
                if (p != null) p.sendMessage(prefix(lobby.settings.type).append(Component.text("Mode lobby diganti, undangan dibatalin.", NamedTextColor.GRAY)));
            }
            lobby.pendingTeamInvites.clear();
            lobby.matchTeam.clear();
            if (teamMode) {
                lobby.ready.remove(lobby.host);
            } else {
                lobby.ready.add(lobby.host);
            }
        }
        lobby.settings.brTeamMode = teamMode;
        lobby.settings.brTeamSize = Math.max(2, Math.min(4, teamSize));
        return null;
    }


    // ===================== GAME =====================

    public void unregister(Match g) {
        for (UUID id : g.playerIds()) games.remove(id, g);
        active.remove(g);
        List<UUID> tagged = tagSuspended.remove(g);
        if (tagged != null) plugin.teamTags().resume(tagged);
        if (active.isEmpty()) plugin.teamHud().setPaused(false);
    }

    public void forget(UUID id) {
        games.remove(id);
        Lobby l = lobbies.get(id);
        if (l == null) return;
        Player p = Bukkit.getPlayer(id);
        String who = p != null ? p.getName() : "Pemain";
        // BR: host disconnect → lobby TETAP HIDUP (setting + invite sama)
        if (l.settings.type == GameType.BATTLEROYALE) {
            if (l.host.equals(id)) {
                lobbyMsg(l, Component.text("Host disconnect. Lobby tetap jalan — host /panel lagi buat lanjut.", NamedTextColor.YELLOW));
                return;
            }
            removeFromLobby(l, id, who + " disconnect, keluar lobby.");
            return;
        }
        // Game non-BR: siapa pun disconnect → lobby batal (perilaku lama)
        cancelLobby(l, who + " keluar, lobby batal.");
    }

    public void shutdown() {
        for (Match g : new ArrayList<>(active)) g.forceShutdown();
        active.clear();
        games.clear();
        lobbies.clear();
    }

    // ===================== UTIL =====================

    private void lobbyMsg(Lobby lobby, Component c) {
        Component pre = prefix(lobby.settings.type);
        for (UUID id : lobby.invited) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(pre.append(c));
        }
        for (UUID id : lobby.spectators) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(pre.append(c));
        }
    }

    private static Component prefix() {
        return Component.text("[MINIGAMES] ", NamedTextColor.GOLD);
    }

    private static Component prefix(GameType type) {
        return type != null ? type.prefix() : prefix();
    }

    private Component prefixOf(Player p) {
        Lobby l = lobbies.get(p.getUniqueId());
        if (l != null) return prefix(l.settings.type);
        Match g = games.get(p.getUniqueId());
        // games don't expose type easily; default
        return prefix();
    }

    /** Tombol klik di chat TANPA command (pakai click callback). */
    private Component button(String label, NamedTextColor color, Consumer<Player> action, String hover) {
        return Component.text(label, color, TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> action.accept(p));
                    }
                }, ClickCallback.Options.builder()
                        .uses(ClickCallback.UNLIMITED_USES)
                        .lifetime(Duration.ofMinutes(3))
                        .build()))
                .hoverEvent(HoverEvent.showText(Component.text(hover)));
    }

    public static void deleteRecursive(File folder) {
        if (folder == null || !folder.exists()) return;
        try (Stream<java.nio.file.Path> walk = Files.walk(folder.toPath())) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
        }
    }
}
