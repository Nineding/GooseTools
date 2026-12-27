package com.goosethings.tools.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** Keep the source pixels for reloads without retaining the native allocation. */
public final class RuntimeImages {
    private RuntimeImages() {}

    public static void register(Identifier id, NativeImage source) {
        int width = source.getWidth(), height = source.getHeight();
        int[] pixels = source.getPixels();
        source.close();
        Minecraft.getInstance().getTextureManager().registerProvider(id, new TextureProvider2d() {
            @Override public TextureContents prepareState(ResourceManager manager, Identifier name) {
                NativeImage image = new NativeImage(width, height, false);
                for (int y = 0; y < height; y++)
                    for (int x = 0; x < width; x++) image.setPixel(x, y, pixels[y * width + x]);
                return new TextureContents(image, null);
            }
        });
    }
}
