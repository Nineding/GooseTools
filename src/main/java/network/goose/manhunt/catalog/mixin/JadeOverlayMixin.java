package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

@Pseudo
@Mixin(targets = "snownee.jade.overlay.OverlayRenderer", remap = false)
abstract class JadeOverlayMixin {
    @Inject(method = "renderOverlay478757", at = @At("HEAD"), cancellable = true)
    private static void gooseStopDrawing(CallbackInfo ci) {
        if (CatalogClient.blocked()) ci.cancel();
    }

    @ModifyExpressionValue(method = "shouldShow", at = @At(value = "INVOKE",
            target = "Lsnownee/jade/api/config/IWailaConfig$General;shouldDisplayTooltip()Z"))
    private static boolean gooseEnableDrawing(boolean configured) {
        return CatalogClient.manhunt() || configured;
    }
}
