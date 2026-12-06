package com.goosethings.tools.network;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Keeps administrator choices when a release adds or removes default exceptions. */
final class ClientModExceptions {
    private static final String DEFAULTS = "/client-mod-exceptions.txt";
    private final Path file;
    private final Set<String> defaults;
    private Map<String, Boolean> overrides;
    private volatile Set<String> allowed;

    private ClientModExceptions(Path file, Set<String> defaults, Map<String, Boolean> overrides) {
        this.file = file;
        this.defaults = Set.copyOf(defaults);
        this.overrides = Map.copyOf(overrides);
        allowed = effective(overrides);
    }

    static ClientModExceptions load(Path file) throws IOException {
        Set<String> defaults = new HashSet<>();
        try (var data = ClientModExceptions.class.getResourceAsStream(DEFAULTS)) {
            if (data == null) throw new IOException("Missing built-in mod exceptions");
            for (String line : lines(new String(data.readAllBytes(), StandardCharsets.UTF_8).lines().toList())) {
                defaults.add(checkedId(line));
            }
        }
        return load(file, defaults);
    }

    static ClientModExceptions load(Path file, Set<String> defaults) throws IOException {
        Map<String, Boolean> overrides = new TreeMap<>();
        if (Files.exists(file)) {
            for (String line : lines(Files.readAllLines(file))) {
                char sign = line.charAt(0);
                if (sign != '+' && sign != '-') throw new IOException("Invalid mod exception entry: " + line);
                overrides.put(checkedId(line.substring(1)), sign == '+');
            }
        }
        return new ClientModExceptions(file, defaults, overrides);
    }

    Set<String> allowed() {
        return allowed;
    }

    synchronized boolean setAllowed(String id, boolean allow) throws IOException {
        checkedId(id);
        if (allowed.contains(id) == allow) return false;
        var next = new TreeMap<>(overrides);
        // Retain the explicit choice even if a later release changes the bundled defaults.
        next.put(id, allow);
        var entries = new ArrayList<String>();
        next.forEach((mod, enabled) -> entries.add((enabled ? "+" : "-") + mod));
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), ".client-mod-exceptions-", ".tmp");
        try {
            Files.write(temporary, entries);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        overrides = Map.copyOf(next);
        allowed = effective(next);
        return true;
    }

    private Set<String> effective(Map<String, Boolean> overrides) {
        var ids = new HashSet<>(defaults);
        overrides.forEach((id, enabled) -> {
            if (enabled) ids.add(id);
            else ids.remove(id);
        });
        return Set.copyOf(ids);
    }

    private static List<String> lines(List<String> lines) {
        return lines.stream().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
    }

    private static String checkedId(String id) throws IOException {
        if (!ClientModAdmission.validModId(id)) throw new IOException("Invalid Fabric mod ID: " + id);
        return id;
    }
}
