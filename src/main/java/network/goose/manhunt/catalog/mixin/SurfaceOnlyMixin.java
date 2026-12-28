package network.goose.manhunt.catalog.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Pseudo
@Mixin(targets={"xaero.map.config.util.WorldMapClientConfigUtils",
                "xaero.hud.minimap.config.util.MinimapConfigClientUtils"},remap=false)
abstract class SurfaceOnlyMixin {
    @Inject(method="getEffectiveCaveModeAllowed",at=@At("HEAD"),cancellable=true)
    private static void gooseSurface(CallbackInfoReturnable<Boolean> ci){
        var level=Minecraft.getInstance().level;
        if(level!=null&&"goosemanhunt".equals(level.dimension().identifier().getNamespace()))
            ci.setReturnValue(false);
    }
}
