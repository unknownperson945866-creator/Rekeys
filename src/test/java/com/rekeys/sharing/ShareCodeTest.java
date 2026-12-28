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
        char firstChecksumChar = exported.charAt("REKEYS1-".length());
        String corrupted = exported.substring(0, "REKEYS1-".length())
                + (firstChecksumChar == '0' ? '1' : '0')
                + exported.substring("REKEYS1-".length() + 1);

        assertThrows(java.io.IOException.class, () -> ShareCode.decode(corrupted));
    }
}
