package network.goose.manhunt.catalog;

import com.goosethings.tools.GooseTools;
import com.goosethings.tools.xaero.GgdServerContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import network.goose.manhunt.catalog.mixin.CommandBoxAccessor;

import java.nio.charset.StandardCharsets;

public final class CatalogClient implements ClientModInitializer {
    private static volatile Backend backend = Backend.LOCAL;
    private static ClientPacketListener owner;
    private static boolean jei;
    private static Runnable deferredStart;

    public static void deferJei(Runnable start) {
        deferredStart = start;
    }

    private record Snapshot(String data) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(Identifier.parse("goosemanhunt:catalog_v1"));
        static final StreamCodec<FriendlyByteBuf, Snapshot> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeBytes(value.data().getBytes(StandardCharsets.UTF_8)), buf -> {
                int n = buf.readableBytes();
                if (n > 8192) {
                    buf.skipBytes(n);
                    return new Snapshot(null);
                }
                return new Snapshot(buf.readCharSequence(n, StandardCharsets.UTF_8).toString());
            });
        @Override public Type<Snapshot> type() { return TYPE; }
    }

    public static boolean blocked() { return backend.blocked(); }
    public static boolean manhunt() { return backend == Backend.MANHUNT; }
    static boolean owns(ClientPacketListener listener) {
        return listener != null && owner == listener && listener == Minecraft.getInstance().getConnection()
                && listener.isAcceptingMessages();
    }

    @Override public void onInitializeClient() {
        PunchyCompat.initialize();
        jei = FabricLoader.getInstance().isModLoaded("jei");
        var registry = PayloadTypeRegistry.clientboundPlay();
        registry.register(Snapshot.TYPE, Snapshot.CODEC);
        if(jei)registry.register(TalentSnapshot.TYPE,TalentSnapshot.CODEC);
        registry.register(BattleMap.Packet.TYPE, BattleMap.Packet.CODEC);
        registry.register(BattleMap.Moving.TYPE, BattleMap.Moving.CODEC);
        registry.register(SurfaceSheet.Packet.TYPE, SurfaceSheet.Packet.CODEC);
        registry.register(Veteran.State.TYPE, Veteran.State.CODEC);

        ClientConfigurationConnectionEvents.INIT.register((handler, client) ->
                client.execute(() -> reset(null, Backend.SWITCHING)));
        ClientConfigurationConnectionEvents.DISCONNECT.register((handler, client) ->
                client.execute(() -> { if (owner == null) reset(null, Backend.LOCAL); }));
        ClientPlayConnectionEvents.INIT.register((handler, client) -> {
            reset(handler, Backend.SWITCHING);
            // Local receivers capture the exact listener, even when Velocity reuses a socket.
            ClientPlayNetworking.registerReceiver(Snapshot.TYPE, (packet, context) -> {
                if (!current(handler, context) || packet.data() == null) return;
                transition(backend.catalog());
                if (jei && manhunt()) Catalog.receive(packet.data());
            });
            if(jei)ClientPlayNetworking.registerReceiver(TalentSnapshot.TYPE,(packet,context)->{
                if(current(handler,context)&&manhunt())Catalog.talents(packet.data());
            });
            // Terrain and talent updates can precede the first catalog on reconnect.
            ClientPlayNetworking.registerReceiver(Veteran.State.TYPE, (packet, context) -> {
                if (current(handler, context)) Veteran.update(packet.enabled());
            });
            ClientPlayNetworking.registerReceiver(BattleMap.Packet.TYPE, (packet, context) -> {
                if (current(handler, context)) BattleMap.receive(packet.data(), false);
            });
            ClientPlayNetworking.registerReceiver(BattleMap.Moving.TYPE, (packet, context) -> {
                if (current(handler, context)) BattleMap.receive(packet.data(), true);
            });
            ClientPlayNetworking.registerReceiver(SurfaceSheet.Packet.TYPE, (packet, context) -> {
                if (current(handler, context)) SurfaceSheet.receive(packet.data());
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (owner == handler) reset(null, Backend.LOCAL);
        }));
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (owner == null) return;
            // A local exit can discard queued disconnect work while closing the play listener.
            // Never let that listener retain a match or a deferred JEI start on the title screen.
            if (!owner.isAcceptingMessages()) {
                reset(null, Backend.LOCAL);
                return;
            }
            if (owner != client.getConnection()) return;
            identify();
            if (blocked()) {
                closeTools(client);
            } else if (deferredStart != null && client.level != null) {
                Runnable start = deferredStart;
                deferredStart = null;
                start.run();
            }
        });
    }

    private static boolean current(ClientPacketListener handler, ClientPlayNetworking.Context context) {
        if (handler != owner || handler != context.client().getConnection()) return false;
        identify();
        return backend != Backend.GOOSE && backend != Backend.LOBBY;
    }

    public static void gooseHandshake(ClientPlayNetworking.Context context) {
        if (owner != null && context.player().connection == owner) transition(Backend.GOOSE);
    }

    private static void identify() {
        if (backend == Backend.GOOSE) return;
        var box = owner.commandSuggestions();
        boolean ready = box != null && box != SuggestionBox.EMPTY;
        boolean lobby = ready && ((CommandBoxAccessor) box).gooseToolsDispatcher()
                .getRoot().getChild("ggdserver") != null;
        // Commands can precede the catalog by several ticks in the citadel and round worlds.
        // Avoid showing a vanilla JEI list or an unfiltered Jade tooltip during that gap.
        var level = Minecraft.getInstance().level;
        boolean waitingForCatalog = level != null
                && "goosemanhunt".equals(level.dimension().identifier().getNamespace());
        transition(backend.identify(GgdServerContext.isGooseServer(), lobby, ready && !waitingForCatalog));
    }

    private static void reset(ClientPacketListener handler, Backend next) {
        deferredStart = null;
        owner = handler;
        backend = next;
        clearMatch();
    }

    private static void transition(Backend next) {
        if (backend == next) return;
        backend = next;
        if (blocked()) clearMatch();
        GooseTools.LOGGER.info("GooseTools client backend: {}", next);
    }

    private static void clearMatch() {
        Veteran.update(false);
        BattleMap.reset();
        if (jei) Catalog.disconnect();
    }

    private static void closeTools(Minecraft client) {
        var screen = client.gui.screen();
        if (screen == null) return;
        String name = screen.getClass().getName();
        if (name.startsWith("mezz.jei.") || name.startsWith("snownee.jade.")) {
            client.gui.setScreen(null);
        }
    }
}
