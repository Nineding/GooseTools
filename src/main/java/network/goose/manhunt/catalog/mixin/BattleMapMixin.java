package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.BattleMap;
import network.goose.manhunt.catalog.TerrainClip;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRenderer;
import xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRendererProvider;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

@Pseudo
@Mixin(targets="xaero.map.gui.GuiMap",remap=false)
abstract class BattleMapMixin {
    @Shadow @Final private static org.joml.Vector4f black4f;
    // Xaero normally clears depth only and relies on full-screen compositing
    // to overwrite the previous frame. Scissoring leaves the margins untouched.
    @ModifyArg(method="extractRenderState",index=0,at=@At(value="INVOKE",
        target="Lxaero/lib/client/graphics/util/TextureUtils;clearRenderTargetDepth(Lcom/mojang/blaze3d/pipeline/RenderTarget;F)V"))
    private com.mojang.blaze3d.pipeline.RenderTarget gooseClear(com.mojang.blaze3d.pipeline.RenderTarget target){
        TerrainClip.clear(target,black4f);
        return target;
    }
    @Shadow private double cameraX;
    @Shadow private double cameraZ;
    @Shadow private double scale;
    @Shadow private double screenScale;
    @Shadow private ResourceKey<Level> lastViewedDimensionId;
    @Inject(method="extractRenderState",at=@At(value="INVOKE",target="Lxaero/map/WorldMapClientOnly;getMapScreenPoseStack()Lcom/mojang/blaze3d/vertex/PoseStack;"))
    private void gooseTerrain(GuiGraphicsExtractor g,CallbackInfo ci){
        var level=Minecraft.getInstance().level;
        if(level!=null&&(lastViewedDimensionId==null||lastViewedDimensionId.equals(level.dimension())))
            network.goose.manhunt.catalog.XaeroTerrain.draw(g,cameraX,cameraZ,scale,screenScale);
    }
    // Composite the native terrain before markers and interface elements.
    @Redirect(method="extractRenderState",at=@At(value="INVOKE",ordinal=2,
        target="Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRendererProvider;draw(Lxaero/map/graphics/renderer/multitexture/MultiTextureRenderTypeRenderer;)V"))
    private void gooseComposite(MultiTextureRenderTypeRendererProvider provider,MultiTextureRenderTypeRenderer layer){
        var window=Minecraft.getInstance().getWindow();
        int w=window.getWidth(),h=window.getHeight();
        TerrainClip.begin(w,h,w/2d-cameraX*scale,h/2d+cameraZ*scale,scale);
        try{provider.draw(layer);}
        finally{TerrainClip.end();}
    }
    @Inject(method="extractRenderState",at=@At("RETURN"))
    private void gooseBorder(GuiGraphicsExtractor g,CallbackInfo ci){
        var level=Minecraft.getInstance().level;
        if(level!=null&&(lastViewedDimensionId==null||lastViewedDimensionId.equals(level.dimension())))
            BattleMap.large(g,cameraX,cameraZ,scale,screenScale);
    }
}
