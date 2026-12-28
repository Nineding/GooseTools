package network.goose.manhunt.catalog.mixin;

import com.goosethings.tools.xaero.GgdServerContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "squeek.appleskin.client.DebugInfoHudEntry", remap = false)
abstract class AppleSkinDebugMixin {
    @Inject(method = "display", at = @At("HEAD"), cancellable = true)
    private void gooseHideFoodDebug(CallbackInfo ci) {
        if (GgdServerContext.isGooseServer()) ci.cancel();
    }
}
