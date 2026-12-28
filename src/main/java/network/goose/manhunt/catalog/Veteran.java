package network.goose.manhunt.catalog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Server renews the local player's talent every 40 ticks. Never infer it from terrain. */
public final class Veteran {
    private static final Identifier MARKER = Identifier.parse("goosemanhunt:veteran");
    private static final VeteranLease LEASE = new VeteranLease();

    record State(boolean enabled) implements CustomPacketPayload {
        static final Type<State> TYPE = new Type<>(Identifier.parse("goosemanhunt:veteran_v1"));
        static final StreamCodec<FriendlyByteBuf, State> CODEC =
                StreamCodec.of((buf, state) -> buf.writeBoolean(state.enabled()), buf -> new State(buf.readBoolean()));

        @Override public Type<State> type() { return TYPE; }
    }

    static void update(boolean enabled) {
        LEASE.update(enabled, System.nanoTime());
    }

    public static boolean active(Object entity) {
        if (!(entity instanceof LocalPlayer player) || !CatalogClient.manhunt()
                || player != Minecraft.getInstance().player || !CatalogClient.owns(player.connection)) return false;
        var movement = player.getAttribute(Attributes.MOVEMENT_EFFICIENCY);
        return LEASE.active(movement != null && movement.hasModifier(MARKER), System.nanoTime());
    }

    private Veteran() {}
}
