package com.goosethings.tools.client.vision;

/** A short, downward-facing extension of the terrain mask, independent of entity visibility. */
record RoadLight(double heading, float transmission, float reach) {
    static final int FADE_LAYERS = 3;
    static final float NORMAL_REACH = 3.0F;
    static final float BOTTOM = -3.25F;
    static final float FLOOR = -1.75F;
    static final float WALL = -0.60F;
    private static final double INNER = Math.cos(Math.toRadians(25));
    private static final double OUTER = Math.cos(Math.toRadians(50));

    static boolean enabled(boolean shaders, boolean birdwatcher, boolean zeroRange, float strength) {
        // Keep the original time-based fades into and out of meetings and skills.
        return shaders && !birdwatcher && !zeroRange && strength >= 1.0F;
    }

    static RoadLight forView(boolean shaders, boolean birdwatcher, boolean zeroRange,
            VisionFogState.MaskParameters mask, float yaw) {
        if (!enabled(shaders, birdwatcher, zeroRange, mask.strength())) {
            return null;
        }
        double heading = Math.toRadians(yaw + 90.0);
        return mask.horizontalCylinder()
                ? new RoadLight(heading, 0.02F, 1.0F)
                : new RoadLight(heading, 0.05F, NORMAL_REACH);
    }

    int edgeAlpha(double longitude, float y, int maskLayers) {
        if (y >= 0 || y <= BOTTOM) {
            return 255;
        }
        double forward = Math.clamp((Math.cos(longitude - heading) - OUTER) / (INNER - OUTER), 0.0, 1.0);
        double vertical = Math.min(1.0, Math.min(y / WALL, (y - BOTTOM) / (FLOOR - BOTTOM)));
        // The unchanged inner layers already leave only 1 / maskLayers of the scene.
        double pass = transmission * maskLayers * forward * vertical;
        return (int) Math.round(255 * (1.0 - Math.min(1.0, pass)));
    }
}
