package com.rekeys.keybind;
import com.rekeys.ReKeysClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
public final class OpenSettingsKey {
 private OpenSettingsKey(){}
 public static void register(){
  KeyBinding key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rekeys.open",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_F8,"category.rekeys"));
  ClientTickEvents.END_CLIENT_TICK.register(client->{while(key.wasPressed())ReKeysClient.INSTANCE.openScreen();});
 }
}
