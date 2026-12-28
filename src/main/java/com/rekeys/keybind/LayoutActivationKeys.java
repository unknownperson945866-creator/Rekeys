package com.rekeys.keybind;

import com.rekeys.ReKeysClient;
import com.rekeys.layout.KeyLayout;
import com.rekeys.mixin.KeyBindingAccessor;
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
        if (hasConflict(key, null)) {
            System.err.println("[ReKeys] Saved activation key for '" + layout.name
                    + "' conflicts with another Minecraft control; leaving it unbound.");
            key = InputUtil.UNKNOWN_KEY;
        }
        String bindingId = "key.rekeys.activate." + layout.id.replace("-", "");
        KeyBinding existing = KeyBinding.byId(bindingId);
        if (existing != null) {
            // Recover a stale entry left by an interrupted reload without registering twice.
            KeyBindingAccessor.rekeys$getKeysById().remove(bindingId, existing);
            KeyBinding.updateKeysByCode();
        }
        // Fabric's helper intentionally rejects registrations after GameOptions is created.
        // The vanilla constructor registers this binding in KeyBinding's runtime lookup maps;
        // ReKeys persists its own activation value in the layout JSON, not options.txt.
        KeyBinding binding = new KeyBinding(bindingId, key.getCategory(), key.getCode(),
                ReKeysKeyCategories.MAIN);
        binding.setBoundKey(key);
        KEYS.put(layout.id, binding);
        KeyBinding.updateKeysByCode();
    }

    public static void tick() {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean gameplayInputAllowed = client.currentScreen == null && client.player != null;
        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            // Always drain queued presses. Otherwise a press made while chat or a GUI is
            // open could activate unexpectedly after the screen closes.
            boolean pressed = entry.getValue().wasPressed();
            if (pressed && gameplayInputAllowed && ReKeysClient.INSTANCE.find(entry.getKey()) != null) {
                ReKeysClient.INSTANCE.activate(entry.getKey());
            }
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

        if (hasConflict(key, binding)) {
            throw new IllegalArgumentException("That key is already assigned to another Minecraft or ReKeys control.");
        }

        String old = binding.getBoundKeyTranslationKey();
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
            binding.setBoundKey(InputUtil.fromTranslationKey(old));
            layout.activationKey = oldSaved;
            KeyBinding.updateKeysByCode();
            throw error;
        }
    }

    public static void unregister(String layoutId) {
        KeyBinding binding = KEYS.remove(layoutId);
        if (binding != null) {
            binding.setBoundKey(InputUtil.UNKNOWN_KEY);
            KeyBindingAccessor.rekeys$getKeysById().remove(binding.getId(), binding);
            KeyBinding.updateKeysByCode();
            KeyBinding.unpressAll();
        }
    }

    private static boolean hasConflict(InputUtil.Key key, KeyBinding ignored) {
        if (key == null || key.equals(InputUtil.UNKNOWN_KEY)) return false;
        for (Map.Entry<String, KeyBinding> entry : KeyBindingAccessor.rekeys$getKeysById().entrySet()) {
            KeyBinding other = entry.getValue();
            if (other == ignored || entry.getKey().startsWith("key.rekeys.activate.")) continue;
            if (key.getTranslationKey().equals(other.getBoundKeyTranslationKey())) return true;
        }
        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            if (entry.getValue() != ignored && ReKeysClient.INSTANCE.find(entry.getKey()) != null
                    && key.getTranslationKey().equals(entry.getValue().getBoundKeyTranslationKey())) return true;
        }
        return false;
    }

    private static InputUtil.Key parse(String translation) {
        if (translation == null || translation.isBlank()
                || translation.endsWith(".unbound") || translation.endsWith(".unknown")) {
            return InputUtil.UNKNOWN_KEY;
        }
        try {
            InputUtil.Key key = InputUtil.fromTranslationKey(translation);
            if (!translation.equals(key.getTranslationKey())
                    && !translation.endsWith(".unbound") && !translation.endsWith(".unknown")) {
                System.err.println("[ReKeys] Unknown activation key '" + translation + "'.");
                return InputUtil.UNKNOWN_KEY;
            }
            return key;
        } catch (RuntimeException error) {
            System.err.println("[ReKeys] Invalid saved activation key '" + translation + "': " + error.getMessage());
            return InputUtil.UNKNOWN_KEY;
        }
    }
}
