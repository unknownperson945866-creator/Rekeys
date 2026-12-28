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
        if (active != null) {
            BindingManager.ApplyResult result = BindingManager.apply(active);
            if (!result.successful()) {
                System.err.println("[ReKeys] Saved active layout could not be applied: 0/"
                        + result.requested() + " bindings matched.");
            }
        }
    }

    public void openScreen() { MinecraftClient.getInstance().setScreen(new ReKeysScreen()); }

    public KeyLayout find(String id) {
        if (id == null) return null;
        return layouts.stream().filter(layout -> id.equals(layout.id)).findFirst().orElse(null);
    }

    public void saveLayout(KeyLayout layout) {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            storage.save(layout);
            if (!layouts.contains(layout)) layouts.add(layout);
            LayoutActivationKeys.register(layout);
        } catch (IOException error) {
            notify("ReKeys: save failed: " + error.getMessage());
        }
    }

    public BindingManager.ApplyResult activate(String id) {
        KeyLayout layout = find(id);
        if (layout == null) {
            notify("ReKeys: layout not found.");
            return new BindingManager.ApplyResult(0, 0, 1, 0, List.of("Layout not found."));
        }
        if (id.equals(config.activeLayoutId)) {
            return new BindingManager.ApplyResult(layout.bindings.size(), 0, 0, 0, List.of("Already active."));
        }

        BindingManager.ApplyResult result = BindingManager.apply(layout);
        if (!result.successful()) {
            notify("ReKeys: nothing applied (" + result.applied() + "/" + result.requested()
                    + "). Check whether the imported controls exist in this Minecraft version.");
            return result;
        }

        if (!config.activeLayoutId.isBlank()) config.previousLayoutId = config.activeLayoutId;
        config.activeLayoutId = layout.id;
        if (!persist()) notify("ReKeys: applied, but active layout could not be saved.");
        notify("ReKeys: " + layout.name + " (" + result.applied() + "/" + result.requested() + " bindings)");
        return result;
    }

    public void restorePrevious() {
        if (!config.previousLayoutId.isBlank()) activate(config.previousLayoutId);
    }

    /**
     * Decodes, validates, backs up, persists and applies an imported layout.
     * Returns the exact outcome for display in the settings GUI.
     */
    public String importCode(String code) {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            KeyLayout layout = ShareCode.decode(code);
            if (layout.bindings.isEmpty()) return "Import failed: the share code contains no keybindings.";

            layout.name = uniqueImportedName(layout.name);

            // The backup must be durable before any live keybinding is changed.
            KeyLayout backup = BindingManager.capture("Pre-import backup");
            storage.backup("pre-import", GSON.toJson(backup));

            storage.save(layout);
            layouts.add(layout);
            LayoutActivationKeys.register(layout);

            BindingManager.ApplyResult result = BindingManager.apply(layout);
            if (!result.successful()) {
                return "Import saved as '" + layout.name + "', but NOT applied: 0/"
                        + result.requested() + " bindings matched. Backup created.";
            }

            if (!config.activeLayoutId.isBlank()) config.previousLayoutId = config.activeLayoutId;
            config.activeLayoutId = layout.id;
            boolean configSaved = persist();

            String outcome = "Imported and activated '" + layout.name + "': "
                    + result.applied() + "/" + result.requested() + " bindings applied";
            if (result.missing() > 0) outcome += ", " + result.missing() + " unavailable";
            if (result.invalid() > 0) outcome += ", " + result.invalid() + " invalid";
            outcome += ". Backup created.";
            if (!configSaved) outcome += " Warning: active layout setting could not be saved.";
            notify("ReKeys: " + outcome);
            return outcome;
        } catch (Exception error) {
            String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            System.err.println("[ReKeys] Import failed: " + error);
            return "Import failed: " + message;
        }
    }

    private String uniqueImportedName(String requested) {
        String base = requested == null || requested.isBlank() ? "Imported Layout" : requested.trim();
        boolean duplicate = layouts.stream().anyMatch(existing ->
                existing.name != null && existing.name.equalsIgnoreCase(base));
        if (!duplicate) return base;

        String candidate = base + " (Imported)";
        int suffix = 2;
        while (nameExists(candidate)) candidate = base + " (Imported " + suffix++ + ")";
        return candidate;
    }

    private boolean nameExists(String name) {
        return layouts.stream().anyMatch(existing -> existing.name != null && existing.name.equalsIgnoreCase(name));
    }

    public String exportCode(KeyLayout layout) {
        try { return ShareCode.encode(layout); }
        catch (IOException error) {
            notify("ReKeys export failed: " + error.getMessage());
            return "";
        }
    }

    public void restoreBackup() {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            storage.restoreLatestBackup();
            notify("ReKeys: latest backup restored");
        } catch (IOException error) {
            notify("ReKeys backup restore failed: " + error.getMessage());
        }
    }

    private boolean persist() {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            storage.saveConfig(GSON.toJson(config));
            return true;
        } catch (IOException error) {
            System.err.println("[ReKeys] Could not save config: " + error.getMessage());
            return false;
        }
    }

    private void notify(String message) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) client.player.sendMessage(Text.literal(message), true);
    }
}
