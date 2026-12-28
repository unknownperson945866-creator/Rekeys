package com.rekeys.sharing;

import com.rekeys.layout.KeyLayout;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShareCodeTest {
    @Test
    void freshlyExportedCodeCanBeDecodedForImport() throws Exception {
        KeyLayout original = new KeyLayout();
        original.name = "Touch Layout";
        original.activationKey = "key.keyboard.f6";
        original.bindings.put("key.forward", "key.keyboard.w");
        original.bindings.put("key.jump", "key.keyboard.space");
        original.bindings.put("key.attack", "key.mouse.left");

        String exported = ShareCode.encode(original);
        KeyLayout imported = ShareCode.decode(exported);

        assertEquals(original.name, imported.name);
        assertEquals(original.activationKey, imported.activationKey);
        assertEquals(original.bindings, imported.bindings);
        assertNotEquals(original.id, imported.id, "An imported layout must receive its own independent ID.");
    }

    @Test
    void rejectsCorruptedShareCode() throws Exception {
        KeyLayout original = new KeyLayout();
        original.bindings.put("key.forward", "key.keyboard.w");
        String exported = ShareCode.encode(original);
        String corrupted = exported.substring(0, exported.length() - 1)
                + (exported.endsWith("A") ? "B" : "A");

        assertThrows(java.io.IOException.class, () -> ShareCode.decode(corrupted));
    }
}
