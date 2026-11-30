package id.zetminigames.core;

import id.zetminigames.ArenaZ;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * History per match, satu match = satu file:
 *   plugins/ArenaZ/history/br/br_2026-11-30_14-05-33.yml
 *   plugins/ArenaZ/history/pof/pof_2026-11-30_15-10-02.yml
 *   plugins/ArenaZ/history/ds/...   plugins/ArenaZ/history/mace/...
 * Dua match di jam yang sama tetap kepisah (nama file = jam selesai, detik ikut).
 */
public final class MatchHistory {
    private MatchHistory() {}

    public static final String BR = "br";
    public static final String POF = "pof";
    public static final String DS = "ds";
    public static final String MACE = "mace";

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final DateTimeFormatter FILE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Tulis satu match. data = isi yaml (game + time otomatis ditaruh paling atas). Return file-nya (null kalau gagal). */
    public static File write(ArenaZ plugin, String game, Map<String, Object> data) {
        return write(plugin, game, LocalDateTime.now(ZONE), data);
    }

    private static File write(ArenaZ plugin, String game, LocalDateTime when, Map<String, Object> data) {
        try {
            File dir = new File(plugin.getDataFolder(), "history" + File.separator + game);
            if (!dir.exists() && !dir.mkdirs()) {
                plugin.getLogger().warning("Gagal bikin folder " + dir.getPath());
                return null;
            }
            String base = game + "_" + FILE_FMT.format(when);
            File file = new File(dir, base + ".yml");
            for (int i = 2; file.exists(); i++) file = new File(dir, base + "_" + i + ".yml");

            YamlConfiguration y = new YamlConfiguration();
            y.set("game", game);
            y.set("time", TIME_FMT.format(when));
            for (Map.Entry<String, Object> e : data.entrySet()) y.set(e.getKey(), e.getValue());
            y.save(file);
            return file;
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("Gagal simpan history " + game + ": " + ex.getMessage());
            return null;
        }
    }

    /**
     * Match tipe ronde (PoF / Deathswap / Mace).
     * @param players nama -> jumlah win (urut bebas, otomatis diurut dari win terbanyak)
     */
    public static void writeRounds(ArenaZ plugin, String game, String gameLabel, int roundsSet, int roundsPlayed,
                                   String result, List<String> winners, Map<String, Integer> players,
                                   boolean testMode) {
        Map<String, Integer> sorted = new LinkedHashMap<>();
        players.entrySet().stream()
                .sorted((a, b) -> b.getValue() - a.getValue())
                .forEach(e -> sorted.put(e.getKey(), e.getValue()));
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("mode", gameLabel);
        d.put("result", result);                       // WINNER / DRAW / NO_WINNER
        d.put("winner", winners.isEmpty() ? "-" : String.join(", ", winners));
        d.put("rounds-set", roundsSet);
        d.put("rounds-played", roundsPlayed);
        d.put("test-mode", testMode);
        d.put("players", new ArrayList<>(sorted.keySet()));
        d.put("wins", sorted);
        write(plugin, game, d);
    }

    /** history.yml lama (semua BR numpuk di satu file) dipecah jadi file per match, file lamanya di-rename .bak. */
    public static void migrateLegacy(ArenaZ plugin) {
        File legacy = new File(plugin.getDataFolder(), "history.yml");
        if (!legacy.exists()) return;
        try {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(legacy);
            List<?> raw = y.getList("games");
            int n = 0;
            if (raw != null) {
                for (Object o : raw) {
                    if (!(o instanceof Map<?, ?> m)) continue;
                    LocalDateTime when = LocalDateTime.now(ZONE);
                    Object t = m.get("time");
                    if (t != null) {
                        try {
                            when = LocalDateTime.parse(String.valueOf(t), TIME_FMT);
                        } catch (RuntimeException ignored) {
                        }
                    }
                    Map<String, Object> d = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> e : m.entrySet()) {
                        String k = String.valueOf(e.getKey());
                        if (!k.equals("time")) d.put(k, e.getValue());
                    }
                    if (write(plugin, BR, when, d) != null) n++;
                }
            }
            File bak = new File(plugin.getDataFolder(), "history.yml.bak");
            if (bak.exists()) bak = new File(plugin.getDataFolder(), "history-" + System.currentTimeMillis() + ".yml.bak");
            if (legacy.renameTo(bak)) {
                plugin.getLogger().info("history.yml lama dipecah jadi " + n + " file di history/br/ (backup: " + bak.getName() + ")");
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Migrasi history.yml gagal: " + ex.getMessage());
        }
    }

    /** Dipakai kalau butuh timestamp "sekarang" dalam format yang sama. */
    public static String nowLabel() {
        return TIME_FMT.format(Instant.now().atZone(ZONE));
    }
}
