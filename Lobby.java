package id.zetminigames.core;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Lobby {
    public final UUID host;
    public final GameSettings settings;
    public final Set<UUID> invited = new LinkedHashSet<>();
    public final Set<UUID> ready = new LinkedHashSet<>();
    /** Spectator BR: invite per player, gak ikut fight. */
    public final Set<UUID> spectators = new LinkedHashSet<>();

    /**
     * BR Team mode: player UUID -> team key di match ini.
     * One for All: kosong / diabaikan.
     */
    public final Map<UUID, String> matchTeam = new HashMap<>();

    /** Pending invite ke ketua team: leader UUID -> data invite. */
    public final Map<UUID, PendingTeamInvite> pendingTeamInvites = new HashMap<>();

    public Lobby(UUID host, GameSettings settings) {
        this.host = host;
        this.settings = settings;
    }

    public static final class PendingTeamInvite {
        public final String teamKey;
        public final long expiresAt;

        public PendingTeamInvite(String teamKey, long expiresAt) {
            this.teamKey = teamKey;
            this.expiresAt = expiresAt;
        }
    }
}
