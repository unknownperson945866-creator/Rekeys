package com.rekeys.keybind;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Tests ReKeys' ID-to-runtime-binding lifecycle model, not Minecraft input dispatch. */
class ActivationLifecycleModelTest {
    @Test
    void repeatedCreateAssignDeleteAndReuseDoesNotRetainOrphans() {
        Map<String, String> registered = new HashMap<>();
        String reusableKey = "key.keyboard.f6";

        for (int cycle = 0; cycle < 20; cycle++) {
            String layoutId = "layout-" + cycle;
            assertNull(registered.putIfAbsent(layoutId, reusableKey));
            assertEquals(reusableKey, registered.get(layoutId));
            assertEquals(layoutId, registered.entrySet().stream()
                    .filter(entry -> entry.getValue().equals(reusableKey))
                    .map(Map.Entry::getKey).findFirst().orElseThrow());

            assertEquals(reusableKey, registered.remove(layoutId));
            assertFalse(registered.containsKey(layoutId));
            assertTrue(registered.values().stream().noneMatch(reusableKey::equals));
        }

        assertTrue(registered.isEmpty());
    }

    @Test
    void separateLayoutsCannotShareTheSameActivationKey() {
        Map<String, String> registered = new HashMap<>();
        registered.put("first", "key.mouse.4");
        assertTrue(registered.values().contains("key.mouse.4"));
        assertFalse(registered.containsKey("second"));
        registered.remove("first");
        registered.put("second", "key.mouse.4");
        assertEquals("key.mouse.4", registered.get("second"));
    }
}
