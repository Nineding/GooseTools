package network.goose.manhunt.catalog.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.AbstractClientPlayer;
import network.goose.manhunt.catalog.Veteran;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractClientPlayer.class)
abstract class VeteranFovMixin {
    // Limit only the speed read used for FOV. Vanilla still handles bows, scopes and FOV settings.
    @ModifyExpressionValue(method = "getFieldOfViewModifier", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double gooseVeteranViewSpeed(double speed) {
        if (!Veteran.active(this)) return speed;
        float walking = ((AbstractClientPlayer) (Object) this).getAbilities().getWalkingSpeed();
        return walking > 0 ? Math.min(speed, walking) : speed;
    }
}
