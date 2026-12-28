package network.goose.manhunt.catalog;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VeteranLeaseTest {
    private final VeteranLease lease = new VeteranLease();

    @Test void needsBothTheServerMessageAndTheSyncedAttribute() {
        assertFalse(lease.active(true, 100));
        lease.update(true, 101);
        assertFalse(lease.active(false, 102));
        assertTrue(lease.active(true, 103));
        lease.update(false, 104);
        assertFalse(lease.active(true, 104));
    }

    @Test void refreshExtendsTheDeadlineButLostMessagesExpire() {
        lease.update(true, 0);
        lease.update(true, 2_000_000_000L);
        assertTrue(lease.active(true, 7_999_999_999L));
        assertFalse(lease.active(true, 8_000_000_000L));
    }

    @Test void clearingAtTransferWinsEvenIfTheClockIsNegative() {
        lease.update(true, -20L);
        lease.update(false, -19L);
        assertFalse(lease.active(true, -18L));
    }
}
