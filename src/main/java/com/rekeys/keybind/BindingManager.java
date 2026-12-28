package com.rekeys.keybind;

import com.rekeys.layout.KeyLayout;
import com.rekeys.mixin.KeyBindingAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import java.util.*;

public final class BindingManager {
    private BindingManager() {}

    public record ApplyResult(int requested, int applied, int unchanged, int missing, int invalid, List<String> errors) {
        public boolean successful() { return applied > 0 || (requested > 0 && unchanged == requested); }
    }

    public static KeyLayout capture(String name) {
        KeyLayout layout = new KeyLayout();
        layout.name = name;
        for (var entry : KeyBindingAccessor.rekeys$getKeysById().entrySet()) {
            if (entry.getKey().startsWith("key.rekeys.")) continue;
            layout.bindings.put(entry.getKey(), entry.getValue().getBoundKeyTranslationKey());
        }
        return layout;
    }

    public static ApplyResult apply(KeyLayout layout) {
        Map<String, KeyBinding> all = KeyBindingAccessor.rekeys$getKeysById();
        int requested = 0, applied = 0, unchanged = 0, missing = 0, invalid = 0;
        List<String> errors = new ArrayList<>();
        if (layout == null || layout.bindings == null) {
            return new ApplyResult(0, 0, 0, 0, 1, List.of("Layout or binding map is missing."));
        }

        for (var entry : layout.bindings.entrySet()) {
            String id = entry.getKey();
            if (id == null || id.startsWith("key.rekeys.")) continue;
            requested++;
            KeyBinding binding = all.get(id);
            if (binding == null) {
                missing++;
                errors.add(id + ": control is not registered in this Minecraft instance.");
                continue;
            }
            String translationKey = entry.getValue();
            if (translationKey == null || translationKey.isBlank()) {
                invalid++;
                errors.add(id + ": saved key value is empty.");
                continue;
            }
            try {
                InputUtil.Key key = InputUtil.fromTranslationKey(translationKey);
                if (key == null || (!translationKey.equals(key.getTranslationKey())
                        && !translationKey.endsWith(".unknown") && !translationKey.endsWith(".unbound"))) {
                    invalid++;
                    errors.add(id + ": saved key value '" + translationKey + "' could not be decoded.");
                } else if (translationKey.equals(binding.getBoundKeyTranslationKey())) {
                    unchanged++;
                } else {
                    String previous = binding.getBoundKeyTranslationKey();
                    binding.setBoundKey(key);
                    if (translationKey.equals(binding.getBoundKeyTranslationKey())) {
                        applied++;
                    } else {
                        binding.setBoundKey(InputUtil.fromTranslationKey(previous));
                        invalid++;
                        errors.add(id + ": Minecraft did not retain the requested key value.");
                    }
                }
            } catch (RuntimeException error) {
                invalid++;
                errors.add(id + ": invalid key '" + translationKey + "' (" + error.getClass().getSimpleName() + ").");
            }
        }

        KeyBinding.updateKeysByCode();
        KeyBinding.unpressAll();
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && (applied > 0 || unchanged > 0)) client.options.write();
        if (requested == 0) errors.add("The layout contains no applicable Minecraft controls.");
        return new ApplyResult(requested, applied, unchanged, missing, invalid, List.copyOf(errors));
    }

    public static Map<String, String> conflicts(KeyLayout layout) {
        Map<String, String> seen = new HashMap<>(), conflicts = new LinkedHashMap<>();
        if (layout == null || layout.bindings == null) return conflicts;
        for (var entry : layout.bindings.entrySet()) {
            String key = entry.getValue();
            if (key == null || key.endsWith(".unbound") || key.endsWith(".unknown")) continue;
            String previous = seen.putIfAbsent(key, entry.getKey());
            if (previous != null) conflicts.put(entry.getKey(), previous);
        }
        return conflicts;
    }
}
