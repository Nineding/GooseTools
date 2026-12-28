package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.Veteran;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(LivingEntity.class)
abstract class VeteranFluidMixin {
    // Keep full water_movement_efficiency when the player leaves the bottom.
    @ModifyConstant(method="travelInWater",constant=@Constant(floatValue=.5f,ordinal=0))
    private float gooseWater(float factor){
        return Veteran.active(this)?1f:factor;
    }
    // Match the steady ground speed while retaining lava's vertical physics and damage.
    // GooseThings adjusts the vanilla 0.02 constant for Cuckoo children. Compose at the call site
    // so both mixins apply, regardless of mod order, and preserve the incoming value outside Manhunt.
    @ModifyArg(method = "travelInLava", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;moveRelative(FLnet/minecraft/world/phys/Vec3;)V"), index = 0)
    private float gooseLava(float acceleration){
        return Veteran.active(this)?((LivingEntity)(Object)this).getSpeed()*.5f/(1-.546f):acceleration;
    }
}
