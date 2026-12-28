package network.goose.manhunt.catalog;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import xaero.map.WorldMapSession;

/** Optional Xaero World Map integration. Let already mapped chunks show through at native resolution. */
public final class XaeroTerrain {
    public static void draw(GuiGraphicsExtractor g,double cameraX,double cameraZ,double scale,double screenScale){
        var v=BattleMap.current;
        if(v==null||v.dimension()!=0||!SurfaceSheet.ready(v.size())||!(scale>0)||!(screenScale>0))return;
        var session=WorldMapSession.getCurrentSession();
        if(session==null)return;
        var processor=session.getMapProcessor();
        if(processor==null)return;
        int layer=processor.getCurrentCaveLayer();
        var window=Minecraft.getInstance().getWindow();
        double px=scale/screenScale;
        int size=v.size(),lo=Math.floorDiv(-size,2),hi=lo+size;
        double cx=(window.getWidth()/2)/screenScale-cameraX*px,cz=(window.getHeight()/2)/screenScale-cameraZ*px;
        int left=Math.max(lo,((int)Math.floor(-cx/px)>>4)<<4);
        int top=Math.max(lo,((int)Math.floor(-cz/px)>>4)<<4);
        int right=Math.min(hi,(((int)Math.floor((g.guiWidth()-cx)/px)>>4)+1)<<4);
        int bottom=Math.min(hi,(((int)Math.floor((g.guiHeight()-cz)/px)>>4)+1)<<4);
        if(left>=right||top>=bottom)return;
        g.nextStratum();
        // One fractional transform for every span. Keep UVs and vertices in world
        // units so changing the set of loaded tiles cannot rescale adjoining rows.
        var pose=g.pose();pose.pushMatrix();
        pose.translate((float)cx,(float)cz);
        pose.scale((float)px,(float)px);
        try{
        for(int z=top,endZ;z<bottom;z=endZ){
            endZ=Math.min(bottom,(z&~15)+16);
            int start=left;
            for(int x=left,endX;x<right;x=endX){
                endX=Math.min(right,(x&~15)+16);
                var tile=processor.getMapTile(layer,x>>4,z>>4);
                if(tile!=null&&(tile.isLoaded()||tile.wasWrittenOnce())&&tile.getBlock(8,8)!=null){
                    if(x>start)span(g,lo,size,start,z,x,endZ);
                    start=endX;
                }
            }
            if(start<right)span(g,lo,size,start,z,right,endZ);
        }
        }finally{pose.popMatrix();}
    }
    static void span(GuiGraphicsExtractor g,int lo,int size,int x,int z,int endX,int endZ){
        g.blit(MapTexture.PIPELINE,SurfaceSheet.IMAGE,x,z,
            (float)(x-lo),(float)(z-lo),endX-x,endZ-z,endX-x,endZ-z,size,size);
    }
}
