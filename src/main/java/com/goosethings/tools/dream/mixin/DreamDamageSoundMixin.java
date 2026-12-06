package com.goosethings.tools.dream.mixin;

import com.goosethings.tools.dream.DreamAvatarServer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class DreamDamageSoundMixin {
    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void dream$muteMeetingBody(SoundEvent sound, float volume, float pitch, CallbackInfo callback) {
        // This server-side call broadcasts separately to nearby players, excluding the victim.
        if (DreamAvatarServer.isForwardingDreamDamage((Player) (Object) this)) {
            callback.cancel();
        }
    }
}
