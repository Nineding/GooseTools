package com.goosethings.tools.network;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientModAdmissionTest {
    @TempDir Path mods;

    @Test
    void permitsOptionalModsToBeOmittedAndDetectsExtras() {
        var allowed = Set.of("goosetools", "cloth-config", "invmove");
        assertEquals(List.of(), ClientModAdmission.extraMods(List.of("goosetools"), allowed));
        assertEquals(List.of(), ClientModAdmission.extraMods(List.of("goosetools", "invmove"), allowed));
        assertEquals(List.of("extra_lib", "extra_mod"),
                ClientModAdmission.extraMods(List.of("extra_mod", "goosetools", "extra_lib"), allowed));
    }

    @Test
    void requiresAWellFormedReport() {
        assertTrue(ClientModAdmission.validReport(List.of("goosetools", "fabric-api")));
        assertFalse(ClientModAdmission.validReport(List.of()));
        assertFalse(ClientModAdmission.validReport(List.of("invmove")));
        assertFalse(ClientModAdmission.validReport(List.of("goosetools", "goosetools")));
        assertFalse(ClientModAdmission.validReport(List.of("goosetools", "bad id")));
    }

    @Test
    void readsInstalledClientOnlyAndDeclaredNestedMods() throws IOException {
        var nestedMetadata = """
                {"id":"client_api","environment":"client"}
                """;
        var metadata = """
                {"id":"client_mod","environment":"client","jars":[{"file":"client-api.jar"}]}
                """;
        Files.write(mods.resolve("client-mod.jar"), jar(Map.of(
                "fabric.mod.json", metadata.getBytes(StandardCharsets.UTF_8),
                "client-api.jar", jar(Map.of("fabric.mod.json", nestedMetadata.getBytes(StandardCharsets.UTF_8))),
                "undeclared.jar", jar(Map.of("fabric.mod.json", "{\"id\":\"undeclared\"}".getBytes(StandardCharsets.UTF_8))))));
        Files.write(mods.resolve("disabled.jar.disabled"), jar(Map.of(
                "fabric.mod.json", "{\"id\":\"disabled\"}".getBytes(StandardCharsets.UTF_8))));
        var archive = Files.createDirectory(mods.resolve("backups"));
        Files.write(archive.resolve("old.jar"), jar(Map.of(
                "fabric.mod.json", "{\"id\":\"old\"}".getBytes(StandardCharsets.UTF_8))));

        var ids = new HashSet<String>();
        InstalledServerMods.addInstalledJars(mods, ids);
        assertEquals(Set.of("client_mod", "client_api"), ids);
    }

    private static byte[] jar(Map<String, byte[]> entries) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var jar = new ZipOutputStream(bytes)) {
            for (var entry : entries.entrySet()) {
                jar.putNextEntry(new ZipEntry(entry.getKey()));
                jar.write(entry.getValue());
                jar.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
