package com.goosethings.tools.client.animation.mixin;

import com.goosethings.tools.client.appearance.SkinPreviewClient;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SkinTextureDownloader.class)
abstract class SkinPixelsMixin {
    @Inject(method="registerTextureInManager", at=@At("HEAD"))
    private void goose$skin(ClientAsset.Texture key, NativeImage image, CallbackInfoReturnable<?> ci) {
        SkinPreviewClient.remember(key.texturePath(), image);
    }
}
