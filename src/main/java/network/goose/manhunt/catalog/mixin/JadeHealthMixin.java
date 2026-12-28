package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.resources.Identifier;

@Pseudo
@Mixin(targets = "snownee.jade.impl.config.ClientPluginConfig", remap = false)
abstract class JadeHealthMixin {
    // Filter just the health component. Armor and all non-health providers stay intact.
    @Inject(method = "get(Lnet/minecraft/resources/Identifier;)Z", at = @At("HEAD"), cancellable = true)
    private void gooseHideHealth(Identifier key, CallbackInfoReturnable<Boolean> ci) {
        if (CatalogClient.manhunt() && key.getNamespace().equals("minecraft")
                && key.getPath().equals("entity_health")) ci.setReturnValue(false);
    }
}
