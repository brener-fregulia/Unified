package unified.qol.feature.targetinfo;

import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Trial Spawner and Vault lines (target-info-v1.md §20). Pure: the Minecraft side passes the synced block-state values
 * (state name, Ominous flag), the synced spawn mob's display name and the vault's synced connected-player set. Nothing
 * here knows a time: the trial spawner's cooldown end is server-only, so no countdown or estimate is ever produced.
 */
public final class TrialChambers {
    private TrialChambers() {
    }

    /** Trial spawner states of Minecraft 26.3, keyed by their serialized block-state names. */
    public enum SpawnerPhase {
        INACTIVE("inactive", SPAWNER_INACTIVE),
        WAITING_FOR_PLAYERS("waiting_for_players", SPAWNER_WAITING),
        ACTIVE("active", SPAWNER_ACTIVE),
        WAITING_FOR_REWARD_EJECTION("waiting_for_reward_ejection", SPAWNER_PREPARING_REWARD),
        EJECTING_REWARD("ejecting_reward", SPAWNER_EJECTING_REWARD),
        COOLDOWN("cooldown", SPAWNER_COOLDOWN);

        final String serialized;
        final String key;

        SpawnerPhase(String serialized, String key) {
            this.serialized = serialized;
            this.key = key;
        }

        /** The phase, or {@code null} for a name this version does not know (no line is invented for it). */
        public static SpawnerPhase of(String serialized) {
            for (SpawnerPhase phase : values()) {
                if (phase.serialized.equals(serialized)) {
                    return phase;
                }
            }
            return null;
        }
    }

    /** Vault states of Minecraft 26.3, keyed by their serialized block-state names. */
    public enum VaultPhase {
        INACTIVE("inactive", VAULT_INACTIVE),
        ACTIVE("active", VAULT_ACTIVE),
        UNLOCKING("unlocking", VAULT_UNLOCKING),
        EJECTING("ejecting", VAULT_EJECTING);

        final String serialized;
        final String key;

        VaultPhase(String serialized, String key) {
            this.serialized = serialized;
            this.key = key;
        }

        /** The phase, or {@code null} for an unknown name. */
        public static VaultPhase of(String serialized) {
            for (VaultPhase phase : values()) {
                if (phase.serialized.equals(serialized)) {
                    return phase;
                }
            }
            return null;
        }
    }

    /**
     * What the client can say about the local player's own vault reward. There is deliberately no "already claimed":
     * absence from the synced set also means "out of range" or "not detected", so it proves nothing.
     */
    public enum Eligibility {
        /** The server lists the player as detected and not yet rewarded, right now. */
        AVAILABLE,
        /** Not established; no line. */
        UNKNOWN
    }

    /**
     * The server refreshes a vault's connected players (detected players minus rewarded ones) only while it is
     * inactive or active, and the vault is active exactly when that set is not empty. While unlocking or ejecting the
     * set is not refreshed, so it is not trusted then.
     *
     * @param connected the synced set, or {@code null} when the block entity or its data is not available
     */
    public static Eligibility eligibility(VaultPhase phase, Set<UUID> connected, UUID self) {
        if (phase != VaultPhase.ACTIVE || connected == null || self == null) {
            return Eligibility.UNKNOWN;
        }
        return connected.contains(self) ? Eligibility.AVAILABLE : Eligibility.UNKNOWN;
    }

    /**
     * @param state the block state's serialized {@code trial_spawner_state}
     * @param mob the synced next mob's display name, or {@code null} when not synced or not a known entity type
     */
    public static List<DetailLine> spawner(String state, boolean ominous, Object mob) {
        List<DetailLine> lines = new ArrayList<>(3);
        SpawnerPhase phase = SpawnerPhase.of(state);
        if (phase != null) {
            lines.add(DetailLine.of(TRIAL_STATE, DetailLine.of(phase.key)));
        }
        if (ominous) {
            lines.add(DetailLine.of(OMINOUS));
        }
        if (mob != null) {
            lines.add(DetailLine.of(SPAWNER_MOB, mob));
        }
        return List.copyOf(lines);
    }

    /** @param state the block state's serialized {@code vault_state} */
    public static List<DetailLine> vault(String state, boolean ominous, Eligibility eligibility) {
        List<DetailLine> lines = new ArrayList<>(3);
        VaultPhase phase = VaultPhase.of(state);
        if (phase != null) {
            lines.add(DetailLine.of(TRIAL_STATE, DetailLine.of(phase.key)));
        }
        if (ominous) {
            lines.add(DetailLine.of(OMINOUS));
        }
        if (eligibility == Eligibility.AVAILABLE) {
            lines.add(DetailLine.of(VAULT_REWARD_AVAILABLE));
        }
        return List.copyOf(lines);
    }
}
