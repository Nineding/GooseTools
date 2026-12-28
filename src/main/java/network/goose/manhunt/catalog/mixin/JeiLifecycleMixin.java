package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep recipe sync intact, but do not build a UI or emit missing-recipe messages in the lobby. */
@Pseudo
@Mixin(targets = "mezz.jei.fabric.startup.ClientLifecycleHandler", remap = false)
abstract class JeiLifecycleMixin {
    @Shadow private boolean running;
    @Shadow private void startJei() { throw new AssertionError(); }

    @Inject(method = "startJei", at = @At("HEAD"), cancellable = true)
    private void gooseWaitForBackend(CallbackInfo ci) {
        if (CatalogClient.blocked()) {
            CatalogClient.deferJei(() -> { if (!running) startJei(); });
            ci.cancel();
        }
    }

    @Inject(method = "lambda$registerEvents$1", at = @At("HEAD"), cancellable = true)
    private void gooseNoContainerFallback(CallbackInfo ci) {
        if (CatalogClient.blocked()) ci.cancel();
    }
}
