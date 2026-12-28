package com.goosethings.tools.client.shader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/** Apply the map's own options without inheriting changes to the pack's POPULAR preset. */
final class GgdShaderProfile {
    private static final String PRESET = "/goosetools-shader.properties";

    private GgdShaderProfile() {}

    static void apply(Path pack) throws IOException {
        if (!Files.isRegularFile(pack.resolve("shaders/shaders.properties"))) {
            throw new IOException("Missing shaders/shaders.properties");
        }
        Properties preset = new Properties();
        try (InputStream input = GgdShaderProfile.class.getResourceAsStream(PRESET)) {
            if (input == null) throw new IOException("Missing " + PRESET);
            preset.load(input);
        }

        Path options = pack.resolveSibling(pack.getFileName() + ".txt");
        Properties current = new Properties();
        if (Files.isRegularFile(options)) {
            try (InputStream input = Files.newInputStream(options)) {
                current.load(input);
            } catch (IllegalArgumentException e) {
                throw new IOException("Invalid Iris shader options", e);
            }
            // Repeated clicks must not replace the last useful backup with the preset.
            if (current.entrySet().containsAll(preset.entrySet())) return;
            backup(options);
        }
        current.putAll(preset);
        Path temp = Files.createTempFile(options.getParent(), "goosetools-shader-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temp)) {
                current.store(output, "GooseTools shader preset");
            }
            try {
                Files.move(temp, options, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, options, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static void backup(Path path) throws IOException {
        if (Files.isRegularFile(path)) {
            Files.copy(path, path.resolveSibling(path.getFileName() + ".goosetools.bak"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
