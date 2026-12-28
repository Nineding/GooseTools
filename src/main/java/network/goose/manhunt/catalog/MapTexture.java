package network.goose.manhunt.catalog;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

// The external provider borrows the GPU resources. The match owns both copies.
final class MapTexture {
    static final GuiPipeline PIPELINE = GuiPipeline.TEXTURED;
    private final Identifier id;
    private final NativeImage pixels;
    private TextureResources gpu;

    MapTexture(Identifier id, int side) {
        this.id = id;
        pixels = new NativeImage(side, side, true);
    }

    NativeImage getPixels() { return pixels; }
    GpuTextureView getTextureView() { return gpu.textureView(); }

    void upload() {
        if (gpu == null) {
            gpu = TextureResources.from2dImage(id::toString, pixels);
            Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(gpu));
        } else {
            pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), gpu.texture());
        }
    }

    void dispose() {
        if (gpu != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            gpu.close();
        }
        pixels.close();
    }
}
