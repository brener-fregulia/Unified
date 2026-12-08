package unified.qol.feature.targetinfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import unified.qol.feature.targetinfo.TameOwnership.Owned;
import unified.qol.feature.targetinfo.TameOwnership.OwnerUnavailable;
import unified.qol.feature.targetinfo.TameOwnership.State;
import unified.qol.feature.targetinfo.TameOwnership.Tamed;
import unified.qol.feature.targetinfo.TameOwnership.Wild;

/** Tame status and local owner-name resolution (target-info-v1.md §19). */
class TameOwnershipTest {
    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1ec");
    private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-000000057e7e");
    private static final Function<UUID, String> NOBODY = id -> null;

    /** The player list (or loaded players) of a fake connection; mutable to model logins and logouts. */
    private final Map<UUID, String> online = new HashMap<>();
    /** Minecraft's own local name cache, read-only. */
    private final Map<UUID, String> stored = new HashMap<>();
    private final OwnerNames names = new OwnerNames();

    private State look(boolean tame, UUID owner) {
        return TameOwnership.of(tame, Optional.ofNullable(owner), id -> names.resolve(id, online::get, stored::get));
    }

    @Test
    void wildAnimalHasNoLineEvenIfANameWouldResolve() {
        online.put(ALEX, "Alex");
        assertInstanceOf(Wild.class, look(false, null));
        assertInstanceOf(Wild.class, look(false, ALEX), "tame flag off wins over a stray reference");
    }

    @Test
    void tameAnimalWithOnlineOwnerIsNamed() {
        online.put(ALEX, "Alex");
        assertEquals(new Owned("Alex"), look(true, ALEX));
    }

    @Test
    void ownerWhoLogsOffKeepsTheNameLearnedThisSession() {
        online.put(ALEX, "Alex");
        assertEquals(new Owned("Alex"), look(true, ALEX));
        online.remove(ALEX);
        assertEquals(new Owned("Alex"), look(true, ALEX));
    }

    @Test
    void ownerOfflineAndNeverSeenIsUnavailableNotNamed() {
        State state = look(true, ALEX);
        assertInstanceOf(OwnerUnavailable.class, state);
        assertFalse(state.toString().contains(ALEX.toString()), "a UUID is never shown as a name");
    }

    @Test
    void minecraftsLocalCacheNamesAnOfflineOwnerWithoutBeingCopied() {
        stored.put(ALEX, "Alex");
        assertEquals(new Owned("Alex"), look(true, ALEX));
        assertNull(names.remembered(ALEX), "stored names are read, not collected");
    }

    @Test
    void liveNameWinsOverAStaleCachedName() {
        stored.put(ALEX, "OldAlex");
        online.put(ALEX, "Alex");
        assertEquals(new Owned("Alex"), look(true, ALEX));
    }

    @Test
    void tameWithoutSyncedOwnerIsJustTamed() {
        // The horse family never syncs its owner; a wolf can also be tame with no owner set.
        online.put(ALEX, "Alex");
        assertInstanceOf(Tamed.class, look(true, null));
    }

    @Test
    void blankNamesAreNotNames() {
        online.put(ALEX, " ");
        stored.put(ALEX, "");
        assertInstanceOf(OwnerUnavailable.class, look(true, ALEX));
        assertNull(names.remembered(ALEX));
    }

    @Test
    void animalsOfDifferentOwnersNeverShareANameEvenWhenOneIsUnknown() {
        online.put(ALEX, "Alex");
        assertEquals(new Owned("Alex"), look(true, ALEX));
        assertInstanceOf(OwnerUnavailable.class, look(true, STEVE), "Steve's pet is never labeled Alex");
        online.put(STEVE, "Steve");
        assertEquals(new Owned("Steve"), look(true, STEVE));
        assertEquals(new Owned("Alex"), look(true, ALEX));
    }

    @Test
    void clearingOnDisconnectOrJoinForgetsLearnedNames() {
        online.put(ALEX, "Alex");
        look(true, ALEX);
        online.clear();
        names.clear();
        assertInstanceOf(OwnerUnavailable.class, look(true, ALEX), "nothing survives a reconnect");
        assertEquals(0, names.size());
    }

    @Test
    void sessionMemoryIsBoundedLeastRecentlyUsedFirst() {
        UUID first = new UUID(1, 0);
        names.learn(first, "first");
        for (int i = 1; i <= OwnerNames.CAPACITY; i++) {
            names.learn(new UUID(1, i), "p" + i);
            if (i == OwnerNames.CAPACITY / 2) {
                assertEquals("first", names.remembered(first), "a lookup refreshes the entry");
            }
        }
        assertEquals(OwnerNames.CAPACITY, names.size());
        assertEquals("first", names.remembered(first), "recently used entries stay");
        assertNull(names.remembered(new UUID(1, 1)), "the least recently used entry is dropped");
    }

    @Test
    void resolverWithoutAnySourceReturnsNull() {
        assertNull(names.resolve(ALEX, NOBODY, NOBODY));
        names.learn(null, "x");
        names.learn(ALEX, null);
        assertEquals(0, names.size());
    }
}
