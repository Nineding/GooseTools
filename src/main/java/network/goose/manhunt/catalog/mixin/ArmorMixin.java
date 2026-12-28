package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.Specials;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import java.util.Optional;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Applies to the render call only. No modification of an inventory or gameplay component. */
@Mixin(HumanoidArmorLayer.class)
abstract class ArmorMixin {
    @ModifyVariable(method="renderArmorPiece",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private ItemStack gooseWornArt(ItemStack stack){
        var id=Specials.model(stack);
        if(id==null)return stack;
        var current=stack.get(DataComponents.EQUIPPABLE);
        if(current==null)return stack;
        var asset=ResourceKey.create(EquipmentAssets.ROOT_ID,id);
        if(current.assetId().filter(asset::equals).isPresent())return stack;
        var rendered=stack.copy();
        rendered.set(DataComponents.EQUIPPABLE,new Equippable(current.slot(),current.equipSound(),Optional.of(asset),
            current.cameraOverlay(),current.allowedEntities(),current.dispensable(),current.swappable(),
            current.damageOnHurt(),current.equipOnInteract(),current.canBeSheared(),current.shearingSound()));
        return rendered;
    }
}
