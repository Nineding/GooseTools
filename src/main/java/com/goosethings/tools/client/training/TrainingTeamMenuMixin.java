package com.goosethings.tools.client.training;

import com.goosethings.tools.client.skin.TrainingNpcSkins;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets="net.minecraft.client.gui.spectator.categories.TeleportToTeamMenuCategory$TeamSelectionItem")
abstract class TrainingTeamMenuMixin {
    @ModifyExpressionValue(method="create",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/multiplayer/ClientPacketListener;getPlayerInfo(Ljava/lang/String;)Lnet/minecraft/client/multiplayer/PlayerInfo;"))
    private static PlayerInfo goose$teamMember(PlayerInfo info) {
        return info!=null && TrainingNpcSkins.practice(info.getProfile()) ? null : info;
    }
}
