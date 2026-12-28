package com.rekeys.keybind;

import com.rekeys.ReKeysClient;
import com.rekeys.layout.KeyLayout;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

/** Independent, persistent keybindings for switching layouts. */
public final class LayoutActivationKeys {
    private static final Map<String, KeyBinding> KEYS = new LinkedHashMap<>();

    private LayoutActivationKeys() {}

    public static void registerAll() {
        for (KeyLayout layout : ReKeysClient.INSTANCE.layouts) register(layout);
    }

    public static void register(KeyLayout layout) {
        if (layout == null || layout.id == null || KEYS.containsKey(layout.id)) return;
        InputUtil.Key key = parse(layout.activationKey);
        KeyBinding binding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rekeys.activate." + layout.id.replace("-", ""),
                key.getCategory(), key.getCode(), ReKeysKeyCategories.MAIN));
        KEYS.put(layout.id, binding);
    }

    public static void tick() {
        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            if (entry.getValue().wasPressed()) ReKeysClient.INSTANCE.activate(entry.getKey());
        }
    }

    /** Translation key suitable for persistence/export. */
    public static String getBoundKey(String layoutId) {
        KeyBinding binding = KEYS.get(layoutId);
        return binding == null ? InputUtil.UNKNOWN_KEY.getTranslationKey() : binding.getBoundKeyTranslationKey();
    }

    /** Localized label suitable for the settings screen. */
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

        binding.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        KeyBinding.unpressAll();
        layout.activationKey = key.getTranslationKey();
        ReKeysClient.INSTANCE.saveLayout(layout);

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null) client.options.write();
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
