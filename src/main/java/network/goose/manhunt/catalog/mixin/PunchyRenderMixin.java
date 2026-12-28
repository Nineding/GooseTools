package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Independent Moves render paths that can run without a prepared player pose. */
@Pseudo
@Mixin(targets = {
        "punchymoves.client.render.BoatPaddleAnimation",
        "punchymoves.client.render.BoatRowingPose",
        "punchymoves.client.render.AvatarRenderStateTracker",
        "punchymoves.client.render.HeldItemAnimation",
        "punchymoves.client.render.FishingRodLines",
        "punchymoves.client.compat.SpatialGuiCompat",
        "punchymoves.client.map.MapViewState"
}, remap = false)
abstract class PunchyRenderMixin {
    @Inject(method = {
            "carry", "submitHeldLayer", "posesAvatar", "carryPose", "hidesEquippedItems", "ownsCamera",
            "spatialCameraActive", "fullSupported", "isActive"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntDisabled(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(false);
    }

    @Inject(method = {
            "orientHull", "apply", "applyBodyRotationBlend", "applyArm"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntSkip(CallbackInfo ci) {
        if (CatalogClient.manhunt()) ci.cancel();
    }

    @Inject(method = {
            "frame", "heldMapHand"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntNoPose(CallbackInfoReturnable<Object> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(null);
    }
}
