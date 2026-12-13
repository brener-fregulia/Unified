package unified.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import unified.protocol.capability.EntityOwner;

class EntityOwnerTest {
    static final UUID ID = UUID.fromString("12345678-9abc-def0-1122-334455667788");

    @Test
    void roundTripsAndRevisionsFollowTheData() {
        for (EntityOwner o : new EntityOwner[] {EntityOwner.none(), EntityOwner.of(ID, null), EntityOwner.of(ID, "Alex")}) {
            assertEquals(o, EntityOwner.decode(o.encode()));
        }
        assertNotEquals(EntityOwner.of(ID, "Alex").revision(), EntityOwner.of(ID, null).revision());
        assertEquals(EntityOwner.of(ID, "Alex").revision(), EntityOwner.of(ID, "Alex").revision());
        assertEquals(EntityOwner.of(ID, null), EntityOwner.of(ID, "Alex").withoutName());
    }

    @Test
    void rejectsInconsistentValuesAndDropsNamesThatDoNotFit() {
        assertThrows(ProtocolException.class, () -> new EntityOwner(false, ID, null));
        assertThrows(ProtocolException.class, () -> new EntityOwner(true, new UUID(0, 0), null));
        assertThrows(ProtocolException.class, () -> new EntityOwner(true, ID, " "));
        assertNull(EntityOwner.of(ID, "a".repeat(17)).name());
    }
}
