package network.goose.manhunt.catalog;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import xaero.common.graphics.CustomRenderTypes;
import xaero.common.minimap.render.MinimapRenderer;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.render.util.MultiTextureRenderUtil;

/** One quad under the native tiles. Xaero clips, rotates and scales it along with its terrain. */
public final class MiniSurface {
    public static void draw(Object session,PoseStack pose,Vec3 camera,Object renderer){
        var v=BattleMap.current;
        if(v==null)return;
        int side=v.size(),lo=Math.floorDiv(-side,2);
        int x=(int)Math.floor(camera.x),z=(int)Math.floor(camera.z);
        double zoom=((MinimapRenderer)renderer).getZoom();
        if(zoom==.5){x&=~1;z&=~1;}
        TerrainClip.begin(512,512,256-x*zoom,256+z*zoom,zoom);
        if(v.dimension()!=0||!SurfaceSheet.ready(side))return;
        var provider=((MinimapSession)session).getMultiTextureRenderTypeRenderers();
        var out=provider.getRenderer(zoom==(int)zoom?CustomRenderTypes.MINIMAP:CustomRenderTypes.MINIMAP_ZOOM);
        MultiTextureRenderUtil.prepareTexturedColoredRect(pose.last().pose(),lo-x,lo-z,0,side,side,side,-side,side,
            1,1,1,1,SurfaceSheet.texture.getTextureView(),out);
        provider.draw(out);
    }
}
