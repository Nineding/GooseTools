package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.BattleMap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.entity.LivingEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Pseudo
@Mixin(targets="xaero.hud.minimap.radar.state.RadarList",remap=false)
abstract class BattleRadarMixin {
    @Inject(method="add(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void gooseFilter(Entity entity,CallbackInfoReturnable<Boolean> ci){
        if(entity instanceof Player p){
            if(!BattleMap.visible(p.getUUID()))ci.setReturnValue(false);
        }else if(entity instanceof LivingEntity
                &&"goosemanhunt".equals(entity.level().dimension().identifier().getNamespace())){
            ci.setReturnValue(false);
        }
    }
}
