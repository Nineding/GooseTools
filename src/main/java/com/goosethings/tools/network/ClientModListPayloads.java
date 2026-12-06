package com.goosethings.tools.network;

import com.goosethings.tools.GooseTools;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.UUID;

public final class ClientModListPayloads {
    private static final int MAX_MODS = 1024;
    private static final int MAX_ID_LENGTH = 64;

    private ClientModListPayloads() { }

    public static void register() {
        PayloadTypeRegistry.clientboundConfiguration().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.serverboundConfiguration().register(Report.TYPE, Report.CODEC);
    }

    public record Request(UUID nonce, int protocol, String serverVersion) implements CustomPacketPayload {
        public static final Type<Request> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(GooseTools.MOD_ID, "mod_list_request"));
        private static final StreamCodec<ByteBuf, Request> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Request::nonce,
                ByteBufCodecs.VAR_INT, Request::protocol,
                ByteBufCodecs.stringUtf8(64), Request::serverVersion,
                Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    public record Report(UUID nonce, List<String> modIds) implements CustomPacketPayload {
        public static final Type<Report> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(GooseTools.MOD_ID, "mod_list_report"));
        private static final StreamCodec<ByteBuf, Report> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Report::nonce,
                ByteBufCodecs.stringUtf8(MAX_ID_LENGTH).apply(ByteBufCodecs.list(MAX_MODS)), Report::modIds,
                Report::new);

        @Override
        public Type<Report> type() {
            return TYPE;
        }
    }
}
