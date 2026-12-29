package network.goose.manhunt.catalog;

import org.junit.jupiter.api.Test;

import static network.goose.manhunt.catalog.CaveMaps.surfaceOnly;
import static org.junit.jupiter.api.Assertions.*;

class CaveMapsTest {
    @Test void onlyTheRoundNetherCanUseCaves() {
        assertTrue(surfaceOnly("goosemanhunt", "mh_round_0", false));
        assertFalse(surfaceOnly("goosemanhunt", "mh_round_1", true));
        assertTrue(surfaceOnly("goosemanhunt", "mh_round_2", false));
        assertTrue(surfaceOnly("goosemanhunt", "mh_round_1", false));
        assertTrue(surfaceOnly("goosemanhunt", "other_1", true));
    }

    @Test void unrelatedWorldsKeepTheirSettings() {
        assertFalse(surfaceOnly("minecraft", "overworld", false));
        assertFalse(surfaceOnly("minecraft", "the_nether", true));
        assertFalse(surfaceOnly("other", "mh_round_0", false));
    }
}
