package com.goosethings.tools.network.mixin;

import com.goosethings.tools.network.ClientModAdmission;
import net.minecraft.network.protocol.common.ServerCommonPacketListener;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerboundCustomPayloadPacket.class)
abstract class ServerboundModChannelMixin {
    @Shadow public abstract CustomPacketPayload payload();

    @Inject(method = "handle(Lnet/minecraft/network/protocol/common/ServerCommonPacketListener;)V",
            at = @At("HEAD"), cancellable = true)
    private void goosetools$checkModChannel(ServerCommonPacketListener listener, CallbackInfo callback) {
        if (listener instanceof ServerCommonPacketListenerImpl handler
                && ClientModAdmission.rejectIncomingChannel(handler, payload().type().id())) {
            callback.cancel();
        }
    }
}
