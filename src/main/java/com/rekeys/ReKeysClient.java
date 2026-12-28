package com.rekeys;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.rekeys.config.ReKeysConfig;
import com.rekeys.gui.ReKeysScreen;
import com.rekeys.keybind.BindingManager;
import com.rekeys.keybind.LayoutActivationKeys;
import com.rekeys.layout.KeyLayout;
import com.rekeys.sharing.ShareCode;
import com.rekeys.storage.LayoutStorage;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class ReKeysClient implements ClientModInitializer {
    public static ReKeysClient INSTANCE;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public LayoutStorage storage;
    public final List<KeyLayout> layouts = new ArrayList<>();
    public ReKeysConfig config = new ReKeysConfig();

    @Override public void onInitializeClient() {
        INSTANCE = this;
        try {
            storage = new LayoutStorage();
            layouts.addAll(storage.loadAll());
            config = storage.loadConfig();
        } catch (IOException error) {
            System.err.println("[ReKeys] Storage error: " + error.getMessage());
        }
        com.rekeys.keybind.OpenSettingsKey.register();
        LayoutActivationKeys.registerAll();
        KeyLayout active = find(config.activeLayoutId);
        if (active != null) BindingManager.apply(active);
    }

    public void openScreen() { MinecraftClient.getInstance().setScreen(new ReKeysScreen()); }
    public KeyLayout find(String id) { return layouts.stream().filter(layout -> layout.id.equals(id)).findFirst().orElse(null); }

    public void saveLayout(KeyLayout layout) {
        try {
            storage.save(layout);
            if (!layouts.contains(layout)) layouts.add(layout);
            LayoutActivationKeys.register(layout);
        } catch (IOException error) { notify("ReKeys: save failed: " + error.getMessage()); }
    }

    public void activate(String id) {
        KeyLayout layout = find(id);
        if (layout == null || id.equals(config.activeLayoutId)) return;
        if (!config.activeLayoutId.isBlank()) config.previousLayoutId = config.activeLayoutId;
        int count = BindingManager.apply(layout);
        config.activeLayoutId = layout.id;
        persist();
        notify("ReKeys: " + layout.name + " (" + count + " bindings)");
    }

    public void restorePrevious() {
        if (!config.previousLayoutId.isBlank()) activate(config.previousLayoutId);
    }

    public void importCode(String code) {
        try {
            KeyLayout layout = ShareCode.decode(code);
            KeyLayout backup = BindingManager.capture("Pre-import backup");
            storage.backup("pre-import", GSON.toJson(backup));
            if (layouts.stream().anyMatch(existing -> existing.name.equalsIgnoreCase(layout.name)))
                layout.name += " (Imported)";
            saveLayout(layout);
            activate(layout.id);
        } catch (Exception error) { notify("ReKeys import failed: " + error.getMessage()); }
    }

    public String exportCode(KeyLayout layout) {
        try { return ShareCode.encode(layout); }
        catch (IOException error) { notify("ReKeys export failed."); return ""; }
    }

    public void restoreBackup() {
        try {
            storage.restoreLatestBackup();
            notify("ReKeys: latest backup restored");
        } catch (IOException error) { notify("ReKeys: " + error.getMessage()); }
    }

    private void persist() {
        try { storage.saveConfig(GSON.toJson(config)); }
        catch (IOException ignored) { }
    }

    private void notify(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.sendMessage(Text.literal(message), true);
    }
}
