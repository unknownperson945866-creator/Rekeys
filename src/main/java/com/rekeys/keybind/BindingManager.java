package com.rekeys.keybind;

import com.rekeys.layout.KeyLayout;
import com.rekeys.mixin.KeyBindingAccessor;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import java.util.*;

public final class BindingManager {
    private BindingManager() {}

    public static KeyLayout capture(String name) {
        KeyLayout layout = new KeyLayout();
        layout.name = name;
        for (var entry : KeyBindingAccessor.rekeys$getKeysById().entrySet()) {
            if (entry.getKey().startsWith("key.rekeys.")) continue;
            layout.bindings.put(entry.getKey(), entry.getValue().getBoundKey().getTranslationKey());
        }
        return layout;
    }

    public static int apply(KeyLayout layout) {
        Map<String, KeyBinding> all = KeyBindingAccessor.rekeys$getKeysById();
        int applied = 0;
        for (var entry : layout.bindings.entrySet()) {
            if (entry.getKey().startsWith("key.rekeys.")) continue;
            KeyBinding binding = all.get(entry.getKey());
            if (binding == null || entry.getValue() == null) continue;
            try {
                binding.setBoundKey(InputUtil.fromTranslationKey(entry.getValue()));
                applied++;
            } catch (RuntimeException ignored) { }
        }
        KeyBinding.updateKeysByCode();
        KeyBinding.unpressAll();
        return applied;
    }

    public static Map<String, String> conflicts(KeyLayout layout) {
        Map<String, String> seen = new HashMap<>(), conflicts = new LinkedHashMap<>();
        for (var entry : layout.bindings.entrySet()) {
            String key = entry.getValue();
            if (key == null || key.endsWith(".unbound")) continue;
            String previous = seen.putIfAbsent(key, entry.getKey());
            if (previous != null) conflicts.put(entry.getKey(), previous);
        }
        return conflicts;
    }
}
