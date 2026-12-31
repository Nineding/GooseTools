package network.goose.manhunt.catalog;

import java.nio.charset.StandardCharsets;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Read-only descriptions. Received only after the active connection identifies as Manhunt. */
record TalentSnapshot(String data) implements CustomPacketPayload {
    static final Type<TalentSnapshot> TYPE=new Type<>(Identifier.parse("goosemanhunt:talents_v1"));
    static final StreamCodec<FriendlyByteBuf,TalentSnapshot> CODEC=StreamCodec.of(
        (buf,packet)->buf.writeBytes(packet.data().getBytes(StandardCharsets.UTF_8)),buf->{
            int size=buf.readableBytes();
            if(size>65536){buf.skipBytes(size);return new TalentSnapshot("-");}
            return new TalentSnapshot(buf.readCharSequence(size,StandardCharsets.UTF_8).toString());
        });
    @Override public Type<TalentSnapshot> type(){return TYPE;}
}
