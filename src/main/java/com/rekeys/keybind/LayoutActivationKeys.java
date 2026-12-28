package com.rekeys.keybind;

import com.rekeys.ReKeysClient;
import com.rekeys.layout.KeyLayout;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

/** Independent, persistent keybindings for switching layouts. */
public final class LayoutActivationKeys {
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("rekeys", "main"));
    private static final Map<String, KeyBinding> KEYS = new LinkedHashMap<>();

    private LayoutActivationKeys() {}

    public static void registerAll() {
        for (KeyLayout layout : ReKeysClient.INSTANCE.layouts) register(layout);
    }

    public static void register(KeyLayout layout) {
        if (KEYS.containsKey(layout.id)) return;
        InputUtil.Key key = parse(layout.activationKey);
        KeyBinding binding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rekeys.activate." + layout.id.replace("-", ""),
                key.getCategory(), key.getCode(), CATEGORY));
        KEYS.put(layout.id, binding);
    }

    public static void tick() {
        for (Map.Entry<String, KeyBinding> entry : KEYS.entrySet()) {
            if (entry.getValue().wasPressed()) ReKeysClient.INSTANCE.activate(entry.getKey());
        }
    }

    public static String getBoundKey(String layoutId) {
        KeyBinding binding = KEYS.get(layoutId);
        return binding == null ? "key.keyboard.unbound" : binding.getBoundKeyTranslationKey();
    }

    public static void setBoundKey(KeyLayout layout, InputUtil.Key key) {
        register(layout);
        KeyBinding binding = KEYS.get(layout.id);
        binding.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        KeyBinding.unpressAll();
        layout.activationKey = key.getTranslationKey();
        ReKeysClient.INSTANCE.saveLayout(layout);
        MinecraftOptionsSave.save();
    }

    private static InputUtil.Key parse(String translation) {
        try {
            return InputUtil.fromTranslationKey(translation);
        } catch (RuntimeException ignored) {
            return InputUtil.fromKeyCode(new net.minecraft.client.input.KeyInput(GLFW.GLFW_KEY_UNKNOWN, 0, 0));
        }
    }

    private static final class MinecraftOptionsSave {
        static void save() {
            var client = net.minecraft.client.MinecraftClient.getInstance();
            if (client.options != null) client.options.write();
        }
    }
}
