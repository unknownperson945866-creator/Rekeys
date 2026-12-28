package com.rekeys.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.rekeys.config.ReKeysConfig;
import com.rekeys.keybind.BindingManager;
import com.rekeys.layout.KeyLayout;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class LayoutStorage {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path root;
    private final Path dir;

    public LayoutStorage() throws IOException {
        this(FabricLoader.getInstance().getConfigDir().resolve("rekeys"));
    }

    /** Injectable root for deterministic storage tests. */
    public LayoutStorage(Path root) throws IOException {
        this.root = Objects.requireNonNull(root, "root");
        this.dir = root.resolve("layouts");
        Files.createDirectories(dir);
        Files.createDirectories(root.resolve("backups"));
    }

    public List<KeyLayout> loadAll() throws IOException {
        List<KeyLayout> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path path : stream) {
                try {
                    KeyLayout layout = GSON.fromJson(Files.readString(path), KeyLayout.class);
                    if (layout == null || layout.bindings == null) {
                        System.err.println("[ReKeys] Skipped invalid layout file (missing fields): " + path.getFileName());
                        continue;
                    }
                    boolean repairedId = layout.id == null || !layout.id.matches("[0-9a-fA-F-]{36}");
                    if (repairedId) layout.id = UUID.randomUUID().toString();
                    if (!ids.add(layout.id)) {
                        System.err.println("[ReKeys] Skipped duplicate layout ID in " + path.getFileName());
                        continue;
                    }
                    if (layout.name == null || layout.name.isBlank()) layout.name = "Recovered Layout";
                    if (repairedId || !path.equals(pathFor(layout.id))) {
                        save(layout); // write canonical file before removing the old legacy filename
                        if (!path.equals(pathFor(layout.id))) Files.deleteIfExists(path);
                    }
                    out.add(layout);
                } catch (RuntimeException | IOException error) {
                    System.err.println("[ReKeys] Could not load " + path.getFileName()
                            + "; file was preserved and other layouts will continue loading: " + error.getMessage());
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
            System.err.println("[ReKeys] Could not read config.json; original file preserved: " + error.getMessage());
            return new ReKeysConfig();
        }
    }

    public void save(KeyLayout layout) throws IOException {
        if (layout == null || layout.id == null || layout.id.isBlank() || layout.bindings == null) {
            throw new IOException("Cannot save an invalid layout.");
        }
        layout.updatedAt = System.currentTimeMillis();
        Path destination = pathFor(layout.id);
        atomic(destination, GSON.toJson(layout));
        // Remove stale legacy/renamed files only after the new canonical file is durable.
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path path : stream) {
                if (path.equals(destination)) continue;
                try {
                    KeyLayout previous = GSON.fromJson(Files.readString(path), KeyLayout.class);
                    if (previous != null && layout.id.equals(previous.id)) Files.deleteIfExists(path);
                } catch (RuntimeException ignored) {
                    // Preserve unrelated/corrupt files.
                }
            }
        }
    }

    public void delete(KeyLayout layout) throws IOException {
        if (layout == null || layout.id == null) throw new IOException("Cannot delete an invalid layout.");
        boolean deleted = false;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.json")) {
            for (Path path : stream) {
                try {
                    KeyLayout stored = GSON.fromJson(Files.readString(path), KeyLayout.class);
                    if (stored != null && layout.id.equals(stored.id)) deleted |= Files.deleteIfExists(path);
                } catch (RuntimeException ignored) {
                    // Never delete a file whose identity cannot be established.
                }
            }
        }
        if (!deleted) throw new IOException("No stored file was found for layout " + layout.id + ".");
    }

    public void backup(String label, String json) throws IOException {
        String unique = System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
        atomic(root.resolve("backups").resolve(unique + "-" + clean(label) + ".json"), json);
    }

    public void saveConfig(String json) throws IOException {
        atomic(root.resolve("config.json"), json);
    }

    public BindingManager.ApplyResult restoreLatestBackup() throws IOException {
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
        BindingManager.ApplyResult result = BindingManager.apply(backup);
        if (!result.successful()) {
            throw new IOException("Backup found, but no controls were restored ("
                    + result.applied() + " changed, " + result.unchanged() + " unchanged, "
                    + result.missing() + " missing, " + result.invalid() + " invalid).");
        }
        return result;
    }

    private Path pathFor(String id) {
        String safe = id.replaceAll("[^a-zA-Z0-9-]", "_");
        return dir.resolve("layout-" + safe + ".json");
    }

    private void atomic(Path path, String value) throws IOException {
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try {
            Files.writeString(temp, value, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String clean(String value) {
        String safe = value == null ? "layout" : value.replaceAll("[^a-zA-Z0-9._-]", "_");
        return safe.isBlank() ? "layout" : safe.substring(0, Math.min(48, safe.length()));
    }
}
