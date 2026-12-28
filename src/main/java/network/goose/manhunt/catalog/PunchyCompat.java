package network.goose.manhunt.catalog;

import com.goosethings.tools.GooseTools;
import net.fabricmc.loader.api.FabricLoader;

import java.util.function.BooleanSupplier;

/** Install one live predicate. Never toggle the user's first-person animation setting. */
public final class PunchyCompat {
    private static boolean registered;

    private PunchyCompat() {}

    static void initialize() {
        if (!FabricLoader.getInstance().isModLoaded("punchy")) return;
        try {
            Class.forName("punchy.api.PunchyApi").getMethod("disable", String.class, BooleanSupplier.class)
                    .invoke(null, "goosetools:manhunt", (BooleanSupplier) CatalogClient::manhunt);
            registered = true;
        } catch (ReflectiveOperationException | LinkageError e) {
            GooseTools.LOGGER.warn("Punchy disable API unavailable, using the config read hook", e);
        }
    }

    public static boolean needsFallback() {
        return !registered && CatalogClient.manhunt();
    }
}
