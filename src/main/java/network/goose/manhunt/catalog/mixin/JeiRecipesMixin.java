package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.CatalogClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "mezz.jei.gui.recipes.RecipesGui", remap = false)
abstract class JeiRecipesMixin {
    @Inject(method = {"open", "show", "showTypes", "showRecipes"}, at = @At("HEAD"),
            cancellable = true, require = 4)
    private void gooseBlockLookup(CallbackInfo ci) {
        if (CatalogClient.blocked()) ci.cancel();
    }
}
