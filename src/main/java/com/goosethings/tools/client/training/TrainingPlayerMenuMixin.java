package com.goosethings.tools.client.training;

import com.goosethings.tools.client.skin.TrainingNpcSkins;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.gui.spectator.categories.TeleportToPlayerMenuCategory;
import java.util.Collection;

@Mixin(TeleportToPlayerMenuCategory.class)
abstract class TrainingPlayerMenuMixin {
    @ModifyVariable(method="<init>(Ljava/util/Collection;)V",at=@At("HEAD"),argsOnly=true)
    private static Collection<PlayerInfo> goose$visibleTargets(Collection<PlayerInfo> players) {
        return players.stream().filter(p->!TrainingNpcSkins.practice(p.getProfile())).toList();
    }
}
