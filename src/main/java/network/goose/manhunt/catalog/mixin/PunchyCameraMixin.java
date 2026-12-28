package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "punchymoves.client.camera.ShoulderCameraController", remap = false)
abstract class PunchyCameraMixin {
    @Inject(method = {
            "isActive", "hasCustomCamera", "isActivationTransitionRunning", "isFreeCameraActive",
            "turnFreeCamera", "shouldHideLocalPlayerDuringTransition",
            "shouldSkipLocalAvatarForCameraCollision"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntDisabled(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(false);
    }

    @Inject(method = {
            "toggle", "toggleFreeCamera", "openEditor", "onVanillaPerspectiveChange"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntSkip(CallbackInfo ci) {
        if (CatalogClient.manhunt()) ci.cancel();
    }
}
