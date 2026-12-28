package com.goosethings.tools.dream.mixin;

import com.goosethings.tools.dream.DreamAvatarServer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the real meeting body seated while preserving input for menus and dream control. */
@Mixin(Player.class)
public abstract class DreamMeetingPoseMixin {
    @Unique
    private boolean goosetools$onMeetingSeat() {
        if (!((Object) this instanceof ServerPlayer player)) return false;
        Entity seat = player.getVehicle();
        return seat != null && seat.entityTags().contains("talk") && seat.entityTags().contains("ggdMeetingSeat")
                && (player.entityTags().contains("inTalk") || player.entityTags().contains("inDream"));
    }

    // Only the vanilla Shift check in rideTick. Scripted dismounts and spectator cameras still work.
    @ModifyExpressionValue(method = "rideTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;wantsToStopRiding()Z"))
    private boolean goosetools$meetingDismount(boolean requested) {
        return requested && !goosetools$onMeetingSeat();
    }

    @ModifyExpressionValue(method = "getDesiredPose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;isShiftKeyDown()Z"))
    private boolean goosetools$meetingCrouch(boolean pressed) {
        return pressed && !goosetools$onMeetingSeat();
    }

    @Inject(method="updatePlayerPose",at=@At("HEAD"),cancellable=true)
    private void dream$meetingPose(CallbackInfo callback) {
        if ((Object)this instanceof ServerPlayer player) {
            Pose pose = DreamAvatarServer.meetingPose(player);
            if (pose != null) {
                player.setPose(pose);
                callback.cancel();
            }
        }
    }
}
