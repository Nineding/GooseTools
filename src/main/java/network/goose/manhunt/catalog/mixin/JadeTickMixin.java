package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

@Pseudo
@Mixin(targets = "snownee.jade.overlay.WailaTickHandler", remap = false)
abstract class JadeTickMixin {
    @Shadow public abstract void clearWorldState();

    @Inject(method = "tickClient", at = @At("HEAD"), cancellable = true)
    private void gooseStopTracking(CallbackInfo ci) {
        if (CatalogClient.blocked()) {
            clearWorldState();
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "tickClient", at = @At(value = "INVOKE",
            target = "Lsnownee/jade/api/config/IWailaConfig$General;shouldDisplayTooltip()Z"))
    private boolean gooseEnableTracking(boolean configured) {
        return CatalogClient.manhunt() || configured;
    }
}
