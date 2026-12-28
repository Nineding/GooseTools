package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mezz.jei.gui.input.ClientInputHandler", remap = false)
abstract class JeiInputMixin {
    @Inject(method = {"onKeyboardKeyPressedPre", "onKeyboardKeyPressedPost", "onKeyboardCharTypedPre",
            "onGuiMouseClicked", "onGuiMouseReleased", "onGuiMouseScroll", "onGuiMouseDragged"},
            at = @At("HEAD"), cancellable = true, require = 7)
    private void gooseIgnoreInput(CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.blocked()) ci.setReturnValue(false);
    }

    @Inject(method = {"onKeyboardKeyReleased", "onKeyboardCharTypedPost"},
            at = @At("HEAD"), cancellable = true, require = 2)
    private void gooseIgnorePostInput(CallbackInfo ci) {
        if (CatalogClient.blocked()) ci.cancel();
    }
}
