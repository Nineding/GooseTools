package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the no-animation paths. Leave resource loading and cleanup running across transfers. */
@Pseudo
@Mixin(targets = "punchymoves.client.PlayerAnimationEngine", remap = false)
abstract class PunchyMovesMixin {
    @Inject(method = {
            "hasPlayerAnimations", "posesModel", "hasCustomSwimming", "isCustomSwimmingActive",
            "hasCustomElytra", "isCustomElytraActive", "isMapViewActive", "isBetterCombatOverrideEnabled",
            "staticWhenUsing", "isCustomProjectileAiming", "isSpearAttackCameraActive",
            "isToolUseAttempt", "isWorldInteractionGesture", "isTimedItemPoseActive",
            "isExternalLocomotion", "prefersBaseMovement", "isHoldingThrowable",
            "suppressesNotEnoughAnimations"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntDisabled(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(false);
    }

    @Inject(method = {
            "apply", "applyPoseBase", "prepareStationaryTurning", "finishOuterPose", "finishExternalPose",
            "startBetterCombatAttack", "triggerItemSwitch", "triggerPrimaryAction", "triggerUseItem",
            "triggerEmote", "triggerElytraFirework", "triggerCrossbowShoot", "noteHit",
            "triggerShieldReaction", "triggerHurt"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntSkip(CallbackInfo ci) {
        if (CatalogClient.manhunt()) ci.cancel();
    }

    @Inject(method = {
            "preparePlayer", "passengerView", "delayedHandSwapVisual", "captureOuterPose"
    }, at = @At("HEAD"), cancellable = true, require = 0)
    private static void gooseManhuntNoPose(CallbackInfoReturnable<Object> ci) {
        if (CatalogClient.manhunt()) ci.setReturnValue(null);
    }
}
