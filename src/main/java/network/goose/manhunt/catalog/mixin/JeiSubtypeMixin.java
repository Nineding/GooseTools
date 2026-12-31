package network.goose.manhunt.catalog.mixin;
import network.goose.manhunt.catalog.Specials;

import mezz.jei.api.ingredients.IIngredientTypeWithSubtypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.subtypes.UidContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep JEI's built-in potion, book and other subtype rules intact for every non-Manhunt stack. */
@org.spongepowered.asm.mixin.Pseudo
@Mixin(targets="mezz.jei.library.ingredients.subtypes.SubtypeManager",remap=false)
abstract class JeiSubtypeMixin {
    @Inject(method="getSubtypeData(Lmezz/jei/api/ingredients/IIngredientTypeWithSubtypes;Ljava/lang/Object;Lmezz/jei/api/ingredients/subtypes/UidContext;)Ljava/lang/Object;",at=@At("HEAD"),cancellable=true)
    private void gooseCatalogRaw(IIngredientTypeWithSubtypes<?,?> type,Object value,UidContext context,CallbackInfoReturnable<Object> cir){
        var id=Specials.subtype(value);
        if(id!=null)cir.setReturnValue(id);
    }
    @Inject(method="getSubtypeData(Lmezz/jei/api/ingredients/IIngredientTypeWithSubtypes;Lmezz/jei/api/ingredients/ITypedIngredient;Lmezz/jei/api/ingredients/subtypes/UidContext;)Ljava/lang/Object;",at=@At("HEAD"),cancellable=true)
    private void gooseCatalogTyped(IIngredientTypeWithSubtypes<?,?> type,ITypedIngredient<?> value,UidContext context,CallbackInfoReturnable<Object> cir){
        var id=Specials.subtype(value.getIngredient());
        if(id!=null)cir.setReturnValue(id);
    }
    @Inject(method="hasSubtypes",at=@At("HEAD"),cancellable=true)
    private void gooseCatalogDistinct(IIngredientTypeWithSubtypes<?,?> type,Object value,CallbackInfoReturnable<Boolean> cir){
        if(Specials.id(value)!=null)cir.setReturnValue(true);
    }
}
