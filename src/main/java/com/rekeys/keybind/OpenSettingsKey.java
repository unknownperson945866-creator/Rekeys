package com.rekeys.keybind;

import com.rekeys.ReKeysClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class OpenSettingsKey {
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("rekeys", "main"));

    private OpenSettingsKey() { }

    public static void register() {
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rekeys.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, CATEGORY));
        KeyBinding restore = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.rekeys.restore_previous", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (open.wasPressed()) ReKeysClient.INSTANCE.openScreen();
            if (restore.wasPressed()) ReKeysClient.INSTANCE.restorePrevious();
            LayoutActivationKeys.tick();
        });
    }
}
