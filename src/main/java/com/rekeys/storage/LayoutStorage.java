package com.rekeys.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.rekeys.config.ReKeysConfig;
import com.rekeys.layout.KeyLayout;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class LayoutStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path root = FabricLoader.getInstance().getConfigDir().resolve("rekeys");
    private final Path dir = root.resolve("layouts");

    public LayoutStorage() throws IOException {
        Files.createDirectories(dir);
        Files.createDirectories(root.resolve("backups"));
    }

    public List<KeyLayout> loadAll() throws IOException {
        List<KeyLayout> out = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path path : stream) {
                try {
                    KeyLayout layout = GSON.fromJson(Files.readString(path), KeyLayout.class);
                    if (layout != null && layout.id != null && layout.bindings != null) out.add(layout);
                    else System.err.println("[ReKeys] Skipped invalid layout file: " + path.getFileName());
                } catch (RuntimeException error) {
                    System.err.println("[ReKeys] Could not load " + path.getFileName() + ": " + error.getMessage());
                }
            }
        }
        return out;
    }

    public ReKeysConfig loadConfig() throws IOException {
        Path path = root.resolve("config.json");
        if (!Files.exists(path)) return new ReKeysConfig();
        try {
            ReKeysConfig config = GSON.fromJson(Files.readString(path), ReKeysConfig.class);
            return config == null ? new ReKeysConfig() : config;
        } catch (RuntimeException error) {
            System.err.println("[ReKeys] Could not read config.json: " + error.getMessage());
            return new ReKeysConfig();
        }
    }

    public void save(KeyLayout layout) throws IOException {
        if (layout == null || layout.id == null || layout.id.isBlank() || layout.bindings == null) {
            throw new IOException("Cannot save an invalid layout.");
        }
        layout.updatedAt = System.currentTimeMillis();
        atomic(dir.resolve(clean(layout.name) + "-" + idPrefix(layout.id) + ".json"), GSON.toJson(layout));
    }

    public void delete(KeyLayout layout) throws IOException {
        if (layout == null || layout.id == null) throw new IOException("Cannot delete an invalid layout.");
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*-" + idPrefix(layout.id) + ".json")) {
            for (Path path : stream) Files.deleteIfExists(path);
        }
    }

    public void backup(String label, String json) throws IOException {
        String unique = System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
        atomic(root.resolve("backups").resolve(unique + "-" + clean(label) + ".json"), json);
    }

    public void saveConfig(String json) throws IOException {
        atomic(root.resolve("config.json"), json);
    }

    public void restoreLatestBackup() throws IOException {
        Path backups = root.resolve("backups");
        Path latest = null;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(backups, "*.json")) {
            for (Path path : stream) {
                if (latest == null || Files.getLastModifiedTime(path).compareTo(Files.getLastModifiedTime(latest)) > 0)
                    latest = path;
            }
        }
        if (latest == null) throw new IOException("No backup exists.");
        KeyLayout backup;
        try {
            backup = GSON.fromJson(Files.readString(latest), KeyLayout.class);
        } catch (RuntimeException error) {
            throw new IOException("Latest backup is invalid: " + error.getMessage(), error);
        }
        if (backup == null || backup.bindings == null) throw new IOException("Latest backup is invalid.");
        var result = com.rekeys.keybind.BindingManager.apply(backup);
        if (!result.successful()) {
            throw new IOException("Backup found, but no bindings could be restored (0/" + result.requested() + ").");
        }
    }

    private void atomic(Path path, String value) throws IOException {
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, value, StandardCharsets.UTF_8);
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String idPrefix(String id) {
        return id.substring(0, Math.min(8, id.length()));
    }

    private static String clean(String value) {
        String safe = value == null ? "layout" : value.replaceAll("[^a-zA-Z0-9._-]", "_");
        return safe.isBlank() ? "layout" : safe.substring(0, Math.min(48, safe.length()));
    }
}
