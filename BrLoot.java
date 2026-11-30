package id.zetminigames.battleroyale;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Loot chest Battle Royale — fokus PVP.
 *
 * Sistem RARITY: tiap roll item = pilih tier dulu (Common..Legendary), baru pilih item di dalam tier.
 * Jadi nambah/ngurangin item di satu tier gak ngerubah peluang tier itu sendiri -> adil buat semua pemain.
 *
 * Enchant: semua level bisa keluar (chance makin kecil makin tinggi), numpuk maksimal 4 enchant / item,
 * armor maksimal 3 enchant / item. Chance & rarity-nya sama persis dengan senjata.
 */
public final class BrLoot {
    private BrLoot() {}

    private static final int ITEMS_PER_CHEST = 5;

    // ================= RARITY =================
    // weight = bobot relatif tier (Legendary = tepat 8% dari total). Netherite/EGA = Legendary, diamond/mace/totem = Epic, dst.
    private enum Rarity {
        COMMON(50), UNCOMMON(40), RARE(30), EPIC(20), LEGENDARY(140.0 * 8.0 / 92.0);
        final double weight;
        Rarity(double weight) { this.weight = weight; }
    }

    private record Entry(Material material, int min, int max, int weight, PotionType potion) {}

    private static final Map<Rarity, List<Entry>> POOL = new EnumMap<>(Rarity.class);

    // ================= ENCHANT CHANCE =================
    /** Peluang item (yg bisa di-enchant) dapet enchant sama sekali — makin langka materialnya makin kecil. */
    private static final double ENCHANT_CHANCE = 0.40;
    private static final double ENCHANT_CHANCE_DIAMOND = 0.35;
    private static final double ENCHANT_CHANCE_NETHERITE = 0.25;

    /** Level 1..5+ (bobot relatif; level 5 ke atas pakai angka terakhir). Contoh sharpness 5: 1=40 2=38 3=30 4=20 5=10. */
    private static final int[] LEVEL_WEIGHT = {40, 38, 30, 20, 10};

    /** Numpuk enchant: peluang item yg ke-enchant dapet lebih dari 1 enchant (chance kecil). */
    private static final double STACK_CHANCE = 0.25;
    /** Maksimal enchant per item (senjata, tool, bow, dll). */
    private static final int MAX_ENCHANTS = 4;
    /** Maksimal enchant per armor (helmet / chestplate / leggings / boots / turtle helmet). */
    private static final int MAX_ENCHANTS_ARMOR = 3;
    /** Kalau numpuk: {jumlah enchant, bobot} = 2:40%, 3:30%, 4:20%, 5:10% (kena cap item -> turun ke cap). */
    private static final int[][] STACK_COUNT = {{2, 40}, {3, 30}, {4, 20}, {5, 10}};

    private record Opt(String key, int weight) {}

    private static List<Opt> opts(Object... kv) {
        List<Opt> out = new ArrayList<>();
        for (int i = 0; i < kv.length; i += 2) out.add(new Opt((String) kv[i], (Integer) kv[i + 1]));
        return out;
    }

    private static List<Opt> plus(List<Opt> base, Object... kv) {
        List<Opt> out = new ArrayList<>(base);
        out.addAll(opts(kv));
        return out;
    }

    private static final List<Opt> SWORD = opts("sharpness", 4, "smite", 1, "bane_of_arthropods", 1, "knockback", 2,
            "fire_aspect", 2, "sweeping_edge", 2, "looting", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> AXE = opts("sharpness", 4, "smite", 1, "bane_of_arthropods", 1, "efficiency", 2,
            "unbreaking", 2, "mending", 1);
    private static final List<Opt> DIGGER = opts("efficiency", 3, "unbreaking", 2, "mending", 1, "fortune", 1, "silk_touch", 1);
    private static final List<Opt> SPEAR = opts("sharpness", 3, "lunge", 2, "unbreaking", 1);
    private static final List<Opt> ARMOR = opts("protection", 6, "fire_protection", 2, "blast_protection", 2,
            "projectile_protection", 2, "thorns", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> HELMET = plus(ARMOR, "respiration", 1, "aqua_affinity", 1);
    private static final List<Opt> LEGGINGS = plus(ARMOR, "swift_sneak", 1);
    private static final List<Opt> BOOTS = opts("protection", 5, "fire_protection", 2, "blast_protection", 2,
            "projectile_protection", 2, "feather_falling", 3, "depth_strider", 1, "frost_walker", 1, "soul_speed", 1, "thorns", 1,
            "unbreaking", 2, "mending", 1);
    private static final List<Opt> BOW = opts("power", 5, "punch", 2, "flame", 1, "infinity", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> CROSSBOW = opts("quick_charge", 3, "piercing", 2, "multishot", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> MACE = opts("density", 3, "wind_burst", 2, "breach", 2, "unbreaking", 2, "mending", 1);
    private static final List<Opt> SHIELD = opts("unbreaking", 2, "mending", 1);
    private static final List<Opt> TRIDENT = opts("impaling", 3, "riptide", 1, "loyalty", 1, "channeling", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> ROD = opts("lure", 1, "luck_of_the_sea", 1, "unbreaking", 2, "mending", 1);
    private static final List<Opt> UTILITY = opts("unbreaking", 2, "mending", 1);
    private static final List<Opt> SHEARS = opts("efficiency", 2, "unbreaking", 2, "mending", 1);

    // ================= POOL =================
    private static void add(Rarity r, Material material, int min, int max, int weight) {
        add(r, new Entry(material, min, max, weight, null));
    }

    private static void add(Rarity r, Entry e) {
        POOL.computeIfAbsent(r, k -> new ArrayList<>()).add(e);
    }

    /** Material yg mungkin belum ada di versi API tertentu (spear / copper) — di-skip kalau gak ada. */
    private static void addNamed(Rarity r, String name, int min, int max, int weight) {
        Material material = Material.matchMaterial(name);
        if (material != null) add(r, material, min, max, weight);
    }

    private static void addPotion(Rarity r, Material bottle, PotionType type, int weight) {
        add(r, new Entry(bottle, 1, 1, weight, type));
    }

    /** Satu set tool lengkap: sword, axe, pickaxe, shovel, hoe, spear. */
    private static void addToolSet(Rarity r, String mat, int weight) {
        addNamed(r, mat + "_SWORD", 1, 1, weight);
        addNamed(r, mat + "_AXE", 1, 1, weight);
        addNamed(r, mat + "_PICKAXE", 1, 1, weight);
        addNamed(r, mat + "_SHOVEL", 1, 1, weight);
        addNamed(r, mat + "_HOE", 1, 1, weight);
        addNamed(r, mat + "_SPEAR", 1, 1, weight);
    }

    private static void addArmorSet(Rarity r, String mat, int weight) {
        addNamed(r, mat + "_HELMET", 1, 1, weight);
        addNamed(r, mat + "_CHESTPLATE", 1, 1, weight);
        addNamed(r, mat + "_LEGGINGS", 1, 1, weight);
        addNamed(r, mat + "_BOOTS", 1, 1, weight);
    }

    static {
        // ===== COMMON (50) — kayu, batu, emas, leather, makanan, barang receh =====
        addToolSet(Rarity.COMMON, "WOODEN", 8);
        addToolSet(Rarity.COMMON, "STONE", 8);
        addToolSet(Rarity.COMMON, "GOLDEN", 6);
        addArmorSet(Rarity.COMMON, "LEATHER", 8);
        add(Rarity.COMMON, Material.BOW, 1, 1, 10);
        add(Rarity.COMMON, Material.ARROW, 8, 24, 12);
        add(Rarity.COMMON, Material.FISHING_ROD, 1, 1, 6);
        add(Rarity.COMMON, Material.SHEARS, 1, 1, 4);
        add(Rarity.COMMON, Material.WATER_BUCKET, 1, 1, 8);
        add(Rarity.COMMON, Material.COBWEB, 4, 12, 8);
        add(Rarity.COMMON, Material.SNOWBALL, 8, 16, 6);
        add(Rarity.COMMON, Material.EGG, 8, 16, 4);
        add(Rarity.COMMON, Material.COBBLESTONE, 16, 32, 5);
        add(Rarity.COMMON, Material.OAK_PLANKS, 16, 32, 5);
        add(Rarity.COMMON, Material.COOKED_BEEF, 4, 12, 8);
        add(Rarity.COMMON, Material.COOKED_PORKCHOP, 4, 12, 6);
        add(Rarity.COMMON, Material.GOLDEN_CARROT, 4, 10, 6);
        add(Rarity.COMMON, Material.BREAD, 6, 16, 6);

        // ===== UNCOMMON (40) — copper, chainmail, gold armor, utility PVP =====
        addToolSet(Rarity.UNCOMMON, "COPPER", 8);
        addArmorSet(Rarity.UNCOMMON, "COPPER", 6);
        addArmorSet(Rarity.UNCOMMON, "CHAINMAIL", 6);
        addArmorSet(Rarity.UNCOMMON, "GOLDEN", 6);
        add(Rarity.UNCOMMON, Material.IRON_SHOVEL, 1, 1, 6);
        add(Rarity.UNCOMMON, Material.IRON_HOE, 1, 1, 6);
        add(Rarity.UNCOMMON, Material.SHIELD, 1, 1, 10);
        add(Rarity.UNCOMMON, Material.CROSSBOW, 1, 1, 10);
        add(Rarity.UNCOMMON, Material.SPECTRAL_ARROW, 4, 12, 6);
        add(Rarity.UNCOMMON, Material.TURTLE_HELMET, 1, 1, 4);
        add(Rarity.UNCOMMON, Material.ENDER_PEARL, 2, 6, 14);
        add(Rarity.UNCOMMON, Material.WIND_CHARGE, 4, 12, 14);
        add(Rarity.UNCOMMON, Material.GOLDEN_APPLE, 2, 5, 14);
        add(Rarity.UNCOMMON, Material.EXPERIENCE_BOTTLE, 8, 32, 10);   // max 1 stack = 32
        add(Rarity.UNCOMMON, Material.ANVIL, 1, 1, 6);
        add(Rarity.UNCOMMON, Material.FLINT_AND_STEEL, 1, 1, 6);
        add(Rarity.UNCOMMON, Material.FIRE_CHARGE, 4, 10, 6);
        add(Rarity.UNCOMMON, Material.TNT, 2, 6, 6);
        add(Rarity.UNCOMMON, Material.LAVA_BUCKET, 1, 1, 6);
        add(Rarity.UNCOMMON, Material.OBSIDIAN, 4, 12, 4);
        addPotion(Rarity.UNCOMMON, Material.POTION, PotionType.SWIFTNESS, 6);
        addPotion(Rarity.UNCOMMON, Material.POTION, PotionType.HEALING, 6);
        addPotion(Rarity.UNCOMMON, Material.POTION, PotionType.FIRE_RESISTANCE, 5);
        addPotion(Rarity.UNCOMMON, Material.POTION, PotionType.NIGHT_VISION, 3);
        addPotion(Rarity.UNCOMMON, Material.SPLASH_POTION, PotionType.POISON, 5);
        addPotion(Rarity.UNCOMMON, Material.SPLASH_POTION, PotionType.SLOWNESS, 5);
        addPotion(Rarity.UNCOMMON, Material.SPLASH_POTION, PotionType.WEAKNESS, 4);

        // ===== RARE (30) — iron, trident, potion kuat =====
        addNamed(Rarity.RARE, "IRON_SWORD", 1, 1, 8);
        addNamed(Rarity.RARE, "IRON_AXE", 1, 1, 8);
        addNamed(Rarity.RARE, "IRON_PICKAXE", 1, 1, 8);
        addNamed(Rarity.RARE, "IRON_SPEAR", 1, 1, 8);
        addArmorSet(Rarity.RARE, "IRON", 8);
        add(Rarity.RARE, Material.DIAMOND_SHOVEL, 1, 1, 4);
        add(Rarity.RARE, Material.DIAMOND_HOE, 1, 1, 4);
        add(Rarity.RARE, Material.TRIDENT, 1, 1, 5);
        add(Rarity.RARE, Material.ENDER_CHEST, 1, 1, 3);
        addPotion(Rarity.RARE, Material.POTION, PotionType.STRENGTH, 6);
        addPotion(Rarity.RARE, Material.POTION, PotionType.INVISIBILITY, 5);
        addPotion(Rarity.RARE, Material.POTION, PotionType.TURTLE_MASTER, 3);
        addPotion(Rarity.RARE, Material.SPLASH_POTION, PotionType.HARMING, 6);

        // ===== EPIC (20) — diamond, mace, totem =====
        addNamed(Rarity.EPIC, "DIAMOND_SWORD", 1, 1, 8);
        addNamed(Rarity.EPIC, "DIAMOND_AXE", 1, 1, 8);
        addNamed(Rarity.EPIC, "DIAMOND_PICKAXE", 1, 1, 8);
        addNamed(Rarity.EPIC, "DIAMOND_SPEAR", 1, 1, 8);
        addArmorSet(Rarity.EPIC, "DIAMOND", 8);
        add(Rarity.EPIC, Material.MACE, 1, 1, 6);
        add(Rarity.EPIC, Material.TOTEM_OF_UNDYING, 1, 1, 8);

        // ===== LEGENDARY (8%) — netherite + enchanted golden apple =====
        addNamed(Rarity.LEGENDARY, "NETHERITE_SWORD", 1, 1, 8);
        addNamed(Rarity.LEGENDARY, "NETHERITE_AXE", 1, 1, 8);
        addNamed(Rarity.LEGENDARY, "NETHERITE_SPEAR", 1, 1, 5);
        addNamed(Rarity.LEGENDARY, "NETHERITE_PICKAXE", 1, 1, 5);
        addNamed(Rarity.LEGENDARY, "NETHERITE_SHOVEL", 1, 1, 2);
        addNamed(Rarity.LEGENDARY, "NETHERITE_HOE", 1, 1, 2);
        addArmorSet(Rarity.LEGENDARY, "NETHERITE", 8);
        add(Rarity.LEGENDARY, Material.ENCHANTED_GOLDEN_APPLE, 1, 1, 6);
    }

    // Shuffle-bag per tier: tiap item di tier itu PASTI keluar sekali per putaran (tanpa pengulangan sampai
    // semua kebagian), jadi diamond/netherite spear dkk dijamin muncul, gak bergantung hoki doang.
    private static final Map<Rarity, List<Entry>> BAGS = new EnumMap<>(Rarity.class);

    private static Entry drawFromBag(Rarity tier, Set<Entry> exclude, ThreadLocalRandom random) {
        List<Entry> bag = BAGS.computeIfAbsent(tier, k -> new ArrayList<>());
        for (int attempt = 0; attempt < 2; attempt++) {
            for (int i = 0; i < bag.size(); i++) {
                if (!exclude.contains(bag.get(i))) return bag.remove(i);
            }
            bag.clear();
            bag.addAll(POOL.get(tier));
            Collections.shuffle(bag, random);
        }
        return POOL.get(tier).get(random.nextInt(POOL.get(tier).size()));
    }

    private static synchronized Entry pick(Set<Entry> exclude, ThreadLocalRandom random) {
        double total = 0;
        for (Rarity r : Rarity.values()) if (POOL.containsKey(r)) total += r.weight;
        double roll = random.nextDouble() * total;
        Rarity tier = Rarity.COMMON;
        for (Rarity r : Rarity.values()) {
            if (!POOL.containsKey(r)) continue;
            roll -= r.weight;
            if (roll < 0) { tier = r; break; }
        }
        return drawFromBag(tier, exclude, random);
    }

    public static void fill(Inventory inventory) {
        inventory.clear();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inventory.getSize(); i++) slots.add(i);
        Collections.shuffle(slots);
        int count = Math.min(ITEMS_PER_CHEST, slots.size());
        Set<Entry> picked = new HashSet<>();
        for (int i = 0; i < count; i++) {
            Entry entry = pick(picked, random);
            picked.add(entry);
            int amount = entry.min() >= entry.max() ? entry.min()
                    : entry.min() + random.nextInt(entry.max() - entry.min() + 1);
            ItemStack stack = new ItemStack(entry.material(), amount);
            if (entry.potion() != null && stack.getItemMeta() instanceof PotionMeta pm) {
                pm.setBasePotionType(entry.potion());
                stack.setItemMeta(pm);
            }
            enchant(stack, random);
            inventory.setItem(slots.get(i), stack);
        }
    }

    // ================= ENCHANT =================
    private static List<Opt> optionsFor(String n) {
        if (n.endsWith("_SWORD")) return SWORD;
        if (n.endsWith("_AXE")) return AXE;
        if (n.endsWith("_PICKAXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")) return DIGGER;
        if (n.endsWith("_SPEAR")) return SPEAR;
        if (n.endsWith("_BOOTS")) return BOOTS;
        if (n.endsWith("_HELMET") || n.equals("TURTLE_HELMET")) return HELMET;
        if (n.endsWith("_LEGGINGS")) return LEGGINGS;
        if (n.endsWith("_CHESTPLATE")) return ARMOR;
        if (n.equals("BOW")) return BOW;
        if (n.equals("CROSSBOW")) return CROSSBOW;
        if (n.equals("MACE")) return MACE;
        if (n.equals("SHIELD")) return SHIELD;
        if (n.equals("TRIDENT")) return TRIDENT;
        if (n.equals("FISHING_ROD")) return ROD;
        if (n.equals("SHEARS")) return SHEARS;
        if (n.equals("FLINT_AND_STEEL")) return UTILITY;
        return null;
    }

    private static int rollLevel(int max, ThreadLocalRandom random) {
        int total = 0;
        for (int level = 1; level <= max; level++) total += levelWeight(level);
        int r = random.nextInt(total);
        for (int level = 1; level <= max; level++) {
            r -= levelWeight(level);
            if (r < 0) return level;
        }
        return 1;
    }

    private static int levelWeight(int level) {
        return LEVEL_WEIGHT[Math.min(level, LEVEL_WEIGHT.length) - 1];
    }

    private static boolean isArmor(String n) {
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS")
                || n.endsWith("_BOOTS") || n.equals("TURTLE_HELMET");
    }

    private static int maxEnchants(String n) {
        return isArmor(n) ? MAX_ENCHANTS_ARMOR : MAX_ENCHANTS;
    }

    private static double enchantChance(String n) {
        if (n.startsWith("NETHERITE")) return ENCHANT_CHANCE_NETHERITE;
        if (n.startsWith("DIAMOND")) return ENCHANT_CHANCE_DIAMOND;
        return ENCHANT_CHANCE;
    }

    /** Berapa enchant yg mau dipasang di item ini (1..cap, cap = 4 biasa / 3 armor). */
    private static int rollCount(ThreadLocalRandom random, int cap) {
        if (random.nextDouble() >= STACK_CHANCE) return 1;
        int total = 0;
        for (int[] c : STACK_COUNT) total += c[1];
        int r = random.nextInt(total);
        for (int[] c : STACK_COUNT) {
            r -= c[1];
            if (r < 0) return Math.min(c[0], cap);
        }
        return Math.min(2, cap);
    }

    private static void enchant(ItemStack stack, ThreadLocalRandom random) {
        String n = stack.getType().name();
        List<Opt> options = optionsFor(n);
        if (options == null || random.nextDouble() >= enchantChance(n)) return;
        int count = rollCount(random, maxEnchants(n));
        List<Opt> left = new ArrayList<>(options);
        int applied = 0;
        while (applied < count && !left.isEmpty()) {
            int total = 0;
            for (Opt o : left) total += o.weight();
            int r = random.nextInt(total);
            Opt chosen = left.get(0);
            for (Opt o : left) {
                r -= o.weight();
                if (r < 0) { chosen = o; break; }
            }
            left.remove(chosen);
            Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(chosen.key()));
            if (ench == null) continue;
            boolean conflict = false;
            for (Enchantment have : stack.getEnchantments().keySet()) {
                if (have.conflictsWith(ench)) {
                    conflict = true;
                    break;
                }
            }
            if (conflict) continue;
            stack.addUnsafeEnchantment(ench, rollLevel(ench.getMaxLevel(), random));
            applied++;
        }
    }
}
