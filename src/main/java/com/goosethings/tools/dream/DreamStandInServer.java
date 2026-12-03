package com.goosethings.tools.dream;

import com.goosethings.tools.network.GooseToolsPayloads;
import com.goosethings.tools.network.MandatoryHandshake;
import com.goosethings.tools.projection.ProjectionBodyServer;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server authority for viewer-private dream visuals. The server keeps only
 * immutable snapshots and sends client-only RemotePlayer descriptions; it
 * never creates a visible vanilla mannequin for this system.
 */
public final class DreamStandInServer {
    private static final String DEAD_BODY_TAG = "deadbody";
    private static final String PROFESSIONAL_CORPSE_TAG = "ProfessionalKillCorpse";
    private static final String CORPSE_VISIBLE_SCORE = "DreamCorpseVisible";
    private static final String PROF_CORPSE_VISIBLE_SCORE = "DreamProfCorpseVisible";
    private static final int MAX_PLAYER_SEAT = 21;
    private static final int PREPARE_TIMEOUT_TICKS = 40;
    private static final int RETIRE_TICKS = 40;
    private static final int SCENE_HEARTBEAT_TICKS = 20;

    private static final Map<UUID, PlayerSnapshot> SNAPSHOTS = new HashMap<>();
    private static final Map<UUID, PlayerSnapshot> MAP_SNAPSHOTS = new HashMap<>();
    // Per-viewer navigation only; never published as a player or corpse snapshot.
    private record ObserverPosition(ServerLevel level, Vec3 position, float yaw, float pitch) {}
    private static final Map<UUID, ObserverPosition> OBSERVER_POSITIONS = new HashMap<>();
    private static int mapSnapshotGame = -1;
    private static final List<CorpseSnapshot> CORPSES = new ArrayList<>();
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, PlayerSnapshot> PENDING_WAKES = new HashMap<>();
    private static final Map<UUID, RetiringProxy> RETIRING = new HashMap<>();
    private static final Map<UUID, GooseToolsPayloads.DreamSceneS2C> LAST_SCENES =
            new HashMap<>();
    private static final Map<UUID, Integer> LAST_SCENE_SENT_TICKS = new HashMap<>();

    private static long revision;
    private static boolean dirty;

    private DreamStandInServer() {
    }

    public static void register() {
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
                dispatcher.register(Commands.literal("ggdream")
                        .then(Commands.literal("observe").executes(context -> {
                            ServerPlayer player = context.getSource().getPlayerOrException();
                            int result = observe(player);
                            if (result == 0) context.getSource().sendFailure(net.minecraft.network.chat.Component.translatableWithFallback(
                                    "text.dream.spectator.enter_failed", "Observation dreams are only available to spectators during a meeting"));
                            return result;
                        }))
                        .then(Commands.literal("return").executes(context -> returnObserver(context.getSource().getPlayerOrException())))));

        ServerTickEvents.END_SERVER_TICK.register(DreamStandInServer::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            handler.player.removeTag("spectatorDream");
            LAST_SCENES.remove(handler.player.getUUID());
            LAST_SCENE_SENT_TICKS.remove(handler.player.getUUID());
            dirty = true;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            handler.player.removeTag("spectatorDream");
            UUID playerId = handler.player.getUUID();
            OBSERVER_POSITIONS.remove(playerId);
            Session departing = SESSIONS.get(playerId);
            if (departing != null && DreamAvatarServer.active(handler.player))
                SNAPSHOTS.put(playerId, PlayerSnapshot.capture(handler.player));
            SESSIONS.remove(playerId);
            PENDING_WAKES.remove(playerId);
            RETIRING.remove(playerId);
            LAST_SCENES.remove(playerId);
            LAST_SCENE_SENT_TICKS.remove(playerId);
            dirty = true;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clearState());
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("dream")
                .then(Commands.literal("snapshot")
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(context -> snapshot(
                                        context.getSource().getServer(),
                                        EntityArgument.getPlayers(context, "players")))))
                .then(Commands.literal("prepare")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("lucid")
                                        .executes(context -> prepare(
                                                context.getSource().getServer(),
                                                EntityArgument.getPlayer(context, "player"),
                                                DreamType.LUCID)))
                                .then(Commands.literal("raven")
                                        .executes(context -> prepare(
                                                context.getSource().getServer(),
                                                EntityArgument.getPlayer(context, "player"),
                                                DreamType.RAVEN)))))
                .then(Commands.literal("commit")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> commit(
                                        context.getSource().getServer(),
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("cancel")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> cancel(
                                        context.getSource().getServer(),
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("prepare-wake")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> prepareWake(
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("commit-wake")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> commitWake(
                                        context.getSource().getServer(),
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("cancel-wake")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> cancelWake(
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("abandon")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(context -> abandon(
                                        context.getSource().getServer(),
                                        EntityArgument.getPlayer(context, "player")))))
                .then(Commands.literal("cleanup")
                        .executes(context -> cleanup(context.getSource().getServer())));
    }

    private static int snapshot(MinecraftServer server, Iterable<ServerPlayer> players) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.entityTags().contains("ggdTraining") && DreamAvatarServer.active(player)) {
                DreamAvatarServer.end(player);
            }
        }
        clearState();
        int count = 0;
        for (ServerPlayer player : players) {
            SNAPSHOTS.put(player.getUUID(), PlayerSnapshot.capture(player));
            count++;
        }
        MAP_SNAPSHOTS.forEach((uuid, cached) -> {
            if (server.getPlayerList().getPlayer(uuid) == null && MeetingParticipantBridge.living(server, uuid)) {
                SNAPSHOTS.put(uuid, cached);
            }
        });
        snapshotCorpses(server);
        dirty = true;
        syncAll(server);
        return count;
    }

    /** Self-only public command; no role, DLC, task allowance or passenger is required. */
    public static int observe(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        int phase = dummyScore(server, "#MeetingPhase", "ggdSession");
        if (!ObserverDreamPolicy.allowed(player.entityTags(), phase) || !MandatoryHandshake.isVerified(player)
                || SESSIONS.containsKey(player.getUUID()) || DreamAvatarServer.active(player)) return 0;
        PlayerSnapshot destination = SNAPSHOTS.values().stream()
                .sorted(Comparator.comparing(snapshot -> snapshot.playerId)).findFirst().orElse(null);
        ServerLevel level = destination == null ? CORPSES.stream().map(corpse -> corpse.level).findFirst().orElse(null) : destination.level;
        Vec3 position = destination == null ? CORPSES.stream().map(corpse -> corpse.position).findFirst().orElse(null) : destination.position;
        ObserverPosition previous = OBSERVER_POSITIONS.get(player.getUUID());
        float yaw = destination == null ? 0 : destination.yRot, pitch = destination == null ? 0 : destination.xRot;
        if (previous != null && server.getLevel(previous.level.dimension()) == previous.level
                && Double.isFinite(previous.position.lengthSqr())
                && previous.level.getWorldBorder().isWithinBounds(previous.position.x, previous.position.z)) {
            level = previous.level; position = previous.position; yaw = previous.yaw; pitch = previous.pitch;
        }
        if (level == null || position == null) return 0;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(player)
                .withLevel(player.level()).withPosition(player.position()).withSuppressedOutput(), "function ggd:canceltask");
        Session session = new Session(player.getUUID(), DreamType.OBSERVER, ProxySnapshot.capture(player), server.getTickCount(), false);
        SESSIONS.put(player.getUUID(), session);
        if (!DreamAvatarServer.beginObserver(player, level, position, yaw, pitch)) {
            SESSIONS.remove(player.getUUID());return 0;
        }
        player.addTag("spectatorDream");session.active = true;dirty = true;syncAll(server);refreshObserverInventory(player);return 1;
    }

    public static int returnObserver(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.type != DreamType.OBSERVER) return 0;
        boolean present = player.entityTags().contains("spectatorDream") || session != null || DreamAvatarServer.observing(player);
        boolean valid = ObserverDreamPolicy.allowed(player.entityTags(), dummyScore(player.level().getServer(), "#MeetingPhase", "ggdSession"));
        if (valid && DreamAvatarServer.observing(player)) {
            Entity actor = DreamAvatarServer.actor(player);
            if (actor != null) OBSERVER_POSITIONS.put(player.getUUID(), new ObserverPosition(
                    (ServerLevel)actor.level(), actor.position(), actor.getYRot(), actor.getXRot()));
        } else if (!valid) OBSERVER_POSITIONS.remove(player.getUUID());
        player.removeTag("spectatorDream");
        if (session != null) abandon(player.level().getServer(), player);
        else if (DreamAvatarServer.observing(player)) DreamAvatarServer.end(player);
        if (present && !player.hasDisconnected()) refreshObserverInventory(player);
        return present ? 1 : 0;
    }

    private static void refreshObserverInventory(ServerPlayer player) {
        player.level().getServer().getCommands().performPrefixedCommand(player.level().getServer().createCommandSourceStack()
                .withEntity(player).withLevel(player.level()).withPosition(player.position()).withSuppressedOutput(),
                "function ggd:skill/dream/spectator/render_inventory");
    }

    public static boolean observerPrepared(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.type == DreamType.OBSERVER && !session.active
                && ObserverDreamPolicy.allowed(player.entityTags(), dummyScore(player.level().getServer(), "#MeetingPhase", "ggdSession"));
    }

    private static int prepare(MinecraftServer server, ServerPlayer player, DreamType type) {
        PlayerSnapshot destination=SNAPSHOTS.get(player.getUUID());
        if(!readFlag(server, "FullBloodDLC", false) || destination==null || SESSIONS.containsKey(player.getUUID()) || !player.entityTags().contains("inTalk")
                || player.getVehicle()==null) return 0;
        SESSIONS.put(player.getUUID(),new Session(player.getUUID(),type,ProxySnapshot.capture(player),server.getTickCount(),false));
        PENDING_WAKES.remove(player.getUUID());RETIRING.remove(player.getUUID());return 1;
    }

    private static int commit(MinecraftServer server, ServerPlayer player) {
        Session session=SESSIONS.get(player.getUUID());
        if(session==null || DreamAvatarServer.actor(player)==null)return 0;
        session.active=true;dirty=true;syncAll(server);return 1;
    }

    private static int cancel(MinecraftServer server, ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || session.active) {
            return 0;
        }
        SESSIONS.remove(player.getUUID());
        DreamAvatarServer.end(player);
        dirty = true;
        syncAll(server);
        return 1;
    }

    private static int prepareWake(ServerPlayer player) {
        if (!SESSIONS.containsKey(player.getUUID())) {
            return 0;
        }
        PENDING_WAKES.put(player.getUUID(), PlayerSnapshot.capture(player));
        return 1;
    }

    private static int commitWake(MinecraftServer server, ServerPlayer player) {
        PlayerSnapshot wake = PENDING_WAKES.remove(player.getUUID());
        Session session = SESSIONS.remove(player.getUUID());
        if (wake == null || session == null) {
            if (session != null) {
                SESSIONS.put(player.getUUID(), session);
            }
            return 0;
        }
        SNAPSHOTS.put(player.getUUID(), wake);
        RETIRING.remove(player.getUUID());
        dirty = true;
        syncAll(server);
        return 1;
    }

    private static int cancelWake(ServerPlayer player) {
        return PENDING_WAKES.remove(player.getUUID()) == null ? 0 : 1;
    }

    private static int abandon(MinecraftServer server, ServerPlayer player) {
        PENDING_WAKES.remove(player.getUUID());
        RETIRING.remove(player.getUUID());
        Session removed = SESSIONS.remove(player.getUUID());
        if (removed == null) {
            return 0;
        }
        DreamAvatarServer.end(player);
        dirty = true;
        syncAll(server);
        return 1;
    }

    private static int cleanup(MinecraftServer server) {
        int count = SESSIONS.size() + RETIRING.size();
        clearState();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.entityTags().contains("ggdTraining") && DreamAvatarServer.active(player)) {
                DreamAvatarServer.end(player);
            }
        }
        dirty = true;
        syncAll(server);
        return Math.max(1, count);
    }

    private static void tick(MinecraftServer server) {
        boolean changed = false;
        int tick = server.getTickCount();
        int game = dummyScore(server, "#Global", "ggdGameId");
        if (mapSnapshotGame != game) {
            MAP_SNAPSHOTS.clear();
            OBSERVER_POSITIONS.clear();
            mapSnapshotGame = game;
        }
        if (tick % 20 == 0 && dummyScore(server, "#MeetingPhase", "ggdSession") == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.entityTags().contains("gamingGGD") && !player.entityTags().contains("spectator")
                        && !player.entityTags().contains("inTalk") && !player.entityTags().contains("inDream")) {
                    MAP_SNAPSHOTS.put(player.getUUID(), PlayerSnapshot.capture(player));
                }
            }
        }

        OBSERVER_POSITIONS.keySet().removeIf(id -> {
            ServerPlayer viewer = server.getPlayerList().getPlayer(id);
            return viewer == null || !ObserverDreamPolicy.allowed(viewer.entityTags(), dummyScore(server, "#MeetingPhase", "ggdSession"));
        });
        for (Session session : List.copyOf(SESSIONS.values())) {
            ServerPlayer player = server.getPlayerList().getPlayer(session.playerId);
            if (player == null) {
                SESSIONS.remove(session.playerId);
                changed = true;
                continue;
            }
            if (!session.active && tick - session.preparedAt > PREPARE_TIMEOUT_TICKS
                    && !player.entityTags().contains("inDream")) {
                SESSIONS.remove(session.playerId);
                DreamAvatarServer.end(player);
                changed = true;
                continue;
            }
            if (session.type == DreamType.OBSERVER && !ObserverDreamPolicy.valid(player.entityTags(), dummyScore(server, "#MeetingPhase", "ggdSession"))) {
                returnObserver(player);changed = true;continue;
            }
            if (session.active && session.type != DreamType.OBSERVER) {
                updateRemoteProxy(server, player, session);
            }
        }

        for (Map.Entry<UUID, RetiringProxy> entry : List.copyOf(RETIRING.entrySet())) {
            if (tick >= entry.getValue().expiresAt) {
                RETIRING.remove(entry.getKey());
                changed = true;
            }
        }

        dirty |= changed;
        if (dirty || tick % 20 == 0) {
            syncAll(server);
        }
    }

    private static void updateRemoteProxy(
            MinecraftServer server, ServerPlayer player, Session session) {
        Entity avatar = DreamAvatarServer.actor(player);
        if (!(avatar instanceof LivingEntity living)) return;
        float swingProgress = living.isSwinging() ? living.getSwingAnimation(1.0F) : -1.0F;
        boolean newSwing = living.isSwinging()
                && (session.lastSwingProgress < 0.0F || swingProgress < session.lastSwingProgress);
        session.lastSwingProgress = swingProgress;
        if (newSwing) {
            session.swingSequence++;
            LivingEntity.SwingDescription swing = living.getCurrentSwing();
            session.offHand = swing != null && swing.hand() == InteractionHand.OFF_HAND;
        }

        ProxySnapshot next = new ProxySnapshot(session.proxy.playerName, session.proxy.level, session.proxy.position, avatar.getYRot(), avatar.getXRot(), living.yBodyRot, living.getYHeadRot(), normalizePose(avatar.getPose()), session.proxy.equipment);
        boolean transformChanged = !next.sameMotion(session.proxy);
        if (!transformChanged && !newSwing) {
            return;
        }
        session.proxy = next;
        GooseToolsPayloads.DreamMotionS2C payload = new GooseToolsPayloads.DreamMotionS2C(
                namedId("avatar", player.getUUID(), player.getUUID()),
                next.yRot, next.xRot, next.bodyRot, next.headRot, next.pose.name(),
                session.swingSequence, session.offHand);
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            Session viewing = SESSIONS.get(viewer.getUUID());
            if (viewing == null || !viewing.active
                    || !MandatoryHandshake.isVerified(viewer)
                    || !ServerPlayNetworking.canSend(
                            viewer, GooseToolsPayloads.DreamMotionS2C.TYPE)) {
                continue;
            }
            ServerPlayNetworking.send(viewer, payload);
        }
    }

    public static void avatarChanged() { dirty=true; }

    public static void retainAvatarSnapshot(ServerPlayer player) {
        if (SESSIONS.containsKey(player.getUUID()) && DreamAvatarServer.active(player))
            SNAPSHOTS.put(player.getUUID(), PlayerSnapshot.capture(player));
    }

    public static boolean isPrepared(ServerPlayer player, boolean raven) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && !session.active && (session.type == DreamType.RAVEN) == raven
                && readFlag(player.level().getServer(), "FullBloodDLC", false);
    }

    private static void syncAll(MinecraftServer server) {
        long nextRevision = ++revision;
        int tick = server.getTickCount();
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (!MandatoryHandshake.isVerified(viewer)
                    || !ServerPlayNetworking.canSend(viewer, GooseToolsPayloads.DreamSceneS2C.TYPE)) {
                continue;
            }
            GooseToolsPayloads.DreamSceneS2C scene = new GooseToolsPayloads.DreamSceneS2C(
                    nextRevision, buildScene(server, viewer));
            GooseToolsPayloads.DreamSceneS2C previous = LAST_SCENES.get(viewer.getUUID());
            boolean changed = !sameStandIns(previous, scene);
            Integer lastSentTick = LAST_SCENE_SENT_TICKS.get(viewer.getUUID());
            if (!DreamSceneSyncPolicy.shouldSend(
                    changed, tick, lastSentTick, SCENE_HEARTBEAT_TICKS)) {
                continue;
            }
            ServerPlayNetworking.send(viewer, scene);
            LAST_SCENES.put(viewer.getUUID(), scene);
            LAST_SCENE_SENT_TICKS.put(viewer.getUUID(), tick);
        }
        Set<UUID> online = server.getPlayerList().getPlayers().stream()
                .map(ServerPlayer::getUUID).collect(java.util.stream.Collectors.toSet());
        LAST_SCENES.keySet().removeIf(id -> !online.contains(id));
        LAST_SCENE_SENT_TICKS.keySet().removeIf(id -> !online.contains(id));
        dirty = false;
    }

    private static boolean sameStandIns(GooseToolsPayloads.DreamSceneS2C previous,
                                        GooseToolsPayloads.DreamSceneS2C next) {
        return previous != null && previous.standIns().equals(next.standIns());
    }

    private static List<GooseToolsPayloads.DreamStandIn> buildScene(
            MinecraftServer server, ServerPlayer viewer) {
        List<GooseToolsPayloads.DreamStandIn> result = new ArrayList<>();
        List<Session> sessions = SESSIONS.values().stream()
                .sorted(Comparator.comparing(session -> session.playerId))
                .toList();
        appendProjectionAvatars(server, viewer, result);
        Session ownSession = SESSIONS.get(viewer.getUUID());
        if (ownSession == null || !ownSession.active) {
            return List.copyOf(result);
        }

        for (Session session : sessions) {
            ServerPlayer source=server.getPlayerList().getPlayer(session.playerId);
            Entity actor=source==null?null:DreamAvatarServer.actor(source);
            if(actor==null || !session.active || session.type == DreamType.OBSERVER && session != ownSession)continue;
            UUID appearance=ownSession.type==DreamType.LUCID && session.type==DreamType.RAVEN
                    ?viewer.getUUID():session.playerId;
            List<ItemStack> equipment=new ArrayList<>();
            for(EquipmentSlot slot:EquipmentSlot.values())equipment.add(slot.isArmor() && !appearance.equals(session.playerId)
                    ?viewer.getItemBySlot(slot).copy():source.getItemBySlot(slot).copy());
            result.add(new GooseToolsPayloads.DreamStandIn(namedId("avatar",session.playerId,session.playerId),
                    session.playerId,appearance,source.getGameProfile().name(),actor.level().dimension().identifier().toString(),
                    GooseToolsPayloads.DreamStandIn.LIVE_AVATAR,false,actor.isPassenger(),actor.getX(),actor.getY(),actor.getZ(),
                    actor.getYRot(),actor.getXRot(),actor.getYRot(),actor.getYRot(),actor.getPose().name(),List.copyOf(equipment)));
        }

        SNAPSHOTS.values().stream()
                .sorted(Comparator.comparing(snapshot -> snapshot.playerId))
                .filter(snapshot -> ownSession.type == DreamType.OBSERVER || !snapshot.playerId.equals(viewer.getUUID()))
                .filter(snapshot -> ownSession.type == DreamType.OBSERVER
                        // Keep ordinary map evidence, but never duplicate an actual live dreamer.
                        // Preparing/cancelled sessions without a live avatar retain their snapshot.
                        ? result.stream().noneMatch(body -> body.kind() == GooseToolsPayloads.DreamStandIn.LIVE_AVATAR
                                && !body.sourcePlayerId().equals(viewer.getUUID())
                                && body.sourcePlayerId().equals(snapshot.playerId))
                        : !SESSIONS.containsKey(snapshot.playerId))
                .filter(snapshot -> ownSession.type == DreamType.OBSERVER || MeetingParticipantBridge.living(server, snapshot.playerId))
                .map(snapshot -> mapBody(viewer, ownSession.type, snapshot))
                .forEach(result::add);

        if (ownSession.type == DreamType.OBSERVER || readFlag(server, CORPSE_VISIBLE_SCORE, true)) {
            boolean showProfessional = ownSession.type == DreamType.OBSERVER || readFlag(server, PROF_CORPSE_VISIBLE_SCORE, false);
            CORPSES.stream()
                    .filter(corpse -> !corpse.professional || showProfessional)
                    .sorted(Comparator.comparing(corpse -> corpse.sourceId))
                    .map(corpse -> dreamCorpse(viewer, ownSession.type, corpse))
                    .forEach(result::add);
        }
        return List.copyOf(result);
    }

    private static void appendProjectionAvatars(MinecraftServer server, ServerPlayer viewer,
                                                List<GooseToolsPayloads.DreamStandIn> result) {
        int viewerKind = DreamAvatarServer.projectionKind(viewer);
        for (ServerPlayer source : server.getPlayerList().getPlayers()) {
            if (!ProjectionBodyServer.isRetained(source)) continue;
            int kind = DreamAvatarServer.projectionKind(source);
            // Keep Astral and Esper's remote avatars private from each other.
            if ((viewerKind == GooseToolsPayloads.ProjectionBody.ASTRAL && kind == GooseToolsPayloads.ProjectionBody.ESPER)
                    || (viewerKind == GooseToolsPayloads.ProjectionBody.ESPER && kind == GooseToolsPayloads.ProjectionBody.ASTRAL)) {
                continue;
            }
            boolean owner = source == viewer;
            UUID targetId = DreamAvatarServer.projectionTarget(source);
            boolean controlledViewer = kind == GooseToolsPayloads.ProjectionBody.MIME
                    && viewer.getUUID().equals(targetId)
                    && com.goosethings.tools.mime.MimeControlSync.followsBody(viewer);
            boolean hiddenAudience = viewer.entityTags().contains("spectator")
                    || viewerKind == GooseToolsPayloads.ProjectionBody.ASTRAL
                    || viewerKind == GooseToolsPayloads.ProjectionBody.ESPER
                    || viewerKind == GooseToolsPayloads.ProjectionBody.MIME;
            // Sniper has a private scope; Mime's target already owns the public controlled body.
            if (!owner && !controlledViewer && (kind == GooseToolsPayloads.ProjectionBody.SNIPER
                    || kind == GooseToolsPayloads.ProjectionBody.MIME || !hiddenAudience)) continue;
            Entity actor = DreamAvatarServer.actor(source);
            if (actor == null) continue;
            ServerPlayer appearance = kind == GooseToolsPayloads.ProjectionBody.MIME && targetId != null
                    ? server.getPlayerList().getPlayer(targetId) : source;
            if (appearance == null) appearance = source;
            if (viewerKind == GooseToolsPayloads.ProjectionBody.ASTRAL && !owner) appearance = viewer;
            List<ItemStack> equipment = new ArrayList<>();
            for (EquipmentSlot slot : EquipmentSlot.values()) equipment.add(appearance.getItemBySlot(slot).copy());
            result.add(new GooseToolsPayloads.DreamStandIn(namedId("avatar", source.getUUID(), source.getUUID()),
                    source.getUUID(), appearance.getUUID(), source.getGameProfile().name(),
                    actor.level().dimension().identifier().toString(), GooseToolsPayloads.DreamStandIn.LIVE_AVATAR,
                    false, actor.isPassenger(), actor.getX(), actor.getY(), actor.getZ(), actor.getYRot(),
                    actor.getXRot(), actor.getYRot(), actor.getYRot(), actor.getPose().name(), List.copyOf(equipment)));
        }
    }

    private static GooseToolsPayloads.DreamStandIn meetingStandIn(
            UUID playerId, ProxySnapshot proxy, boolean retiring) {
        return standIn(
                meetingFakeId(playerId), playerId, playerId, proxy.playerName,
                proxy.level, GooseToolsPayloads.DreamStandIn.MEETING_PROXY, retiring,
                proxy.position, proxy.yRot, proxy.xRot, proxy.bodyRot, proxy.headRot,
                proxy.pose, proxy.equipment);
    }

    private static GooseToolsPayloads.DreamStandIn mapBody(
            ServerPlayer viewer, DreamType type, PlayerSnapshot snapshot) {
        boolean lucid = type == DreamType.LUCID;
        UUID appearanceId = lucid ? viewer.getUUID() : snapshot.playerId;
        List<ItemStack> equipment = lucid
                ? viewerArmour(snapshot.equipment, viewer) : snapshot.equipment;
        var body = standIn(
                privateFakeId(viewer.getUUID(), snapshot.playerId, "body"),
                snapshot.playerId, appearanceId, snapshot.playerName,
                snapshot.level, GooseToolsPayloads.DreamStandIn.MAP_BODY, false,
                snapshot.position, snapshot.yRot, snapshot.xRot,
                snapshot.bodyRot, snapshot.headRot, snapshot.pose, equipment);
        // Never transmit hidden identities to living dream roles. Read settings every scene sync.
        MinecraftServer server = viewer.level().getServer();
        if (type != DreamType.OBSERVER || !ObserverDreamPolicy.valid(viewer.entityTags(),
                dummyScore(server, "#MeetingPhase", "ggdSession"))
                || !readFlag(server, "FullBloodDLC", false)
                || !readFlag(server, "DLCRoleVisible", false)
                || !readFlag(server, "DLCGlowByFaction", false)) return body;
        var role = server.getCommandStorage().get(net.minecraft.resources.Identifier.parse("ggd:role"))
                .getCompoundOrEmpty(snapshot.seatTag);
        if (role.contains("UUID")) {
            var owner = net.minecraft.core.UUIDUtil.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, role.get("UUID")).result();
            if (owner.isEmpty() || !owner.get().equals(snapshot.playerId)) return body;
        }
        String faction = role.getStringOr("faction", ""), name = role.getStringOr("role", "");
        String key = "role." + faction + "." + name;
        if (key.length() > 128 || !faction.matches("[a-z0-9_]+") || !name.matches("[a-z0-9_]+")) return body;
        String colour = role.getStringOr("color", "#FFFFFF");
        int rgb = colour.matches("#[0-9a-fA-F]{6}") ? Integer.parseInt(colour.substring(1), 16) : 0xffffff;
        return body.withObserverRole(key, rgb);
    }

    private static GooseToolsPayloads.DreamStandIn dreamCorpse(
            ServerPlayer viewer, DreamType type, CorpseSnapshot corpse) {
        boolean lucid = type == DreamType.LUCID;
        UUID appearanceId = lucid ? viewer.getUUID() : corpse.sourceId;
        List<ItemStack> equipment = lucid
                ? viewerArmour(corpse.equipment, viewer) : corpse.equipment;
        return standIn(
                privateFakeId(viewer.getUUID(), corpse.sourceId, "corpse"),
                corpse.sourceId, appearanceId, corpse.playerName,
                corpse.level, GooseToolsPayloads.DreamStandIn.DREAM_CORPSE, false,
                corpse.position, corpse.yRot, corpse.xRot,
                corpse.bodyRot, corpse.headRot, Pose.SLEEPING, equipment);
    }

    private static GooseToolsPayloads.DreamStandIn standIn(
            UUID fakeId, UUID sourceId, UUID appearanceId, String playerName,
            ServerLevel level, int kind, boolean retiring, Vec3 position,
            float yRot, float xRot, float bodyRot, float headRot, Pose pose,
            List<ItemStack> equipment) {
        return new GooseToolsPayloads.DreamStandIn(
                fakeId, sourceId, appearanceId, playerName,
                level.dimension().identifier().toString(), kind, retiring, false,
                position.x, position.y, position.z,
                yRot, xRot, bodyRot, headRot, pose.name(), copyEquipment(equipment));
    }

    private static UUID meetingFakeId(UUID playerId) {
        return namedId("meeting", playerId, playerId);
    }

    private static UUID privateFakeId(UUID viewerId, UUID sourceId, String kind) {
        return namedId(kind, viewerId, sourceId);
    }

    private static UUID namedId(String kind, UUID first, UUID second) {
        String value = "goosetools:dream:" + kind + ':' + first + ':' + second;
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
    }

    private static void snapshotCorpses(MinecraftServer server) {
        CORPSES.clear();
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof Mannequin mannequin)
                        || !entity.entityTags().contains(DEAD_BODY_TAG)) {
                    continue;
                }
                GameProfile profile;
                try {
                    profile = mannequin.getProfile().partialProfile();
                } catch (RuntimeException exception) {
                    continue;
                }
                if (profile == null || profile.id() == null) {
                    continue;
                }
                CORPSES.add(new CorpseSnapshot(
                        profile.id(), profile.name(), level, mannequin.position(),
                        mannequin.getYRot(), mannequin.getXRot(), mannequin.yBodyRot,
                        mannequin.getYHeadRot(), captureEquipment(mannequin),
                        mannequin.entityTags().contains(PROFESSIONAL_CORPSE_TAG)));
            }
        }
    }

    private static List<ItemStack> captureEquipment(LivingEntity entity) {
        List<ItemStack> equipment = new ArrayList<>(EquipmentSlot.values().length);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = slot.isArmor() ? entity.getItemBySlot(slot).copy() : ItemStack.EMPTY;
            equipment.add(stack);
        }
        return List.copyOf(equipment);
    }

    private static List<ItemStack> viewerArmour(
            List<ItemStack> source, ServerPlayer viewer) {
        List<ItemStack> equipment = new ArrayList<>(EquipmentSlot.values().length);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = slot.isArmor()
                    ? viewer.getItemBySlot(slot).copy()
                    : source.get(slot.ordinal()).copy();
            equipment.add(stack);
        }
        return List.copyOf(equipment);
    }

    private static List<ItemStack> copyEquipment(List<ItemStack> source) {
        List<ItemStack> result = new ArrayList<>(source.size());
        for (ItemStack stack : source) {
            result.add(stack.copy());
        }
        return List.copyOf(result);
    }

    private static boolean readFlag(MinecraftServer server, String holder, boolean fallback) {
        Objective objective = server.getScoreboard().getObjective("ggdadv");
        if (objective == null) {
            return fallback;
        }
        ReadOnlyScoreInfo score = server.getScoreboard().getPlayerScoreInfo(
                ScoreHolder.forNameOnly(holder), objective);
        return score == null ? fallback : score.value() == 1;
    }

    private static Pose normalizePose(Pose pose) {
        return switch (pose) {
            case CROUCHING, SWIMMING, FALL_FLYING, SLEEPING, STANDING -> pose;
            case SPIN_ATTACK -> Pose.FALL_FLYING;
            default -> Pose.STANDING;
        };
    }

    private static String seatTag(ServerPlayer player) {
        for (int seat = 1; seat <= MAX_PLAYER_SEAT; seat++) {
            if (player.entityTags().contains("p" + seat)) {
                return "p" + seat;
            }
        }
        return "unknown";
    }

    private static void clearState() {
        OBSERVER_POSITIONS.clear();
        SNAPSHOTS.clear();
        CORPSES.clear();
        SESSIONS.clear();
        PENDING_WAKES.clear();
        RETIRING.clear();
        LAST_SCENES.clear();
        LAST_SCENE_SENT_TICKS.clear();
    }

    private enum DreamType {
        LUCID,
        RAVEN,
        OBSERVER
    }

    private static int dummyScore(MinecraftServer server, String holder, String name) {
        Objective objective = server.getScoreboard().getObjective(name);
        ReadOnlyScoreInfo info = objective == null ? null : server.getScoreboard()
                .getPlayerScoreInfo(ScoreHolder.forNameOnly(holder), objective);
        return info == null ? -1 : info.value();
    }

    private record PlayerSnapshot(
            UUID playerId,
            String playerName,
            ServerLevel level,
            Vec3 position,
            float yRot,
            float xRot,
            float bodyRot,
            float headRot,
            Pose pose,
            List<ItemStack> equipment,
            String seatTag) {
        private static PlayerSnapshot capture(ServerPlayer player) {
            return new PlayerSnapshot(
                    player.getUUID(), player.getGameProfile().name(),
                    DreamAvatarServer.actor(player)==null?player.level():(ServerLevel)DreamAvatarServer.actor(player).level(),
                    DreamAvatarServer.actor(player)==null?player.position():DreamAvatarServer.actor(player).position(),
                    DreamAvatarServer.actor(player)==null?player.getYRot():DreamAvatarServer.actor(player).getYRot(),
                    DreamAvatarServer.actor(player)==null?player.getXRot():DreamAvatarServer.actor(player).getXRot(),
                    DreamAvatarServer.actor(player)==null?player.yBodyRot:DreamAvatarServer.actor(player).getYRot(),
                    DreamAvatarServer.actor(player)==null?player.getYHeadRot():DreamAvatarServer.actor(player).getYRot(),
                    normalizePose(DreamAvatarServer.actor(player)==null?player.getPose():DreamAvatarServer.actor(player).getPose()),
                    captureEquipment(player), DreamStandInServer.seatTag(player));
        }
    }

    private record CorpseSnapshot(
            UUID sourceId,
            String playerName,
            ServerLevel level,
            Vec3 position,
            float yRot,
            float xRot,
            float bodyRot,
            float headRot,
            List<ItemStack> equipment,
            boolean professional) {
    }

    private static final class ProxySnapshot {
        private final String playerName;
        private final ServerLevel level;
        private final Vec3 position;
        private final float yRot;
        private final float xRot;
        private final float bodyRot;
        private final float headRot;
        private final Pose pose;
        private final List<ItemStack> equipment;

        private ProxySnapshot(String playerName, ServerLevel level, Vec3 position,
                              float yRot, float xRot, float bodyRot, float headRot,
                              Pose pose, List<ItemStack> equipment) {
            this.playerName = playerName;
            this.level = level;
            this.position = position;
            this.yRot = yRot;
            this.xRot = xRot;
            this.bodyRot = bodyRot;
            this.headRot = headRot;
            this.pose = pose;
            this.equipment = equipment;
        }

        private static ProxySnapshot capture(ServerPlayer player) {
            return new ProxySnapshot(
                    player.getGameProfile().name(), player.level(), player.position(),
                    player.getYRot(), player.getXRot(), player.yBodyRot,
                    player.getYHeadRot(), normalizePose(player.getPose()),
                    captureEquipment(player));
        }

        private ProxySnapshot withMotion(ServerPlayer player) {
            return new ProxySnapshot(
                    playerName, level, position, player.getYRot(), player.getXRot(),
                    player.yBodyRot, player.getYHeadRot(), normalizePose(player.getPose()),
                    equipment);
        }

        private boolean sameMotion(ProxySnapshot other) {
            return Float.compare(yRot, other.yRot) == 0
                    && Float.compare(xRot, other.xRot) == 0
                    && Float.compare(bodyRot, other.bodyRot) == 0
                    && Float.compare(headRot, other.headRot) == 0
                    && pose == other.pose;
        }
    }

    private static final class Session {
        private final UUID playerId;
        private final DreamType type;
        private final int preparedAt;
        private ProxySnapshot proxy;
        private boolean active;
        private float lastSwingProgress = -1.0F;
        private int swingSequence;
        private boolean offHand;

        private Session(UUID playerId, DreamType type, ProxySnapshot proxy,
                        int preparedAt, boolean active) {
            this.playerId = playerId;
            this.type = type;
            this.proxy = proxy;
            this.preparedAt = preparedAt;
            this.active = active;
        }
    }

    private record RetiringProxy(ProxySnapshot proxy, int expiresAt) {
    }
}
