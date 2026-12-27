package com.goosethings.tools.client;

import com.goosethings.tools.GooseTools;
import com.goosethings.tools.client.animation.PlayerArmAnimationContinuity;
import com.goosethings.tools.client.ai.AiReportClient;
import com.goosethings.tools.client.ai.AiDebugTraceClient;
import com.goosethings.tools.client.ai.AiProgressHud;
import com.goosethings.tools.client.ai.AiReviewFlowClient;
import com.goosethings.tools.client.hud.BroadcastHud;
import com.goosethings.tools.client.hud.MeetingAlertHud;
import com.goosethings.tools.client.dream.DreamStandInClient;
import com.goosethings.tools.client.projection.ProjectionBodyClient;
import com.goosethings.tools.client.vision.VisionFogState;
import com.goosethings.tools.client.vision.BirdwatcherClientState;
import com.goosethings.tools.client.vision.WitchDoctorTargetClient;
import com.goosethings.tools.client.vision.BlackoutAssistClient;
import com.goosethings.tools.client.vision.BlackoutWallGuide;
import com.goosethings.tools.client.shader.RecommendedShaderManager;
import com.goosethings.tools.client.shader.RestartGuard;
import com.goosethings.tools.client.nametag.NameTagClientState;
import com.goosethings.tools.client.nametag.NameTagRenderer;
import com.goosethings.tools.client.marker.PlayerMarkerItemDecorator;
import com.goosethings.tools.client.noclip.AdventureNoClipClient;
import com.goosethings.tools.client.noclip.ForcedFlightClient;
import com.goosethings.tools.client.presence.GamePresenceClient;
import com.goosethings.tools.xaero.GgdXaeroMapClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;

public final class GooseToolsClient implements ClientModInitializer {
    private static final ClientWebManager WEB_MANAGER = new ClientWebManager();
    private static final AiReportClient AI_REPORT = new AiReportClient();
    private static final AiDebugTraceClient AI_DEBUG_TRACE = new AiDebugTraceClient();

    @Override
    public void onInitializeClient() {
        com.goosethings.tools.client.menu.TitleMovie.register();
        com.goosethings.tools.client.broodkeeper.BroodkeeperChickRenderer.register();
        com.goosethings.tools.client.fairplay.ClientFairPlayGuard.register();
        com.goosethings.tools.client.animation.ResultOutlinePipeline.bootstrap();
        com.goosethings.tools.client.input.GuiMovementGuard.register();
        RestartGuard.register();
        GamePresenceClient.register();
        com.goosethings.tools.client.regions.RegionClient.register();
        com.goosethings.tools.client.ambience.ChapelAmbienceClient.register();
        com.goosethings.tools.client.outfit.OutfitClient.register();
        ClientClickActions.register();
        ClientHandshake.register();
        com.goosethings.tools.client.appearance.SkinPreviewClient.register();
        com.goosethings.tools.client.task.TaskClient.register();
        com.goosethings.tools.client.game.GameClient.register();
        com.goosethings.tools.client.gomoku.GomokuClient.register();
        AdventureNoClipClient.register();
        ForcedFlightClient.register();
        MeetingAlertHud.register();
        com.goosethings.tools.client.hud.RoleIntroScreen.register();
        com.goosethings.tools.client.hud.PostgameSummaryScreen.register();
        DreamStandInClient.register();
        com.goosethings.tools.client.dream.DreamAvatarClient.register();
        ProjectionBodyClient.register();
        com.goosethings.tools.client.mime.MimeControlClient.register();
        com.goosethings.tools.client.mime.MimeControllerViewClient.register();
        com.goosethings.tools.client.camera.CameraClient.register();
        ClientTaskMarkers.register();
        PlayerArmAnimationContinuity.register();
        com.goosethings.tools.client.swordman.SwordmanClient.register();
        com.goosethings.tools.client.swordman.SakuraIaidoClient.register();
        VisionFogState.register();
        BlackoutAssistClient.register();
        BlackoutWallGuide.register();
        BirdwatcherClientState.register();
        WitchDoctorTargetClient.register();
        NameTagClientState.register();
        com.goosethings.tools.client.spectator.SpectatorGlowClient.register();
        NameTagRenderer.register();
        PlayerMarkerItemDecorator.register();
        WEB_MANAGER.register();
        AI_REPORT.register();
        AI_DEBUG_TRACE.register();
        AiReviewFlowClient.register();
        com.goosethings.tools.client.ai.AiSummaryClient.register();
        GooseToolsClientCommands.register(WEB_MANAGER, AI_REPORT);
        new GgdXaeroMapClient().onInitializeClient();
        RecommendedShaderManager.register();
        com.goosethings.tools.client.update.AutoUpdateManager.register();
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(GooseTools.MOD_ID, "broadcast_hud"),
                graphics -> BroadcastHud.render(graphics));
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(GooseTools.MOD_ID, "ai_progress_hud"),
                graphics -> AiProgressHud.render(graphics));
        GooseTools.LOGGER.info(
                "GooseTools client initialized (Web UI + Xaero + stand-in visual continuity)");
    }
}
