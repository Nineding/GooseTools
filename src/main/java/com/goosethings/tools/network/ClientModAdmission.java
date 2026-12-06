package com.goosethings.tools.network;

import com.goosethings.tools.GooseTools;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** An opt-in configuration task that finishes only after the server accepts the reported mod IDs. */
public final class ClientModAdmission {
    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_-]{1,63}");
    private static final int DISPLAY_LIMIT = 10;
    private static final ConfigurationTask.Type TASK_TYPE = new ConfigurationTask.Type("goosetools:mod_list");
    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);

    private ClientModAdmission() { }

    public static void register() {
        var loader = FabricLoader.getInstance();
        if (!Files.exists(loader.getConfigDir().resolve("goosetools/enforce-client-mod-allowlist"))) return;

        Set<String> allowed;
        try {
            allowed = InstalledServerMods.read(loader);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Could not read the server's installed mods for client admission", exception);
        }
        GooseTools.LOGGER.info("Enforcing client mod allowlist ({} IDs)", allowed.size());
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) -> {
            if (!ServerConfigurationNetworking.canSend(handler, ClientModListPayloads.Request.TYPE)) {
                handler.disconnect(Component.translatableWithFallback(
                        "disconnect.goosetools.mod_list_required",
                        "Install GooseTools %s to verify your mod list before joining this server. Download: %s",
                        GooseTools.VERSION, "https://github.com/Nineding/GooseTools/releases/tag/v" + GooseTools.VERSION));
                return;
            }
            var task = new VerifyModsTask(handler, allowed);
            ServerConfigurationNetworking.registerReceiver(handler, ClientModListPayloads.Report.TYPE,
                    (payload, context) -> task.receive(payload));
            handler.addTask(task);
        });
    }

    static boolean validReport(List<String> ids) {
        return ids.contains(GooseTools.MOD_ID) && new HashSet<>(ids).size() == ids.size()
                && ids.stream().allMatch(id -> MOD_ID.matcher(id).matches());
    }

    static List<String> extraMods(List<String> ids, Set<String> allowed) {
        return ids.stream().filter(id -> !allowed.contains(id)).sorted().toList();
    }

    private static final class VerifyModsTask implements ConfigurationTask {
        private final ServerConfigurationPacketListenerImpl handler;
        private final Set<String> allowed;
        private final UUID nonce = UUID.randomUUID();
        private final AtomicReference<List<String>> report = new AtomicReference<>();
        private volatile long deadline;

        private VerifyModsTask(ServerConfigurationPacketListenerImpl handler, Set<String> allowed) {
            this.handler = handler;
            this.allowed = allowed;
        }

        @Override
        public void start(Consumer<Packet<?>> sender) {
            deadline = System.nanoTime() + TIMEOUT_NANOS;
            sender.accept(ServerConfigurationNetworking.createClientboundPacket(
                    new ClientModListPayloads.Request(nonce, GooseTools.PROTOCOL_VERSION, GooseTools.VERSION)));
        }

        private void receive(ClientModListPayloads.Report payload) {
            if (nonce.equals(payload.nonce())) report.compareAndSet(null, payload.modIds());
        }

        @Override
        public boolean tick() {
            List<String> ids = report.get();
            if (ids == null) {
                if (System.nanoTime() - deadline >= 0) {
                    handler.disconnect(Component.translatableWithFallback(
                            "disconnect.goosetools.mod_list_timeout",
                            "Timed out waiting for your GooseTools mod list."));
                }
                return false;
            }
            if (!validReport(ids)) {
                handler.disconnect(Component.translatableWithFallback(
                        "disconnect.goosetools.mod_list_invalid",
                        "GooseTools sent an invalid mod list."));
                return false;
            }
            List<String> extraMods = extraMods(ids, allowed);
            if (!extraMods.isEmpty()) {
                String names = String.join(", ", extraMods.subList(0, Math.min(DISPLAY_LIMIT, extraMods.size())));
                if (extraMods.size() > DISPLAY_LIMIT) names += ", …";
                handler.disconnect(Component.translatableWithFallback(
                        "disconnect.goosetools.extra_mods",
                        "Remove these mods before joining this server (%s extra): %s", extraMods.size(), names));
                return false;
            }
            ServerConfigurationNetworking.unregisterReceiver(handler, ClientModListPayloads.Report.TYPE.id());
            // Fabric must resume vanilla configuration after the early task finishes.
            handler.completeTask(TASK_TYPE);
            return false;
        }

        @Override
        public Type type() {
            return TASK_TYPE;
        }
    }
}
