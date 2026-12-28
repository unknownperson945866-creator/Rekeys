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
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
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
        registerPauseMenuButton();
        try {
            storage = new LayoutStorage();
            layouts.addAll(storage.loadAll());
            config = storage.loadConfig();
        } catch (IOException error) {
            System.err.println("[ReKeys] Storage initialization failed: " + error.getMessage());
        }
        com.rekeys.keybind.OpenSettingsKey.register();
        LayoutActivationKeys.registerAll();
        KeyLayout active = find(config.activeLayoutId);
        if (active != null) {
            BindingManager.ApplyResult result = BindingManager.apply(active);
            if (!result.successful()) {
                System.err.println("[ReKeys] Saved active layout could not be applied: " + result.errors());
            }
        } else if (config.activeLayoutId != null && !config.activeLayoutId.isBlank()) {
            config.activeLayoutId = "";
            persist();
        }
        if (config.previousLayoutId != null && find(config.previousLayoutId) == null) {
            config.previousLayoutId = "";
            persist();
        }
    }

    private static void registerPauseMenuButton() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof GameMenuScreen)) return;

            List<ClickableWidget> buttons = Screens.getButtons(screen);
            for (ClickableWidget widget : buttons) {
                if (widget instanceof ButtonWidget button
                        && button.getMessage().getString().equals("ReKeys")) return;
            }

            final int buttonWidth = 100;
            final int buttonHeight = 20;
            final int x = Math.max(4, (screen.width - buttonWidth) / 2);
            int y = screen.height - buttonHeight - 8;
            boolean found = false;

            while (y >= 8) {
                boolean overlaps = false;
                for (ClickableWidget widget : buttons) {
                    if (x < widget.getX() + widget.getWidth()
                            && x + buttonWidth > widget.getX()
                            && y < widget.getY() + widget.getHeight()
                            && y + buttonHeight > widget.getY()) {
                        overlaps = true;
                        break;
                    }
                }
                if (!overlaps) {
                    found = true;
                    break;
                }
                y -= buttonHeight + 2;
            }

            if (!found) {
                System.err.println("[ReKeys] Could not find a free pause-menu slot for the ReKeys button.");
                return;
            }

            buttons.add(ButtonWidget.builder(Text.literal("ReKeys"),
                    button -> client.setScreen(new ReKeysScreen(screen)))
                    .dimensions(x, y, buttonWidth, buttonHeight).build());
        });
    }

    public void openScreen() { MinecraftClient.getInstance().setScreen(new ReKeysScreen()); }

    public void openScreen(net.minecraft.client.gui.screen.Screen returnScreen) {
        MinecraftClient.getInstance().setScreen(new ReKeysScreen(returnScreen));
    }

    public KeyLayout find(String id) {
        if (id == null) return null;
        return layouts.stream().filter(layout -> id.equals(layout.id)).findFirst().orElse(null);
    }

    public void saveLayout(KeyLayout layout) {
        try { saveLayoutOrThrow(layout); }
        catch (RuntimeException error) { notify("ReKeys: save failed: " + error.getMessage()); }
    }

    public void removeLayout(KeyLayout layout) {
        if (layout == null) throw new IllegalArgumentException("Layout is required.");
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            storage.delete(layout);
            layouts.remove(layout);
            LayoutActivationKeys.unregister(layout.id);
            if (layout.id.equals(config.activeLayoutId)) config.activeLayoutId = "";
            if (layout.id.equals(config.previousLayoutId)) config.previousLayoutId = "";
            if (!persist()) throw new IllegalStateException("Layout deleted, but configuration could not be saved.");
        } catch (IOException error) {
            throw new IllegalStateException("Could not delete layout: " + error.getMessage(), error);
        }
    }

    public void saveLayoutOrThrow(KeyLayout layout) {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            storage.save(layout);
            if (!layouts.contains(layout)) layouts.add(layout);
            LayoutActivationKeys.register(layout);
        } catch (IOException error) {
            throw new IllegalStateException("Could not save layout: " + error.getMessage(), error);
        }
    }

    public BindingManager.ApplyResult activate(String id) {
        KeyLayout layout = find(id);
        if (layout == null) {
            notify("ReKeys: layout not found.");
            return new BindingManager.ApplyResult(0, 0, 0, 0, 1, List.of("Layout not found."));
        }

        // Explicit Apply must reapply even when the selected layout is already active.
        BindingManager.ApplyResult result = BindingManager.apply(layout);
        if (!result.successful()) {
            notify("ReKeys: apply failed; " + result.applied() + " changed, " + result.unchanged()
                    + " unchanged, " + result.missing() + " missing, " + result.invalid() + " invalid.");
            return result;
        }

        if (!id.equals(config.activeLayoutId)) {
            if (config.activeLayoutId != null && !config.activeLayoutId.isBlank())
                config.previousLayoutId = config.activeLayoutId;
            config.activeLayoutId = layout.id;
        }
        if (!persist()) notify("ReKeys: controls applied, but active-layout state could not be saved.");
        notify("ReKeys: " + layout.name + " — " + result.applied() + " changed, "
                + result.unchanged() + " unchanged, " + result.missing() + " missing, "
                + result.invalid() + " invalid.");
        return result;
    }

    public BindingManager.ApplyResult restorePrevious() {
        if (config.previousLayoutId == null || config.previousLayoutId.isBlank()) {
            notify("ReKeys: there is no previous layout to restore.");
            return new BindingManager.ApplyResult(0, 0, 0, 0, 1, List.of("No previous layout."));
        }
        return activate(config.previousLayoutId);
    }

    public String importCode(String code) {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            KeyLayout layout = ShareCode.decode(code);
            if (layout.bindings.isEmpty()) return "Import failed: the share code contains no keybindings.";
            layout.name = uniqueImportedName(layout.name);

            KeyLayout backup = BindingManager.capture("Pre-import backup");
            storage.backup("pre-import", GSON.toJson(backup));
            BindingManager.ApplyResult result = BindingManager.apply(layout);
            if (!result.successful()) {
                BindingManager.ApplyResult restored = BindingManager.apply(backup);
                return "Import not applied: " + result.applied() + " changed, " + result.missing()
                        + " missing, " + result.invalid() + " invalid. Previous controls "
                        + (restored.successful() ? "restored." : "could not be fully restored; backup retained.");
            }

            try {
                storage.save(layout);
            } catch (IOException saveError) {
                BindingManager.ApplyResult restored = BindingManager.apply(backup);
                return "Import was rolled back because layout storage failed: " + saveError.getMessage()
                        + (restored.successful() ? " Previous controls restored." : " WARNING: restore was incomplete.");
            }

            layouts.add(layout);
            LayoutActivationKeys.register(layout);
            if (config.activeLayoutId != null && !config.activeLayoutId.isBlank())
                config.previousLayoutId = config.activeLayoutId;
            config.activeLayoutId = layout.id;
            boolean configSaved = persist();

            String outcome = "Imported and activated '" + layout.name + "': " + result.applied()
                    + " changed, " + result.unchanged() + " unchanged, " + result.missing()
                    + " unavailable, " + result.invalid() + " invalid. Backup created.";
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
        if (!nameExists(base)) return base;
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

    public String restoreBackup() {
        try {
            if (storage == null) throw new IOException("Layout storage is unavailable.");
            BindingManager.ApplyResult result = storage.restoreLatestBackup();
            config.activeLayoutId = "";
            config.previousLayoutId = "";
            boolean saved = persist();
            String message = "Backup restored: " + result.applied() + " changed, "
                    + result.unchanged() + " unchanged, " + result.missing() + " missing.";
            if (!saved) message += " Warning: active-layout state could not be saved.";
            notify("ReKeys: " + message);
            return message;
        } catch (IOException error) {
            String message = "Backup restore failed: " + error.getMessage();
            notify("ReKeys: " + message);
            return message;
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
