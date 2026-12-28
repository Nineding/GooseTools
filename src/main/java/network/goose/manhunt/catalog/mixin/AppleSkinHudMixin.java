package network.goose.manhunt.catalog.mixin;

import com.goosethings.tools.xaero.GgdServerContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "squeek.appleskin.client.HUDOverlayHandler", remap = false)
abstract class AppleSkinHudMixin {
    @Inject(method = "onPreRenderFood", at = @At("HEAD"), cancellable = true)
    private void gooseHideExhaustion(CallbackInfo ci) {
        if (GgdServerContext.isGooseServer()) ci.cancel();
    }

    @Inject(method = "shouldRenderAnyOverlays", at = @At("HEAD"), cancellable = true)
    private void gooseHideFoodHud(CallbackInfoReturnable<Boolean> cir) {
        if (GgdServerContext.isGooseServer()) cir.setReturnValue(false);
    }
}
