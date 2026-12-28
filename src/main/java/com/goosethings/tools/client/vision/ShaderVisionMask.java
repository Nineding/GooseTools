package com.goosethings.tools.client.vision;

import com.goosethings.tools.GooseTools;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;

/** Enforces radial limited vision when a shader pack ignores vanilla fog uniforms. */
final class ShaderVisionMask {
    private static final int MASK_LAYERS = 12;
    private static final int LATITUDE_SEGMENTS = 16;
    private static final int LONGITUDE_SEGMENTS = 64;
    private static final int CYLINDER_SEGMENTS = 96;
    private static final float[] ROAD_HEIGHTS = {RoadLight.BOTTOM, RoadLight.FLOOR, RoadLight.WALL, 0.0F};
    private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;
    private static final Identifier OPAQUE_MASK_TEXTURE = Identifier.withDefaultNamespace(
            "textures/block/white_concrete.png");
    /**
     * Iris explicitly maps the world-text pipeline into shader packs. Keeping the mask in that
     * pipeline lets deferred lighting and bloom retain distant silhouettes and exceptional bright
     * lights, while the ordinary depth-tested pipeline still hides opaque and translucent scenery.
     * Deliberately omit OIT here because the mask is flushed after translucent terrain composition.
     */
    private static final RenderType MASK_RENDER_TYPE = RenderType.create(
            "goosetools_vision_mask",
            RenderSetup.nonOitBuilder(RenderPipelines.text(new RenderPipelines.TextParameters(net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant.WORLD, null)))
                    .withTexture("Sampler0", OPAQUE_MASK_TEXTURE)
                    .useLightmap()
                    .createRenderSetup());
    private static boolean activationLogged;

    private ShaderVisionMask() {
    }

    static void register() {
        // Geometry must be submitted during extraction, but is placed in Minecraft's dedicated
        // after-terrain feature phase below. That phase runs after glass, panes, ice and other
        // translucent terrain while remaining before the glowing-entity outline pass.
        LevelRenderEvents.COLLECT_SUBMITS.register(ShaderVisionMask::render);
    }

    private static void render(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.mainCamera();
        if (!camera.isInitialized() || client.level == null || client.player == null) {
            return;
        }

        VisionFogState.MaskParameters parameters = VisionFogState.maskParameters(camera);
        boolean birdwatcherLimited = VisionFogState.birdwatcherLimitedActive();
        if (parameters.strength() <= 0.001F && !birdwatcherLimited) {
            activationLogged = false;
            return;
        }
        // The horizontal-cylinder blackout must use geometry on both vanilla and Iris;
        // ordinary spherical limited vision only needs this fallback when Iris is active.
        boolean shaders = !birdwatcherLimited && IrisShaderCompat.shouldRenderVisionMask();
        if (!birdwatcherLimited && !parameters.horizontalCylinder() && !shaders) {
            activationLogged = false;
            return;
        }

        RoadLight road = RoadLight.forView(shaders, birdwatcherLimited, VisionFogState.zeroClearRange(),
                parameters, camera.yRot());
        var renderer = (net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer)
                (poseState, consumer) -> writeMaskGeometry(
                        consumer, poseState.pose(), client, camera, parameters, birdwatcherLimited, road);

        // Fabric exposes the collector interface, while vanilla's concrete storage owns the
        // after-terrain phase. Use that phase explicitly so translucent terrain cannot be drawn
        // over the mask. The fallback keeps compatibility with a future alternate collector.
        if (context.submitNodeCollector() instanceof SubmitNodeStorage storage) {
            storage.order(0).afterTerrain.submit(new CustomFeatureRenderer.Submit(
                    context.poseStack().last().copy(), MASK_RENDER_TYPE, renderer));
        } else {
            context.submitNodeCollector().submitCustomGeometry(
                    context.poseStack(), MASK_RENDER_TYPE, renderer);
        }
        if (!activationLogged) {
            GooseTools.LOGGER.info("Shader-independent radial vision mask active");
            activationLogged = true;
        }
    }

    private static void writeMaskGeometry(
            VertexConsumer consumer,
            Matrix4fc pose,
            Minecraft client,
            Camera camera,
            VisionFogState.MaskParameters parameters,
            boolean birdwatcherLimited,
            RoadLight road) {
        if (birdwatcherLimited) {
            addBirdwatcherMask(consumer, pose, client, camera);
        } else {
            // Draw far to near. Only the original opaque edge admits light. The extra
            // shells attenuate it and close the view again at a finite distance.
            int extra = road == null ? 0 : RoadLight.FADE_LAYERS;
            for (int layer = MASK_LAYERS + extra; layer >= 1; layer--) {
                boolean beyond = layer > MASK_LAYERS;
                int index = beyond ? layer - MASK_LAYERS : layer;
                int count = beyond ? extra : MASK_LAYERS;
                float radius = beyond
                        ? parameters.fullFogRadius() + road.reach() * index / count
                        : RadialFogMaskMath.layerRadius(
                                parameters.clearRadius(), parameters.fullFogRadius(), index, count);
                int alpha = Math.round(RadialFogMaskMath.layerAlpha(
                        parameters.strength(), index, count) * 255.0F);
                RoadLight edge = layer == MASK_LAYERS ? road : null;
                if (alpha > 0 && parameters.horizontalCylinder()) {
                    addCylinder(consumer, pose, client, camera, radius, alpha, edge);
                } else if (alpha > 0) {
                    addSphere(consumer, pose, radius, alpha, edge, beyond);
                }
            }
            if (parameters.horizontalCylinder()) {
                addCylinderCaps(consumer, pose, client, camera, parameters.fullFogRadius(),
                        Math.clamp(Math.round(parameters.strength() * 255.0F), 0, 255));
            }
        }
    }

    private static void addBirdwatcherMask(
            VertexConsumer consumer,
            Matrix4fc pose,
            Minecraft client,
            Camera camera) {
        float nearStart = (float) BirdwatcherVisionMath.NEAR_RADIUS;
        float nearEnd = nearStart + (float) com.goosethings.tools.vision.BirdwatcherVisionRules.EDGE_FADE_DISTANCE;
        float farStart = VisionFogState.birdwatcherLimitedRange();
        float farEnd = farStart + VisionFogState.birdwatcherFadeDistance();

        // Fade the distant end like ordinary limited vision instead of closing it abruptly.
        for (int layer = MASK_LAYERS; layer >= 1; layer--) {
            float radius = RadialFogMaskMath.layerRadius(
                    farStart, farEnd, layer, MASK_LAYERS);
            int alpha = Math.clamp(Math.round(RadialFogMaskMath.layerAlpha(
                    1.0F, layer, MASK_LAYERS) * 255.0F), 0, 255);
            addCylinder(consumer, pose, client, camera, radius, alpha, null);
        }
        addCylinderCaps(consumer, pose, client, camera, farEnd, 255);

        // The two-block area around the player remains visible; outside that circle,
        // the 40-degree clear fan fades smoothly to black at 50 degrees.
        for (int layer = MASK_LAYERS; layer >= 1; layer--) {
            float radius = RadialFogMaskMath.layerRadius(
                    nearStart, nearEnd, layer, MASK_LAYERS);
            addCylinderAngularBoundary(
                    consumer, pose, client, camera, radius, layer);
        }
    }

    private static void addCylinder(
            VertexConsumer consumer,
            Matrix4fc pose,
            Minecraft client,
            Camera camera,
            float radius,
            int alpha,
            RoadLight edge) {
        double cameraX = camera.position().x();
        double cameraY = camera.position().y();
        double cameraZ = camera.position().z();
        var playerPosition = VisionFogState.visibilityAnchor(client).getPosition(
                camera.getCameraEntityPartialTicks(client.getDeltaTracker()));
        float centerX = (float) (playerPosition.x - cameraX);
        float centerZ = (float) (playerPosition.z - cameraZ);
        float bottomY = (float) (client.level.getMinY() - cameraY - 16.0D);
        float topY = (float) (client.level.getMaxY() - cameraY + 16.0D);

        for (int segment = 0; segment < CYLINDER_SEGMENTS; segment++) {
            double angle0 = Math.PI * 2.0D * segment / CYLINDER_SEGMENTS;
            double angle1 = Math.PI * 2.0D * (segment + 1) / CYLINDER_SEGMENTS;
            float x0 = centerX + (float) (Math.cos(angle0) * radius);
            float z0 = centerZ + (float) (Math.sin(angle0) * radius);
            float x1 = centerX + (float) (Math.cos(angle1) * radius);
            float z1 = centerZ + (float) (Math.sin(angle1) * radius);

            // Split only the edge at road height. Interpolating between the world
            // limits would otherwise make the entire vertical column translucent.
            float low = bottomY;
            int a0 = alpha, a1 = alpha;
            if (edge != null) {
                for (float high : ROAD_HEIGHTS) {
                    int b0 = edge.edgeAlpha(angle0, high, MASK_LAYERS);
                    int b1 = edge.edgeAlpha(angle1, high, MASK_LAYERS);
                    addCylinderVertex(consumer, pose, x0, low, z0, a0);
                    addCylinderVertex(consumer, pose, x1, low, z1, a1);
                    addCylinderVertex(consumer, pose, x1, high, z1, b1);
                    addCylinderVertex(consumer, pose, x0, high, z0, b0);
                    low = high;
                    a0 = b0;
                    a1 = b1;
                }
            }
            addCylinderVertex(consumer, pose, x0, low, z0, a0);
            addCylinderVertex(consumer, pose, x1, low, z1, a1);
            addCylinderVertex(consumer, pose, x1, topY, z1, alpha);
            addCylinderVertex(consumer, pose, x0, topY, z0, alpha);
        }
    }

    private static void addCylinderVertex(
            VertexConsumer consumer,
            Matrix4fc pose,
            float x,
            float y,
            float z,
            int alpha) {
        consumer.addVertex(pose, x, y, z)
                .setColor(0, 0, 0, alpha)
                .setUv(0.5F, 0.5F)
                .setLight(FULL_BRIGHT_LIGHT);
    }

    /**
     * Closes the otherwise open X/Z cylinder outside the buildable world. In-world visibility
     * therefore remains horizontal-distance based, but looking steeply up or down can no longer
     * miss every side quad and expose an unmasked frame.
     */
    private static void addCylinderCaps(
            VertexConsumer consumer,
            Matrix4fc pose,
            Minecraft client,
            Camera camera,
            float radius,
            int alpha) {
        if (alpha <= 0) {
            return;
        }
        double cameraX = camera.position().x();
        double cameraY = camera.position().y();
        double cameraZ = camera.position().z();
        var playerPosition = VisionFogState.visibilityAnchor(client).getPosition(
                camera.getCameraEntityPartialTicks(client.getDeltaTracker()));
        float centerX = (float) (playerPosition.x - cameraX);
        float centerZ = (float) (playerPosition.z - cameraZ);
        float bottomY = (float) (client.level.getMinY() - cameraY - 16.0D);
        float topY = (float) (client.level.getMaxY() - cameraY + 16.0D);

        for (int segment = 0; segment < CYLINDER_SEGMENTS; segment++) {
            double angle0 = Math.PI * 2.0D * segment / CYLINDER_SEGMENTS;
            double angle1 = Math.PI * 2.0D * (segment + 1) / CYLINDER_SEGMENTS;
            float x0 = centerX + (float) (Math.cos(angle0) * radius);
            float z0 = centerZ + (float) (Math.sin(angle0) * radius);
            float x1 = centerX + (float) (Math.cos(angle1) * radius);
            float z1 = centerZ + (float) (Math.sin(angle1) * radius);

            // Top faces down toward the camera; bottom faces up. The repeated centre vertex
            // expresses each triangle through the QUADS topology used by the text pipeline.
            addCylinderVertex(consumer, pose, centerX, topY, centerZ, alpha);
            addCylinderVertex(consumer, pose, x0, topY, z0, alpha);
            addCylinderVertex(consumer, pose, x1, topY, z1, alpha);
            addCylinderVertex(consumer, pose, centerX, topY, centerZ, alpha);

            addCylinderVertex(consumer, pose, centerX, bottomY, centerZ, alpha);
            addCylinderVertex(consumer, pose, x1, bottomY, z1, alpha);
            addCylinderVertex(consumer, pose, x0, bottomY, z0, alpha);
            addCylinderVertex(consumer, pose, centerX, bottomY, centerZ, alpha);
        }
    }

    private static void addSphere(VertexConsumer consumer, Matrix4fc pose, float radius,
            int alpha, RoadLight edge, boolean beyond) {
        // No light is admitted above the equator, so the outer fade needs only its lower half.
        int limit = beyond ? LATITUDE_SEGMENTS / 2 : LATITUDE_SEGMENTS;
        for (int latitude = 0; latitude < limit; latitude++) {
            double latitude0 = -Math.PI * 0.5D + Math.PI * latitude / LATITUDE_SEGMENTS;
            double latitude1 = -Math.PI * 0.5D + Math.PI * (latitude + 1) / LATITUDE_SEGMENTS;
            if (edge != null && latitude0 < 0) {
                // Preserve the original mesh. Insert road-height rings even at long
                // view distances where one regular latitude spans several blocks.
                for (float height : ROAD_HEIGHTS) {
                    if (height > Math.sin(latitude0) * radius && height < Math.sin(latitude1) * radius) {
                        double split = Math.asin(height / radius);
                        addSphereBand(consumer, pose, radius, latitude0, split, alpha, edge);
                        latitude0 = split;
                    }
                }
            }
            addSphereBand(consumer, pose, radius, latitude0, latitude1, alpha, edge);
        }
    }

    private static void addSphereBand(VertexConsumer consumer, Matrix4fc pose, float radius,
            double latitude0, double latitude1, int alpha, RoadLight edge) {
        for (int longitude = 0; longitude < LONGITUDE_SEGMENTS; longitude++) {
            double longitude0 = Math.PI * 2.0D * longitude / LONGITUDE_SEGMENTS;
            double longitude1 = Math.PI * 2.0D * (longitude + 1) / LONGITUDE_SEGMENTS;

            // Inward winding keeps the camera-facing side visible with vanilla culling.
            addVertex(consumer, pose, radius, latitude0, longitude0, alpha, edge);
            addVertex(consumer, pose, radius, latitude0, longitude1, alpha, edge);
            addVertex(consumer, pose, radius, latitude1, longitude1, alpha, edge);
            addVertex(consumer, pose, radius, latitude1, longitude0, alpha, edge);
        }
    }

    private static void addCylinderAngularBoundary(
            VertexConsumer consumer,
            Matrix4fc pose,
            Minecraft client,
            Camera camera,
            float radius,
            int layer) {
        double cameraX = camera.position().x();
        double cameraY = camera.position().y();
        double cameraZ = camera.position().z();
        var viewer = VisionFogState.visibilityAnchor(client);
        var playerPosition = viewer.getPosition(camera.getCameraEntityPartialTicks(client.getDeltaTracker()));
        var look = viewer.getLookAngle();
        float centerX = (float) (playerPosition.x - cameraX);
        float centerZ = (float) (playerPosition.z - cameraZ);
        float bottomY = (float) (client.level.getMinY() - cameraY - 16.0D);
        float topY = (float) (client.level.getMaxY() - cameraY + 16.0D);

        for (int segment = 0; segment < CYLINDER_SEGMENTS; segment++) {
            double angle0 = Math.PI * 2.0D * segment / CYLINDER_SEGMENTS;
            double angle1 = Math.PI * 2.0D * (segment + 1) / CYLINDER_SEGMENTS;
            float opacity0 = (float) (1.0D - BirdwatcherVisionMath.angularVisibility(
                    Math.cos(angle0), Math.sin(angle0), look.x(), look.z()));
            float opacity1 = (float) (1.0D - BirdwatcherVisionMath.angularVisibility(
                    Math.cos(angle1), Math.sin(angle1), look.x(), look.z()));
            int alpha0 = Math.clamp(Math.round(RadialFogMaskMath.layerAlpha(
                    opacity0, layer, MASK_LAYERS) * 255.0F), 0, 255);
            int alpha1 = Math.clamp(Math.round(RadialFogMaskMath.layerAlpha(
                    opacity1, layer, MASK_LAYERS) * 255.0F), 0, 255);
            if (alpha0 == 0 && alpha1 == 0) {
                continue;
            }
            float x0 = centerX + (float) (Math.cos(angle0) * radius);
            float z0 = centerZ + (float) (Math.sin(angle0) * radius);
            float x1 = centerX + (float) (Math.cos(angle1) * radius);
            float z1 = centerZ + (float) (Math.sin(angle1) * radius);
            addCylinderVertex(consumer, pose, x0, bottomY, z0, alpha0);
            addCylinderVertex(consumer, pose, x1, bottomY, z1, alpha1);
            addCylinderVertex(consumer, pose, x1, topY, z1, alpha1);
            addCylinderVertex(consumer, pose, x0, topY, z0, alpha0);
        }
    }

    private static void addVertex(
            VertexConsumer consumer,
            Matrix4fc pose,
            float radius,
            double latitude,
            double longitude,
            int alpha,
            RoadLight edge) {
        double horizontal = Math.cos(latitude) * radius;
        float x = (float) (horizontal * Math.cos(longitude));
        float y = (float) (Math.sin(latitude) * radius);
        float z = (float) (horizontal * Math.sin(longitude));
        consumer.addVertex(pose, x, y, z)
                .setColor(0, 0, 0, edge == null ? alpha : edge.edgeAlpha(longitude, y, MASK_LAYERS))
                .setUv(0.5F, 0.5F)
                .setLight(FULL_BRIGHT_LIGHT);
    }
}
