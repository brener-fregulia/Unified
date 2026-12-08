package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static unified.qol.feature.targetinfo.TargetInfoTexts.*;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.qol.feature.targetinfo.TrialChambers.Eligibility;
import unified.qol.feature.targetinfo.TrialChambers.SpawnerPhase;
import unified.qol.feature.targetinfo.TrialChambers.VaultPhase;

/** Trial Spawner and Vault lines (target-info-v1.md §20). */
class TrialChambersTest {
    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000e2");

    private static DetailLine state(String key) {
        return DetailLine.of(TRIAL_STATE, DetailLine.of(key));
    }

    @Test
    void everySpawnerStateHasItsOwnLabel() {
        String[][] cases = {
            {"inactive", SPAWNER_INACTIVE},
            {"waiting_for_players", SPAWNER_WAITING},
            {"active", SPAWNER_ACTIVE},
            {"waiting_for_reward_ejection", SPAWNER_PREPARING_REWARD},
            {"ejecting_reward", SPAWNER_EJECTING_REWARD},
            {"cooldown", SPAWNER_COOLDOWN},
        };
        assertEquals(SpawnerPhase.values().length, cases.length, "every 26.3 state is covered");
        for (String[] c : cases) {
            assertEquals(List.of(state(c[1])), TrialChambers.spawner(c[0], false, null), c[0]);
        }
    }

    @Test
    void ominousAndMobAreSeparateRowsInAFixedOrder() {
        assertEquals(List.of(state(SPAWNER_ACTIVE), DetailLine.of(OMINOUS), DetailLine.of(SPAWNER_MOB, "Breeze")),
                TrialChambers.spawner("active", true, "Breeze"));
        assertEquals(List.of(state(SPAWNER_ACTIVE), DetailLine.of(SPAWNER_MOB, "Zombie")),
                TrialChambers.spawner("active", false, "Zombie"), "normal spawners show no Ominous row");
    }

    @Test
    void unavailableMobOrMissingBlockEntityOmitsTheMobOnly() {
        assertEquals(List.of(state(SPAWNER_WAITING), DetailLine.of(OMINOUS)),
                TrialChambers.spawner("waiting_for_players", true, null));
    }

    @Test
    void cooldownNeverCarriesATime() {
        List<DetailLine> lines = TrialChambers.spawner("cooldown", true, "Husk");
        assertEquals(List.of(state(SPAWNER_COOLDOWN), DetailLine.of(OMINOUS), DetailLine.of(SPAWNER_MOB, "Husk")),
                lines);
        for (DetailLine line : lines) {
            for (Object arg : line.args()) {
                assertFalse(arg instanceof Number, "no number anywhere: " + line);
            }
        }
    }

    @Test
    void unknownOrFutureStatesInventNothing() {
        assertNull(SpawnerPhase.of("recharging"));
        assertNull(VaultPhase.of("sealed"));
        assertEquals(List.of(DetailLine.of(OMINOUS)), TrialChambers.spawner("recharging", true, null));
        assertEquals(List.of(), TrialChambers.vault("sealed", false, Eligibility.UNKNOWN));
    }

    @Test
    void everyVaultStateHasItsOwnLabel() {
        String[][] cases = {
            {"inactive", VAULT_INACTIVE}, {"active", VAULT_ACTIVE},
            {"unlocking", VAULT_UNLOCKING}, {"ejecting", VAULT_EJECTING},
        };
        assertEquals(VaultPhase.values().length, cases.length);
        for (String[] c : cases) {
            assertEquals(List.of(state(c[1])), TrialChambers.vault(c[0], false, Eligibility.UNKNOWN), c[0]);
        }
        assertEquals(List.of(state(VAULT_ACTIVE), DetailLine.of(OMINOUS)),
                TrialChambers.vault("active", true, Eligibility.UNKNOWN));
    }

    @Test
    void rewardIsAvailableOnlyWhenActiveAndTheServerListsThisPlayer() {
        assertEquals(Eligibility.AVAILABLE, TrialChambers.eligibility(VaultPhase.ACTIVE, Set.of(ME, OTHER), ME));
        assertEquals(List.of(state(VAULT_ACTIVE), DetailLine.of(OMINOUS), DetailLine.of(VAULT_REWARD_AVAILABLE)),
                TrialChambers.vault("active", true, Eligibility.AVAILABLE));
    }

    @Test
    void absenceFromTheSetIsNeverIneligibility() {
        // Absent can mean already rewarded, out of range or not detected: no line, never "claimed".
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.ACTIVE, Set.of(OTHER), ME),
                "active because of another player");
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.INACTIVE, Set.of(), ME));
        assertEquals(1, Eligibility.values().length - 1, "only AVAILABLE is a claim");
    }

    @Test
    void staleOrMissingDataIsUnknown() {
        // While unlocking or ejecting the server does not refresh the set, so a listed player proves nothing.
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.UNLOCKING, Set.of(ME), ME));
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.EJECTING, Set.of(ME), ME));
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.ACTIVE, null, ME),
                "block entity unloaded or replaced");
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(null, Set.of(ME), ME), "unknown state");
        assertEquals(Eligibility.UNKNOWN, TrialChambers.eligibility(VaultPhase.ACTIVE, Set.of(ME), null));
    }

    @Test
    void visuallyActiveVaultAloneNeverClaimsAReward() {
        List<DetailLine> lines = TrialChambers.vault("active", false, Eligibility.UNKNOWN);
        assertTrue(lines.stream().noneMatch(l -> l.key().equals(VAULT_REWARD_AVAILABLE)));
    }

    @Test
    void serverCooldownLineFollowsTheStateOnlyWhileCoolingDown() {
        DetailLine exact = TrialChambers.cooldownRemaining(1200, 20.0f);
        assertEquals(List.of(DetailLine.of(TRIAL_STATE, DetailLine.of(SPAWNER_COOLDOWN)), exact,
                DetailLine.of(OMINOUS)), TrialChambers.spawner("cooldown", true, null, exact));
        assertEquals(TrialChambers.spawner("active", false, null),
                TrialChambers.spawner("active", false, null, exact), "never outside the cooldown state");
        assertEquals(TrialChambers.spawner("cooldown", false, null),
                TrialChambers.spawner("cooldown", false, null, null), "no answer: TP2 lines alone");
    }

    @Test
    void cooldownDurationsRoundUpAtTheLevelTickRate() {
        assertEquals("30:00", TrialChambers.duration(36_000, 20.0f));
        assertEquals("1:00:00", TrialChambers.duration(72_000, 20.0f));
        assertEquals("0:01", TrialChambers.duration(1, 20.0f));
        assertEquals("0:00", TrialChambers.duration(0, 20.0f));
        assertEquals("0:00", TrialChambers.duration(-5, 20.0f));
        assertEquals("15:00", TrialChambers.duration(36_000, 40.0f), "faster /tick rate");
        assertEquals("30:00", TrialChambers.duration(36_000, 0.0f), "invalid rate counts as 20");
        assertEquals(DetailLine.of(SPAWNER_COOLDOWN_REMAINING, "30:00"), TrialChambers.cooldownRemaining(36_000, 20));
        assertEquals(DetailLine.of(SPAWNER_COOLDOWN_FROZEN, "0:30"), TrialChambers.cooldownFrozen(600, 20));
    }
}
