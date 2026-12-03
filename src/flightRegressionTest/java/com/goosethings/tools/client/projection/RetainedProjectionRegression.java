package com.goosethings.tools.client.projection;

import com.goosethings.tools.GooseTools;
import com.goosethings.tools.client.dream.DreamAvatarClient;
import com.goosethings.tools.client.dream.DreamTestLatency;
import com.goosethings.tools.client.dream.DreamTcpFixture;
import com.goosethings.tools.client.nametag.NameTagClientState;
import com.goosethings.tools.client.nametag.NameTagRenderer;
import com.goosethings.tools.dream.DreamAvatarServer;
import com.goosethings.tools.dream.DreamSpatialContext;
import com.goosethings.tools.dream.DreamStandInServer;
import com.goosethings.tools.network.MandatoryHandshake;
import com.goosethings.tools.network.GooseToolsPayloads;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import com.goosethings.tools.projection.ProjectionBodyServer;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Actual datapack entry points, real remote-player tracking, and the local owner's native body render. */
public final class RetainedProjectionRegression implements ClientModInitializer {
    public static boolean suspendBodyTicks;
    public static boolean countMimeInputPackets;
    public static int mimeInputPackets;
    private static final String[] ROLES = {"astral", "sniper", "esper", "mime"};
    private static final String[] TAGS = {"Astral", "Sniper", "Esper", "Mime"};
    private boolean opened, initialized, finished;
    private int ticks, scenario, stage, checks, ownerBodyFrames, extractionFrames, renderWaits, sourceId;
    private UUID fakeId;
    private CompletableFuture<?> pending;
    private Vec3 entry;
    private boolean ownerView;
    private String lastRender = "none";
    private Entity movementCamera;
    private Vec3 movementStart, previousCameraPosition;
    private int movementSamples;
    private UUID walkerId;
    private int walkerEntityId, walkingFrames, bodyWalkingFrames;
    private Entity trackedWalker;
    private String idleAnimationError;
    private Vec3 ownBodyStart, previousOwnBody;
    private int ownBodyLerpFrames, ownBodyWalkFrames, victimControllerFrames;
    private float previousOwnBodyYaw;
    private double cameraTravel, ownBodyTravel;
    private boolean mimeInputTested, mimeRecoveryAttack;
    private int mimeRecoveryEntityId;
    public static boolean collectMovementEffects;
    public static int sprintParticles, stepSounds;
    public static volatile boolean countCorrections;
    public static final java.util.concurrent.atomic.AtomicInteger corrections = new java.util.concurrent.atomic.AtomicInteger();

    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("goosetools.retainedProjectionRegression")) return;
        DreamTestLatency.register();
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            suspendBodyTicks=ownerView && (stage==1 || stage==4 && (scenario%4!=3 || ticks<10));
            if(ownerView && stage==4 && scenario%4==3 && ticks==12)
                DreamAvatarClient.turn(180/.15,-40/.15);
            boolean moving=ownerView && ticks<20 && (stage==4 && scenario%4!=2
                    || stage==1 && (scenario%4==0 || scenario%4==1));
            mc.options.keyUp.setDown(moving);
            mc.options.keyDown.setDown(false);mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);mc.options.keySprint.setDown(false);
            mc.options.keyShift.setDown(!ownerView && scenario==7 && (stage==4 || stage==5));
        });
        var checkPhase=net.minecraft.resources.Identifier.fromNamespaceAndPath("goosetools_flight_test","after_projection");
        ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE,checkPhase);
        ClientTickEvents.END_CLIENT_TICK.register(checkPhase,this::tick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerPlayer fake=fakeId==null?null:server.getPlayerList().getPlayer(fakeId);
            // This observer has no real network connection to drive ServerPlayer.doTick().
            // Run vanilla equipment detection so changing its role also updates tracked clients.
            if(fake!=null)fake.doTick();
            ServerPlayer walker=walkerId==null?null:server.getPlayerList().getPlayer(walkerId);
            if(walker!=null) {
                int phase=server.getTickCount()%160;
                walker.absSnapTo(12.5+.1*Math.min(phase,160-phase),81,4.5,90,0);
                walker.doTick();
            }
            if(!ownerView && scenario==7 && stage==4 && fake!=null) {
                Entity actor=DreamAvatarServer.actor(fake);
                if(actor!=null) {
                    DreamAvatarServer.move(fake,fake.level(),actor.position().add(.12,0,0),90,0);
                    com.goosethings.tools.dream.DreamStandInServer.avatarChanged();
                }
            }
            if(ownerView && stage==4 && scenario%4==2 && fake!=null)
                fake.teleportTo(fake.level(),fake.getX()+.1,fake.getY(),fake.getZ(),Set.of(),90,0,false);
        });
        // Run after the body's extraction callback even when Fabric initializes this fixture first.
        var renderPhase=net.minecraft.resources.Identifier.fromNamespaceAndPath("goosetools_flight_test","retained_body");
        LevelRenderEvents.END_EXTRACTION.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE,renderPhase);
        LevelRenderEvents.END_EXTRACTION.register(renderPhase,context -> {
            Minecraft mc = Minecraft.getInstance();
            extractionFrames++;
            if(!ownerView && scenario==7 && mc.player!=null && mc.level!=null) {
                Entity controller=mc.level.getEntity(sourceId);
                if(controller!=null) {
                    Vec3 position=controller.getPosition(context.deltaTracker().getGameTimeDeltaPartialTick(true));
                    for(var extracted:context.levelState().entityRenderStates)
                        if(extracted instanceof AvatarRenderState avatar && !avatar.isInvisible && !avatar.isSpectator
                                && new Vec3(extracted.x,extracted.y,extracted.z).distanceToSqr(position)<.04)
                            victimControllerFrames++;
                }
            }
            if (!ownerView || !DreamAvatarClient.retainedProjection() || mc.player == null
                    || mc.getCameraEntity().distanceToSqr(mc.player)<100) return;
            lastRender=context.levelState().entityRenderStates.stream().map(state->state.getClass().getSimpleName()+":"+state.x+","+state.y+","+state.z
                    +":"+state.isInvisible).toList().toString();
            for (var state : context.levelState().entityRenderStates) {
                if (state instanceof AvatarRenderState avatar && !avatar.isInvisible && !avatar.isSpectator
                        && new Vec3(state.x,state.y,state.z).distanceToSqr(mc.player.position()) < .01) {
                    if (avatar.walkAnimationSpeed != 0)
                        idleAnimationError="stationary extracted body retained walk speed "+avatar.walkAnimationSpeed;
                    ownerBodyFrames++;break;
                }
            }
        });
    }

    private void tick(Minecraft mc) {
        if (finished || !mc.isGameLoadFinished()) return;
        try {
            if (!opened) {
                opened = true;mc.options.pauseOnLostFocus = false;
                if(DreamTcpFixture.open(mc))return;
                mc.createWorldOpenFlows().createFreshLevel("retained-" + System.currentTimeMillis(),
                        new LevelSettings("Retained projection", GameType.ADVENTURE,
                                new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT),
                        new WorldOptions(42,false,false), provider -> provider.lookupOrThrow(Registries.WORLD_PRESET)
                                .getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.gui.screen());
                return;
            }
            if(DreamTcpFixture.awaitConnection(mc))return;
            if (mc.level == null || mc.player == null || !mc.player.connection.hasClientLoaded()) return;
            if (mc.gui.screen() != null) mc.setScreenAndShow(null);
            if (pending != null) { if (!pending.isDone()) return;pending.join();pending = null; }
            if(ownerView && stage==4) {
                require(mc.getCameraEntity()==movementCamera,"projection camera switched back to the physical body");
                Vec3 current=mc.getCameraEntity().position();
                require(current.distanceTo(previousCameraPosition)<1,"projection camera jumped during sustained input: "+previousCameraPosition+" -> "+current);
                cameraTravel+=current.distanceTo(previousCameraPosition);
                previousCameraPosition=current;movementSamples++;
                require(mc.level.getEntity(walkerEntityId)==trackedWalker,"moving player was removed/recreated in detached view");
                if(((RemotePlayer)trackedWalker).walkAnimation.speed()>.01)walkingFrames++;
                if(mc.getCameraEntity() instanceof net.minecraft.world.entity.LivingEntity body
                        && body.walkAnimation.speed()>.01)bodyWalkingFrames++;
                // This fixture's END callback may precede the prediction callback.
                // The second observation is still before the simulated 6-tick round trip.
                if(scenario%4==3 && movementSamples==2)
                    require(current.distanceTo(movementStart)>.01,"Mime ground input waited for delayed server movement: "+movementStart+" -> "+current);
                if(scenario%4==3) {
                    if(movementSamples>1)require(Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.yBodyRotO-previousOwnBodyYaw))<.01,
                            "Mime original body erased its pre-turn render angle: sample="+movementSamples+", tick="+ticks
                                    +", old="+mc.player.yBodyRotO+", previous="+previousOwnBodyYaw+", suspended="+suspendBodyTicks);
                    previousOwnBodyYaw=mc.player.yBodyRot;
                    require(Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYHeadRot()-movementCamera.getYRot()))<.01,
                            "Mime original body's head did not follow local control yaw");
                    require(Math.abs(mc.player.getXRot()-movementCamera.getXRot())<.01,
                            "Mime original body's pitch did not follow local look");
                    require(mc.player.position().subtract(previousOwnBody).horizontalDistance()<.4,
                            "Mime original body jumped during movement");
                    ownBodyTravel+=mc.player.position().subtract(previousOwnBody).horizontalDistance();
                    previousOwnBody=mc.player.position();
                    if(mc.player.getPosition(.25F).distanceToSqr(mc.player.getPosition(.75F))>1E-5)ownBodyLerpFrames++;
                    if(mc.player.walkAnimation.speed()>.01)ownBodyWalkFrames++;
                }
            }
            if(!ownerView && scenario==7 && stage==4) {
                require(com.goosethings.tools.client.mime.MimeControlClient.followsBody(),"victim did not enter body-follow camera");
                require(com.goosethings.tools.client.mime.MimeControlClient.blocksLocalInput(),"victim's native actions were not locked");
                require(!mc.player.input.keyPresses.shift(),"victim's Shift input escaped its lock");
                if(!mimeInputTested) {
                    mimeInputTested=true;
                    var previousHit=mc.hitResult;
                    mc.hitResult=new net.minecraft.world.phys.EntityHitResult(mc.player);
                    mimeInputPackets=0;countMimeInputPackets=true;
                    try {
                        var attack=Minecraft.class.getDeclaredMethod("startAttack");attack.setAccessible(true);attack.invoke(mc);
                        var held=Minecraft.class.getDeclaredMethod("continueAttack",boolean.class);held.setAccessible(true);held.invoke(mc,true);
                        var use=Minecraft.class.getDeclaredMethod("startUseItem");use.setAccessible(true);use.invoke(mc);
                        require(mimeInputPackets==0,"victim sent native attack/use packets from its detached camera");
                    } finally {countMimeInputPackets=false;mc.hitResult=previousHit;}
                    // Bypass the client guard to simulate packets queued before the control notice.
                    mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundAttackPacket(mc.player.getId()));
                    mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(
                            new net.minecraft.world.entity.player.Input(false,false,false,false,false,true,false)));
                }
                require(mc.getCameraEntity()==movementCamera && movementCamera!=mc.player,"victim camera fell back onto the teleported LocalPlayer");
                if (ticks == 4) verifyMimeNameTags(mc, CameraType.THIRD_PERSON_BACK);
                if (ticks == 6) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                if (ticks == 12) verifyMimeNameTags(mc, CameraType.THIRD_PERSON_FRONT);
                Vec3 current=movementCamera.position();
                require(current.distanceTo(previousCameraPosition)<.5,"victim camera jumped during controlled walking");
                previousCameraPosition=current;
            }
            if (++ticks < 25) return;
            ticks = 0;
            if (!initialized) {
                CameraTransferRegressionChecks.verify(mc);
                initialized = true;installPack(mc);return;
            }
            if (stage == 0) {
                ownerBodyFrames=0;renderWaits=0;idleAnimationError=null;victimControllerFrames=0;ownerView=scenario<4 || scenario>=8;
                // Enter while the native walk cycle is active. Suspending aiStep must
                // not freeze this phase and replay its partial-tick limb motion forever.
                if(ownerView)mc.player.walkAnimation.update(.8F,1,1);
                server(mc,p->begin(p));stage++;return;
            }
            if (stage == 1) {
                verifyClient(mc);
                if(ownerView && (scenario%4==0 || scenario%4==1))
                    require(mc.getCameraEntity().position().subtract(entry).horizontalDistance()>.5,"native input could not leave the original body: role="+ROLES[scenario%4]
                            +", camera="+mc.getCameraEntity().position()+", body="+mc.player.position());
                if(ownerView && !DreamAvatarClient.followsTarget())DreamAvatarClient.turn(
                        (90-mc.getCameraEntity().getYRot())/.15, -mc.getCameraEntity().getXRot()/.15);
                server(mc,p->separate(p));stage++;return;
            }
            if (stage == 2) {
                verifyClient(mc);
                // Resource reload can advance many client ticks before drawing the first world frame.
                if(ownerView && ownerBodyFrames==0 && ++renderWaits<5)return;
                if (ownerView) require(ownerBodyFrames>0,"owner's actual body never entered entity render extraction: scenario="+scenario
                        +", frames="+extractionFrames+", body="+mc.player.position()+", camera="+mc.getCameraEntity().position()
                        +", chunk="+mc.level.hasChunkAt(mc.player.blockPosition())
                        +", culled="+com.goosethings.tools.client.vision.VisionFogState.shouldHideEntityVisual(mc.player)
                        +", range="+mc.player.shouldRenderAtSqrDistance(mc.getCameraEntity().distanceToSqr(mc.player))+", states="+lastRender);
                if(ownerView)require(idleAnimationError==null,idleAnimationError);
                if(scenario==1 || scenario==5)net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image->{
                    try(image){image.writeToFile(mc.gameDirectory.toPath().resolve(scenario==1?"retained-owner-sniper.png":"retained-observer-sniper.png"));}
                    catch(Exception error){throw new RuntimeException(error);}
                });
                server(mc,p->verifyServer(p));stage++;return;
            }
            if (stage == 3) {
                movementCamera=mc.getCameraEntity();movementStart=previousCameraPosition=movementCamera.position();movementSamples=0;
                if (!ownerView && scenario == 7) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                walkingFrames=bodyWalkingFrames=0;
                ownBodyStart=previousOwnBody=mc.player.position();ownBodyLerpFrames=ownBodyWalkFrames=0;
                cameraTravel=ownBodyTravel=0;
                previousOwnBodyYaw=mc.player.yBodyRot;
                if(ownerView && scenario%4==3)DreamAvatarClient.turn(
                        (137-movementCamera.getYRot())/.15,(25-movementCamera.getXRot())/.15);
                if(ownerView) {
                    trackedWalker=mc.level.getEntity(walkerEntityId);
                    require(trackedWalker instanceof RemotePlayer,"detached view did not track the walking player");
                }
                corrections.set(0);countCorrections=!ownerView && scenario==7 || ownerView && scenario%4==3;
                server(mc,p->{
                    if(scenario%4==3)require(source(p).getX()>entry.x+.1,"Mime real body did not mirror plausible remote movement");
                    if(ownerView)ServerPlayNetworking.send(p,new GooseToolsPayloads.MimeControlS2C(true,fakeId));
                });
                DreamTestLatency.enabled=ownerView && scenario%4!=2;
                stage++;return;
            }
            if(stage==4) {
                if(ownerView) {
                    require(!com.goosethings.tools.client.mime.MimeControlClient.blocksLocalInput(),"projected target lost its independent native actions");
                    require(movementSamples>=20,"not enough continuous camera samples");
                    require(scenario%4==3?cameraTravel>1:mc.getCameraEntity().position().distanceTo(movementStart)>.5,
                            "native movement left the projection stuck at its origin: role="+ROLES[scenario%4]+", travel="+cameraTravel);
                    require(walkingFrames>10,"tracked remote player slid without walking animation");
                    if(scenario%4==3) {
                        countCorrections=false;
                        require(corrections.get()==0,"Mime original body received repeated TP packets: "+corrections.get());
                        require(bodyWalkingFrames>10,"predicted Mime model slid without walking animation");
                        require(ownBodyTravel>.8,"original Mime body did not mirror the forward/reverse movement: "+ownBodyTravel);
                        require(ownBodyLerpFrames>5,"original Mime body did not interpolate between rendered positions");
                        require(ownBodyWalkFrames>5,"original Mime body moved without a continuous walk cycle");
                    }
                }
                if(!ownerView && scenario==7) {
                    countCorrections=false;
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    require(corrections.get()==0,"victim received continuous position teleports: "+corrections.get());
                    require(movementCamera.position().distanceTo(movementStart)>1,"victim's spectator-style body camera did not follow movement");
                    require(victimControllerFrames>0,"controlled victim saw controller nameplate but no actual rendered controller model");
                }
                DreamTestLatency.enabled=false;mc.options.keyUp.setDown(false);
                server(mc,p->{
                    if(!ownerView && scenario==7) {
                        require(!p.hasDisconnected(),"queued self-attack disconnected the controlled victim");
                        require(!p.getLastClientInput().shift(),"server accepted the controlled victim's queued Shift input");
                    }
                    if(ownerView)ServerPlayNetworking.send(p,new GooseToolsPayloads.MimeControlS2C(false,fakeId));
                    end(p);
                    if(!ownerView && scenario==7) {
                        var interaction=new net.minecraft.world.entity.Interaction(net.minecraft.world.entity.EntityTypes.INTERACTION,p.level());
                        interaction.setWidth(1);interaction.setHeight(2);interaction.setResponse(true);
                        interaction.setPos(p.position().add(0,0,1));p.level().addFreshEntity(interaction);
                        mimeRecoveryEntityId=interaction.getId();
                    }
                });stage++;return;
            }
            require(!DreamAvatarClient.retainedProjection(),"owner retained remote camera after cleanup");
            if(!ownerView && scenario==7)require(!com.goosethings.tools.client.mime.MimeControlClient.isControlled()
                    && mc.getCameraEntity()==mc.player,"victim camera/input was not restored after disconnect cleanup");
            boolean verifyMimeRecovery=!ownerView && scenario==7;
            if(verifyMimeRecovery && !mimeRecoveryAttack) {
                verifyMimeNameTags(mc, CameraType.FIRST_PERSON);
                require(!com.goosethings.tools.client.mime.MimeControlClient.blocksLocalInput(),"victim's attack lock survived cleanup");
                require(mc.player.input.keyPresses.shift(),"victim's native Shift input did not recover");
                Entity interaction=mc.level.getEntity(mimeRecoveryEntityId);
                require(interaction!=null,"recovery interaction was not tracked");
                var previousHit=mc.hitResult;
                mc.hitResult=new net.minecraft.world.phys.EntityHitResult(interaction);
                var attack=Minecraft.class.getDeclaredMethod("startAttack");attack.setAccessible(true);attack.invoke(mc);
                mc.hitResult=previousHit;mimeRecoveryAttack=true;return;
            }
            boolean previouslySilent = scenario==2;
            server(mc,p->{
                if(verifyMimeRecovery) {
                    var interaction=(net.minecraft.world.entity.Interaction)p.level().getEntity(mimeRecoveryEntityId);
                    require(interaction!=null && interaction.getLastAttacker()==p,"native entity attacks did not recover after control ended");
                    interaction.discard();
                }
                ServerPlayer source=source(p);
                require(!ProjectionBodyServer.isRetained(source) && DreamAvatarServer.actor(source)==null,"server session survived cleanup");
                require(!source.entityTags().contains("projectionBodyRetained"),"retained tag survived cleanup");
                require(source.gameMode()==GameType.ADVENTURE,"projection changed the source game mode");
                require(source.isSilent()==previouslySilent,"projection did not restore previous silence");
            });
            if(scenario%4!=3)verifyMovementEffects(mc,ownerView?mc.player:mc.level.getEntity(sourceId),false);
            GooseTools.LOGGER.info("Retained projection passed {} {}",ownerView?"owner":"observer",ROLES[scenario%4]);
            if (++scenario==11) {
                finish(mc,"PASS "+checks+" checks: backend JOIN camera/input reset and scene revision isolation, actual four-role datapack entry points, owner and tracked remote observer, "
                        +"Astral/Esper avatar privacy in both activation orders and after return, regular and dead spectators, "
                        +"Seagull borrowing, predicted Mime input, continuous tracked player identity/walk cycles, victim follow camera with zero ongoing teleports, native body ID/render, 20-block separation, crosshair/voice origins, "
                        +"physical/remote coordinates, armour, airborne gravity/landing, native sprint particles/footsteps, silence restoration, return, meeting/swallowing/death/disconnect cleanup, "
                        +"Mime victim third-person nametag privacy and recovery, native attack/use suppression, queued self-attack rejection without disconnect, Shift lock and post-control native attack/Shift recovery");
            } else stage=0;
        } catch (Throwable error) { GooseTools.LOGGER.error("Retained projection regression failed",error);finish(mc,"FAIL "+error); }
    }

    private void verifyMimeNameTags(Minecraft mc, CameraType perspective) throws Exception {
        boolean following = !perspective.isFirstPerson();
        var camera = mc.gameRenderer.mainCamera();
        require(mc.options.getCameraType() == perspective, "unexpected perspective during nameplate check");
        require(camera.entity() == (following ? movementCamera : mc.player), "unexpected render camera");
        var entry = NameTagClientState.entry(fakeId);
        require(entry != null && !entry.name().isEmpty(), "missing controller nameplate fixture");
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cameraPosition = camera.position();
        List<Vec3> positions = new ArrayList<>();
        var collector = new SubmitNodeStorage() {
            @Override public void submitText(PoseStack poses, float x, float y, FormattedCharSequence text,
                    boolean shadow, Font.DisplayMode mode, int light, int colour, int background, int outline) {
                var plain = new StringBuilder();
                text.accept((index, style, codepoint) -> { plain.appendCodePoint(codepoint); return true; });
                if (entry.name().contentEquals(plain)) {
                    var pose = poses.last().pose();
                    positions.add(new Vec3(pose.m30(), 0, pose.m32()));
                }
            }
        };
        var context = (LevelRenderContext) Proxy.newProxyInstance(LevelRenderContext.class.getClassLoader(),
                new Class<?>[]{LevelRenderContext.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "poseStack" -> new PoseStack();
                    case "submitNodeCollector" -> collector;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var render = NameTagRenderer.class.getDeclaredMethod("renderWorld", LevelRenderContext.class);
        render.setAccessible(true);
        render.invoke(null, context);
        if (following) {
            Vec3 relative = movementCamera.getPosition(partialTick).subtract(cameraPosition);
            require(positions.stream().noneMatch(position -> position.distanceToSqr(relative.x, 0, relative.z) < .01),
                    "Mime controller name leaked above the private camera avatar in " + perspective);
        }
        Entity body = mc.level.getEntity(sourceId);
        require(body != null, "controller body was not tracked during the nameplate check");
        Vec3 relative = body.getPosition(partialTick).subtract(cameraPosition);
        require(positions.stream().anyMatch(position -> position.distanceToSqr(relative.x, 0, relative.z) < .01),
                "real Mime body lost its ordinary nameplate");
    }

    private void installPack(Minecraft mc) throws Exception {
        var srv=DreamTcpFixture.server(mc);
        Path source=Path.of(System.getProperty("goosetools.retainedDatapack"));
        Path target=srv.getWorldPath(LevelResource.DATAPACK_DIR).resolve("Whoiskiller");
        pending=CompletableFuture.runAsync(()->{try (var files=Files.walk(source)) {
            for (Path file:files.toList()) {
                Path relative=source.relativize(file);
                String name=relative.toString().replace('\\','/');
                if (name.equals("data/minecraft/tags/function/tick.json") || name.equals("data/minecraft/tags/function/load.json")) continue;
                Path destination=target.resolve(relative);
                if(Files.isDirectory(file))Files.createDirectories(destination);else Files.copy(file,destination);
            }
        } catch(Exception error){throw new java.util.concurrent.CompletionException(error);}}).thenRunAsync(()->{
            srv.getPackRepository().reload();
        },srv).thenCompose(ignored->{
            var ids=new ArrayList<>(srv.getPackRepository().getSelectedIds());ids.add("file/Whoiskiller");
            return srv.reloadResources(ids);
        }).thenRunAsync(()->{
            ServerPlayer player=srv.getPlayerList().getPlayer(mc.player.getUUID());
            var objectives=new HashSet<String>();
            Pattern objective=Pattern.compile("scoreboard objectives add ([A-Za-z0-9_]+)");
            try(var files=Files.walk(source)) {
                for(Path file:files.filter(p->p.toString().endsWith(".mcfunction")).toList()) {
                    var matcher=objective.matcher(new String(Files.readAllBytes(file),java.nio.charset.StandardCharsets.UTF_8));
                    while(matcher.find())objectives.add(matcher.group(1));
                }
            } catch(Exception error){throw new RuntimeException(error);}
            objectives.addAll(List.of("ggdadv","ggdRoleSetting","carrotrightclick","gamesetting"));
            GooseTools.LOGGER.info("Retained fixture initializing {} objectives",objectives.size());
            for(String name:objectives)if(srv.getScoreboard().getObjective(name)==null)command(player,"scoreboard objectives add "+name+" dummy");
            for(String setting:List.of("FullBloodDLC 1","DLCVisionFog 0","AstralDuration 50","SniperDuration 50","MimeDuration 10","EsperDuration 10"))
                command(player,"scoreboard players set "+setting.split(" ")[0]+" ggdadv "+setting.split(" ")[1]);
            GooseTools.LOGGER.info("Retained fixture building isolated arena");
            for(int x=-8;x<=44;x++)for(int z=-8;z<=12;z++)player.level().setBlock(new BlockPos(x,80,z),Blocks.STONE.defaultBlockState(),2);
            GooseTools.LOGGER.info("Retained fixture adding tracked observer");
            var profile=new GameProfile(UUID.randomUUID(),"RetainedObserver");
            var fake=new ServerPlayer(srv,player.level(),profile,ClientInformation.createDefault());
            fake.connection=new ServerGamePacketListenerImpl(srv,new Connection(PacketFlow.SERVERBOUND),fake,CommonListenerCookie.createInitial(profile,false)) {
                @Override public void send(Packet<?> packet) {}
                @Override public void send(Packet<?> packet,io.netty.channel.ChannelFutureListener listener) {}
            };
            srv.getPlayerList().getPlayers().add(fake);srv.getPlayerList().getPlayersByUUID().put(fake.getUUID(),fake);
            player.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(fake)));
            player.level().addNewPlayer(fake);fakeId=fake.getUUID();
            GooseTools.LOGGER.info("Retained fixture adding tracked walking player");
            var walkerProfile=new GameProfile(UUID.randomUUID(),"ProjectionWalker");
            var walker=new ServerPlayer(srv,player.level(),walkerProfile,ClientInformation.createDefault());
            walker.connection=new ServerGamePacketListenerImpl(srv,new Connection(PacketFlow.SERVERBOUND),walker,
                    CommonListenerCookie.createInitial(walkerProfile,false)) {
                @Override public void send(Packet<?> packet) {}
                @Override public void send(Packet<?> packet,io.netty.channel.ChannelFutureListener listener) {}
            };
            walker.absSnapTo(14.5,81,4.5,90,0);
            srv.getPlayerList().getPlayers().add(walker);srv.getPlayerList().getPlayersByUUID().put(walker.getUUID(),walker);
            player.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(walker)));
            player.level().addNewPlayer(walker);walkerId=walker.getUUID();walkerEntityId=walker.getId();
            GooseTools.LOGGER.info("Retained fixture initialized");
            try {
                Field verified=MandatoryHandshake.class.getDeclaredField("VERIFIED");verified.setAccessible(true);
                ((Set<UUID>)verified.get(null)).add(fakeId);
                verifyProjectionVisibility(player, fake, walker);
            }catch(Exception error){throw new RuntimeException(error);}
        },srv);
    }

    private void verifyProjectionVisibility(ServerPlayer astral, ServerPlayer esper, ServerPlayer witness)
            throws ReflectiveOperationException {
        Method buildScene = DreamStandInServer.class.getDeclaredMethod("buildScene", MinecraftServer.class, ServerPlayer.class);
        buildScene.setAccessible(true);
        for (boolean astralFirst : new boolean[]{true, false}) {
            ServerPlayer first = astralFirst ? astral : esper;
            ServerPlayer second = astralFirst ? esper : astral;
            for (ServerPlayer projecting : List.of(first, second)) {
                var kind = projecting == astral ? ProjectionBodyServer.Kind.ASTRAL : ProjectionBodyServer.Kind.ESPER;
                require(ProjectionBodyServer.prepare(projecting, kind), "could not prepare " + kind);
                if (projecting == esper) {
                    require(DreamAvatarServer.followProjection(esper, witness), "Esper did not follow its target");
                }
                require(ProjectionBodyServer.commit(projecting), "could not commit " + kind);
            }
            require(!hasProjectionAvatar(buildScene, astral, esper), "Astral received Esper's remote avatar");
            require(!hasProjectionAvatar(buildScene, esper, astral), "Esper received Astral's remote avatar");
            require(hasProjectionAvatar(buildScene, astral, astral), "Astral lost their own remote avatar");
            require(hasProjectionAvatar(buildScene, esper, esper), "Esper lost their own remote avatar");
            for (ServerPlayer source : List.of(astral, esper)) {
                require(source.level().getEntity(source.getId()) == source, "the physical body stopped being tracked");
                require(!hasProjectionAvatar(buildScene, witness, source), "a living player received a remote avatar");
            }
            witness.addTag("spectator");
            try {
                for (ServerPlayer source : List.of(astral, esper)) {
                    require(hasProjectionAvatar(buildScene, witness, source), "a dead spectator lost a remote avatar");
                }
                require(ProjectionBodyServer.returnToBody(second), "second projection did not return");
                require(!hasProjectionAvatar(buildScene, witness, second), "remote avatar survived its return");
                require(hasProjectionAvatar(buildScene, witness, first), "the remaining remote avatar was removed");
                require(!hasProjectionAvatar(buildScene, second, first), "a returning player received a remote avatar");
                require(ProjectionBodyServer.returnToBody(first), "first projection did not return");
                require(!hasProjectionAvatar(buildScene, witness, first), "remote avatar survived both returns");
            } finally {
                witness.removeTag("spectator");
            }
        }
    }

    private static boolean hasProjectionAvatar(Method buildScene, ServerPlayer viewer, ServerPlayer source)
            throws ReflectiveOperationException {
        @SuppressWarnings("unchecked")
        var scene = (List<GooseToolsPayloads.DreamStandIn>) buildScene.invoke(null, viewer.level().getServer(), viewer);
        return scene.stream().anyMatch(entity -> entity.kind() == GooseToolsPayloads.DreamStandIn.LIVE_AVATAR
                && entity.sourcePlayerId().equals(source.getUUID()));
    }

    private void begin(ServerPlayer local) {
        ServerPlayer fake=local.level().getServer().getPlayerList().getPlayer(fakeId);
        for(ServerPlayer p:List.of(local,fake)) {
            command(p,"goosetools projection abandon @s");
            for(String tag:List.copyOf(p.entityTags()))p.removeTag(tag);
            for(String tag:List.of("players","gamingGGD","good"))p.addTag(tag);
            p.setGameMode(GameType.ADVENTURE);p.setHealth(p.getMaxHealth());p.noPhysics=false;
            p.getInventory().clearContent();
            p.setSilent(false);
            p.removeTag("ggdInvisibilitySilenced");p.removeTag("ggdInvisibilityWasSilent");
        }
        local.teleportTo(local.level(),.5,81,ownerView?.5:6.5,Set.of(),180,0,false);
        fake.teleportTo(fake.level(),ownerView?8.5:.5,81,ownerView?6.5:.5,Set.of(),0,0,false);
        local.addTag("p1");fake.addTag("p2");
        ServerPlayer source=source(local),target=source==local?fake:local;
        entry=source.position();sourceId=source.getId();
        if(scenario%4!=3) {
            source.teleportTo(source.level(),entry.x,entry.y+4,entry.z,Set.of(),180,0,false);
            source.setSprinting(true);
            source.setDeltaMovement(.2,.3,.1);
        }
        if(scenario==2)source.setSilent(true);
        source.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.GOLDEN_CHESTPLATE));
        target.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
        int role=scenario%4;source.addTag(TAGS[role]);
        if(scenario>=8){source.addTag("Seagull");source.addTag("seagullHasBorrow");}
        for(String objective:List.of("ggdAstralCD","ggdSniperCD","ggdMimeCD","ggdEsperCD"))command(source,"scoreboard players set @s "+objective+" 0");
        String action="open";
        if(role==2){source.addTag("esperWaiting");target.addTag(scenario>=8?"seagullEsperTarget":"esperTarget");action="begin_possession";}
        if(role==3){source.addTag("mimeArmed");target.addTag("mimeMarked");action="begin_control";}
        command(source,"function ggd:skill/"+ROLES[role]+"/"+action);
        require(ProjectionBodyServer.isRetained(source),"actual role entry did not retain its body: "+ROLES[role]);
        require(DreamAvatarServer.actor(source)!=null,"actual role entry did not create its remote actor");
        if(scenario%4!=3)require(source.getY()>entry.y+3.9,"skill entry snapped airborne body to the floor");
    }

    private void separate(ServerPlayer local) {
        ServerPlayer source=source(local),target=source==local?local.level().getServer().getPlayerList().getPlayer(fakeId):local;
        if(scenario%4==2)target.teleportTo(target.level(),20.5,81,.5,Set.of(),90,0,false);
        else DreamAvatarServer.move(source,source.level(),new Vec3(20.5,81,.5),90,0);
    }

    private void verifyServer(ServerPlayer local) {
        ServerPlayer source=source(local);Entity actor=DreamAvatarServer.actor(source);
        require(actor!=null && actor.position().distanceTo(source.position())>10,"body followed the remote actor");
        require(source.position().distanceTo(entry)<.2,"stationary body left its entry point");
        if(scenario%4!=3) {
            require(source.onGround(),"airborne body did not land: "+ROLES[scenario%4]);
            require(!source.isSprinting() && source.isSilent(),"retained body kept native sprint/sound state");
            require(Math.abs(ProjectionBodyServer.visualAnchor(source).position().y-entry.y)<.01,
                    "body hit anchor did not fall to its landing point");
        }
        require(source.getId()==sourceId && source.level().getEntity(sourceId)==source,"native player body was replaced");
        require(source.gameMode()==GameType.ADVENTURE && !source.isInvisible(),"real body became spectator/invisible");
        require(source.getItemBySlot(EquipmentSlot.CHEST).is(Items.GOLDEN_CHESTPLATE),"body inherited target armour");
        require(DreamSpatialContext.runFor(source,()->source.getX())==actor.getX(),"executor did not use remote origin");
        ServerPlayer observer=source==local?local.level().getServer().getPlayerList().getPlayer(fakeId):local;
        require(DreamSpatialContext.runFor(observer,()->source.getX())==source.getX(),"observer targeting used the soul rather than body");
        require(ProjectionBodyServer.visualAnchor(source).position().distanceToSqr(source.position())<.01,"hit marker did not match physical body");
        try {
            Object voice=Class.forName("com.goosethings.projection.ProjectionAvatarBridge").getMethod("voiceAnchor",UUID.class).invoke(null,source.getUUID());
            require(voice!=null && ((Vec3)voice.getClass().getMethod("position").invoke(voice)).distanceTo(actor.position())<1,
                    "voice snapshot remained at the physical body");
        } catch(Exception error){throw new RuntimeException(error);}
        if(scenario%4==1) {
            command(source,"function ggd:skill/"+(scenario>=8?"seagull/":"")+"sniper/update_crosshair");
            Entity marker=null;
            for(Entity candidate:source.level().getAllEntities())if(candidate.entityTags().contains("sniperCrosshair")){marker=candidate;break;}
            require(marker!=null && Math.abs(marker.getX()-actor.getX())<.01 && Math.abs(marker.getZ()-actor.getZ())<.01,
                    "crosshair followed the retained body instead of soul");
        }
        if(scenario%4==3)DreamAvatarServer.move(source,source.level(),actor.position().add(.3,0,0),actor.getYRot(),actor.getXRot());
    }

    private void verifyClient(Minecraft mc) {
        if(scenario%4!=3)verifyMovementEffects(mc,ownerView?mc.player:mc.level.getEntity(sourceId),true);
        if(ownerView) {
            require(DreamAvatarClient.retainedProjection() && mc.getCameraEntity()!=mc.player,"owner camera never left physical body");
            for(float partial:new float[]{0,.5F,1}) {
                var body=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(mc.player,partial);
                require(body.walkAnimationSpeed==0 && mc.player.walkAnimation.speed(partial)==0,
                        "stationary own body kept walking at partial tick "+partial+": "+body.walkAnimationSpeed);
            }
            require(mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.GOLDEN_CHESTPLATE),"owner body armour changed in the client");
        }
        else {
            Entity body=mc.level.getEntity(sourceId);
            require(body instanceof RemotePlayer,"observer lost the real remote-player entity");
            require(((RemotePlayer)body).getItemBySlot(EquipmentSlot.CHEST).is(Items.GOLDEN_CHESTPLATE),"observer's tracked body armour was stale");
            require(!ProjectionBodyClient.shouldSuppressBody(body) && !ProjectionBodyClient.shouldSuppressSource(body),"observer body was suppressed");
            var state=(AvatarRenderState)mc.getEntityRenderDispatcher().extractEntity(body,1);
            require(!state.isInvisible && !state.isInvisibleToPlayer && !state.isSpectator,"observer real body did not have a visible full render state");
        }
    }

    private void verifyMovementEffects(Minecraft mc,Entity body,boolean quiet) {
        require(body!=null,"native movement-effect body is missing");
        require(!quiet || !body.isSprinting(),"stationary body's sprint metadata survived");
        require(!quiet || body.isSilent(),"body silence did not reach the real client");
        boolean sprinting=body.isSprinting();
        try {
            var particle=Entity.class.getDeclaredMethod("spawnSprintParticle");particle.setAccessible(true);
            var step=net.minecraft.world.entity.player.Player.class.getDeclaredMethod("playStepSound",
                    BlockPos.class,net.minecraft.world.level.block.state.BlockState.class);step.setAccessible(true);
            sprintParticles=stepSounds=0;collectMovementEffects=true;
            // Owners must reject even an old sprint flag before the next metadata tick.
            // Observers use the authoritative sprint flag sent by the real server.
            if(!quiet || ownerView)body.setSprinting(true);
            if(!quiet || ownerView || body.canSpawnSprintParticle())particle.invoke(body);
            step.invoke(body,BlockPos.containing(body.getX(),80,body.getZ()),Blocks.STONE.defaultBlockState());
            if(quiet)require(sprintParticles==0 && stepSounds==0,
                    "stationary body emitted effects: particles="+sprintParticles+", steps="+stepSounds);
            else {
                require(sprintParticles>0,"ordinary sprint particles did not recover");
                // Remote-player footsteps arrive as server sound packets; only
                // the local player's direct step call emits a client sound.
                require(!ownerView || body.isSilent() || stepSounds>0,"ordinary footsteps did not recover");
            }
        } catch(ReflectiveOperationException error) {throw new RuntimeException(error);}
        finally {collectMovementEffects=false;body.setSprinting(sprinting);}
    }

    private void end(ServerPlayer local) {
        ServerPlayer source=source(local);
        if(scenario==4)source.addTag("spectator");
        if(scenario==7) {
            try {Class.forName("com.goosethings.mime.MimeManager").getMethod("onDisconnect",ServerPlayer.class,
                    net.minecraft.server.MinecraftServer.class).invoke(null,source,source.level().getServer());}
            catch(Exception error){throw new RuntimeException(error);}
            ProjectionBodyServer.abandon(source.level().getServer(),source);return;
        }
        if(scenario==5){source.addTag("inPelican");source.teleportTo(source.level(),-4.5,81,.5,Set.of(),0,0,false);}
        if(scenario==6){source.addTag("inTalk");source.teleportTo(source.level(),-4.5,81,.5,Set.of(),0,0,false);}
        String action=switch(scenario%4){case 0->"close";case 1->"close";case 2->"abort";default->"finish";};
        command(source,"function ggd:skill/"+ROLES[scenario%4]+"/"+action);
        if(scenario==5 || scenario==6)require(Math.abs(source.getX()+4.5)<.01,"cleanup teleported a swallowed/seated real body backwards");
    }

    private ServerPlayer source(ServerPlayer local) {return ownerView?local:local.level().getServer().getPlayerList().getPlayer(fakeId);}
    private void server(Minecraft mc,Consumer<ServerPlayer> operation) {
        var srv=DreamTcpFixture.server(mc);UUID local=mc.player.getUUID();
        pending=CompletableFuture.runAsync(()->operation.accept(srv.getPlayerList().getPlayer(local)),srv);
    }
    private static void command(ServerPlayer player,String command) {
        var srv=player.level().getServer();CommandSourceStack source=srv.createCommandSourceStack()
                .withEntity(player).withLevel(player.level()).withPosition(player.position()).withSuppressedOutput();
        srv.getCommands().performPrefixedCommand(source,command);
    }
    private void require(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    private void finish(Minecraft mc,String result) {
        finished=true;
        suspendBodyTicks=false;
        countMimeInputPackets=false;
        mc.options.keyUp.setDown(false);mc.options.keyShift.setDown(false);DreamTestLatency.enabled=false;
        try{Files.writeString(mc.gameDirectory.toPath().resolve("retained-result.txt"),result);}catch(Exception error){GooseTools.LOGGER.error("Cannot write retained result",error);}
        DreamTcpFixture.stop();mc.stop();
    }
}
