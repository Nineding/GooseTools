package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.Veteran;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Player.class)
abstract class VeteranPlayerMixin {
    @Inject(method="isPushedByFluid",at=@At("HEAD"),cancellable=true)
    private void gooseCurrent(CallbackInfoReturnable<Boolean> cir){
        if(Veteran.active(this))cir.setReturnValue(false);
    }
    @Inject(method="makeStuckInBlock",at=@At("HEAD"),cancellable=true)
    private void gooseStuck(BlockState state,Vec3 drag,CallbackInfo ci){
        if(Veteran.active(this))ci.cancel();
    }
}
