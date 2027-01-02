package network.goose.manhunt.catalog.mixin;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vanilla ingredient sync flattens the exact custom blank into an ordinary echo shard. */
@Pseudo
@Mixin(targets="mezz.jei.library.plugins.vanilla.crafting.CraftingCategoryExtension",remap=false)
abstract class JeiScytheMixin {
    @Inject(method="getIngredients(Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/List;",
        at=@At("RETURN"),cancellable=true)
    private void gooseBlank(RecipeHolder<CraftingRecipe> holder,CallbackInfoReturnable<List<SlotDisplay>> ci){
        if(!holder.id().identifier().toString().equals("goosemanhunt:royale/hex_122")||ci.getReturnValue().size()!=9)return;
        var patch=DataComponentPatch.builder()
            .set(DataComponents.CUSTOM_NAME,Component.literal("龙息镰胚").withStyle(ChatFormatting.GOLD))
            .set(DataComponents.LORE,new ItemLore(List.of(Component.literal("外圈放满 8 个金块，锻造成死神镰刀"))))
            .set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(List.of(),List.of(),List.of("goosemanhunt:royale/hex_204"),List.of()))
            .set(DataComponents.ITEM_MODEL,Identifier.parse("goosemanhunt:relic/blank"))
            .build();
        var slots=new ArrayList<>(ci.getReturnValue());
        slots.set(4,new SlotDisplay.ItemStackSlotDisplay(new ItemStackTemplate(Items.ECHO_SHARD,patch)));
        ci.setReturnValue(slots);
    }
}
