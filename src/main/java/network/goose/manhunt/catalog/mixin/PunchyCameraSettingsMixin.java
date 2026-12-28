package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "punchymoves.client.camera.ShoulderCameraSettings", remap = false)
abstract class PunchyCameraSettingsMixin {
    @Inject(method = {
            "enabled", "fenceCamera", "ladderCamera", "proximityCamera", "elytraCamera", "mapCamera",
            "bowAndCrossbowCameraFix", "spearAndTridentCameraFix", "ladderBodyLock"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntDisabled(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(false);
    }
}
