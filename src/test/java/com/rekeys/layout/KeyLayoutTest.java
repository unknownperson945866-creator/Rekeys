package com.rekeys.layout;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class KeyLayoutTest {
    @Test
    void duplicateGetsIndependentIdentityAndActivationKey() {
        KeyLayout original = new KeyLayout();
        original.name = "Original";
        original.activationKey = "key.keyboard.f8";
        original.bindings.put("key.forward", "key.keyboard.w");

        KeyLayout copy = original.copy("Copy");
        assertNotEquals(original.id, copy.id);
        assertEquals("key.keyboard.unbound", copy.activationKey);
        assertEquals(original.bindings, copy.bindings);

        copy.bindings.put("key.jump", "key.keyboard.space");
        assertFalse(original.bindings.containsKey("key.jump"));
    }

    @Test
    void renameDoesNotChangeStableIdentity() {
        KeyLayout layout = new KeyLayout();
        String id = layout.id;
        layout.name = "Renamed";
        assertEquals(id, layout.id);
    }
}
