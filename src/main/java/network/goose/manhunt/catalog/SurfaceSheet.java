package network.goose.manhunt.catalog;

import java.io.*;
import java.util.zip.InflaterInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** One match-scoped sheet. Wire order is guaranteed by the play connection. */
final class SurfaceSheet {
    static final int WIDTH=128, HEIGHT=64;
    static final Identifier IMAGE=Identifier.parse("goosemanhunt:royale_surface");
    static MapTexture texture;
    static int size,next;
    static long match;
    static boolean complete;
    record Packet(byte[] data) implements CustomPacketPayload {
        static final Type<Packet> TYPE=new Type<>(Identifier.parse("goosemanhunt:surface_v1"));
        static final StreamCodec<FriendlyByteBuf,Packet> CODEC=StreamCodec.of(
            (buf,v)->buf.writeBytes(v.data()),buf->{
                int n=buf.readableBytes();
                if(n>30000){buf.skipBytes(n);return new Packet(new byte[]{0});}
                byte[] data=new byte[n];buf.readBytes(data);return new Packet(data);
            });
        public Type<Packet> type(){return TYPE;}
    }
    static void reset(){
        if(texture!=null)texture.dispose();
        texture=null;next=size=0;match=0;complete=false;
    }
    static boolean ready(int expected){return complete&&size==expected;}
    static void receive(byte[] payload){
        try{
            var in=new DataInputStream(new ByteArrayInputStream(payload));
            int op=in.readUnsignedByte();
            if(op==0){reset();return;}
            long id=in.readLong();int side=in.readUnsignedShort(),index=in.readUnsignedShort();
            if(op!=1||side<500||side>5000)return;
            int cols=Math.ceilDiv(side,WIDTH),count=cols*Math.ceilDiv(side,HEIGHT);
            if(index>=count||index!=0&&(match!=id||index!=next||side!=size))return;
            int x=index%cols*WIDTH,z=index/cols*HEIGHT;
            int w=Math.min(WIDTH,side-x),h=Math.min(HEIGHT,side-z);
            byte[] rgb=new byte[3*w*h];
            try(var raw=new DataInputStream(new InflaterInputStream(in))){
                raw.readFully(rgb);if(raw.read()!=-1)return;
            }
            if(index==0){
                reset();match=id;size=side;
                texture=new MapTexture(IMAGE,side);
            }
            var image=texture.getPixels();
            int i=0;
            for(int j=z;j<z+h;j++)for(int k=x;k<x+w;k++){
                int r=rgb[i++]&255,g=rgb[i++]&255,b=rgb[i++]&255;
                image.setPixel(k,j,0xff000000|r<<16|g<<8|b);
            }
            if(++next==count){
                texture.upload();complete=true;
                System.out.println("[GooseManhunt] Xaero surface "+side+"x"+side+" ready");
            }
        }catch(IOException error){reset();}
    }
}
