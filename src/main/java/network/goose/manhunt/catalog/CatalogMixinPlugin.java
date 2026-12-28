package network.goose.manhunt.catalog;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Do not request target classes from an optional mod that isn't installed. */
public final class CatalogMixinPlugin implements IMixinConfigPlugin {
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (target.startsWith("punchy.")) return FabricLoader.getInstance().isModLoaded("punchy");
        if (target.startsWith("punchymoves.client.face.")) return FabricLoader.getInstance().isModLoaded("punchy_expressions");
        if (target.startsWith("punchymoves.")) return FabricLoader.getInstance().isModLoaded("punchy_moves");
        if (target.startsWith("mezz.jei.")) return FabricLoader.getInstance().isModLoaded("jei");
        if (target.startsWith("snownee.jade.")) return FabricLoader.getInstance().isModLoaded("jade");
        if (target.startsWith("squeek.appleskin.")) return FabricLoader.getInstance().isModLoaded("appleskin");
        return true;
    }

    @Override public void onLoad(String packageName) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> targets, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
