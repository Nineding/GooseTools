package com.goosethings.tools.meeting;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Input;

import java.util.Arrays;
import java.util.UUID;

/** Launch the dedicated regression mod with -Dgoosetools.meetingSeatSmoke=true. */
public final class MeetingSeatServerSmoke implements DedicatedServerModInitializer {
    @Override public void onInitializeServer() {
        if (!Boolean.getBoolean("goosetools.meetingSeatSmoke")) return;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() != 10) return;
            try {
                verify(server);
                System.out.println("MEETING_SEAT_PASS");
            } finally {
                server.halt(false);
            }
        });
    }

    private static void verify(MinecraftServer server) {
        var profile = new GameProfile(UUID.randomUUID(), "SeatCheck");
        var rider = new ServerPlayer(server, server.overworld(), profile, ClientInformation.createDefault());
        var connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override public boolean isConnected() { return true; }
            @Override public boolean isMemoryConnection() { return true; }
            @Override public void send(Packet<?> packet) {}
            @Override public void send(Packet<?> packet, ChannelFutureListener listener) {}
            @Override public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}
        };
        rider.connection = new ServerGamePacketListenerImpl(server, connection, rider,
                CommonListenerCookie.createInitial(profile, false));
        rider.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        var seat = new ArmorStand(EntityTypes.ARMOR_STAND, server.overworld());
        seat.setPos(1, 80, 1);
        seat.addTag("ggdMeetingSeat");
        seat.addTag("talk");
        var shift = new ServerboundPlayerInputPacket(new Input(false, false, false, false, false, true, false));
        for (String tag : new String[]{"inTalk", "inDream"}) {
            rider.addTag(tag);
            check(rider.startRiding(seat, true, true), "mount");
            rider.connection.handlePlayerInput(shift);
            for (int i = 0; i < 80; i++) {
                rider.rideTick();
                check(rider.isShiftKeyDown(), "Shift input lost");
                check(rider.getVehicle() == seat && rider.getPose() != Pose.CROUCHING, "rider left seat or crouched");
                check(Arrays.equals(new ClientboundSetPassengersPacket(seat).getPassengers(),
                        new int[]{rider.getId()}), "observer lost passenger");
            }
            rider.stopRiding();
            check(!rider.isPassenger(), "scripted release blocked");
            rider.removeTag(tag);
        }
        check(rider.startRiding(seat, true, true), "ordinary mount");
        rider.rideTick();
        check(!rider.isPassenger(), "non-participant locked");
        rider.addTag("inTalk");
        seat.removeTag("talk");
        check(rider.startRiding(seat, true, true), "inactive table mount");
        rider.connection.handlePlayerInput(shift);
        rider.rideTick();
        check(!rider.isPassenger(), "inactive seat locked");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
