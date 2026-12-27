package com.goosethings.tools.client.training;

import com.goosethings.tools.client.skin.TrainingNpcSkins;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionContext;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Collection;
import java.util.List;

@Mixin(ClientSuggestionContext.class)
abstract class TrainingSuggestionsMixin {
    @ModifyExpressionValue(method="onlinePlayerNames",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/multiplayer/ClientPacketListener;getOnlinePlayers()Ljava/util/Collection;"))
    private Collection<PlayerInfo> goose$names(Collection<PlayerInfo> players) {
        return players.stream().filter(p->!TrainingNpcSkins.practice(p.getProfile())).toList();
    }

    @Inject(method="selectedEntities",at=@At("HEAD"),cancellable=true)
    private void goose$crosshair(CallbackInfoReturnable<Collection<String>> result) {
        var mc=Minecraft.getInstance();
        if(mc.hitResult instanceof EntityHitResult hit && mc.getConnection()!=null) {
            var info=mc.getConnection().getPlayerInfo(hit.getEntity().getUUID());
            if(info!=null && TrainingNpcSkins.practice(info.getProfile()))result.setReturnValue(List.of());
        }
    }
}
