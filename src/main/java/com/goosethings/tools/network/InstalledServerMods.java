package com.goosethings.tools.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

final class InstalledServerMods {
    private static final String METADATA = "fabric.mod.json";

    private InstalledServerMods() { }

    static Set<String> read(FabricLoader loader) throws IOException {
        Set<String> ids = new HashSet<>();
        loader.getAllMods().forEach(mod -> ids.add(mod.getMetadata().getId()));
        // Fabric excludes client-only mods from the dedicated runtime, even when their jars are installed.
        addInstalledJars(loader.getGameDir().resolve("mods"), ids);
        return Set.copyOf(ids);
    }

    static void addInstalledJars(Path mods, Set<String> ids) throws IOException {
        try (var paths = Files.list(mods)) {
            for (Path path : paths.filter(InstalledServerMods::isModJar).toList()) {
                try (var jar = new ZipFile(path.toFile())) {
                    var entry = jar.getEntry(METADATA);
                    if (entry == null) continue;
                    JsonObject metadata;
                    try (var contents = jar.getInputStream(entry)) {
                        metadata = readMetadata(contents);
                    }
                    ids.add(metadata.get("id").getAsString());
                    for (String nested : nestedJars(metadata)) {
                        var nestedEntry = jar.getEntry(nested);
                        if (nestedEntry == null) {
                            throw new IOException("Missing nested mod " + nested + " in " + path);
                        }
                        try (var contents = jar.getInputStream(nestedEntry)) {
                            addNestedJar(contents.readAllBytes(), ids);
                        }
                    }
                }
            }
        }
    }

    private static boolean isModJar(Path path) {
        String name = path.getFileName().toString();
        try {
            return name.endsWith(".jar") && !name.startsWith(".") && Files.isRegularFile(path)
                    && !Files.isHidden(path);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void addNestedJar(byte[] archive, Set<String> ids) throws IOException {
        JsonObject metadata = null;
        try (var jar = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (var entry = jar.getNextEntry(); entry != null; entry = jar.getNextEntry()) {
                if (METADATA.equals(entry.getName())) {
                    metadata = readMetadata(jar);
                    break;
                }
            }
        }
        if (metadata == null) return;
        ids.add(metadata.get("id").getAsString());
        Set<String> nested = nestedJars(metadata);
        if (nested.isEmpty()) return;
        try (var jar = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (var entry = jar.getNextEntry(); entry != null; entry = jar.getNextEntry()) {
                if (nested.contains(entry.getName())) addNestedJar(jar.readAllBytes(), ids);
            }
        }
    }

    private static JsonObject readMetadata(InputStream in) throws IOException {
        return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static Set<String> nestedJars(JsonObject metadata) {
        Set<String> paths = new HashSet<>();
        if (metadata.has("jars")) {
            metadata.getAsJsonArray("jars").forEach(entry ->
                    paths.add(entry.getAsJsonObject().get("file").getAsString()));
        }
        return paths;
    }
}
