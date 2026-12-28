package network.goose.manhunt.catalog;

import com.mojang.renderpearl.api.commands.RenderPass;

/** Physical framebuffer bounds, scoped to Xaero's terrain passes on the render thread. */
public final class TerrainClip {
    private record Rect(int x,int y,int width,int height){}
    private static Rect active;

    public static void clear(com.mojang.blaze3d.pipeline.RenderTarget target,org.joml.Vector4fc color){
        if(BattleMap.current!=null)
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder()
                .clearColorTexture(target.getColorTexture(),color);
    }

    public static void begin(int width,int height,double centerX,double centerY,double pixels){
        active=null;
        var v=BattleMap.current;
        if(v==null||!(pixels>0))return;
        double half=pixels*(v.dimension()==2?80d:v.size()/2d);
        // centerY is measured from the bottom of the unrotated terrain target.
        int left=(int)Math.ceil(Math.clamp(centerX-half,0,width));
        int bottom=(int)Math.ceil(Math.clamp(centerY-half,0,height));
        int right=(int)Math.floor(Math.clamp(centerX+half,0,width));
        int top=(int)Math.floor(Math.clamp(centerY+half,0,height));
        if(left!=0||bottom!=0||right!=width||top!=height)
            active=new Rect(left,bottom,right-left,top-bottom);
    }
    public static void end(){active=null;}
    public static void draw(RenderPass pass,int a,int b,int c,int d,int e){
        Rect clip=active;
        if(clip==null){pass.drawIndexed(a,b,c,d,e);return;}
        if(clip.width<=0||clip.height<=0)return;
        pass.enableScissor(clip.x,clip.y,clip.width,clip.height);
        try{pass.drawIndexed(a,b,c,d,e);}
        finally{pass.disableScissor();}
    }
}
