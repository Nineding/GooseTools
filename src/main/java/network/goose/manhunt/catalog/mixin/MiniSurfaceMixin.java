package network.goose.manhunt.catalog.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.ResourceKey;
import network.goose.manhunt.catalog.MiniSurface;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="xaero.common.minimap.render.MinimapFBORenderer",remap=false)
abstract class MiniSurfaceMixin {
    // After clearing the FBO and installing its world transform, before either
    // Xaero tile source, grid, markers, frame mask, or rotation is drawn.
    @Inject(method="renderChunksToFBO",at=@At(value="INVOKE",
        target="Lxaero/lib/client/XaeroLibClient;getBufferProvider()Lxaero/lib/client/graphics/XaeroBufferProvider;"))
    private void gooseTerrain(@Coerce Object session,PoseStack pose,@Coerce Object processor,Vec3 camera,
            ResourceKey<?> key,double angle,int size,float scale,int light,boolean worldMap,
            boolean locked,int shape,double x,double y,boolean cave,@Coerce Object buffers,CallbackInfo ci){
        MiniSurface.draw(session,pose,camera,this);
    }
    @Inject(method="renderChunksToFBO",at=@At(value="INVOKE",ordinal=0,shift=At.Shift.AFTER,
        target="Lxaero/lib/client/graphics/XaeroBufferProvider;endBatch()V"))
    private void gooseTerrainEnd(CallbackInfo ci){
        network.goose.manhunt.catalog.TerrainClip.end();
    }
}
