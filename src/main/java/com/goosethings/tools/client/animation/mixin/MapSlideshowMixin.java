package com.goosethings.tools.client.animation.mixin;

import com.goosethings.tools.client.menu.TitleMovie;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "de.keksuccino.fancymenu.customization.background.backgrounds.slideshow.SlideshowMenuBackground", remap = false)
abstract class MapSlideshowMixin {
    @Shadow protected String lastSlideshowName;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void goose$film(GuiGraphicsExtractor graphics, int x, int y, float partial, CallbackInfo ci) {
        if ("whoiskiller".equals(lastSlideshowName) && TitleMovie.draw(graphics)) ci.cancel();
    }
}
