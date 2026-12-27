package com.goosethings.tools.client.menu;

import com.goosethings.tools.GooseTools;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.zip.ZipFile;

/** Optional local movie for the Whoiskiller slideshow. No browser or network access. */
public final class TitleMovie {
    private static final int WIDTH = 1920, HEIGHT = 1080, FPS = 24;
    private static final int CLIPS = 6, FRAMES = FPS * 12, MAX_JPEG = 2 * 1024 * 1024;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("goosetools", "menu/film");
    private static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("fancymenu/assets/whoiskiller");
    private static TitleMovie active;
    private static boolean failed;
    private static int resume;
    private final ArrayBlockingQueue<ByteBuffer> ready = new ArrayBlockingQueue<>(3);
    private final Thread decoder;
    private volatile Exception error;
    private GpuTexture texture;
    private GpuTextureView view;
    private long nextFrame;

    private TitleMovie(int start) {
        decoder = Thread.ofPlatform().name("Whoiskiller background").daemon().start(() -> decode(start));
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!(mc.gui.screen() instanceof TitleScreen)) stop(mc);
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(TitleMovie::stop);
    }

    private static Path clip(int scene) {
        return ROOT.resolve("loop-" + scene + ".zip");
    }

    public static boolean draw(GuiGraphicsExtractor graphics) {
        var mc = Minecraft.getInstance();
        if (failed || !(mc.gui.screen() instanceof TitleScreen)) return false;
        try {
            if (active == null) {
                for (int i = 0; i < CLIPS; ++i) {
                    if (!Files.isRegularFile(clip(i))) {
                        failed = true;
                        return false;
                    }
                }
                active = new TitleMovie(resume);
            }
            if (active.error != null) throw active.error;
            return active.present(graphics);
        } catch (Exception e) {
            failed = true;
            GooseTools.LOGGER.warn("Falling back to FancyMenu's Whoiskiller slides", e);
            stop(mc);
            return false;
        }
    }

    private boolean present(GuiGraphicsExtractor graphics) {
        long now = System.nanoTime();
        if (now >= nextFrame) {
            ByteBuffer frame = ready.poll();
            if (frame != null) {
                try {
                    var device = RenderSystem.getDevice();
                    if (texture == null) {
                        texture = device.createTexture("Whoiskiller title", GpuTexture.USAGE_COPY_DST
                                | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, WIDTH, HEIGHT, 1, 1);
                        view = device.createTextureView(texture);
                        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                        Minecraft.getInstance().getTextureManager().registerProvider(TEXTURE,
                                new ExternalTextureProvider(new TextureResources(texture, view, sampler)));
                        GooseTools.LOGGER.info("Playing Whoiskiller map loop at {} fps", FPS);
                    }
                    var encoder = device.createCommandEncoder();
                    encoder.writeToTexture(texture, frame, 0, 0, 0, 0, WIDTH, HEIGHT);
                    encoder.submit();
                    resume = (resume + 1) % (FRAMES * CLIPS);
                    long period = 1_000_000_000L / FPS;
                    nextFrame = Math.max(nextFrame + period, now + period / 2);
                } finally {
                    STBImage.stbi_image_free(frame);
                }
            }
        }
        if (texture == null) return false;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        double scale = Math.max((double) width / WIDTH, (double) height / HEIGHT);
        int w = (int) Math.ceil(WIDTH * scale), h = (int) Math.ceil(HEIGHT * scale);
        graphics.blit(GuiPipeline.TEXTURED, TEXTURE, (width - w) / 2, (height - h) / 2, 0f, 0f, w, h, w, h);
        return true;
    }

    private void decode(int index) {
        ByteBuffer compressed = MemoryUtil.memAlloc(MAX_JPEG);
        try {
            int[] w = new int[1], h = new int[1], channels = new int[1];
            while (!Thread.currentThread().isInterrupted()) {
                try (ZipFile zip = new ZipFile(clip(index / FRAMES).toFile())) {
                    do {
                        var entry = zip.getEntry(index % FRAMES + ".jpg");
                        if (entry == null || entry.getSize() < 1 || entry.getSize() > MAX_JPEG)
                            throw new IOException("Missing or invalid title frame " + index);
                        try (var input = zip.getInputStream(entry)) {
                            compressed.clear().put(input.readNBytes((int) entry.getSize())).flip();
                        }
                        if (!STBImage.stbi_info_from_memory(compressed, w, h, channels) || w[0] != WIDTH || h[0] != HEIGHT)
                            throw new IOException("Unexpected title frame dimensions at " + index);
                        var pixels = STBImage.stbi_load_from_memory(compressed, w, h, channels, 4);
                        if (pixels == null) throw new IOException("Invalid title frame " + index);
                        try {
                            ready.put(pixels);
                        } catch (InterruptedException e) {
                            STBImage.stbi_image_free(pixels);
                            throw e;
                        }
                        index = (index + 1) % (CLIPS * FRAMES);
                    } while (index % FRAMES != 0 && !Thread.currentThread().isInterrupted());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            error = e;
        } finally {
            MemoryUtil.memFree(compressed);
            for (ByteBuffer frame; (frame = ready.poll()) != null; ) STBImage.stbi_image_free(frame);
        }
    }

    private static void stop(Minecraft mc) {
        TitleMovie movie = active;
        if (movie == null) return;
        active = null;
        movie.decoder.interrupt();
        if (movie.view != null) {
            mc.getTextureManager().release(TEXTURE);
            movie.view.close();
        }
        if (movie.texture != null) movie.texture.close();
    }
}
