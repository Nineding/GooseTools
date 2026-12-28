package network.goose.manhunt.catalog.mixin;

import com.goosethings.tools.xaero.GgdServerContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "squeek.appleskin.client.TooltipOverlayHandler", remap = false)
abstract class AppleSkinTooltipMixin {
    @Inject(method = "shouldShowTooltip", at = @At("HEAD"), cancellable = true)
    private void gooseHideFoodTooltip(CallbackInfoReturnable<Boolean> cir) {
        if (GgdServerContext.isGooseServer()) cir.setReturnValue(false);
    }

    @Inject(method = "onRenderTooltip", at = @At("HEAD"), cancellable = true)
    private void gooseHideCachedTooltip(CallbackInfo ci) {
        if (GgdServerContext.isGooseServer()) ci.cancel();
    }
}
