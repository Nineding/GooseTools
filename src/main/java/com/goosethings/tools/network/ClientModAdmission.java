package com.goosethings.tools.network;

import com.goosethings.tools.GooseTools;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.permissions.Permissions;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** An opt-in configuration task that finishes only after the server accepts the reported mod IDs. */
public final class ClientModAdmission {
    private static final Pattern MOD_ID = Pattern.compile("[a-z][a-z0-9_-]{1,63}");
    private static final int DISPLAY_LIMIT = 10;
    private static final ConfigurationTask.Type TASK_TYPE = new ConfigurationTask.Type("goosetools:mod_list");
    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static ClientModExceptions exceptions;
    private static Set<String> installedMods = Set.of();

    private ClientModAdmission() { }

    public static void register() {
        var loader = FabricLoader.getInstance();
        var config = loader.getConfigDir().resolve("goosetools");
        if (!Files.exists(config.resolve("enforce-client-mod-allowlist"))) return;

        try {
            installedMods = InstalledServerMods.read(loader);
            exceptions = ClientModExceptions.load(config.resolve("client-mod-exceptions.txt"));
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Could not read the server's client mod allowlist", exception);
        }
        GooseTools.LOGGER.info("Enforcing client mod allowlist ({} installed IDs, {} exception IDs)",
                installedMods.size(), exceptions.allowed().size());
        ServerConfigurationConnectionEvents.BEFORE_CONFIGURE.register((handler, server) -> {
            if (!ServerConfigurationNetworking.canSend(handler, ClientModListPayloads.Request.TYPE)) {
                handler.disconnect(Component.translatableWithFallback(
                        "disconnect.goosetools.mod_list_required",
                        "Install GooseTools %s to verify your mod list before joining this server. Download: %s",
                        GooseTools.VERSION, "https://github.com/Nineding/GooseTools/releases/tag/v" + GooseTools.VERSION));
                return;
            }
            var task = new VerifyModsTask(handler);
            ServerConfigurationNetworking.registerReceiver(handler, ClientModListPayloads.Report.TYPE,
                    (payload, context) -> task.receive(payload));
            handler.addTask(task);
        });
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("modallowlist")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_ADMIN))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word())
                        .executes(context -> edit(context.getSource(), StringArgumentType.getString(context, "id"), true))))
                .then(Commands.literal("remove").then(Commands.argument("id", StringArgumentType.word())
                        .executes(context -> edit(context.getSource(), StringArgumentType.getString(context, "id"), false))));
    }

    private static int list(CommandSourceStack source) {
        if (exceptions == null) return disabled(source);
        var ids = exceptions.allowed().stream().sorted().toList();
        source.sendSuccess(() -> message("list", "Client mod exceptions (%s): %s", ids.size(), String.join(", ", ids)), false);
        return ids.size();
    }

    private static int edit(CommandSourceStack source, String id, boolean add) {
        if (exceptions == null) return disabled(source);
        if (!validModId(id)) {
            source.sendFailure(message("invalid_id", "Invalid Fabric mod ID: %s", id));
            return 0;
        }
        if (installedMods.contains(id)) {
            source.sendFailure(message("installed", "%s is already allowed because it is installed on this server.", id));
            return 0;
        }
        try {
            if (!exceptions.setAllowed(id, add)) {
                source.sendFailure(add ? message("already_added", "%s is already a client mod exception.", id)
                        : message("already_removed", "%s is not a client mod exception.", id));
                return 0;
            }
            source.sendSuccess(() -> add ? message("added", "Allowed client mod %s.", id)
                    : message("removed", "Removed client mod exception %s.", id), true);
            return 1;
        } catch (IOException failure) {
            GooseTools.LOGGER.error("Could not save the client mod exceptions", failure);
            source.sendFailure(message("save_failed", "Could not save the client mod exceptions."));
            return 0;
        }
    }

    private static int disabled(CommandSourceStack source) {
        source.sendFailure(message("disabled", "The client mod allowlist is disabled on this server."));
        return 0;
    }

    private static Component message(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("command.goosetools.modallowlist." + key, fallback, args);
    }

    static boolean validModId(String id) {
        return MOD_ID.matcher(id).matches();
    }

    static boolean validReport(List<String> ids) {
        return ids.contains(GooseTools.MOD_ID) && new HashSet<>(ids).size() == ids.size()
                && ids.stream().allMatch(ClientModAdmission::validModId);
    }

    static List<String> extraMods(List<String> ids, Predicate<String> allowed) {
        return ids.stream().filter(allowed.negate()).sorted().toList();
    }

    private static final class VerifyModsTask implements ConfigurationTask {
        private final ServerConfigurationPacketListenerImpl handler;
        private final UUID nonce = UUID.randomUUID();
        private final AtomicReference<List<String>> report = new AtomicReference<>();
        private volatile long deadline;

        private VerifyModsTask(ServerConfigurationPacketListenerImpl handler) {
            this.handler = handler;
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
            Set<String> exceptionsAtAdmission = exceptions.allowed();
            List<String> extraMods = extraMods(ids, id -> installedMods.contains(id) || exceptionsAtAdmission.contains(id));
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
