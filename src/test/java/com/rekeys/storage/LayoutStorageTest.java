package com.rekeys.storage;

import com.rekeys.layout.KeyLayout;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LayoutStorageTest {
    @TempDir Path tempDir;

    @Test
    void renameReusesStableIdAndDoesNotLeaveDuplicateFiles() throws Exception {
        LayoutStorage storage = new LayoutStorage(tempDir.resolve("rekeys"));
        KeyLayout layout = new KeyLayout();
        layout.name = "Old Name";
        layout.bindings.put("key.forward", "key.keyboard.w");
        storage.save(layout);

        String stableId = layout.id;
        layout.name = "New Name";
        storage.save(layout);

        try (var files = Files.list(tempDir.resolve("rekeys/layouts"))) {
            assertEquals(1, files.filter(path -> path.toString().endsWith(".json")).count());
        }
        assertEquals(stableId, storage.loadAll().get(0).id);
        assertEquals("New Name", storage.loadAll().get(0).name);
    }

    @Test
    void deleteRemovesOnlyTheMatchingLayout() throws Exception {
        LayoutStorage storage = new LayoutStorage(tempDir.resolve("rekeys"));
        KeyLayout first = new KeyLayout();
        KeyLayout second = new KeyLayout();
        storage.save(first);
        storage.save(second);

        storage.delete(first);

        var remaining = storage.loadAll();
        assertEquals(1, remaining.size());
        assertEquals(second.id, remaining.get(0).id);
    }

    @Test
    void failedDirectoryInitializationIsReported() throws Exception {
        Path root = tempDir.resolve("broken");
        Files.createDirectories(root);
        Files.writeString(root.resolve("layouts"), "not a directory");
        assertThrows(IOException.class, () -> new LayoutStorage(root));
    }
}
