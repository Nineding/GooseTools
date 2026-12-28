package network.goose.manhunt.catalog.mixin;
import network.goose.manhunt.catalog.Specials;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Select the model without copying the item. The draw and cast checks use stack identity. */
@Mixin(ItemModelResolver.class)
abstract class ModelMixin {
    @ModifyVariable(method="appendItemLayers",at=@At("STORE"),ordinal=0)
    private Identifier gooseItemArt(Identifier original,ItemStackRenderState state,ItemStack stack){
        var id=Specials.model(stack);
        return id==null?original:id;
    }
}
