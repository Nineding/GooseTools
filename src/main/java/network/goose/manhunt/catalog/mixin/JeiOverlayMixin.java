package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mezz.jei.common.config.ClientToggleState", remap = false)
abstract class JeiOverlayMixin {
    @Inject(method = "isOverlayEnabled", at = @At("HEAD"), cancellable = true)
    private void gooseOverlay(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.blocked()) ci.setReturnValue(false);
        else if (CatalogClient.manhunt()) ci.setReturnValue(true);
    }

    @Inject(method = {"isBookmarkOverlayEnabled", "isBookmarkEnabled"}, at = @At("HEAD"),
            cancellable = true, require = 2)
    private void gooseBookmarks(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.blocked()) ci.setReturnValue(false);
    }
}
