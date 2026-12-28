package com.goosethings.tools.client.shader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class GgdShaderProfileTest {
    @TempDir Path directory;
    private Path pack, options, backup;

    @BeforeEach
    void createPack() throws IOException {
        pack = directory.resolve("ComplementaryReimagined + EuphoriaPatches");
        options = directory.resolve(pack.getFileName() + ".txt");
        backup = directory.resolve(options.getFileName() + ".goosetools.bak");
        Files.createDirectories(pack.resolve("shaders"));
        Files.writeString(pack.resolve("shaders/shaders.properties"), "# no named profiles\n");
    }

    @Test
    void firstSetupUsesTheMapPresetEvenWithoutPopular() throws IOException {
        GgdShaderProfile.apply(pack);
        Properties saved = readOptions();
        assertEquals(49, saved.size());
        assertEquals("192", saved.getProperty("COLORED_LIGHTING"));
        assertEquals("true", saved.getProperty("BLOCKLIGHT_CAUSTICS"));
        assertEquals("1.3", saved.getProperty("WATER_CAUSTIC_STRENGTH"));
        assertEquals("-1", saved.getProperty("AURORA_COLOR_PRESET"));
        assertFalse(saved.stringPropertyNames().stream().anyMatch(k -> k.contains("EUPHORIA_PATCHES")));
        assertFalse(Files.exists(backup));
    }

    @Test
    void reapplyOnlyReplacesPresetKeysAndPreservesBackup() throws IOException {
        Files.writeString(pack.resolve("shaders/shaders.properties"),
                "profile2.POPULAR=COLORED_LIGHTING=32 BLOOM_STRENGTH=0.12 !BLOCKLIGHT_CAUSTICS\n");
        String personal = "BLOOM_STRENGTH=0.21\nCOLORED_LIGHTING=64\n"
                + "AAB_FOR_EUPHORIA_PATCHES_VERSION_1_11_8=true\nBLOCKLIGHT_CAUSTICS=false\n";
        Files.writeString(options, personal);
        GgdShaderProfile.apply(pack);
        Properties saved = readOptions();
        assertEquals(51, saved.size());
        assertEquals("0.21", saved.getProperty("BLOOM_STRENGTH"));
        assertEquals("true", saved.getProperty("AAB_FOR_EUPHORIA_PATCHES_VERSION_1_11_8"));
        assertEquals("192", saved.getProperty("COLORED_LIGHTING"));
        assertEquals("true", saved.getProperty("BLOCKLIGHT_CAUSTICS"));
        GgdShaderProfile.apply(pack);
        assertEquals(personal, Files.readString(backup));
        assertEquals(saved, readOptions());
    }

    @Test
    void missingPackOrUnreadableSettingsNeverOverwriteTheOriginal() throws IOException {
        String invalid = "INVALID=\\uZZZZ\n";
        Files.writeString(options, invalid);
        assertThrows(IOException.class, () -> GgdShaderProfile.apply(pack));
        assertEquals(invalid, Files.readString(options));
        assertFalse(Files.exists(backup));
        assertThrows(IOException.class, () -> GgdShaderProfile.apply(directory.resolve("missing")));
        assertFalse(Files.exists(directory.resolve("missing.txt")));
    }

    private Properties readOptions() throws IOException {
        var settings = new Properties();
        try (var in = Files.newInputStream(options)) {
            settings.load(in);
        }
        return settings;
    }
}
