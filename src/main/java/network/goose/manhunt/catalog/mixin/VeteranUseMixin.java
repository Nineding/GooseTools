package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.Veteran;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class VeteranUseMixin {
    // The separate sneaking multiplier in modifyInput is deliberately untouched.
    @Inject(method="itemUseSpeedMultiplier",at=@At("HEAD"),cancellable=true)
    private void gooseUseSpeed(CallbackInfoReturnable<Float> cir){
        if(Veteran.active(this))cir.setReturnValue(1f);
    }
    @Inject(method="isSlowDueToUsingItem",at=@At("HEAD"),cancellable=true)
    private void gooseUseSprint(CallbackInfoReturnable<Boolean> cir){
        if(Veteran.active(this))cir.setReturnValue(false);
    }
}
