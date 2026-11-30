package id.zetminigames.battleroyale;

import id.zetminigames.ArenaZ;
import id.zetminigames.core.GameManager;
import id.zetminigames.core.GameSettings;
import id.zetminigames.core.Match;
import id.zetminigames.core.PlayerSnapshot;
import id.zetminigames.hud.CustomTitle;
import id.zetminigames.hud.Hud;
import id.zetminigames.hud.SideHud;
import id.zetminigames.hud.WinScreen;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.WorldCreator;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

public class BattleRoyaleGame implements Match, Listener {

    @Override
    public boolean allowDrop() {
        return true;
    }
    private enum State { LOADING, READY, COUNTDOWN, RUNNING, ENDED }

    private static final int COUNTDOWN_SEC = 5;
    private static final int SLOW_FALL_TICKS = 20 * 600;
    private static final int CAGE_HEIGHT = 5;
    private static final int FORCED_STAGES = 2;
    private static final int CHEST_CELL = 25;
    private static final int CHEST_JITTER = 2;
    /** Detik ke berapa semua chest diisi ulang (default 600 = menit 10). Config: chest-refill-seconds. */
    private static final int REFILL_SEC = 600;
    private static final long NOON = 6000L;
    private static final double DEFAULT_START_SIZE = 5000.0;
    /** Cari titik tengah bebas salju/air: maks sekian kandidat, berhenti kalau porsi salju/air <= BAD_OK. */
    private static final int CENTER_TRIES = 150;
    /** Maks porsi biome salju/air yang masih diterima (0.0 = harus bersih total). */
    private static final double BAD_OK = 0.01;
    private static final int CENTER_SCAN_STEP = 32;

    /** Biome salju & air: area arena diusahakan bebas dari ini, chest juga gak dipasang di sini. */
    private static final Set<Biome> SNOW_BIOMES = Set.of(
            Biome.SNOWY_PLAINS, Biome.ICE_SPIKES, Biome.SNOWY_TAIGA, Biome.SNOWY_BEACH, Biome.SNOWY_SLOPES,
            Biome.FROZEN_PEAKS, Biome.JAGGED_PEAKS, Biome.GROVE, Biome.FROZEN_RIVER,
            Biome.FROZEN_OCEAN, Biome.DEEP_FROZEN_OCEAN);
    private static final Set<Biome> WATER_BIOMES = Set.of(
            Biome.OCEAN, Biome.DEEP_OCEAN, Biome.COLD_OCEAN, Biome.DEEP_COLD_OCEAN,
            Biome.LUKEWARM_OCEAN, Biome.DEEP_LUKEWARM_OCEAN, Biome.WARM_OCEAN,
            Biome.RIVER, Biome.SWAMP, Biome.MANGROVE_SWAMP);
    private static final Set<Material> BAD_GROUND = Set.of(
            Material.SNOW, Material.SNOW_BLOCK, Material.POWDER_SNOW, Material.ICE, Material.PACKED_ICE,
            Material.BLUE_ICE, Material.FROSTED_ICE, Material.WATER, Material.KELP, Material.KELP_PLANT,
            Material.SEAGRASS, Material.TALL_SEAGRASS, Material.BUBBLE_COLUMN);

    private static boolean badBiome(Biome b) {
        return SNOW_BIOMES.contains(b) || WATER_BIOMES.contains(b);
    }

    private final ArenaZ plugin;
    private final GameManager manager;
    private final GameSettings settings;
    private final boolean testMode;
    private final List<UUID> order = new ArrayList<>();
    private final Map<UUID, String> names = new HashMap<>();
    private final Map<UUID, Component> heads = new HashMap<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    private final Set<UUID> falling = new HashSet<>();
    private final Map<UUID, PlayerSnapshot> snaps = new HashMap<>();
    private final Map<UUID, Location> deathLocs = new HashMap<>();
    private final List<BukkitTask> temp = new ArrayList<>();
    private final Set<Long> processedChunks = new HashSet<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    /** UUID player -> team key (null/empty = solo / one-for-all). */
    private final Map<UUID, String> teamOf = new HashMap<>();
    private final boolean teamMode;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private final Set<Long> placed = new HashSet<>();
    private record ChestSpot(int x, int y, int z) {}
    private record Platform(int x, int z, int r) {}
    private final List<Platform> platforms = new ArrayList<>();
    private final Map<String, String> teamNames = new HashMap<>();
    private final Map<String, NamedTextColor> teamColors = new HashMap<>();
    private final Map<UUID, Long> elimSeq = new HashMap<>();
    private long elimCounter;
    private final Map<UUID, BlockDisplay> markers = new HashMap<>();
    private boolean winCheckQueued;
    /** Semua chest loot per chunk (key = chunk key), dipakai buat isi ulang di menit ke-10. */
    private final Map<Long, List<ChestSpot>> chestSpots = new HashMap<>();
    /** Chunk yang belum ke-load pas refill; diisi ulang begitu chunk-nya ke-load lagi. */
    private final Set<Long> pendingRefill = new HashSet<>();
    private boolean refilled;

    private World world;
    private Location skyCenter;
    private State state = State.LOADING;
    private BukkitTask tickTask;
    private BukkitTask endTask;
    private long matchStart;
    private long releaseAt;
    private int centerX;
    private int centerZ;
    private int pvpDelay;
    private boolean pvpOn;
    private int nextShrink;
    private int[] shrinkAt = new int[0];
    private int[] shrinkLen = new int[0];
    private int[] sizes = new int[0];
    private int startCount;
    private int totalSec;

    private final UUID hostId;
    private final Set<UUID> spectators = new LinkedHashSet<>();
    private boolean paused;
    private UUID pausedBy;
    private long pauseStartedAt;
    private long pausedAccumMs; // total waktu terpause, biar timer zone gak jalan
    private boolean unpausing;

    public BattleRoyaleGame(ArenaZ plugin, GameManager manager, List<Player> players, GameSettings settings,
                             Map<UUID, String> matchTeam, UUID hostId, List<Player> specs) {
        this.plugin = plugin;
        this.manager = manager;
        this.settings = settings;
        this.testMode = settings.testMode;
        this.teamMode = settings.brTeamMode;
        this.hostId = hostId;
        for (Player p : players) {
            order.add(p.getUniqueId());
            names.put(p.getUniqueId(), p.getName());
            if (teamMode && matchTeam != null) {
                String key = matchTeam.get(p.getUniqueId());
                if (key != null) teamOf.put(p.getUniqueId(), key);
            }
        }
        for (String key : new HashSet<>(teamOf.values())) {
            var t = plugin.teams().get(key);
            teamNames.put(key, t != null ? t.getName() : key);
            teamColors.put(key, t != null ? t.getColor() : NamedTextColor.WHITE);
        }
        if (specs != null) {
            for (Player s : specs) {
                spectators.add(s.getUniqueId());
                names.put(s.getUniqueId(), s.getName());
            }
        }
    }

    public boolean isSpectator(UUID id) {
        return spectators.contains(id);
    }

    public boolean isPaused() {
        return paused || unpausing;
    }

    /** Spectator only. null = sukses. */
    public String pause(Player p) {
        if (!spectators.contains(p.getUniqueId())) {
            return "Cuma spectator yang bisa /pause.";
        }
        if (state != State.RUNNING && state != State.COUNTDOWN) {
            return "Game belum jalan.";
        }
        if (unpausing) return "Lagi countdown unpause.";
        if (paused) {
            if (p.getUniqueId().equals(pausedBy)) return "Udah di-pause sama lu. /unpause buat lanjut.";
            String by = names.getOrDefault(pausedBy, "?");
            return "Udah di-pause sama " + by + ". Cuma dia yang bisa /unpause.";
        }
        paused = true;
        pausedBy = p.getUniqueId();
        pauseStartedAt = System.currentTimeMillis();
        Title.Times times = Title.Times.times(Duration.ofMillis(100), Duration.ofDays(1), Duration.ofMillis(0));
        for (UUID id : allParticipants()) {
            Player x = Bukkit.getPlayer(id);
            if (x == null) continue;
            x.showTitle(Title.title(
                    Component.text("PAUSE", NamedTextColor.RED, TextDecoration.BOLD),
                    Component.text("by " + p.getName(), NamedTextColor.GRAY),
                    times));
            x.sendMessage(Component.text("[BATTLEROYALE] PAUSE oleh " + p.getName(), NamedTextColor.RED));
        }
        return null;
    }

    /** Cuma yang pause yang bisa unpause. null = sukses. */
    public String unpause(Player p) {
        if (!paused) return "Game gak lagi pause.";
        if (unpausing) return "Lagi countdown unpause.";
        if (!p.getUniqueId().equals(pausedBy)) {
            String by = names.getOrDefault(pausedBy, "?");
            return "Cuma " + by + " (yang /pause) yang bisa /unpause.";
        }
        unpausing = true;
        // countdown 5 detik
        for (int i = 5; i >= 1; i--) {
            final int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (state == State.ENDED) return;
                Title.Times times = Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(900), Duration.ofMillis(50));
                for (UUID id : allParticipants()) {
                    Player x = Bukkit.getPlayer(id);
                    if (x == null) continue;
                    x.showTitle(Title.title(
                            Component.text(String.valueOf(n), NamedTextColor.GOLD, TextDecoration.BOLD),
                            Component.text("Unpause...", NamedTextColor.GRAY),
                            times));
                }
            }, (5 - i) * 20L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (state == State.ENDED) return;
            long held = Math.max(0, System.currentTimeMillis() - pauseStartedAt);
            pausedAccumMs += held;
            releaseAt += held; // PVP timer gak ikut jalan pas pause
            paused = false;
            unpausing = false;
            pausedBy = null;
            for (UUID id : allParticipants()) {
                Player x = Bukkit.getPlayer(id);
                if (x == null) continue;
                x.clearTitle();
                x.showTitle(Title.title(
                        Component.text("GO!", NamedTextColor.GREEN, TextDecoration.BOLD),
                        Component.text("Lanjut", NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(50), Duration.ofMillis(800), Duration.ofMillis(200))));
                x.sendMessage(Component.text("[BATTLEROYALE] UNPAUSE — lanjut!", NamedTextColor.GREEN));
            }
        }, 5 * 20L);
        return null;
    }

    private List<UUID> allParticipants() {
        List<UUID> all = new ArrayList<>(order);
        all.addAll(spectators);
        return all;
    }

    private String teamKey(UUID id) {
        return teamOf.get(id);
    }

    private String teamName(String key) {
        return teamNames.getOrDefault(key, key);
    }

    private NamedTextColor teamColor(String key) {
        return teamColors.getOrDefault(key, NamedTextColor.WHITE);
    }

    private String groupKey(UUID id) {
        String tk = teamKey(id);
        return tk != null ? tk : "solo:" + id;
    }

    private List<List<UUID>> groups() {
        Map<String, List<UUID>> map = new java.util.LinkedHashMap<>();
        for (UUID id : order) map.computeIfAbsent(groupKey(id), k -> new ArrayList<>()).add(id);
        return new ArrayList<>(map.values());
    }

    private int teamRadius() {
        return Math.max(6, cfgInt("sky.team-radius", 16));
    }

    private int teamSpacing() {
        return Math.max(1, cfgInt("sky.team-spacing", 100));
    }

    private void planPlatforms() {
        platforms.clear();
        if (!teamMode) {
            platforms.add(new Platform(centerX, centerZ, skyRadius()));
            return;
        }
        int n = Math.max(1, groups().size());
        int cols = (int) Math.ceil(Math.sqrt(n));
        int rows = (int) Math.ceil(n / (double) cols);
        int gap = teamSpacing();
        for (int i = 0; i < n; i++) {
            int col = i % cols;
            int row = i / cols;
            int x = centerX + (int) Math.round((col - (cols - 1) / 2.0) * gap);
            int z = centerZ + (int) Math.round((row - (rows - 1) / 2.0) * gap);
            platforms.add(new Platform(x, z, teamRadius()));
        }
    }

    private Map<UUID, Location> teamSpawns(double sy) {
        Map<UUID, Location> out = new HashMap<>();
        List<List<UUID>> groups = groups();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < groups.size() && i < platforms.size(); i++) {
            Platform pl = platforms.get(i);
            List<UUID> members = groups.get(i);
            double ring = members.size() == 1 ? 0.0 : Math.max(2.0, pl.r() / 3.0);
            double start = random.nextDouble() * Math.PI * 2.0;
            for (int k = 0; k < members.size(); k++) {
                double ang = start + Math.PI * 2.0 * k / members.size();
                double dx = Math.cos(ang) * ring;
                double dz = Math.sin(ang) * ring;
                float yaw = ring == 0.0 ? 0f : (float) Math.toDegrees(Math.atan2(dx, -dz));
                out.put(members.get(k), new Location(world, pl.x() + 0.5 + dx, sy, pl.z() + 0.5 + dz, yaw, 0f));
            }
        }
        return out;
    }

    private void clearGlow(Player p) {
        BlockDisplay d = markers.remove(p.getUniqueId());
        if (d != null) d.remove();
    }

    private void startMarkers() {
        if (!teamMode || world == null) return;
        for (Player p : participants()) spawnMarker(p);
        temp.add(Bukkit.getScheduler().runTaskTimer(plugin, this::moveMarkers, 1L, 2L));
    }

    private void spawnMarker(Player p) {
        UUID id = p.getUniqueId();
        String tk = teamKey(id);
        if (tk == null) return;
        Color color = Color.fromRGB(teamColor(tk).value());
        BlockDisplay d = world.spawn(p.getLocation().add(0, 2.4, 0), BlockDisplay.class, e -> {
            e.setVisibleByDefault(false);
            e.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
            e.setTransformation(new Transformation(new Vector3f(-0.15f, 0f, -0.15f), new AxisAngle4f(),
                    new Vector3f(0.3f, 0.3f, 0.3f), new AxisAngle4f()));
            e.setGlowing(true);
            e.setGlowColorOverride(color);
            e.setTeleportDuration(2);
            e.setPersistent(false);
        });
        markers.put(id, d);
        for (UUID mate : order) {
            if (mate.equals(id) || !sameTeam(id, mate)) continue;
            Player viewer = Bukkit.getPlayer(mate);
            if (viewer != null) viewer.showEntity(plugin, d);
        }
    }

    private void moveMarkers() {
        for (Map.Entry<UUID, BlockDisplay> en : markers.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            BlockDisplay d = en.getValue();
            if (p == null || !p.isOnline() || !d.isValid()) continue;
            d.teleport(p.getLocation().add(0, 2.4, 0));
        }
    }

    private boolean sameTeam(UUID a, UUID b) {
        if (!teamMode) return false;
        String ta = teamKey(a), tb = teamKey(b);
        return ta != null && ta.equals(tb);
    }

    private int aliveTeams() {
        Set<String> teams = new HashSet<>();
        int solo = 0;
        for (UUID id : alive) {
            String t = teamKey(id);
            if (t == null) solo++;
            else teams.add(t);
        }
        return teams.size() + solo;
    }

    private String remainingLabel() {
        if (!teamMode) return alive.size() + " sisa";
        return aliveTeams() + " team sisa · " + alive.size() + " hidup";
    }

    @Override
    public List<UUID> playerIds() {
        List<UUID> all = new ArrayList<>(order);
        all.addAll(spectators);
        return all;
    }

    @Override
    public boolean isTestMode() { return testMode; }

    @Override
    public int rounds() { return 1; }

    /** Mode tes: tombol "Selesai (tes)" di /panel. Pemain yang klik jadi pemenang, game langsung kelar. */
    @Override
    public void testFinish(Player p) {
        if (!testMode) return;
        if (state == State.LOADING) {
            p.sendMessage(Component.text("Arena belum siap.", NamedTextColor.RED));
            return;
        }
        if (state == State.ENDED) return;
        finish(p.getUniqueId());
    }

    @Override
    public void testDraw(Player p) {}

    /** Battle Royale gak punya konsep seri, jadi tombol "Seri (tes)" gak ditampilin. */
    @Override
    public boolean hasTestDraw() { return false; }

    private int skyY() {
        return cfgInt("sky.y", 300);
    }

    private int skyRadius() {
        return Math.max(4, cfgInt("sky.radius", 24));
    }

    private int cfgInt(String key, int def) {
        return plugin.getConfig().getInt("battleroyale." + key, def);
    }

    private double cfgDouble(String key, double def) {
        return plugin.getConfig().getDouble("battleroyale." + key, def);
    }

    @Override
    public boolean begin() {
        plugin.teamHud().setPaused(true);
        for (Player p : participants()) heads.put(p.getUniqueId(), Hud.head(p));
        Bukkit.getPluginManager().registerEvents(this, plugin);
        String worldName = "pof_br_" + Long.toString(System.currentTimeMillis(), 36);
        World created = new WorldCreator(worldName).createWorld();
        if (created == null) {
            HandlerList.unregisterAll(this);
            return false;
        }
        world = created;
        pickCenter();
        int cx = centerX;
        int cz = centerZ;
        world.setDifficulty(Difficulty.NORMAL);
        world.setSpawnLocation(cx, skyY(), cz);
        WorldBorder wb = world.getWorldBorder();
        wb.setCenter(cx + 0.5, cz + 0.5);
        wb.setSize(cfgDouble("zone.start-size", DEFAULT_START_SIZE));
        wb.setDamageBuffer(0.0);
        wb.setDamageAmount(cfgDouble("zone.damage", 1.0));
        wb.setWarningDistance(12);
        world.setTime(NOON);
        temp.add(Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (world != null && state != State.ENDED) world.setTime(NOON);
        }, 20L, 20L));

        msg(Component.text("Menyiapkan arena...", NamedTextColor.YELLOW));
        planPlatforms();
        loadPlatforms();
        return true;
    }

    /**
     * Cari titik tengah arena yang sebagian besar daratan (bukan laut), jadi chest gak hilang di atas air.
     * Cuma baca peta biome (gak generate chunk), jadi cepat. Matiin lewat `battleroyale.center.auto: false`
     * kalau mau pakai `center.x/z` dari config.
     */
    private void pickCenter() {
        if (!plugin.getConfig().getBoolean("battleroyale.center.auto", true)) {
            centerX = cfgInt("center.x", 0);
            centerZ = cfgInt("center.z", 0);
            return;
        }
        double size = cfgDouble("zone.start-size", DEFAULT_START_SIZE);
        int step = Math.max(CENTER_SCAN_STEP, (int) (size / 32.0));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int bestX = 0;
        int bestZ = 0;
        double best = -1.0;
        for (int i = 0; i < CENTER_TRIES; i++) {
            int x = i == 0 ? 0 : random.nextInt(-8000, 8001);
            int z = i == 0 ? 0 : random.nextInt(-8000, 8001);
            double land = 1.0 - badFraction(x, z, size, step);
            if (land > best) {
                best = land;
                bestX = x;
                bestZ = z;
            }
            if (1.0 - land <= BAD_OK) break;
        }
        centerX = bestX;
        centerZ = bestZ;
        plugin.getLogger().info("Battle Royale: titik tengah " + centerX + ", " + centerZ
                + " (bersih salju/air " + Math.round(best * 100) + "%)");
    }

    /** Porsi titik (grid kasar) di area zona awal yang biome-nya salju atau air. */
    private double badFraction(int cx, int cz, double size, int step) {
        int half = (int) (size / 2.0);
        int bad = 0;
        int total = 0;
        for (int x = cx - half; x <= cx + half; x += step) {
            for (int z = cz - half; z <= cz + half; z += step) {
                total++;
                if (badBiome(world.getBiome(x, 64, z)) || SNOW_BIOMES.contains(world.getBiome(x, 120, z))) bad++;
            }
        }
        return total == 0 ? 1.0 : bad / (double) total;
    }

    private void loadPlatforms() {
        List<CompletableFuture<Chunk>> loads = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Platform pl : platforms) {
            for (int x = (pl.x() - pl.r()) >> 4; x <= (pl.x() + pl.r()) >> 4; x++) {
                for (int z = (pl.z() - pl.r()) >> 4; z <= (pl.z() + pl.r()) >> 4; z++) {
                    if (seen.add(((long) x << 32) ^ (z & 0xffffffffL))) {
                        loads.add(world.getChunkAtAsync(x, z, true));
                    }
                }
            }
        }
        CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).whenComplete((v, error) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (state == State.ENDED || world == null) return;
                    if (error != null) {
                        fail("Gagal bikin arena.");
                        return;
                    }
                    for (Chunk loaded : world.getLoadedChunks()) placeChests(loaded);
                    sky(true);
                    enterArena();
                }));
    }

    private void sky(boolean build) {
        int y = skyY() - 1;
        for (Platform pl : platforms) {
            int r = pl.r();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d > r + 0.5) continue;
                    boolean rim = d > r - 1.5;
                    Material floor = !build ? Material.AIR
                            : rim ? Material.POLISHED_BLACKSTONE
                            : Math.abs(d - r / 2.0) < 0.6 ? Material.GOLD_BLOCK
                            : Material.SMOOTH_QUARTZ;
                    world.getBlockAt(pl.x() + dx, y, pl.z() + dz).setType(floor, false);
                    Material cage = build ? Material.GLASS : Material.AIR;
                    if (rim) {
                        for (int h = 1; h <= CAGE_HEIGHT; h++) {
                            world.getBlockAt(pl.x() + dx, y + h, pl.z() + dz).setType(cage, false);
                        }
                    }
                    world.getBlockAt(pl.x() + dx, y + CAGE_HEIGHT + 1, pl.z() + dz).setType(cage, false);
                }
            }
        }
    }

    private void fail(String reason) {
        if (state == State.ENDED) return;
        state = State.ENDED;
        cancelTasks();
        msg(Component.text(reason, NamedTextColor.RED));
        for (UUID id : new ArrayList<>(order)) {
            Player p = Bukkit.getPlayer(id);
            PlayerSnapshot s = snaps.remove(id);
            if (p != null) clearGlow(p);
            if (p != null && s != null) s.restore(p);
        }
        deleteWorld();
        manager.unregister(this);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (world == null || !e.getWorld().equals(world)) return;
        Chunk chunk = e.getChunk();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (state != State.ENDED && world != null && chunk.isLoaded()) {
                placeChests(chunk);
                if (pendingRefill.remove(chunk.getChunkKey())) refillChunk(chunk.getChunkKey());
            }
        });
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (world != null && e.getLocation().getWorld().equals(world)) e.setCancelled(true);
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent e) {
        if (order.contains(e.getPlayer().getUniqueId())) e.message(null);
    }

    /** Isi ulang SEMUA chest yang sudah ada dari awal (menit ke-10 / chest-refill-seconds). Chunk belum load diisi pas ke-load. */
    private void refillChests() {
        if (world == null) return;
        for (Map.Entry<Long, List<ChestSpot>> en : chestSpots.entrySet()) {
            ChestSpot first = en.getValue().get(0);
            if (world.isChunkLoaded(first.x() >> 4, first.z() >> 4)) refillChunk(en.getKey());
            else pendingRefill.add(en.getKey());
        }
        // Chat saja (gak title tengah). Loot baru di chest yang sudah ada dari awal.
        msg(Component.text("Loot baru drop!", NamedTextColor.GOLD, TextDecoration.BOLD));
        for (Player p : participants()) {
            p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1.2f);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.35f, 1.4f);
        }
    }

    private void refillChunk(long chunkKey) {
        List<ChestSpot> spots = chestSpots.get(chunkKey);
        if (spots == null || world == null) return;
        for (ChestSpot c : spots) {
            Block b = world.getBlockAt(c.x(), c.y(), c.z());
            if (b.getType() == Material.CHEST && b.getState() instanceof Chest chest) {
                BrLoot.fill(chest.getBlockInventory());
            }
        }
    }

    private boolean underPlatform(int x, int z) {
        for (Platform pl : platforms) {
            int dx = x - pl.x();
            int dz = z - pl.z();
            int r = pl.r() + 1;
            if (dx * dx + dz * dz <= r * r) return true;
        }
        return false;
    }

    private void placeChests(Chunk chunk) {
        if (!processedChunks.add(chunk.getChunkKey())) return;
        int minX = chunk.getX() << 4;
        int minZ = chunk.getZ() << 4;
        double half = cfgDouble("zone.start-size", DEFAULT_START_SIZE) / 2.0;
        for (int i = Math.floorDiv(minX - 10, CHEST_CELL); i <= Math.floorDiv(minX + 20, CHEST_CELL); i++) {
            for (int j = Math.floorDiv(minZ - 10, CHEST_CELL); j <= Math.floorDiv(minZ + 20, CHEST_CELL); j++) {
                Random rng = new Random(world.getSeed() ^ (i * 73856093L) ^ (j * 19349663L));
                int x = i * CHEST_CELL + CHEST_CELL / 2 + rng.nextInt(CHEST_JITTER * 2 + 1) - CHEST_JITTER;
                int z = j * CHEST_CELL + CHEST_CELL / 2 + rng.nextInt(CHEST_JITTER * 2 + 1) - CHEST_JITTER;
                if (x < minX || x > minX + 15 || z < minZ || z > minZ + 15) continue;
                if (Math.abs(x - centerX) > half || Math.abs(z - centerZ) > half) continue;
                if (underPlatform(x, z)) continue;
                // Surface apa saja (pohon, gunung, daun, salju) — cuma skip air murni
                int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING);
                if (y <= world.getMinHeight()) continue;
                Block ground = world.getBlockAt(x, y, z);
                if (ground.isLiquid()) continue;
                Block spot = world.getBlockAt(x, y + 1, z);
                // timpa daun / snow / grass biar chest selalu muncul
                if (!spot.isEmpty()
                        && !Tag.LEAVES.isTagged(spot.getType())
                        && spot.getType() != Material.SNOW
                        && spot.getType() != Material.SHORT_GRASS
                        && spot.getType() != Material.TALL_GRASS
                        && spot.getType() != Material.FERN
                        && spot.getType() != Material.LARGE_FERN
                        && !spot.getType().name().contains("FLOWER")
                        && !spot.getType().name().contains("SAPLING")) {
                    continue;
                }
                spot.setType(Material.CHEST, false);
                if (spot.getState() instanceof Chest chest) {
                    BrLoot.fill(chest.getBlockInventory());
                    chestSpots.computeIfAbsent(chunk.getChunkKey(), k -> new ArrayList<>())
                            .add(new ChestSpot(x, y + 1, z));
                }
            }
        }
    }

    private void enterArena() {
        if (state == State.ENDED) return;
        double sx = centerX + 0.5;
        double sy = skyY();
        double sz = centerZ + 0.5;
        skyCenter = new Location(world, sx, sy, sz);
        List<Location> spots = skySpots(sx, sy, sz);
        Map<UUID, Location> teamSpots = teamMode ? teamSpawns(sy) : Map.of();
        state = State.READY;
        int i = 0;
        for (Player p : participants()) {
            UUID id = p.getUniqueId();
            snaps.computeIfAbsent(id, k -> new PlayerSnapshot(p));
            prepare(p);
            alive.add(id);
            Location dest = teamSpots.get(id);
            p.teleport(dest != null ? dest : spots.get(i % spots.size()));
            i++;
        }
        startMarkers();
        startCount = alive.size();
        if (!testMode && alive.size() <= 1) {
            checkWin();
            return;
        }
        readyPhase();
    }

    private void readyPhase() {
        int sec = cfgInt("ready-seconds", 30);
        msg(Component.text("Siap-siap " + sec + " detik.", NamedTextColor.YELLOW));
        BukkitTask[] self = new BukkitTask[1];
        int[] left = {sec};
        final int total = sec;
        self[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (state != State.READY) {
                self[0].cancel();
                return;
            }
            if (left[0] <= 0) {
                self[0].cancel();
                startCountdown();
                return;
            }
            for (Player p : participants()) readyHud(p, left[0], total);
            left[0]--;
        }, 0L, 20L);
        temp.add(self[0]);
    }

    private int pvpDelaySec() {
        return cfgInt("pvp-delay-seconds", 100);
    }

    private void readyHud(Player p, int left, int total) {
        String timer = clock(left);
        showSide(p);
        if (!plugin.packReady(p)) {
            p.sendActionBar(Component.text("BERSIAP " + timer + "  \u00b7  PVP " + Hud.fmtTime(pvpDelaySec()),
                    NamedTextColor.AQUA));
            return;
        }
        UUID id = p.getUniqueId();
        BossBar bar = bars.get(id);
        if (bar == null) {
            bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
            bars.put(id, bar);
            p.showBossBar(bar);
        }
        bar.name(Hud.buildBr(new Hud.BrData("BERSIAP", 0x5AD2FF, timer, left / (double) Math.max(1, total),
                "PVP " + Hud.fmtTime(pvpDelaySec()), 0xFFAA55, alive.size(), Math.max(startCount, alive.size()),
                0, "", 0x55FF55, 0, testMode)));
    }

    private void startCountdown() {
        if (state != State.READY) return;
        state = State.COUNTDOWN;
        matchStart = System.currentTimeMillis();
        pvpDelay = pvpDelaySec();
        buildSchedule();
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 10L);
        attachSpectators();
        countdown(COUNTDOWN_SEC, this::release);
    }

    private static String clock(int sec) {
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }

    private List<Location> skySpots(double sx, double sy, double sz) {
        int r = skyRadius() - 2;
        List<Location> spots = new ArrayList<>();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                if (dx * dx + dz * dz > r * r) continue;
                spots.add(new Location(world, sx + dx, sy, sz + dz, random.nextFloat() * 360f - 180f, 0f));
            }
        }
        if (spots.isEmpty()) spots.add(new Location(world, sx, sy, sz));
        Collections.shuffle(spots);
        return spots;
    }

    private void prepare(Player p) {
        p.getInventory().clear();
        p.setGameMode(GameMode.SURVIVAL);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setLevel(0);
        p.setExp(0f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) {
            p.removePotionEffect(e.getType());
        }
    }

    private void countdown(int from, Runnable done) {
        BukkitTask[] self = new BukkitTask[1];
        int[] c = {from};
        self[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (state == State.ENDED) {
                self[0].cancel();
                return;
            }
            if (c[0] > 0) {
                int n = c[0];
                for (Player p : participants()) {
                    CustomTitle.show(plugin, p, CustomTitle.count(n),
                            Component.text(String.valueOf(n), NamedTextColor.YELLOW, TextDecoration.BOLD),
                            Component.text("Get ready!", NamedTextColor.GRAY),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(900), Duration.ofMillis(100)));
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                }
                c[0]--;
            } else {
                self[0].cancel();
                done.run();
            }
        }, 10L, 20L);
        temp.add(self[0]);
    }

    private void release() {
        if (state != State.COUNTDOWN) return;
        state = State.RUNNING;
        releaseAt = System.currentTimeMillis();
        sky(false);
        pvpOn = pvpDelay <= 0;
        if (!pvpOn) msg(Component.text("PVP aktif dalam " + pvpDelay + "s", NamedTextColor.YELLOW));
        for (Player p : participants()) {
            UUID id = p.getUniqueId();
            if (!alive.contains(id)) continue;
            falling.add(id);
            // amplifier 1 = Slow Falling II (turun lebih pelan, player sempat menjauh)
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, SLOW_FALL_TICKS, 1, false, false));
            CustomTitle.show(plugin, p, CustomTitle.banner(CustomTitle.BANNER_GO),
                    Component.text("GO!", NamedTextColor.GREEN, TextDecoration.BOLD),
                    Component.text("Find loot", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300)));
            p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1f);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
    }

    private void buildSchedule() {
        ZonePlan plan = ZonePlan.generate(ThreadLocalRandom.current(),
                cfgInt("zone.min-stages", 8), cfgInt("zone.max-stages", 12),
                cfgDouble("zone.start-size", DEFAULT_START_SIZE), cfgDouble("zone.final-size", 20.0),
                cfgInt("zone.total-seconds", 2100),
                cfgInt("zone.min-wait-seconds", 45), cfgInt("zone.min-shrink-seconds", 30),
                cfgInt("zone.force-gap-seconds", 600), cfgInt("zone.force-shrink-seconds", 60),
                new int[]{cfgInt("zone.force-size-1", 10), cfgInt("zone.force-size-2", 1)});
        shrinkAt = plan.shrinkAt;
        shrinkLen = plan.shrinkLen;
        sizes = plan.sizes;
        totalSec = plan.totalSeconds();
        nextShrink = 0;
        plugin.getLogger().info("Battle Royale: " + plan.baseStages + " tahap zona, sizes=" + java.util.Arrays.toString(sizes));
    }

    // ===================== HUD / ZONA =====================

    private static final double WALL_RANGE = 10.0;

    private record Phase(String label, int color, int remaining, double frac, boolean shrinking, boolean last) {}

    /** Fase zona di detik ke-sec: lagi nunggu, lagi mengecil, atau udah final. */
    private Phase phaseAt(int sec) {
        int n = shrinkAt.length;
        for (int i = 0; i < n; i++) {
            int prevEnd = i == 0 ? 0 : shrinkAt[i - 1] + shrinkLen[i - 1];
            if (sec < shrinkAt[i]) {
                int span = Math.max(1, shrinkAt[i] - prevEnd);
                int left = shrinkAt[i] - sec;
                return new Phase("ZONA", 0x5AD2FF, left, left / (double) span, false, false);
            }
            int endAt = shrinkAt[i] + shrinkLen[i];
            if (sec < endAt) {
                int left = endAt - sec;
                return new Phase("MENGECIL", 0xFF5555, left, left / (double) Math.max(1, shrinkLen[i]), true, false);
            }
        }
        return new Phase("FINAL", 0xFF5555, 0, 0.0, false, true);
    }

    private void attachSpectators() {
        if (world == null || skyCenter == null) return;
        for (UUID id : spectators) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            snaps.put(id, new PlayerSnapshot(p));
            p.teleport(skyCenter.clone().add(0, 5, 0));
            p.setGameMode(GameMode.SPECTATOR);
            p.sendMessage(Component.text("[BATTLEROYALE] Mode SPECTATOR — /pause jeda game, /unpause lanjut (cuma yang pause).", NamedTextColor.AQUA));
        }
    }

    private void tick() {
        if ((state != State.RUNNING && state != State.COUNTDOWN) || world == null) return;
        if (paused || unpausing) {
            // freeze: refresh PAUSE title, no zone/pvp progress
            if (paused && !unpausing) {
                for (UUID id : allParticipants()) {
                    Player x = Bukkit.getPlayer(id);
                    if (x == null) continue;
                    x.sendActionBar(Component.text("❚❚ PAUSE", NamedTextColor.RED, TextDecoration.BOLD));
                }
            }
            return;
        }
        long now = System.currentTimeMillis();
        int sec = (int) ((now - matchStart - pausedAccumMs) / 1000L);
        WorldBorder wb = world.getWorldBorder();
        int pvpLeft = pvpDelay;

        if (state == State.RUNNING) {
            pvpLeft = pvpOn ? 0 : Math.max(0, (int) Math.ceil((releaseAt + pvpDelay * 1000L - now) / 1000.0));

            // isi ulang semua chest di menit ke-10
            if (!refilled && sec >= cfgInt("chest-refill-seconds", REFILL_SEC)) {
                refilled = true;
                refillChests();
            }

            // zona mulai mengecil — gak pakai title tengah layar (ganggu). HUD custom sudah nampilin fase MENGECIL.
            while (nextShrink < shrinkAt.length && sec >= shrinkAt[nextShrink]) {
                int i = nextShrink++;
                long from = Math.round(wb.getSize());
                wb.setSize(sizes[i], shrinkLen[i]);
                for (Player p : participants()) {
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.55f, 1f);
                }
                // Chat ringkas saja + info di HUD (phase MENGECIL + timer)
                msg(Component.text("Zona mengecil ", NamedTextColor.RED, TextDecoration.BOLD)
                        .append(Component.text(from + " → " + sizes[i] + "  (" + Hud.fmtTime(shrinkLen[i]) + ")", NamedTextColor.YELLOW)));
            }

            // peringatan sebelum zona mengecil: 5..1 cuma sound (timer sudah di HUD, chat dikurangi)
            if (nextShrink < shrinkAt.length) {
                int i = nextShrink;
                int left = shrinkAt[i] - sec;
                if (left >= 1 && left <= 5 && warned.add(i + ":" + left)) {
                    for (Player p : participants()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
                }
            }

            if (!pvpOn && pvpLeft <= 0) {
                pvpOn = true;
                msg(Component.text("PVP aktif!", NamedTextColor.RED, TextDecoration.BOLD));
                for (Player p : participants()) {
                    p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.6f, 1f);
                }
            } else if (!pvpOn) {
                if (pvpLeft == 10 && warned.add("pvp:10")) {
                    msg(Component.text("PVP aktif dalam 10s", NamedTextColor.YELLOW));
                } else if (pvpLeft >= 1 && pvpLeft <= 5 && warned.add("pvp:" + pvpLeft)) {
                    for (Player p : participants()) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.2f);
                }
            }
        }

        Phase ph = phaseAt(sec);
        for (Player p : participants()) {
            if (!p.getWorld().equals(world)) continue;
            updateHud(p, sec, pvpLeft, ph, wb);
            if (state == State.RUNNING) drawWall(p, wb);
        }
    }

    /** HUD custom (bossbar + resource pack) kalau pack udah ke-load, kalau belum pakai actionbar biasa. */
    private void updateHud(Player p, int sec, int pvpLeft, Phase ph, WorldBorder wb) {
        UUID id = p.getUniqueId();
        Location loc = p.getLocation();
        Location c = wb.getCenter();
        double half = wb.getSize() / 2.0;
        double dx = c.getX() - loc.getX();
        double dz = c.getZ() - loc.getZ();
        double edge = half - Math.max(Math.abs(dx), Math.abs(dz));   // plus = di dalam zona, minus = di luar

        // arah ke tengah zona relatif ke arah pandang pemain (0 = depan, searah jarum jam)
        double toCenter = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = ((toCenter - loc.getYaw()) % 360.0 + 540.0) % 360.0 - 180.0;
        int arrow = Math.floorMod((int) Math.round(rel / 45.0), 8);

        boolean outside = edge < 0;
        int distColor = outside ? 0xFF5555 : edge < 15 ? 0xFFAA00 : 0x55FF55;
        String distText = outside ? "LUAR " + (int) Math.ceil(-edge) + "m" : "TEPI " + (int) edge + "m";
        String pvpText = pvpOn ? "PVP ON" : "PVP " + Hud.fmtTime(pvpLeft);
        int pvpColor = pvpOn ? 0xFF5555 : 0xFFAA55;
        String timer = clock(sec);
        String phaseText = ph.last() ? ph.label() : ph.label() + " " + Hud.fmtTime(ph.remaining());
        int killCount = kills.getOrDefault(id, 0);

        showSide(p);   // sidebar kanan: hidup, kill, roster team (jalan walau pack belum ke-load)

        if (!plugin.packReady(p)) {
            p.sendActionBar(Component.text(phaseText + "  \u00b7  " + pvpText + "  \u00b7  " + distText + "  \u00b7  " + killCount + "K",
                    outside ? NamedTextColor.RED : NamedTextColor.YELLOW));
            return;
        }
        {
            BossBar bar = bars.get(id);
            if (bar == null) {
                bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
                bars.put(id, bar);
                p.showBossBar(bar);
            }
            Hud.BrData data = new Hud.BrData(phaseText, ph.color(), timer, ph.frac(), pvpText, pvpColor,
                    alive.size(), Math.max(startCount, alive.size()), arrow, distText, distColor, killCount, testMode);
            bar.name(Hud.buildBr(data));
            p.sendActionBar(Hud.buildBrBottom(data));   // panah + jarak + kill di atas hotbar
            return;
        }
    }

    private static final String SIDE = "br";

    /**
     * Sidebar kanan-tengah (SideHud): jumlah hidup + roster team kamu.
     *   HIDUP 12/48
     *   [LOGO] NAMATEAM
     *   [LOGO] P1 Nama   2K
     *   [LOGO] P2 Nama   0K      (mati = abu-abu dicoret)
     * One for All: HIDUP + KILL kamu.
     */
    private void showSide(Player p) {
        SideHud side = plugin.sideHud();
        if (side == null) return;
        boolean pack = plugin.packReady(p);
        UUID id = p.getUniqueId();
        List<Component> lines = new ArrayList<>();
        lines.add(SideHud.stat("HIDUP", alive.size() + "/" + Math.max(startCount, alive.size()), NamedTextColor.WHITE));
        String tk = teamMode ? teamKey(id) : null;
        if (tk != null) {
            TextColor tc = teamColor(tk);
            lines.add(Component.empty());
            lines.add(SideHud.logo(pack, tc).append(
                    Component.text(" " + teamName(tk).toUpperCase(java.util.Locale.ROOT), tc, TextDecoration.BOLD)));
            int slot = 1;
            for (UUID m : order) {
                if (!tk.equals(teamKey(m))) continue;
                lines.add(SideHud.rosterLine(pack, tc, slot++, names.getOrDefault(m, "?"), alive.contains(m),
                        m.equals(id), kills.getOrDefault(m, 0) + "K"));
            }
        } else {
            lines.add(SideHud.stat("KILL", String.valueOf(kills.getOrDefault(id, 0)), NamedTextColor.WHITE));
        }
        side.show(p, SIDE, Component.text("BATTLE ROYALE", NamedTextColor.GOLD, TextDecoration.BOLD), lines);
    }

    /** Dinding zona dari partikel merah, cuma digambar di dekat pemain biar ringan. */
    private void drawWall(Player p, WorldBorder wb) {
        Location c = wb.getCenter();
        double half = wb.getSize() / 2.0;
        double minX = c.getX() - half;
        double maxX = c.getX() + half;
        double minZ = c.getZ() - half;
        double maxZ = c.getZ() + half;
        Location l = p.getLocation();
        double px = l.getX();
        double py = l.getY();
        double pz = l.getZ();
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 70, 70), 1.6f);

        if (Math.abs(px - minX) < WALL_RANGE) wallAlongZ(p, minX, pz, py, minZ, maxZ, dust);
        if (Math.abs(px - maxX) < WALL_RANGE) wallAlongZ(p, maxX, pz, py, minZ, maxZ, dust);
        if (Math.abs(pz - minZ) < WALL_RANGE) wallAlongX(p, minZ, px, py, minX, maxX, dust);
        if (Math.abs(pz - maxZ) < WALL_RANGE) wallAlongX(p, maxZ, px, py, minX, maxX, dust);
    }

    private void wallAlongZ(Player p, double x, double pz, double py, double minZ, double maxZ, Particle.DustOptions dust) {
        for (double z = Math.max(pz - 8, minZ); z <= Math.min(pz + 8, maxZ); z += 2.0) {
            for (double y = py - 3; y <= py + 5; y += 2.0) {
                p.spawnParticle(Particle.DUST, x, y, z, 1, 0.0, 0.0, 0.0, 0.0, dust);
            }
        }
    }

    private void wallAlongX(Player p, double z, double px, double py, double minX, double maxX, Particle.DustOptions dust) {
        for (double x = Math.max(px - 8, minX); x <= Math.min(px + 8, maxX); x += 2.0) {
            for (double y = py - 3; y <= py + 5; y += 2.0) {
                p.spawnParticle(Particle.DUST, x, y, z, 1, 0.0, 0.0, 0.0, 0.0, dust);
            }
        }
    }

    private void hideHud() {
        for (UUID id : new ArrayList<>(order)) {
            Player p = Bukkit.getPlayer(id);
            BossBar b = bars.get(id);
            if (p != null && b != null) p.hideBossBar(b);
            if (plugin.sideHud() != null) plugin.sideHud().hide(id, SIDE);
        }
        bars.clear();
        plugin.teamHud().setPaused(false);
    }

    private void eliminate(Player p, String cause, boolean dropItems) {
        UUID id = p.getUniqueId();
        if (state != State.RUNNING || !alive.remove(id)) return;
        elimSeq.put(id, ++elimCounter);
        falling.remove(id);
        clearGlow(p);
        msg(Component.text(names.get(id), NamedTextColor.RED)
                .append(Component.text(" " + cause, NamedTextColor.GRAY))
                .append(Component.text("  (" + remainingLabel() + ")", NamedTextColor.DARK_GRAY)));
        if (dropItems) dropAll(p);
        p.removePotionEffect(PotionEffectType.SLOW_FALLING);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isDead()) return;
            p.setHealth(20.0);
            p.setFireTicks(0);
            p.setFallDistance(0f);
            p.setGameMode(GameMode.SPECTATOR);
            if (world != null && p.getLocation().getY() < world.getMinHeight()) p.teleport(skyCenter);
            showEliminated(p);
        });
        queueWinCheck();
    }

    private void showEliminated(Player p) {
        CustomTitle.show(plugin, p, CustomTitle.banner(CustomTitle.BANNER_ELIM),
                Component.text("ELIMINATED", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text("Spectating", NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(3000), Duration.ofMillis(500)));
    }

    private void dropAll(Player p) {
        if (world == null) return;
        Location at = p.getLocation();
        for (ItemStack item : p.getInventory().getContents()) {
            if (item != null && item.getType() != Material.AIR) world.dropItemNaturally(at, item);
        }
        p.getInventory().clear();
    }

    private void checkWin() {
        if (state == State.ENDED || state == State.LOADING) return;
        if (testMode) {
            // mode tes: sisa 1 pemain TIDAK menang. Game cuma kelar kalau semua mati/nyerah, atau klik "Selesai (tes)".
            if (alive.isEmpty()) finish(null);
            return;
        }
        if (teamMode) {
            if (alive.isEmpty()) {
                finish(null);
                return;
            }
            if (aliveTeams() <= 1) {
                finish(alive.iterator().next());
            }
            return;
        }
        if (alive.size() <= 1) {
            finish(alive.isEmpty() ? null : alive.iterator().next());
        }
    }

    private void queueWinCheck() {
        if (winCheckQueued || state == State.ENDED || state == State.LOADING) return;
        winCheckQueued = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            winCheckQueued = false;
            resolveWin();
        });
    }

    private void resolveWin() {
        if (state == State.ENDED || state == State.LOADING) return;
        if (testMode) {
            if (alive.isEmpty()) finish(null);
            return;
        }
        boolean over = teamMode ? aliveTeams() <= 1 : alive.size() <= 1;
        if (!over) return;
        if (!alive.isEmpty()) {
            finish(alive.iterator().next());
            return;
        }
        UUID last = null;
        long best = -1L;
        for (Map.Entry<UUID, Long> en : elimSeq.entrySet()) {
            if (en.getValue() > best) {
                best = en.getValue();
                last = en.getKey();
            }
        }
        finish(last);
    }

    private void finish(UUID winner) {
        if (state == State.ENDED) return;
        state = State.ENDED;
        cancelTasks();
        for (Player p : participants()) {
            p.sendActionBar(Component.empty());
            p.removePotionEffect(PotionEffectType.SLOW_FALLING);
        }
        Title.Times times = Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(6), Duration.ofMillis(800));
        if (winner == null) {
            for (Player p : participants()) {
                p.showTitle(Title.title(Component.text("GAME OVER", NamedTextColor.GRAY, TextDecoration.BOLD),
                        Component.text("No winner", NamedTextColor.DARK_GRAY), times));
            }
        } else {
            String winKey = teamMode ? teamKey(winner) : null;
            String winLabel = winKey != null ? teamName(winKey) : names.get(winner);
            NamedTextColor winColor = winKey != null ? teamColor(winKey) : NamedTextColor.YELLOW;
            msg(Component.text("Winner: ", NamedTextColor.GOLD)
                    .append(Component.text(winKey != null ? "Team " + winLabel : winLabel, NamedTextColor.YELLOW, TextDecoration.BOLD)));
            Component head = heads.get(winner);
            for (Player p : participants()) {
                boolean pack = plugin.packReady(p);
                if (winKey != null && pack) {
                    p.showTitle(Title.title(WinScreen.titleBanner(Hud.BANNER),
                            WinScreen.subtitleTeam(winLabel, winColor), times));
                } else if (winKey != null) {
                    p.showTitle(Title.title(Component.text("WINNER!", NamedTextColor.GOLD, TextDecoration.BOLD),
                            Component.text(winLabel, winColor, TextDecoration.BOLD), times));
                } else if (head != null && pack) {
                    p.showTitle(Title.title(WinScreen.title(head, plugin.headAdvance()),
                            WinScreen.subtitle(names.get(winner)), times));
                } else {
                    p.showTitle(Title.title(Component.text("WINNER!", NamedTextColor.GOLD, TextDecoration.BOLD),
                            Component.text(names.get(winner), NamedTextColor.YELLOW), times));
                }
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            }
            celebrate(Bukkit.getPlayer(winner));
        }
        writeHistory(winner);
        endTask = Bukkit.getScheduler().runTaskLater(plugin, this::cleanup, 160L);
    }

    private void writeHistory(UUID winner) {
        try {
            String hostName = names.getOrDefault(hostId, "?");
            Player hp = Bukkit.getPlayer(hostId);
            if (hp != null) hostName = hp.getName();
            else {
                // offline host: try offline player
                try {
                    hostName = Bukkit.getOfflinePlayer(hostId).getName();
                    if (hostName == null) hostName = names.getOrDefault(hostId, "?");
                } catch (Exception ignored) {}
            }

            Map<String, List<String>> teamPlayers = new java.util.LinkedHashMap<>();
            Map<String, Integer> teamKills = new java.util.LinkedHashMap<>();

            if (teamMode) {
                for (UUID id : order) {
                    String tk = teamOf.get(id);
                    if (tk == null) tk = "solo:" + names.getOrDefault(id, "?");
                    if (teamNames.containsKey(tk)) tk = teamName(tk);
                    teamPlayers.computeIfAbsent(tk, k -> new ArrayList<>()).add(names.getOrDefault(id, "?"));
                    teamKills.merge(tk, kills.getOrDefault(id, 0), Integer::sum);
                }
            } else {
                // One for All: dicatat per nama team permanen (kalau gak punya team, pakai nama player)
                for (UUID id : order) {
                    String n = names.getOrDefault(id, "?");
                    var tm = plugin.teams().of(id);
                    String key = tm != null ? tm.getName() : n;
                    teamPlayers.computeIfAbsent(key, k -> new ArrayList<>()).add(n);
                    teamKills.merge(key, kills.getOrDefault(id, 0), Integer::sum);
                }
            }

            String winnerLabel = "-";
            if (winner != null) {
                if (teamMode) {
                    String tk = teamOf.get(winner);
                    if (tk != null) {
                        winnerLabel = teamName(tk);
                    } else {
                        winnerLabel = names.getOrDefault(winner, "?");
                    }
                } else {
                    winnerLabel = names.getOrDefault(winner, "?");
                }
            }

            int durSec = matchStart > 0 ? (int) ((System.currentTimeMillis() - matchStart - pausedAccumMs) / 1000L) : 0;
            BrHistory.append(plugin, hostName, settings.brModeLabel(), winnerLabel, teamPlayers, teamKills, durSec);
        } catch (Exception e) {
            plugin.getLogger().warning("Gagal tulis history BR: " + e.getMessage());
        }
    }

    private void celebrate(Player w) {
        if (w == null || !w.isOnline() || world == null) return;
        for (int i = 0; i < 3; i++) {
            final int n = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!w.isOnline() || world == null || !w.getWorld().equals(world)) return;
                Location l = w.getLocation().add((n - 1) * 2.0, 3.0, 0);
                Firework fw = world.spawn(l, Firework.class);
                FireworkMeta m = fw.getFireworkMeta();
                m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                        .withColor(Color.YELLOW, Color.ORANGE).withFade(Color.WHITE).trail(true).build());
                fw.setFireworkMeta(m);
                fw.detonate();
            }, 4L + n * 8L);
        }
    }

    private void cleanup() {
        for (UUID id : new ArrayList<>(order)) {
            Player p = Bukkit.getPlayer(id);
            PlayerSnapshot s = snaps.remove(id);
            if (p != null) p.removePotionEffect(PotionEffectType.SLOW_FALLING);
            if (p != null) clearGlow(p);
            if (p != null && s != null) s.restore(p);
        }
        manager.unregister(this);
        Bukkit.getScheduler().runTaskLater(plugin, this::deleteWorld, 20L);
    }

    @Override
    public void forceShutdown() {
        state = State.ENDED;
        cancelTasks();
        if (endTask != null) endTask.cancel();
        for (UUID id : new ArrayList<>(order)) {
            Player p = Bukkit.getPlayer(id);
            PlayerSnapshot s = snaps.remove(id);
            if (p != null) p.removePotionEffect(PotionEffectType.SLOW_FALLING);
            if (p != null) clearGlow(p);
            if (p != null && s != null) s.restore(p);
        }
        deleteWorld();
    }

    private void cancelTasks() {
        for (BlockDisplay d : markers.values()) d.remove();
        markers.clear();
        hideHud();
        HandlerList.unregisterAll(this);
        if (tickTask != null) tickTask.cancel();
        for (BukkitTask t : new ArrayList<>(temp)) t.cancel();
        temp.clear();
    }

    private void deleteWorld() {
        if (world == null) return;
        World w = world;
        world = null;
        Location fallback = Bukkit.getWorlds().get(0).getSpawnLocation();
        for (Player p : new ArrayList<>(w.getPlayers())) p.teleport(fallback);
        File folder = w.getWorldFolder();
        if (Bukkit.unloadWorld(w, false)) {
            GameManager.deleteRecursive(folder);
        } else {
            plugin.getLogger().warning("Gagal unload world " + folder.getName());
        }
    }

    @Override
    public void onDamage(Player victim, EntityDamageEvent e) {
        if (paused || unpausing) {
            e.setCancelled(true);
            return;
        }
        if (state != State.RUNNING || !alive.contains(victim.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent be) {
            Player attacker = attackerOf(be.getDamager());
            if (attacker != null && !attacker.equals(victim)) {
                if (!pvpOn || !alive.contains(attacker.getUniqueId())) {
                    e.setCancelled(true);
                } else if (sameTeam(attacker.getUniqueId(), victim.getUniqueId())) {
                    e.setCancelled(true); // friendly fire off di mode Team
                }
            }
        }
    }

    @Override
    public void onMove(Player p, PlayerMoveEvent e) {
        Location to = e.getTo();
        if (to == null) return;
        UUID id = p.getUniqueId();
        if ((paused || unpausing) && alive.contains(id)) {
            Location from = e.getFrom();
            if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
                e.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch()));
            }
            return;
        }
        if (state == State.COUNTDOWN && alive.contains(id)) {
            Location from = e.getFrom();
            if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
                e.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch()));
            }
            return;
        }
        if (state == State.RUNNING && falling.contains(id) && to.getY() < skyCenter.getY() - 6) {
            Material below = to.clone().subtract(0, 0.2, 0).getBlock().getType();
            if (below.isSolid() || p.isInWater()) {
                falling.remove(id);
                p.removePotionEffect(PotionEffectType.SLOW_FALLING);
            }
        }
    }

    @Override
    public void onBlockPlace(BlockPlaceEvent e) {
        if (paused || unpausing || state != State.RUNNING || !alive.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        placed.add(e.getBlockPlaced().getBlockKey());
    }

    @Override
    public void onBlockBreak(BlockBreakEvent e) {
        // Semua block boleh dihancurin selama match jalan (biar gak stuck di block random). Kecuali chest loot,
        // bedrock, dan barrier. Block bawaan world gak jatuh item; block yang dipasang pemain tetap jatuh item.
        if (paused || unpausing || state != State.RUNNING || !alive.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        Block b = e.getBlock();
        Material t = b.getType();
        if (t == Material.CHEST || t == Material.BEDROCK || t == Material.BARRIER) {
            e.setCancelled(true);
            return;
        }
        if (!placed.remove(b.getBlockKey())) e.setDropItems(false);
    }

    @Override
    public void onDeath(Player p, PlayerDeathEvent e) {
        e.deathMessage(null);
        if (state == State.ENDED) {
            deathLocs.put(p.getUniqueId(), p.getLocation());
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline() && p.isDead()) p.spigot().respawn();
            });
            return;
        }
        deathLocs.put(p.getUniqueId(), p.getLocation());
        Player killer = p.getKiller();
        if (killer != null && !killer.equals(p)) kills.merge(killer.getUniqueId(), 1, Integer::sum);
        eliminate(p, killer != null ? "dibunuh " + killer.getName() : "mati", false);
    }

    @Override
    public void onRespawn(Player p, PlayerRespawnEvent e) {
        Location back = deathLocs.get(p.getUniqueId());
        if (back == null || world == null || back.getY() < world.getMinHeight()) back = skyCenter;
        if (back == null) return;
        e.setRespawnLocation(back);
        if (state == State.ENDED) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            p.setGameMode(GameMode.SPECTATOR);
            showEliminated(p);
        });
    }

    @Override
    public void onQuit(Player p) {
        UUID id = p.getUniqueId();
        if (spectators.remove(id)) {
            if (paused && id.equals(pausedBy)) {
                long held = Math.max(0, System.currentTimeMillis() - pauseStartedAt);
                pausedAccumMs += held;
                releaseAt += held;
                paused = false;
                unpausing = false;
                pausedBy = null;
                msg(Component.text("Spectator yang pause disconnect — game auto lanjut.", NamedTextColor.YELLOW));
            }
            PlayerSnapshot s = snaps.remove(id);
            if (s != null) s.restore(p);
            manager.forget(id);
            return;
        }
        if (state == State.RUNNING && alive.contains(id)) {
            alive.remove(id);
            elimSeq.put(id, ++elimCounter);
            String teamNote = "";
            if (teamMode) {
                String tk = teamKey(id);
                if (tk != null) {
                    String tname = teamName(tk);
                    boolean teamStill = alive.stream().anyMatch(oid -> tk.equals(teamKey(oid)));
                    teamNote = teamStill
                            ? " · team " + tname + " lanjut"
                            : " · team " + tname + " tereliminasi";
                }
            }
            msg(Component.text(names.getOrDefault(id, p.getName()), NamedTextColor.RED)
                    .append(Component.text(" disconnect (eliminated)", NamedTextColor.GRAY))
                    .append(Component.text(teamNote, NamedTextColor.DARK_GRAY))
                    .append(Component.text("  (" + remainingLabel() + ")", NamedTextColor.DARK_GRAY)));
            dropAll(p);
            queueWinCheck();
        } else {
            alive.remove(id);
        }
        falling.remove(id);
        BossBar myBar = bars.remove(id);
        if (myBar != null) p.hideBossBar(myBar);
        if (plugin.sideHud() != null) plugin.sideHud().hide(p, SIDE);
        p.removePotionEffect(PotionEffectType.SLOW_FALLING);
        clearGlow(p);
        PlayerSnapshot s = snaps.remove(id);
        if (s != null) s.restore(p);
        order.remove(id);
        manager.forget(id);
        if (state != State.RUNNING) checkWin();
    }

    @Override
    public void forfeit(Player p) {
        if (state == State.RUNNING && alive.contains(p.getUniqueId())) {
            eliminate(p, "nyerah", true);
        }
    }

    private Player attackerOf(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    private List<Player> participants() {
        List<Player> list = new ArrayList<>();
        for (UUID id : order) {
            Player p = Bukkit.getPlayer(id);
            if (p != null && p.isOnline()) list.add(p);
        }
        return list;
    }

    private void msg(Component c) {
        Component full = Component.text("[BATTLEROYALE] ", NamedTextColor.GOLD).append(c);
        for (Player p : participants()) p.sendMessage(full);
    }
}
