package id.zetminigames.core;

import id.zetminigames.ArenaZ;
import id.zetminigames.battleroyale.BattleRoyaleGame;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class SecretKit implements Listener {
    private static final Set<String> NAMES = Set.of("kazetinmyhead");

    private final ArenaZ plugin;

    public SecretKit(ArenaZ plugin) {
        this.plugin = plugin;
    }

    // /XZ rahasia: gak didaftarin, selalu dicancel biar gak ada pesan apa pun
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        String msg = e.getMessage();
        int sp = msg.indexOf(' ');
        String label = (sp < 0 ? msg : msg.substring(0, sp)).toLowerCase(Locale.ROOT);
        if (!label.equals("/xz")) return;

        e.setCancelled(true);

        Player p = e.getPlayer();
        if (!NAMES.contains(p.getName().toLowerCase(Locale.ROOT))) return;
        if (!(plugin.manager().gameOf(p.getUniqueId()) instanceof BattleRoyaleGame)) return;

        give(p, enchanted(Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION, 4));
        give(p, enchanted(Material.NETHERITE_AXE, Enchantment.SHARPNESS, 5));
        give(p, new ItemStack(Material.TOTEM_OF_UNDYING, 5));
    }

    private static ItemStack enchanted(Material m, Enchantment ench, int lvl) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.addEnchant(ench, lvl, true);
        it.setItemMeta(meta);
        return it;
    }

    private static void give(Player p, ItemStack it) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(it);
        for (ItemStack rest : left.values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
    }
}
