package network.goose.manhunt.catalog;

import java.io.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.core.BlockPos;

/** Read-only match overlay. Never edits Xaero's saved tiles, waypoints, or radar preferences. */
public final class BattleMap {
    record Packet(byte[] data) implements CustomPacketPayload {
        static final Type<Packet> TYPE=new Type<>(Identifier.parse("goosemanhunt:atlas_v1"));
        static final StreamCodec<FriendlyByteBuf,Packet> CODEC=StreamCodec.of(
            (buf,v)->buf.writeBytes(v.data()),buf->{
                int n=buf.readableBytes();
                if(n>32766){buf.skipBytes(n);return new Packet(new byte[]{0});}
                byte[] data=new byte[n];buf.readBytes(data);return new Packet(data);
            });
        public Type<Packet> type(){return TYPE;}
    }
    record Moving(byte[] data) implements CustomPacketPayload {
        static final Type<Moving> TYPE=new Type<>(Identifier.parse("goosemanhunt:atlas_v2"));
        static final StreamCodec<FriendlyByteBuf,Moving> CODEC=StreamCodec.of(
            (buf,v)->buf.writeBytes(v.data()),buf->new Moving(Packet.CODEC.decode(buf).data()));
        public Type<Moving> type(){return TYPE;}
    }
    record Pin(int team,float x,float z,String name){}
    static final int[] PALETTE={0x355877,0x5c9ec1,0xdbce9c,0xdab879,0xb56e48,0xdaedf4,0x8a9191,0x527567,
        0x327450,0x477c4e,0x466d61,0xaaa157,0xc797a9,0x967a90,0x87aa63};
    static final int[] COLORS={0xffff6256,0xff659aff,0xff69ee82,0xffffcf48,0xffc880ff,0xff45e0ef,0xffff983f,0xffeeeeee};
    static final int N=80,RES=320;
    static final Identifier IMAGE=Identifier.parse("goosemanhunt:battle_survey");
    static volatile View current;
    // A map can arrive before the first catalog. Keep it buffered until the backend is identified.
    static View view(){return CatalogClient.manhunt()?current:null;}
    record View(int size,byte[] tiles,int dimension,float radius,boolean spectator,Map<UUID,Pin> team,float x,float z,float goalX,float goalZ,float goalRadius){}
    private static MapTexture texture;
    private static byte[] source;
    static void reset(){
        current=null;source=null;TerrainClip.end();SurfaceSheet.reset();
        if(texture!=null){texture.dispose();texture=null;}
    }
    static void receive(byte[] bytes,boolean moving){
        try{
            var in=new DataInputStream(new ByteArrayInputStream(bytes));
            int kind=in.readUnsignedByte();
            if(kind==0){reset();return;}
            View old=current;
            int size;byte[] tiles;
            if(kind==1){
                size=in.readInt();int n=in.readUnsignedShort();
                if(size<500||size>5000||n!=0&&n!=N*N)return;
                tiles=in.readNBytes(n);
                if(tiles.length!=n)return;
            }else if(kind==2&&old!=null){size=old.size;tiles=old.tiles;}
            else return;
            int dim=in.readUnsignedByte();float radius=in.readFloat();boolean spectator=in.readBoolean();
            if(dim>3||!(radius>0&&radius<=2500))return;
            float x=0,z=0,gx=0,gz=0,r=0;
            if(moving){
                x=in.readFloat();z=in.readFloat();
                if(in.readBoolean()){gx=in.readFloat();gz=in.readFloat();r=in.readFloat();}
                if(!Float.isFinite(x+z+gx+gz+r)||r<0||r>2500||Math.max(Math.abs(x),Math.abs(z))>2500
                        ||Math.max(Math.abs(gx),Math.abs(gz))>2500)return;
            }
            Map<UUID,Pin> pins=new HashMap<>();
            while(in.available()>0){
                UUID id=new UUID(in.readLong(),in.readLong());
                var pin=new Pin(in.readUnsignedByte(),in.readFloat(),in.readFloat(),in.readUTF());
                if(pin.team>=8||!Float.isFinite(pin.x)||!Float.isFinite(pin.z)||pin.name.length()>32)return;
                pins.put(id,pin);
            }
            current=new View(size,tiles,dim,radius,spectator,Map.copyOf(pins),x,z,gx,gz,r);
            if(dim==0&&!SurfaceSheet.ready(size)&&texture!=null&&source==tiles)refine(current);
        }catch(IOException ignored){}
    }
    public static boolean visible(UUID id){
        var v=view();
        if(v==null||v.team.containsKey(id))return true;
        var self=Minecraft.getInstance().player;
        return self!=null&&id.equals(self.getUUID());
    }
    static int shade(int rgb,double f){
        return 0xff000000|Math.min(255,(int)((rgb>>16&255)*f))<<16|Math.min(255,(int)((rgb>>8&255)*f))<<8|
            Math.min(255,(int)((rgb&255)*f));
    }
    static void survey(View v){
        if(source==v.tiles)return;
        if(texture==null){
            texture=new MapTexture(IMAGE,RES);
        }
        var img=texture.getPixels();
        for(int z=0;z<RES;z++)for(int x=0;x<RES;x++){
            int i=z*N/RES*N+x*N/RES;
            int cell=v.tiles[i]&255,level=cell&15,up=v.tiles[Math.max(i-N,0)]&15;
            img.setPixel(x,z,shade(PALETTE[Math.min(14,cell>>4)],1+Math.clamp((level-up)*.053,-.2,.2)));
        }
        source=v.tiles;texture.upload();
    }
    // Refine only local columns already known to the client. Never request new chunks.
    static void refine(View v){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||texture.getPixels()==null)return;
        var world=mc.level;
        int cx=(int)((mc.player.getX()/v.size+.5)*RES),cz=(int)((mc.player.getZ()/v.size+.5)*RES);
        int r=Math.min(20,1+96*RES/v.size);
        var pos=new BlockPos.MutableBlockPos();
        boolean dirty=false;
        for(int j=Math.max(0,cz-r);j<=Math.min(RES-1,cz+r);j++)for(int i=Math.max(0,cx-r);i<=Math.min(RES-1,cx+r);i++){
            int x=(int)Math.floor(((i+.5)/RES-.5)*v.size),z=(int)Math.floor(((j+.5)/RES-.5)*v.size);
            if(!world.hasChunk(x>>4,z>>4))continue;
            int y=world.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)-1;
            if(y<world.getMinY())continue;
            pos.set(x,y,z);int color=world.getBlockState(pos).getMapColor(world,pos).col;
            if(color!=0){texture.getPixels().setPixel(i,j,shade(color,.86));dirty=true;}
        }
        if(dirty)texture.upload();
    }
    public static void mini(GuiGraphicsExtractor g,int x,int y,int size,double zoom,double angle,boolean circle,double screenScale){
        var v=view();
        if(v==null||Minecraft.getInstance().player==null)return;
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.mainCamera().position();
        if(size>4&&zoom>0){
            g.nextStratum();
            g.enableScissor(x+1,y+1,x+size-1,y+size-1);
            var map=new ZoneOverlay(g,x+size*.5,y+size*.5,camera.x,camera.z,zoom,angle,
                    size*.5-1,size*.5-1,circle,screenScale);
            map.paint(v,mc.player.getX(),mc.player.getZ());
            g.disableScissor();
        }
    }
    public static void large(GuiGraphicsExtractor g,double x,double z,double scale,double screenScale){
        var v=view();var mc=Minecraft.getInstance();
        if(v==null||mc.player==null||!(scale>0)||!(screenScale>0))return;
        double pixels=scale/screenScale;
        g.nextStratum();
        draw(g,v,(mc.getWindow().getWidth()/2)/screenScale-x*pixels,(mc.getWindow().getHeight()/2)/screenScale-z*pixels,pixels,true);
        if(v.dimension!=0||!SurfaceSheet.ready(v.size)){
            int side=Math.clamp(g.guiHeight()/3,64,160);
            inset(g,v,9,34,side,true);
        }
    }
    static void inset(GuiGraphicsExtractor g,View v,int x,int y,int side,boolean large){
        int right=x+side,bottom=y+side;
        g.fill(x-2,y-2,right+2,bottom+2,0xee121b23);
        if(v.dimension==0&&v.tiles.length==N*N){
            survey(v);
            g.blit(MapTexture.PIPELINE,IMAGE,x,y,0f,0f,side,side,RES,RES,RES,RES);
        }else g.fill(x,y,right,bottom,v.dimension==1?0xff4f2b31:v.dimension==3?0xff382848:0xff424550);
        double span=v.dimension==2?160:v.dimension==3?1200:v.size;
        double pixels=(side-2)/span;
        g.enableScissor(x,y,right,bottom);
        int l=Math.clamp(x+(int)Math.round(side*.5+(v.x-v.radius)*pixels),x,right);
        int t=Math.clamp(y+(int)Math.round(side*.5+(v.z-v.radius)*pixels),y,bottom);
        int r=Math.clamp(x+(int)Math.round(side*.5+(v.x+v.radius)*pixels),l,right);
        int b=Math.clamp(y+(int)Math.round(side*.5+(v.z+v.radius)*pixels),t,bottom);
        g.fill(x,y,right,t,0x75150725);g.fill(x,b,right,bottom,0x75150725);
        g.fill(x,t,l,b,0x75150725);g.fill(r,t,right,b,0x75150725);
        draw(g,v,x+side*.5,y+side*.5,pixels,false);
        g.disableScissor();
        if(large){
            var label=switch(v.dimension){case 1->"下界";case 2->"决战";case 3->"末地";default->"主世界";};
            g.text(Minecraft.getInstance().font,label+"  边长 "+Math.round(2*v.radius),x,y-12,0xffffffff);
        }
    }
    static void draw(GuiGraphicsExtractor g,View v,double cx,double cz,double px,boolean large){
        var mc=Minecraft.getInstance();
        double ox=g.guiWidth()*.5,oy=g.guiHeight()*.5;
        new ZoneOverlay(g,ox,oy,(ox-cx)/px,(oy-cz)/px,px,0,ox,oy,false,0)
            .paint(v,mc.player.getX(),mc.player.getZ());
        for(var p:v.team.values()){
            int x=(int)Math.round(cx+p.x*px),y=(int)Math.round(cz+p.z*px);
            if(x<0||y<0||x>g.guiWidth()||y>g.guiHeight())continue;
            int color=v.spectator?COLORS[p.team]:0xff53ffed;
            dot(g,x,y,color);
            if(large)g.text(mc.font,p.name,x+4,y-4,color);
        }
        if(!large)dot(g,(int)Math.round(cx+mc.player.getX()*px),(int)Math.round(cz+mc.player.getZ()*px),0xffffffff);
    }
    static void dot(GuiGraphicsExtractor g,int x,int y,int color){
        g.fill(x-2,y-2,x+3,y+3,0xd010151b);g.fill(x-1,y-1,x+2,y+2,color);
    }
}
