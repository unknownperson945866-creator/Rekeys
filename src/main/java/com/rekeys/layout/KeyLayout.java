package com.rekeys.layout;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class KeyLayout {
    public int schemaVersion = 1;
    public String id = UUID.randomUUID().toString();
    public String name = "New Layout";
    public Map<String, String> bindings = new LinkedHashMap<>();
    public String activationKey = "key.keyboard.unbound";
    public long updatedAt = System.currentTimeMillis();

    public KeyLayout copy(String newName) {
        KeyLayout copy = new KeyLayout();
        copy.name = newName;
        copy.bindings.putAll(bindings);
        copy.activationKey = "key.keyboard.unbound";
        return copy;
    }
}
