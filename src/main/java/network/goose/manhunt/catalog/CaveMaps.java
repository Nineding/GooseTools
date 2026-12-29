package network.goose.manhunt.catalog;

public final class CaveMaps {
    private CaveMaps() {}

    // Rounds uses mh_<round>_1 for the Nether. Fall through to Xaero's own settings there.
    public static boolean surfaceOnly(String namespace, String path, boolean nether) {
        return "goosemanhunt".equals(namespace)
                && !(nether && path.startsWith("mh_") && path.endsWith("_1"));
    }
}
