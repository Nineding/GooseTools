package com.goosethings.tools.dream.mixin;

import com.goosethings.tools.dream.DreamAvatarServer;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class DreamDamageEventMixin {
    @Inject(method = "broadcastDamageEvent", at = @At("HEAD"), cancellable = true)
    private void dream$sendDamageToDreamer(Entity entity, DamageSource source, CallbackInfo callback) {
        if (entity instanceof ServerPlayer player && DreamAvatarServer.isForwardingDreamDamage(player)) {
            // The vanilla event animates and plays a hurt sound on the receiving client.
            player.connection.send(new ClientboundDamageEventPacket(player, source));
            callback.cancel();
        }
    }
}
