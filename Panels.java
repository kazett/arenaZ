package id.zetminigames.panel;

import id.zetminigames.core.GameSettings;
import id.zetminigames.core.GameType;
import id.zetminigames.hud.Hud;
import id.zetminigames.core.Lobby;
import id.zetminigames.core.Match;
import id.zetminigames.pof.PofMap;
import id.zetminigames.pof.ShrinkSpeed;
import id.zetminigames.ArenaZ;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Panels {
    private Panels() {}

    private static final Key PANEL_FONT = Key.key("zetminigames", "panel");
    private static final int W = 320;
    private static final int HALF = 158;
    private static final TextColor LABEL = TextColor.color(0x9FD8FF);
    private static final TextColor HINT = TextColor.color(0x7FA8D8);
    private static final TextColor ACCENT = TextColor.color(0x5AD2FF);

    static final class Draft {
        String itemText = "60s";
        String borderText = "5m";
        String speed = "SEDANG";
        boolean test = false;
        String testPillars = "4";
        String rounds = "1";
        boolean draw = false;
        boolean skip = true;
        boolean unique = true;
        GameType type = GameType.POF;
        String swapText = "5m";
        String maceText = "15s";
        String map = "RANDOM";
    }

    private static Draft draftOf(GameType type) {
        Draft d = new Draft();
        d.type = type;
        return d;
    }

    private static Component title(ArenaZ plugin, Player p, String t) {
        Component text = Component.text(t, NamedTextColor.GOLD, TextDecoration.BOLD);
        if (plugin.packReady(p)) {
            return Component.text(Hud.LOGO, NamedTextColor.WHITE).font(Hud.FONT)
                    .append(Component.text(" ")).append(text);
        }
        return text;
    }

    private static Component banner(ArenaZ plugin, Player p, GameType type, String fallback) {
        if (!plugin.packReady(p)) {
            return Component.text(fallback, NamedTextColor.GOLD, TextDecoration.BOLD);
        }
        String glyph = switch (type) {
            case POF -> "\uE100";
            case DEATHSWAP -> "\uE101";
            case MACE -> "\uE102";
            case BATTLEROYALE -> "\uE103";
        };
        return Component.text(glyph, NamedTextColor.WHITE).font(PANEL_FONT);
    }

    private static DialogBody step(ArenaZ plugin, Player p, int n, String label) {
        if (!plugin.packReady(p)) {
            return DialogBody.plainMessage(Component.text("Langkah " + n + "/3 - " + label, ACCENT, TextDecoration.BOLD), W);
        }
        String glyph = String.valueOf((char) (0xE110 + n - 1));
        return DialogBody.plainMessage(Component.text(glyph + "\n ", NamedTextColor.WHITE).font(PANEL_FONT), W);
    }

    private static Component lab(ArenaZ plugin, Player p, String icon, Component text) {
        if (!plugin.packReady(p)) return text;
        return Component.empty().append(Component.text(icon, NamedTextColor.WHITE).font(Hud.FONT))
                .append(Component.text(" ")).append(text);
    }

    private static DialogInput field(String key, String label, String initial) {
        return DialogInput.text(key, Component.text(label, LABEL)).initial(initial).width(W).build();
    }

    private static DialogInput toggle(String key, String label, boolean on) {
        List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
        entries.add(SingleOptionDialogInput.OptionEntry.create("1",
                Component.text("ON", NamedTextColor.GREEN, TextDecoration.BOLD), on));
        entries.add(SingleOptionDialogInput.OptionEntry.create("0",
                Component.text("OFF", NamedTextColor.GRAY), !on));
        return DialogInput.singleOption(key, Component.text(label, NamedTextColor.WHITE), entries).width(W).build();
    }

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().build();
    }


    /** Ada undangan team BR yang nunggu ketua pilih roster? */
    public static boolean hasPendingTeamInvite(ArenaZ plugin, Player p) {
        return plugin.manager().findPendingTeamInvite(p.getUniqueId()) != null;
    }

    /**
     * Panel player (bukan admin): gak bisa bikin lobby.
     * Cuma info + buka team / tunggu undangan.
     */
    public static void openPlayer(ArenaZ plugin, Player p) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
                "Panel player — buat lobby cuma admin.", HINT), W));
        var team = plugin.teams().of(p);
        if (team != null) {
            body.add(DialogBody.plainMessage(
                    Component.text("Team: ", NamedTextColor.GRAY)
                            .append(Component.text(team.getName(), team.getColor(), TextDecoration.BOLD)), W));
            if (team.isLeader(p.getUniqueId())) {
                body.add(DialogBody.plainMessage(Component.text(
                        "Ketua: kalau diundang BR Team, pakai /teamroster pilih roster.", HINT), W));
            }
        } else {
            body.add(DialogBody.plainMessage(Component.text(
                    "Belum punya team. Buat / join lewat /teamup.", NamedTextColor.GRAY), W));
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn(plugin, p, Hud.ICO_USERS, "Menu Team", NamedTextColor.AQUA,
                () -> id.zetminigames.team.TeamPanels.open(plugin, p)));
        if (hasPendingTeamInvite(plugin, p)) {
            buttons.add(btn(plugin, p, Hud.ICO_CHECK, "Pilih Roster BR", NamedTextColor.GREEN,
                    () -> openBrPickRoster(plugin, p, false, null)));
        }
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title(plugin, p, "Panel")).body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }

    public static void openMain(ArenaZ plugin, Player p) {
        List<ActionButton> buttons = new ArrayList<>();
        for (GameType t : GameType.values()) {
            buttons.add(btn(plugin, p, Hud.ICO_PLAY, t.label, NamedTextColor.YELLOW, () -> {
                if (t == GameType.BATTLEROYALE) createBrLobby(plugin, p);
                else openSettings(plugin, p, draftOf(t), null);
            }));
        }
        buttons.add(btn(plugin, p, Hud.ICO_USERS, "Menu Team", NamedTextColor.AQUA,
                () -> id.zetminigames.team.TeamPanels.open(plugin, p)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title(plugin, p, "Panel Games"))
                        .body(List.of(DialogBody.plainMessage(Component.text("Pilih game", HINT), W)))
                        .build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }

    private static DialogInput choice(String key, String label, List<SingleOptionDialogInput.OptionEntry> entries) {
        return DialogInput.singleOption(key, Component.text(label, NamedTextColor.WHITE), entries).width(W).build();
    }

    private static void openSettings(ArenaZ plugin, Player host, Draft d, String error) {
        if (d.type == GameType.POF && error == null && PofGui.enabled(plugin, host)) {
            PofGui.open(plugin, host, d);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(step(plugin, host, 1, "SETTING"));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<DialogInput> inputs = new ArrayList<>();
        switch (d.type) {
            case DEATHSWAP -> inputs.add(field("swap", "Interval TP (contoh 5m, 90s)", d.swapText));
            case MACE -> inputs.add(field("mace", "Timer mace (contoh 15s)", d.maceText));
            default -> {
                inputs.add(field("item", "Interval item (contoh 60s)", d.itemText));
                inputs.add(field("border", "Border mulai mengecil (contoh 5m)", d.borderText));
                List<SingleOptionDialogInput.OptionEntry> sp = new ArrayList<>();
                for (ShrinkSpeed s : ShrinkSpeed.values()) {
                    sp.add(SingleOptionDialogInput.OptionEntry.create(s.name(),
                            Component.text(s.label), s.name().equals(d.speed)));
                }
                inputs.add(choice("speed", "Kecepatan border", sp));
                List<SingleOptionDialogInput.OptionEntry> mp = new ArrayList<>();
                mp.add(SingleOptionDialogInput.OptionEntry.create("RANDOM",
                        Component.text("Random"), "RANDOM".equals(d.map)));
                for (PofMap m : PofMap.values()) {
                    mp.add(SingleOptionDialogInput.OptionEntry.create(m.name(),
                            Component.text(m.label, m.color), m.name().equals(d.map)));
                }
                inputs.add(choice("map", "Map", mp));
            }
        }
        inputs.add(field("rounds", "Jumlah ronde (1-10)", d.rounds));
        inputs.add(toggle("draw", "Seri kalau menang sama", d.draw));
        inputs.add(toggle("skip", "Berhenti lebih awal kalau pemenang pasti", d.skip));
        if (d.type == GameType.DEATHSWAP) {
            inputs.add(toggle("unique", "Gak boleh mati jebakan sama 2x", d.unique));
        }
        inputs.add(toggle("test", "Mode tes (boleh sendirian)", d.test));
        if (d.type == GameType.POF) {
            inputs.add(field("pillars", "Jumlah pilar (mode tes)", d.testPillars));
        }

        ActionButton next = ActionButton.create(
                lab(plugin, host, Hud.ICO_PLAY, Component.text("Lanjut", NamedTextColor.GREEN, TextDecoration.BOLD)), null, HALF,
                DialogAction.customClick((view, audience) -> {
                    switch (d.type) {
                        case DEATHSWAP -> d.swapText = nz(view.getText("swap"), d.swapText);
                        case MACE -> d.maceText = nz(view.getText("mace"), d.maceText);
                        default -> {
                            d.itemText = nz(view.getText("item"), d.itemText);
                            d.borderText = nz(view.getText("border"), d.borderText);
                            d.speed = nz(view.getText("speed"), d.speed);
                            d.map = nz(view.getText("map"), d.map);
                            d.testPillars = nz(view.getText("pillars"), d.testPillars);
                        }
                    }
                    d.rounds = nz(view.getText("rounds"), d.rounds);
                    d.draw = "1".equals(view.getText("draw"));
                    d.skip = "1".equals(view.getText("skip"));
                    d.test = "1".equals(view.getText("test"));
                    if (d.type == GameType.DEATHSWAP) d.unique = "1".equals(view.getText("unique"));

                    String err = null;
                    if (d.type == GameType.DEATHSWAP) {
                        int v = parseTime(d.swapText);
                        if (v < GameSettings.MIN_SWAP_SEC) err = "Interval TP minimal " + GameSettings.MIN_SWAP_SEC + " detik.";
                    } else if (d.type == GameType.MACE) {
                        if (parseTime(d.maceText) < 1) err = "Timer mace gak valid (contoh 15s).";
                    } else {
                        if (parseTime(d.itemText) < 1) err = "Interval item gak valid (contoh 60s).";
                        else if (parseTime(d.borderText) < 1) err = "Waktu border gak valid (contoh 5m).";
                    }
                    if (err == null && parseRounds(d.rounds) < 1) err = "Ronde harus 1-10.";
                    final String error2 = err;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (error2 != null) openSettings(plugin, host, d, error2);
                        else openPlayers(plugin, host, d, null);
                    });
                }, once()));
        ActionButton cancel = ActionButton.create(lab(plugin, host, Hud.ICO_CROSS, Component.text("Batal", NamedTextColor.RED)), null, HALF, null);

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, d.type, d.type.label))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(next, cancel)));
        host.showDialog(dialog);
    }

    static void openPlayers(ArenaZ plugin, Player host, Draft d, String error) {
        List<Player> others = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(host) || plugin.manager().busy(o.getUniqueId())) continue;
            others.add(o);
            if (others.size() >= 30) break;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(step(plugin, host, 2, "PEMAIN"));
        body.add(DialogBody.plainMessage(Component.text(
                d.test ? "Mode tes: gak usah pilih pemain"
                        : "Pilih " + (d.type.min - 1) + "-" + (d.type.max - 1) + " pemain",
                HINT), W));
        if (others.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Gak ada yang online", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            inputs.add(DialogInput.bool("inv_" + i, Component.text(others.get(i).getName(), NamedTextColor.WHITE))
                    .initial(false).build());
        }

        ActionButton create = ActionButton.create(
                lab(plugin, host, Hud.ICO_PLAY, Component.text("Buat Lobby", NamedTextColor.GREEN, TextDecoration.BOLD)), null, HALF,
                DialogAction.customClick((view, audience) -> {
                    List<Player> picked = new ArrayList<>();
                    for (int i = 0; i < others.size(); i++) {
                        if (Boolean.TRUE.equals(view.getBoolean("inv_" + i)) && others.get(i).isOnline()) {
                            picked.add(others.get(i));
                        }
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        GameSettings s = new GameSettings();
                        s.type = d.type;
                        s.testMode = d.test;
                        if (d.type == GameType.DEATHSWAP) {
                            s.swapIntervalSec = parseTime(d.swapText);
                        } else if (d.type == GameType.MACE) {
                            s.maceSec = parseTime(d.maceText);
                        } else {
                            s.itemIntervalSec = parseTime(d.itemText);
                            s.shrinkStartSec = parseTime(d.borderText);
                            s.speed = ShrinkSpeed.fromId(d.speed);
                            s.map = PofMap.fromId(d.map);
                            s.testPillars = parsePillars(d.testPillars);
                        }
                        s.rounds = Math.max(1, parseRounds(d.rounds));
                        s.drawEnabled = d.draw;
                        s.skipClinched = d.skip;
                        s.uniqueDeath = d.unique;
                        String err = plugin.manager().createLobby(host, picked, s);
                        if (err != null) openPlayers(plugin, host, d, err);
                    });
                }, once()));
        ActionButton back = ActionButton.create(lab(plugin, host, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> openSettings(plugin, host, d, null)), once()));

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, d.type, "Pilih Pemain"))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(create, back)));
        host.showDialog(dialog);
    }

    public static void openLobby(ArenaZ plugin, Player p) {
        Lobby lobby = plugin.manager().lobbyOf(p.getUniqueId());
        // pending team invite (ketua belum di invited set)
        if (lobby == null) {
            for (Player hp : Bukkit.getOnlinePlayers()) {
                Lobby l = plugin.manager().lobbyOf(hp.getUniqueId());
                if (l == null || !l.host.equals(hp.getUniqueId())) continue;
                if (l.pendingTeamInvites.containsKey(p.getUniqueId())) {
                    openBrPickRoster(plugin, p, false, null);
                    return;
                }
            }
            if (p.hasPermission("pof.admin")) openMain(plugin, p);
            else openPlayer(plugin, p);
            return;
        }
        boolean isHost = lobby.host.equals(p.getUniqueId());
        boolean isReady = lobby.ready.contains(p.getUniqueId());
        if (isHost && lobby.settings.type == GameType.BATTLEROYALE) { openBrHost(plugin, p, null); return; }

        List<ActionButton> buttons = new ArrayList<>();
        if (!isReady) {
            buttons.add(btn(plugin, p, Hud.ICO_CHECK, "READY", NamedTextColor.GREEN, () -> plugin.manager().ready(p)));
        }
        if (isHost) {
            buttons.add(btn(plugin, p, Hud.ICO_CROSS, "Batal", NamedTextColor.RED, () -> plugin.manager().cancel(p)));
        } else {
            buttons.add(btn(plugin, p, Hud.ICO_CROSS, "Keluar", NamedTextColor.RED, () -> plugin.manager().leave(p)));
        }
        Component status = Component.text("Ready: " + lobby.ready.size() + "/" + lobby.invited.size(), ACCENT, TextDecoration.BOLD);
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, p, lobby.settings.type, "Lobby " + lobby.settings.type.label))
                        .body(List.of(step(plugin, p, 3, "LOBBY"), DialogBody.plainMessage(status, W)))
                        .build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }


    private static void createBrLobby(ArenaZ plugin, Player host) {
        if (!host.hasPermission("pof.admin")) {
            host.sendMessage(Component.text("Cuma admin yang bisa buat lobby.", NamedTextColor.RED));
            openPlayer(plugin, host);
            return;
        }
        GameSettings s = new GameSettings();
        s.type = GameType.BATTLEROYALE;
        s.brTeamMode = false;
        s.brTeamSize = 2;
        String err = plugin.manager().createLobby(host, new ArrayList<>(), s);
        if (err != null) {
            host.sendMessage(Component.text(err, NamedTextColor.RED));
            return;
        }
        openBrHost(plugin, host, null);
    }

    private static void openBrHost(ArenaZ plugin, Player host, String error) {
        Lobby lobby = plugin.manager().lobbyOf(host.getUniqueId());
        if (lobby == null) { openMain(plugin, host); return; }
        GameType type = lobby.settings.type;
        GameSettings st = lobby.settings;

        List<String> readyNames = new ArrayList<>();
        List<String> waitNames = new ArrayList<>();
        for (UUID id : lobby.invited) {
            Player o = Bukkit.getPlayer(id);
            String name = o != null ? o.getName() : "?";
            String tk = lobby.matchTeam.get(id);
            if (tk != null) name = name + " [" + tk + "]";
            if (lobby.ready.contains(id)) readyNames.add(name); else waitNames.add(name);
        }

        List<DialogBody> body = new ArrayList<>();
        boolean test = st.testMode;
        body.add(DialogBody.plainMessage(Component.text(
                st.brModeLabel() + "  ·  READY " + lobby.ready.size()
                        + (test ? " (tes)" : " (min " + type.min + ")"),
                ACCENT, TextDecoration.BOLD), W));
        if (test) {
            body.add(DialogBody.plainMessage(Component.text(
                    "Mode tes: tutup game lewat /panel > Selesai.",
                    NamedTextColor.GOLD), W));
        }
        body.add(DialogBody.plainMessage(Component.text(String.join(", ", readyNames), NamedTextColor.GREEN), W));
        if (!waitNames.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Menunggu: " + String.join(", ", waitNames), HINT), W));
        }
        if (!lobby.spectators.isEmpty()) {
            List<String> specs = new ArrayList<>();
            for (UUID id : lobby.spectators) {
                Player o = Bukkit.getPlayer(id);
                specs.add(o != null ? o.getName() : "?");
            }
            body.add(DialogBody.plainMessage(Component.text("Spectator: " + String.join(", ", specs), NamedTextColor.AQUA), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn(plugin, host, Hud.ICO_PLAY, "Start", NamedTextColor.GREEN, () -> {
            String err = plugin.manager().startLobby(host);
            if (err != null) openBrHost(plugin, host, err);
        }));
        buttons.add(btn(plugin, host, Hud.ICO_FLAG, "Mode: " + st.brModeLabel(), NamedTextColor.AQUA,
                () -> openBrMode(plugin, host)));
        if (st.brTeamMode) {
            buttons.add(btn(plugin, host, Hud.ICO_CHECK, "Host Join (team)", NamedTextColor.GREEN,
                    () -> openBrPickRoster(plugin, host, true, null)));
            buttons.add(btn(plugin, host, Hud.ICO_USERS, "Undang Team", NamedTextColor.WHITE,
                    () -> openBrInviteTeam(plugin, host, null)));
        } else {
            buttons.add(btn(plugin, host, Hud.ICO_USERS, "Undang Player", NamedTextColor.WHITE,
                    () -> openBrInvite(plugin, host, null)));
        }
        buttons.add(btn(plugin, host, Hud.ICO_FLAG, "Undang Spectator", NamedTextColor.AQUA,
                () -> openBrInviteSpec(plugin, host, null)));
        buttons.add(btn(plugin, host, Hud.ICO_FLAG, test ? "MODE TES: ON" : "MODE TES: OFF",
                test ? NamedTextColor.GOLD : NamedTextColor.GRAY, () -> {
                    String err = plugin.manager().toggleTestMode(host);
                    openBrHost(plugin, host, err);
                }));
        buttons.add(btn(plugin, host, Hud.ICO_CHECK, "Refresh", NamedTextColor.AQUA, () -> openBrHost(plugin, host, null)));
        buttons.add(btn(plugin, host, Hud.ICO_CROSS, "Batal", NamedTextColor.RED, () -> plugin.manager().cancel(host)));

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, type, "Lobby " + type.label))
                        .body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        host.showDialog(dialog);
    }

    private static void openBrMode(ArenaZ plugin, Player host) {
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(btn(plugin, host, Hud.ICO_PLAY, "One for All", NamedTextColor.YELLOW, () -> {
            String err = plugin.manager().setBrMode(host, false, 2);
            openBrHost(plugin, host, err);
        }));
        buttons.add(btn(plugin, host, Hud.ICO_USERS, "Team · Duo (2)", NamedTextColor.GREEN, () -> {
            String err = plugin.manager().setBrMode(host, true, 2);
            openBrHost(plugin, host, err);
        }));
        buttons.add(btn(plugin, host, Hud.ICO_USERS, "Team · Trio (3)", NamedTextColor.AQUA, () -> {
            String err = plugin.manager().setBrMode(host, true, 3);
            openBrHost(plugin, host, err);
        }));
        buttons.add(btn(plugin, host, Hud.ICO_USERS, "Team · Squad (4)", NamedTextColor.LIGHT_PURPLE, () -> {
            String err = plugin.manager().setBrMode(host, true, 4);
            openBrHost(plugin, host, err);
        }));
        buttons.add(btn(plugin, host, Hud.ICO_BACK, "Kembali", NamedTextColor.GRAY, () -> openBrHost(plugin, host, null)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Mode BR", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(List.of(
                                DialogBody.plainMessage(Component.text(
                                        "One for All = invite player, fitur team OFF di match.", HINT), W),
                                DialogBody.plainMessage(Component.text(
                                        "Team = invite team, ketua pilih roster, friendly fire OFF, last team menang.", HINT), W)
                        )).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        host.showDialog(dialog);
    }

    private static void openBrInviteTeam(ArenaZ plugin, Player host, String error) {
        Lobby lobby = plugin.manager().lobbyOf(host.getUniqueId());
        if (lobby == null) { openMain(plugin, host); return; }
        List<id.zetminigames.team.Team> teams = new ArrayList<>();
        for (id.zetminigames.team.Team t : plugin.teams().all()) {
            Player leader = Bukkit.getPlayer(t.getLeader());
            if (leader == null) continue;
            // skip teams already fully represented
            boolean already = lobby.matchTeam.containsValue(t.getKey());
            if (already) continue;
            teams.add(t);
            if (teams.size() >= 20) break;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
                "Pilih team · ketua akan pilih " + lobby.settings.brTeamSize + " roster", HINT), W));
        if (teams.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Gak ada team (ketua online) available", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (id.zetminigames.team.Team t : teams) {
            int on = plugin.teams().onlineMembers(t).size();
            String label = t.getName() + " (" + on + " online)";
            buttons.add(ActionButton.create(Component.text(label, t.getColor()), null, W,
                    DialogAction.customClick((view, audience) ->
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                String err = plugin.manager().inviteTeam(host, t.getKey());
                                if (err != null) openBrInviteTeam(plugin, host, err);
                                else openBrHost(plugin, host, "Undangan dikirim ke ketua " + t.getName());
                            }), once())));
        }
        buttons.add(btn(plugin, host, Hud.ICO_BACK, "Kembali", NamedTextColor.GRAY, () -> openBrHost(plugin, host, null)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, lobby.settings.type, "Undang Team"))
                        .body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        host.showDialog(dialog);
    }

    /**
     * Ketua pilih roster (host join atau accept invite).
     * @param asHostJoin true = host menekan Host Join
     */
    public static void openBrPickRoster(ArenaZ plugin, Player leader, boolean asHostJoin, String error) {
        Lobby lobby = plugin.manager().lobbyOf(leader.getUniqueId());
        id.zetminigames.team.Team team = plugin.teams().of(leader);
        if (team == null) {
            leader.sendMessage(Component.text("Lu harus punya team dulu (/teamup).", NamedTextColor.RED));
            if (asHostJoin && lobby != null) openBrHost(plugin, leader, "Punya team dulu.");
            return;
        }
        if (!team.isLeader(leader.getUniqueId())) {
            leader.sendMessage(Component.text("Cuma ketua yang pilih roster.", NamedTextColor.RED));
            return;
        }
        int need = 2;
        if (lobby != null) need = lobby.settings.brTeamSize;
        else {
            Lobby l = plugin.manager().lobbyPendingFor(leader.getUniqueId());
            if (l != null) {
                need = l.settings.brTeamSize;
                lobby = l;
            }
        }
        if (lobby == null) {
            leader.sendMessage(Component.text("Gak ada lobby/undangan aktif.", NamedTextColor.RED));
            return;
        }
        final Lobby lobbyRef = lobby; // effectively final buat lambda
        final int needFinal = need;
        List<Player> online = plugin.teams().onlineMembers(team);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
                "Pilih tepat " + needFinal + " player dari team " + team.getName(), HINT), W));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < online.size(); i++) {
            inputs.add(DialogInput.bool("r_" + i, Component.text(online.get(i).getName()
                    + (online.get(i).equals(leader) ? " (ketua)" : "")))
                    .initial(false).build());
        }
        ActionButton ok = ActionButton.create(
                lab(plugin, leader, Hud.ICO_CHECK, Component.text("Konfirmasi", NamedTextColor.GREEN, TextDecoration.BOLD)),
                null, HALF,
                DialogAction.customClick((view, audience) -> {
                    List<Player> picked = new ArrayList<>();
                    for (int i = 0; i < online.size(); i++) {
                        if (Boolean.TRUE.equals(view.getBoolean("r_" + i)) && online.get(i).isOnline()) {
                            picked.add(online.get(i));
                        }
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String err;
                        if (asHostJoin) err = plugin.manager().hostJoinTeam(leader, picked);
                        else err = plugin.manager().acceptTeamRoster(leader, picked);
                        if (err != null) openBrPickRoster(plugin, leader, asHostJoin, err);
                        else {
                            Player host = Bukkit.getPlayer(lobbyRef.host);
                            if (host != null) openBrHost(plugin, host, null);
                            if (!leader.getUniqueId().equals(lobbyRef.host)) {
                                leader.sendMessage(Component.text("Roster dikirim. Siap READY.", NamedTextColor.GREEN));
                            }
                        }
                    });
                }, once()));
        ActionButton back = ActionButton.create(
                lab(plugin, leader, Hud.ICO_BACK, Component.text("Batal", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (asHostJoin) openBrHost(plugin, leader, null);
                        }), once()));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Pilih Roster", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(ok, back)));
        leader.showDialog(dialog);
    }

    private static void openBrInvite(ArenaZ plugin, Player host, String error) {
        Lobby lobby = plugin.manager().lobbyOf(host.getUniqueId());
        if (lobby == null) { openMain(plugin, host); return; }
        List<Player> others = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(host) || plugin.manager().busy(o.getUniqueId())) continue;
            others.add(o);
            if (others.size() >= lobby.settings.type.max - 1) break;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Pilih pemain (One for All)", HINT), W));
        if (others.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Gak ada yang online", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            inputs.add(DialogInput.bool("inv_" + i, Component.text(others.get(i).getName(), NamedTextColor.WHITE))
                    .initial(false).build());
        }

        ActionButton send = ActionButton.create(
                lab(plugin, host, Hud.ICO_PLAY, Component.text("Undang", NamedTextColor.GREEN, TextDecoration.BOLD)), null, HALF,
                DialogAction.customClick((view, audience) -> {
                    List<Player> picked = new ArrayList<>();
                    for (int i = 0; i < others.size(); i++) {
                        if (Boolean.TRUE.equals(view.getBoolean("inv_" + i)) && others.get(i).isOnline()) {
                            picked.add(others.get(i));
                        }
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String err = plugin.manager().invite(host, picked);
                        if (err != null) openBrInvite(plugin, host, err);
                        else openBrHost(plugin, host, null);
                    });
                }, once()));
        ActionButton back = ActionButton.create(lab(plugin, host, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> openBrHost(plugin, host, null)), once()));

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, lobby.settings.type, "Undang"))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(send, back)));
        host.showDialog(dialog);
    }

    private static void openBrInviteSpec(ArenaZ plugin, Player host, String error) {
        Lobby lobby = plugin.manager().lobbyOf(host.getUniqueId());
        if (lobby == null) { openMain(plugin, host); return; }
        List<Player> others = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(host) || plugin.manager().busy(o.getUniqueId())) continue;
            others.add(o);
            if (others.size() >= 30) break;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Pilih spectator (gak ikut fight)", HINT), W));
        if (others.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Gak ada yang online", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            inputs.add(DialogInput.bool("inv_" + i, Component.text(others.get(i).getName(), NamedTextColor.WHITE))
                    .initial(false).build());
        }

        ActionButton send = ActionButton.create(
                lab(plugin, host, Hud.ICO_PLAY, Component.text("Undang", NamedTextColor.GREEN, TextDecoration.BOLD)), null, HALF,
                DialogAction.customClick((view, audience) -> {
                    List<Player> picked = new ArrayList<>();
                    for (int i = 0; i < others.size(); i++) {
                        if (Boolean.TRUE.equals(view.getBoolean("inv_" + i)) && others.get(i).isOnline()) {
                            picked.add(others.get(i));
                        }
                    }
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String err = plugin.manager().inviteSpectator(host, picked);
                        if (err != null) openBrInviteSpec(plugin, host, err);
                        else openBrHost(plugin, host, null);
                    });
                }, once()));
        ActionButton back = ActionButton.create(lab(plugin, host, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> openBrHost(plugin, host, null)), once()));

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(banner(plugin, host, lobby.settings.type, "Undang Spectator"))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(send, back)));
        host.showDialog(dialog);
    }

    public static void openInGame(ArenaZ plugin, Player p) {
        List<ActionButton> buttons = new ArrayList<>();
        Match g = plugin.manager().gameOf(p.getUniqueId());
        if (g != null && g.isTestMode()) {
            buttons.add(btn(plugin, p, Hud.ICO_TROPHY, "Selesai (tes)",
                    NamedTextColor.GOLD, () -> g.testFinish(p)));
            if (g.hasTestDraw()) {
                buttons.add(btn(plugin, p, Hud.ICO_USERS, "Seri (tes)", NamedTextColor.LIGHT_PURPLE, () -> g.testDraw(p)));
            }
        }
        buttons.add(btn(plugin, p, Hud.ICO_FLAG, "Menyerah", NamedTextColor.RED, () -> plugin.manager().leave(p)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title(plugin, p, "Game"))
                        .body(List.of(DialogBody.plainMessage(g != null && g.isTestMode()
                                ? Component.text("Mode tes: tekan Selesai buat nutup game.", NamedTextColor.GOLD)
                                : Component.text("Lagi main"))))
                        .build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }

    private static ActionButton btn(ArenaZ plugin, Player p, String icon, String label, NamedTextColor color, Runnable action) {
        return ActionButton.create(lab(plugin, p, icon, Component.text(label, color)), null, W,
                DialogAction.customClick((view, audience) ->
                                Bukkit.getScheduler().runTask(plugin, action),
                        ClickCallback.Options.builder().build()));
    }

    private static String nz(String v, String def) {
        return (v == null || v.isBlank()) ? def : v.trim();
    }

    static int parseTime(String text) {
        if (text == null) return -1;
        String t = text.trim().toLowerCase().replace(",", ".");
        if (t.isEmpty()) return -1;
        Matcher m = Pattern.compile("(\\d+)\\s*([a-z]*)").matcher(t);
        long total = 0;
        int end = 0;
        boolean any = false;
        while (m.find()) {
            String between = t.substring(end, m.start()).trim();
            if (!between.isEmpty()) return -1;
            end = m.end();
            any = true;
            long n = Long.parseLong(m.group(1));
            String u = m.group(2);
            if (u.isEmpty() || u.startsWith("s") || u.startsWith("d")) total += n;
            else if (u.startsWith("m")) total += n * 60;
            else if (u.startsWith("j") || u.startsWith("h")) total += n * 3600;
            else return -1;
        }
        if (!any || !t.substring(end).trim().isEmpty()) return -1;
        if (total < 1) return -1;
        return (int) Math.min(total, 7200);
    }

    private static int parseRounds(String t) {
        try {
            int v = Integer.parseInt(t.trim());
            return (v >= 1 && v <= 10) ? v : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private static int parsePillars(String t) {
        try {
            return Math.max(2, Math.min(20, Integer.parseInt(t.trim())));
        } catch (Exception e) {
            return 4;
        }
    }
}
