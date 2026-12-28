package com.goosethings.tools.client.vision;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoadLightTest {
    private static final int LAYERS = 12;
    private static final VisionFogState.MaskParameters NORMAL =
            new VisionFogState.MaskParameters(1, 12, 16, false);
    private static final VisionFogState.MaskParameters BLACKOUT =
            new VisionFogState.MaskParameters(1, 1, 2, true);

    @Test
    void requiresActiveShadersAndSettledOrdinaryOrBlackoutVision() {
        for (var mask : new VisionFogState.MaskParameters[]{NORMAL, BLACKOUT}) {
            assertNull(RoadLight.forView(false, false, false, mask, 0));
            assertNull(RoadLight.forView(true, true, false, mask, 0));
            assertNull(RoadLight.forView(true, false, true, mask, 0));
            var transition = new VisionFogState.MaskParameters(0.9F,
                    mask.clearRadius(), mask.fullFogRadius(), mask.horizontalCylinder());
            assertNull(RoadLight.forView(true, false, false, transition, 0));
        }
    }

    @Test
    void followsYawAndFadesToOpaqueAtSidesAndAboveGroundBand() {
        for (float yaw : new float[]{0, 90, 180, -90, 360}) {
            var light = RoadLight.forView(true, false, false, NORMAL, yaw);
            double forward = Math.toRadians(yaw + 90);
            int centre = light.edgeAlpha(forward, -1.6F, LAYERS);
            int side = light.edgeAlpha(forward + Math.toRadians(40), -1.6F, LAYERS);
            assertTrue(centre < side && side < 255);
            assertEquals(255, light.edgeAlpha(forward - Math.toRadians(55), -1.6F, LAYERS));
            assertEquals(255, light.edgeAlpha(forward + Math.PI, -1.6F, LAYERS));
            assertEquals(255, light.edgeAlpha(forward, 0, LAYERS));
            assertEquals(255, light.edgeAlpha(forward, -4, LAYERS));
            assertTrue(centre < light.edgeAlpha(forward, -0.3F, LAYERS));
        }
    }

    @Test
    void accumulatedEightBitAlphaBoundsTheLeakAndClosesTheFarEdge() {
        checkTransmission(NORMAL, 0.05, 19);
        checkTransmission(BLACKOUT, 0.02, 3);
    }

    private static void checkTransmission(VisionFogState.MaskParameters mask, double peak, int end) {
        var light = RoadLight.forView(true, false, false, mask, 0);
        assertEquals(end, mask.fullFogRadius() + light.reach());
        double remaining = 1;
        for (int i = 1; i < LAYERS; i++) {
            remaining *= 1.0 - Math.round(RadialFogMaskMath.layerAlpha(1, i, LAYERS) * 255) / 255.0;
        }
        remaining *= 1.0 - light.edgeAlpha(Math.PI / 2, -1.6F, LAYERS) / 255.0;
        assertEquals(peak, remaining, 0.001);
        for (int i = 1; i <= RoadLight.FADE_LAYERS; i++) {
            double before = remaining;
            float alpha = RadialFogMaskMath.layerAlpha(1, i, RoadLight.FADE_LAYERS);
            remaining *= 1.0 - Math.round(alpha * 255) / 255.0;
            assertTrue(remaining < before);
        }
        assertEquals(0.0, remaining);
    }
}
