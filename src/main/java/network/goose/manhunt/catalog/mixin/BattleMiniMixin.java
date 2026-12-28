package network.goose.manhunt.catalog.mixin;

import network.goose.manhunt.catalog.BattleMap;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;

@Pseudo
@Mixin(targets="xaero.common.minimap.render.MinimapRenderer",remap=false)
abstract class BattleMiniMixin {
    @Shadow protected double zoom;
    @Unique private double gooseAngle;
    @Unique private boolean gooseCircle;
    @Inject(method="getRenderAngle",at=@At("RETURN"))
    private void gooseRotation(boolean locked,CallbackInfoReturnable<Double> ci){
        gooseAngle=Math.toRadians(ci.getReturnValue()-90);
    }
    @ModifyArg(method="renderMinimap",at=@At(value="INVOKE",
        target="Lxaero/hud/minimap/config/util/MinimapConfigClientUtils;getEffectiveNorthLocked(II)Z"),index=1)
    private int gooseShape(int shape){
        gooseCircle=shape==1;
        return shape;
    }
    @Inject(method="renderOutsidePip",at=@At("RETURN"))
    private void gooseMini(@Coerce Object session,int x,int y,int w,int h,double screenScale,float scale,int size,
                           float partial,GuiGraphicsExtractor g,CallbackInfo ci){
        // Xaero 26.5.3 reserves nine units per edge for the compass and frame.
        // Its minimap render target is twice the size of the displayed content.
        double unit=scale/screenScale;
        int inset=(int)Math.round(9*unit);
        BattleMap.mini(g,x+inset,y+inset,(int)Math.round(size*unit)-2*inset,zoom*unit*.5,gooseAngle,gooseCircle,screenScale);
    }
}
