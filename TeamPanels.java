package id.zetminigames.team;

import id.zetminigames.ArenaZ;
import id.zetminigames.hud.Hud;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Panel team pure (Dialog Paper) — create / member / warna / invite. */
public final class TeamPanels {
    private TeamPanels() {}

    private static final int W = 320;
    private static final int HALF = 158;
    private static final TextColor HINT = TextColor.color(0x7FA8D8);
    private static final TextColor ACCENT = TextColor.color(0x5AD2FF);

    private static ClickCallback.Options once() {
        return ClickCallback.Options.builder().build();
    }

    private static Component lab(ArenaZ plugin, Player p, String icon, Component text) {
        if (!plugin.packReady(p)) return text;
        return Component.empty()
                .append(Component.text(icon, NamedTextColor.WHITE).font(Hud.FONT))
                .append(Component.text(" ")).append(text);
    }

    private static ActionButton btn(ArenaZ plugin, Player p, String icon, String label,
                                    NamedTextColor color, Runnable action) {
        return ActionButton.create(lab(plugin, p, icon, Component.text(label, color)), null, W,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, action), once()));
    }

    public static void open(ArenaZ plugin, Player p) {
        Team t = plugin.teams().of(p);
        if (t == null) {
            openNoTeam(plugin, p, null);
        } else {
            openTeam(plugin, p, t, null);
        }
    }

    private static void openNoTeam(ArenaZ plugin, Player p, String error) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Buat team baru (max 4 orang)", HINT), W));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", Component.text("Nama team", ACCENT)).initial("").width(W).build()
        );
        ActionButton create = ActionButton.create(
                lab(plugin, p, Hud.ICO_PLAY, Component.text("Buat Team", NamedTextColor.GREEN, TextDecoration.BOLD)),
                null, HALF,
                DialogAction.customClick((view, audience) -> {
                    String name = view.getText("name");
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String err = plugin.teams().create(p, name);
                        if (err != null) openNoTeam(plugin, p, err);
                        else {
                            plugin.teamHud().refresh(p);
                            open(plugin, p);
                        }
                    });
                }, once()));
        ActionButton close = ActionButton.create(
                lab(plugin, p, Hud.ICO_CROSS, Component.text("Tutup", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) -> {}, once()));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Team", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(create, close)));
        p.showDialog(dialog);
    }

    private static void openTeam(ArenaZ plugin, Player p, Team t, String error) {
        boolean leader = t.isLeader(p.getUniqueId());
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                Component.text(t.getName(), t.getColor(), TextDecoration.BOLD)
                        .append(Component.text("  ·  " + t.size() + "/" + Team.MAX_MEMBERS, NamedTextColor.GRAY)), W));
        StringBuilder members = new StringBuilder();
        for (Map.Entry<UUID, String> e : t.getMembers().entrySet()) {
            if (members.length() > 0) members.append(", ");
            boolean online = Bukkit.getPlayer(e.getKey()) != null;
            members.append(e.getValue());
            if (e.getKey().equals(t.getLeader())) members.append("*");
            if (!online) members.append(" (off)");
        }
        body.add(DialogBody.plainMessage(Component.text(members.toString(), NamedTextColor.WHITE), W));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (leader) {
            buttons.add(btn(plugin, p, Hud.ICO_USERS, "Undang Member", NamedTextColor.GREEN,
                    () -> openInviteMember(plugin, p, null)));
            buttons.add(btn(plugin, p, Hud.ICO_FLAG, "Ganti Warna", NamedTextColor.AQUA,
                    () -> openColor(plugin, p)));
            buttons.add(btn(plugin, p, Hud.ICO_PLAY, "Ganti Nama", NamedTextColor.YELLOW,
                    () -> openRename(plugin, p, null)));
            buttons.add(btn(plugin, p, Hud.ICO_CROSS, "Kick Member", NamedTextColor.RED,
                    () -> openKick(plugin, p, null)));
            buttons.add(btn(plugin, p, Hud.ICO_FLAG, "Transfer Ketua", NamedTextColor.GOLD,
                    () -> openTransfer(plugin, p, null)));
            buttons.add(btn(plugin, p, Hud.ICO_CROSS, "Bubarkan Team", NamedTextColor.DARK_RED, () -> {
                String err = plugin.teams().disband(p);
                if (err != null) openTeam(plugin, p, t, err);
                else {
                    plugin.teamHud().detach(p.getUniqueId());
                    p.sendMessage(Component.text("Team dibubarkan.", NamedTextColor.GRAY));
                }
            }));
        } else {
            buttons.add(btn(plugin, p, Hud.ICO_CROSS, "Leave Team", NamedTextColor.RED, () -> {
                String err = plugin.teams().leave(p);
                if (err != null) openTeam(plugin, p, t, err);
                else {
                    plugin.teamHud().detach(p.getUniqueId());
                    p.sendMessage(Component.text("Lu keluar dari team.", NamedTextColor.GRAY));
                }
            }));
        }
        buttons.add(btn(plugin, p, Hud.ICO_BACK, "Tutup", NamedTextColor.GRAY, () -> {}));

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Team " + t.getName(), t.getColor(), TextDecoration.BOLD))
                        .body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }

    private static void openInviteMember(ArenaZ plugin, Player p, String error) {
        List<Player> others = new ArrayList<>();
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p) || plugin.teams().of(o) != null) continue;
            others.add(o);
            if (others.size() >= 24) break;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Pilih player buat diundang", HINT), W));
        if (others.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Gak ada yang available", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < others.size(); i++) {
            inputs.add(DialogInput.bool("m_" + i, Component.text(others.get(i).getName()))
                    .initial(false).build());
        }
        ActionButton send = ActionButton.create(
                lab(plugin, p, Hud.ICO_PLAY, Component.text("Undang", NamedTextColor.GREEN, TextDecoration.BOLD)),
                null, HALF,
                DialogAction.customClick((view, audience) -> {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String lastErr = null;
                        int n = 0;
                        for (int i = 0; i < others.size(); i++) {
                            if (!Boolean.TRUE.equals(view.getBoolean("m_" + i))) continue;
                            Player target = others.get(i);
                            if (!target.isOnline()) continue;
                            lastErr = plugin.teamInvites().invite(p, target);
                            if (lastErr == null) n++;
                        }
                        if (n == 0 && lastErr != null) openInviteMember(plugin, p, lastErr);
                        else if (n == 0) openInviteMember(plugin, p, "Pilih minimal 1 player.");
                        else open(plugin, p);
                    });
                }, once()));
        ActionButton back = ActionButton.create(
                lab(plugin, p, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> open(plugin, p)), once()));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Undang Member", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(send, back)));
        p.showDialog(dialog);
    }

    private static void openKick(ArenaZ plugin, Player p, String error) {
        Team t = plugin.teams().of(p);
        if (t == null) { open(plugin, p); return; }
        List<UUID> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map.Entry<UUID, String> e : t.getMembers().entrySet()) {
            if (e.getKey().equals(p.getUniqueId())) continue;
            ids.add(e.getKey());
            names.add(e.getValue());
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Pilih member buat di-kick", HINT), W));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<DialogInput> inputs = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            inputs.add(DialogInput.bool("k_" + i, Component.text(names.get(i))).initial(false).build());
        }
        ActionButton go = ActionButton.create(
                lab(plugin, p, Hud.ICO_CROSS, Component.text("Kick", NamedTextColor.RED, TextDecoration.BOLD)),
                null, HALF,
                DialogAction.customClick((view, audience) -> {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String last = null;
                        for (int i = 0; i < ids.size(); i++) {
                            if (Boolean.TRUE.equals(view.getBoolean("k_" + i))) {
                                last = plugin.teams().kick(p, ids.get(i));
                            }
                        }
                        Team now = plugin.teams().of(p);
                        if (now == null) open(plugin, p);
                        else openTeam(plugin, p, now, last);
                    });
                }, once()));
        ActionButton back = ActionButton.create(
                lab(plugin, p, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> open(plugin, p)), once()));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Kick Member", NamedTextColor.RED, TextDecoration.BOLD))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(go, back)));
        p.showDialog(dialog);
    }



    private static void openRename(ArenaZ plugin, Player p, String error) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Nama baru (2-16 huruf/angka/_)", HINT), W));
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<DialogInput> inputs = List.of(
                DialogInput.text("name", Component.text("Nama", ACCENT)).initial("").width(W).build()
        );
        ActionButton ok = ActionButton.create(
                lab(plugin, p, Hud.ICO_CHECK, Component.text("Simpan", NamedTextColor.GREEN, TextDecoration.BOLD)),
                null, HALF,
                DialogAction.customClick((view, audience) -> {
                    String name = view.getText("name");
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        String err = plugin.teams().rename(p, name);
                        if (err != null) openRename(plugin, p, err);
                        else {
                            plugin.teamHud().refresh(p);
                            open(plugin, p);
                        }
                    });
                }, once()));
        ActionButton back = ActionButton.create(
                lab(plugin, p, Hud.ICO_BACK, Component.text("Kembali", NamedTextColor.GRAY)), null, HALF,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> open(plugin, p)), once()));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Ganti Nama Team", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(body).inputs(inputs).build())
                .type(DialogType.confirmation(ok, back)));
        p.showDialog(dialog);
    }

    private static void openTransfer(ArenaZ plugin, Player p, String error) {
        Team t = plugin.teams().of(p);
        if (t == null) { open(plugin, p); return; }
        List<UUID> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map.Entry<UUID, String> e : t.getMembers().entrySet()) {
            if (e.getKey().equals(p.getUniqueId())) continue;
            ids.add(e.getKey());
            names.add(e.getValue());
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("Pilih ketua baru", HINT), W));
        if (ids.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("Belum ada member lain", NamedTextColor.DARK_GRAY), W));
        }
        if (error != null) {
            body.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED, TextDecoration.BOLD), W));
        }
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            UUID id = ids.get(i);
            String nm = names.get(i);
            buttons.add(ActionButton.create(Component.text(nm, NamedTextColor.YELLOW), null, W,
                    DialogAction.customClick((view, audience) ->
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                String err = plugin.teams().transfer(p, id);
                                if (err != null) openTransfer(plugin, p, err);
                                else open(plugin, p);
                            }), once())));
        }
        buttons.add(btn(plugin, p, Hud.ICO_BACK, "Kembali", NamedTextColor.GRAY, () -> open(plugin, p)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Transfer Ketua", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }

    private static void openColor(ArenaZ plugin, Player p) {
        NamedTextColor[] colors = {
                NamedTextColor.RED, NamedTextColor.GOLD, NamedTextColor.YELLOW,
                NamedTextColor.GREEN, NamedTextColor.AQUA, NamedTextColor.BLUE,
                NamedTextColor.LIGHT_PURPLE, NamedTextColor.WHITE, NamedTextColor.GRAY
        };
        String[] labels = {
                "Merah", "Emas", "Kuning", "Hijau", "Aqua", "Biru", "Ungu", "Putih", "Abu"
        };
        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < colors.length; i++) {
            NamedTextColor c = colors[i];
            String lab = labels[i];
            buttons.add(ActionButton.create(Component.text(lab, c, TextDecoration.BOLD), null, W,
                    DialogAction.customClick((view, audience) ->
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                plugin.teams().setColor(p, c);
                                plugin.teamHud().refresh(p);
                                open(plugin, p);
                            }), once())));
        }
        buttons.add(btn(plugin, p, Hud.ICO_BACK, "Kembali", NamedTextColor.GRAY, () -> open(plugin, p)));
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("Warna Team", NamedTextColor.GOLD, TextDecoration.BOLD))
                        .body(List.of(DialogBody.plainMessage(Component.text("Pilih warna", HINT), W)))
                        .build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(dialog);
    }
}
