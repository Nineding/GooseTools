package network.goose.manhunt.catalog.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import network.goose.manhunt.catalog.TerrainClip;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Pseudo
@Mixin(targets={"xaero.common.graphics.renderer.multitexture.MultiTextureRenderTypeRenderer",
                "xaero.map.graphics.renderer.multitexture.MultiTextureRenderTypeRenderer"},remap=false)
abstract class MapClipMixin {
    @Redirect(method="draw",at=@At(value="INVOKE",
        target="Lcom/mojang/renderpearl/api/commands/RenderPass;drawIndexed(IIIII)V"))
    private void gooseClip(RenderPass pass,int a,int b,int c,int d,int e){
        TerrainClip.draw(pass,a,b,c,d,e);
    }
}
