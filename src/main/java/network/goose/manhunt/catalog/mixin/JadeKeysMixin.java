package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;

@Pseudo
@Mixin(targets = "snownee.jade.JadeClient", remap = false)
abstract class JadeKeysMixin {
    // Drain disabled clicks now so a queued key cannot fire in the next backend.
    @Redirect(method = "onKeyPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;consumeClick()Z"))
    private static boolean gooseDiscardKeys(KeyMapping key) {
        if (!CatalogClient.blocked()) return key.consumeClick();
        while (key.consumeClick()) { }
        return false;
    }

    @Inject(method = "appendModName", at = @At("HEAD"), cancellable = true)
    private static void gooseNoItemTooltip(CallbackInfoReturnable<Component> ci) {
        if (CatalogClient.blocked()) ci.setReturnValue(null);
    }
}
