package network.goose.manhunt.catalog;

import org.junit.jupiter.api.Test;

import static network.goose.manhunt.catalog.Backend.*;
import static org.junit.jupiter.api.Assertions.*;

class BackendTest {
    @Test void proxyTransferStartsClosedUntilTheNewBackendIsKnown() {
        assertTrue(SWITCHING.identify(false, false, false).blocked());
        assertEquals(LOBBY, SWITCHING.identify(false, true, true));
        assertTrue(LOBBY.blocked());
        assertEquals(MANHUNT, SWITCHING.catalog());
        assertFalse(MANHUNT.blocked());
        assertEquals(GOOSE, SWITCHING.identify(true, false, false));
        assertTrue(GOOSE.blocked());
    }

    @Test void delayedCatalogCannotReactivateToolsInGooseOrLobby() {
        assertEquals(GOOSE, GOOSE.catalog());
        assertEquals(LOBBY, LOBBY.catalog());
        assertEquals(GOOSE, MANHUNT.identify(true, false, true));
        assertEquals(GOOSE, GOOSE.identify(false, false, true));
        assertEquals(LOBBY, LOBBY.identify(false, false, true));
    }

    @Test void recognitionDoesNotRequireAnAvailableRecipeOrAStartedMatch() {
        assertEquals(MANHUNT, OTHER.catalog());
        assertEquals(MANHUNT, MANHUNT.catalog());
        assertEquals(MANHUNT, MANHUNT.identify(false, false, true));
    }

    @Test void unrelatedSessionsPreserveLocalSettings() {
        assertFalse(LOCAL.blocked());
        assertEquals(LOCAL, LOCAL.catalog());
        assertEquals(OTHER, SWITCHING.identify(false, false, true));
        assertFalse(OTHER.blocked());
    }
}
