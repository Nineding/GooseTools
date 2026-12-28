package com.goosethings.tools.client;

import com.goosethings.tools.GooseTools;
import com.goosethings.tools.client.hud.BroadcastHud;
import com.goosethings.tools.client.hud.MeetingAlertHud;
import com.goosethings.tools.client.vision.VisionFogState;
import com.goosethings.tools.client.vision.BirdwatcherClientState;
import com.goosethings.tools.client.vision.WitchDoctorTargetClient;
import com.goosethings.tools.client.vision.BlackoutAssistClient;
import com.goosethings.tools.client.vision.BlackoutSettingsScreen;
import com.goosethings.tools.client.presence.GamePresenceClient;
import com.goosethings.tools.network.GooseToolsPayloads;
import com.goosethings.tools.network.ClientModListPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;

/** Client half of the required protocol/version handshake. */
public final class ClientHandshake {
    private ClientHandshake() {
    }

    public static void register() {
        ClientConfigurationNetworking.registerGlobalReceiver(ClientModListPayloads.Request.TYPE, (payload, context) -> {
            context.client().execute(() -> checkServerVersion(payload.serverVersion(), payload.protocol()));
            var modIds = FabricLoader.getInstance().getAllMods().stream()
                    .map(mod -> mod.getMetadata().getId()).sorted().toList();
            context.responseSender().sendPacket(new ClientModListPayloads.Report(payload.nonce(), modIds));
        });
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.HelloS2C.TYPE, (payload, context) -> {
            network.goose.manhunt.catalog.CatalogClient.gooseHandshake(context);
            context.client().execute(() -> checkServerVersion(payload.version(), payload.protocol()));
            context.responseSender().sendPacket(new GooseToolsPayloads.HelloC2S(
                    GooseTools.PROTOCOL_VERSION,
                    GooseTools.VERSION,
                    FabricLoader.getInstance().getModContainer("sound_physics_remastered")
                            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("")));
            if (payload.protocol() != GooseTools.PROTOCOL_VERSION) {
                GooseTools.LOGGER.warn(
                        "Server GooseTools protocol is {}, client protocol is {} (server mod {})",
                        payload.protocol(),
                        GooseTools.PROTOCOL_VERSION,
                        payload.version());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.BroadcastHudS2C.TYPE, (payload, context) ->
                context.client().execute(() -> BroadcastHud.apply(payload.active(), payload.speakerUuid())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.MeetingAlertS2C.TYPE, (payload, context) ->
                context.client().execute(() -> MeetingAlertHud.apply(payload)));
        ClientPlayNetworking.registerGlobalReceiver(com.goosethings.tools.intro.RoleIntroPayload.TYPE, (payload, context) ->
                context.client().execute(() -> com.goosethings.tools.client.hud.RoleIntroScreen.apply(payload)));
        ClientPlayNetworking.registerGlobalReceiver(com.goosethings.tools.intro.PresentationBlackoutPayload.TYPE, (payload, context) ->
                context.client().execute(() -> com.goosethings.tools.client.hud.PresentationBlackoutScreen.apply(payload.active())));
        ClientPlayNetworking.registerGlobalReceiver(com.goosethings.tools.intro.PresentationFadePayload.TYPE, (payload, context) ->
                context.client().execute(() -> com.goosethings.tools.client.hud.PresentationBlackoutScreen.apply(payload.active(), true)));
        ClientPlayNetworking.registerGlobalReceiver(com.goosethings.tools.result.MatchResultPayload.TYPE, (payload, context) ->
                context.client().execute(() -> com.goosethings.tools.client.hud.MatchResultScreen.apply(payload)));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.VisionStateS2C.TYPE, (payload, context) ->
                context.client().execute(() -> VisionFogState.apply(
                        payload.active(),
                        payload.clearRadius(),
                        payload.fullFogRadius(),
                        payload.horizontalCylinder())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.BirdwatcherStateS2C.TYPE, (payload, context) ->
                context.client().execute(() -> BirdwatcherClientState.apply(
                        payload.active(), payload.limitedVision())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.WitchDoctorTargetS2C.TYPE, (payload, context) ->
                context.client().execute(() -> WitchDoctorTargetClient.apply(
                        payload.active(), payload.targetUuid(), payload.highlighted())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.BlackoutAssistStateS2C.TYPE, (payload, context) ->
                context.client().execute(() -> BlackoutAssistClient.apply(
                        payload.blackoutActive(), payload.eligible(), payload.inLobby())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.GamePresenceStateS2C.TYPE, (payload, context) ->
                context.client().execute(() -> GamePresenceClient.apply(
                        payload.phaseCode(), payload.mapId())));
        ClientPlayNetworking.registerGlobalReceiver(GooseToolsPayloads.OpenClientSettingsS2C.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreenAndShow(
                        new BlackoutSettingsScreen(context.client().gui.screen()))));
    }

    private static void checkServerVersion(String version, int protocol) {
        try {
            com.goosethings.tools.client.update.AutoUpdateManager.onServerVersion(version, protocol);
        } catch (IllegalArgumentException invalidVersion) {
            GooseTools.LOGGER.warn("Server requested an unsupported GooseTools update version");
        }
    }
}
