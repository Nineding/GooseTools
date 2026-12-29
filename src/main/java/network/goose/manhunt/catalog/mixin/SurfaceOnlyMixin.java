package network.goose.manhunt.catalog.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import network.goose.manhunt.catalog.CaveMaps;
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
        if(level==null)return;
        var id=level.dimension().identifier();
        if(CaveMaps.surfaceOnly(id.getNamespace(),id.getPath(),
                level.dimensionTypeRegistration().is(BuiltinDimensionTypes.NETHER)))
            ci.setReturnValue(false);
    }
}
