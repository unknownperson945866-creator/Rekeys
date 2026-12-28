package com.rekeys.keybind;

import com.rekeys.ReKeysClient;
import com.rekeys.layout.KeyLayout;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

import java.util.LinkedHashMap;
import java.util.Map;

public final class LayoutActivationKeys {
    private static final Map<String, KeyBinding> KEYS = new LinkedHashMap<>();

    private LayoutActivationKeys() {}

    public static void registerAll() {
        for (KeyLayout layout : ReKeysClient.INSTANCE.layouts) register(layout);
        KeyBinding.updateKeysByCode();
    }

    public static void register(KeyLayout layout) {
        if (layout == null || layout.id == null || layout.id.isBlank() || KEYS.containsKey(layout.id)) return;
        InputUtil.Key key = parse(layout.activationKey);
        if (!key.equals(InputUtil.UNKNOWN_KEY)) {
            for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
                if (ReKeysClient.INSTANCE.find(entry.getKey()) != null && entry.getValue().getBoundKey().equals(key)) {
                    System.err.println("[ReKeys] Duplicate activation key on layout '" + layout.name + "'; leaving it unbound.");
                    key = InputUtil.UNKNOWN_KEY;
                    break;
                }
            }
        }
        KeyBinding binding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rekeys.activate." + layout.id.replace("-", ""),
                key.getCategory(), key.getCode(), ReKeysKeyCategories.MAIN));
        binding.setBoundKey(key);
        KEYS.put(layout.id, binding);
        KeyBinding.updateKeysByCode();
    }

    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        // Do not consume activation presses while a screen or text editor is open.
        if (client.currentScreen != null || client.player == null) return;
        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            if (ReKeysClient.INSTANCE.find(entry.getKey()) == null) continue;
            if (entry.getValue().wasPressed()) ReKeysClient.INSTANCE.activate(entry.getKey());
        }
    }

    public static String getBoundKey(String layoutId) {
        KeyBinding binding = KEYS.get(layoutId);
        return binding == null ? InputUtil.UNKNOWN_KEY.getTranslationKey() : binding.getBoundKeyTranslationKey();
    }

    public static String getBoundKeyDisplay(String layoutId) {
        KeyBinding binding = KEYS.get(layoutId);
        return binding == null ? InputUtil.UNKNOWN_KEY.getLocalizedText().getString()
                : binding.getBoundKeyLocalizedText().getString();
    }

    public static void setBoundKey(KeyLayout layout, InputUtil.Key key) {
        if (layout == null || key == null) throw new IllegalArgumentException("Layout and key are required.");
        register(layout);
        KeyBinding binding = KEYS.get(layout.id);
        if (binding == null) throw new IllegalStateException("Activation keybinding could not be registered.");

        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            if (!entry.getKey().equals(layout.id) && ReKeysClient.INSTANCE.find(entry.getKey()) != null
                    && !key.equals(InputUtil.UNKNOWN_KEY) && entry.getValue().getBoundKey().equals(key)) {
                throw new IllegalArgumentException("That key is already assigned to another layout.");
            }
        }

        InputUtil.Key old = binding.getBoundKey();
        String oldSaved = layout.activationKey;
        binding.setBoundKey(key);
        layout.activationKey = key.getTranslationKey();
        KeyBinding.updateKeysByCode();
        KeyBinding.unpressAll();
        try {
            ReKeysClient.INSTANCE.saveLayoutOrThrow(layout);
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.options != null) client.options.write();
        } catch (RuntimeException error) {
            binding.setBoundKey(old);
            layout.activationKey = oldSaved;
            KeyBinding.updateKeysByCode();
            throw error;
        }
    }

    public static void unregister(String layoutId) {
        KeyBinding binding = KEYS.remove(layoutId);
        if (binding != null) {
            binding.setBoundKey(InputUtil.UNKNOWN_KEY);
            KeyBinding.updateKeysByCode();
            KeyBinding.unpressAll();
        }
    }

    private static InputUtil.Key parse(String translation) {
        if (translation == null || translation.isBlank()
                || translation.endsWith(".unbound") || translation.endsWith(".unknown")) {
            return InputUtil.UNKNOWN_KEY;
        }
        try {
            return InputUtil.fromTranslationKey(translation);
        } catch (RuntimeException error) {
            System.err.println("[ReKeys] Invalid saved activation key '" + translation + "': " + error.getMessage());
            return InputUtil.UNKNOWN_KEY;
        }
    }
}
