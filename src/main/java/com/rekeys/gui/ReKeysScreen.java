package com.rekeys.gui;

import com.rekeys.ReKeysClient;
import com.rekeys.keybind.BindingManager;
import com.rekeys.keybind.LayoutActivationKeys;
import com.rekeys.layout.KeyLayout;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class ReKeysScreen extends Screen {
    private final ReKeysClient app = ReKeysClient.INSTANCE;
    private int selected;
    private TextFieldWidget name, code;
    private String status = "Select a layout. Save Current captures your current controls.";
    private boolean waitingForActivation;
    private String waitingLayoutId;

    public ReKeysScreen() { super(Text.literal("ReKeys")); }

    @Override protected void init() {
        int x = width / 2 - 155;
        name = new TextFieldWidget(textRenderer, x, 42, 310, 20, Text.literal("Layout name"));
        name.setPlaceholder(Text.literal("Layout name"));
        addDrawableChild(name);

        code = new TextFieldWidget(textRenderer, x, height - 46, 310, 20, Text.literal("Share code"));
        code.setPlaceholder(Text.literal("Paste a REKEYS1 share code"));
        addDrawableChild(code);

        button("Create / Save Current", x, 68, 150, () -> {
            String title = cleanName(name.getText(), "Layout " + (app.layouts.size() + 1));
            KeyLayout layout = BindingManager.capture(title);
            app.saveLayout(layout);
            selected = app.layouts.indexOf(layout);
            status = "Created " + title;
        });
        button("Edit from Current", x + 160, 68, 150, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                layout.bindings.clear();
                layout.bindings.putAll(BindingManager.capture(layout.name).bindings);
                app.saveLayout(layout);
                status = "Updated saved bindings from current controls.";
            }
        });
        button("Rename", x, 94, 72, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                layout.name = cleanName(name.getText(), layout.name);
                app.saveLayout(layout);
                status = "Layout renamed.";
            }
        });
        button("Duplicate", x + 78, 94, 82, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                KeyLayout copy = layout.copy(layout.name + " Copy");
                app.saveLayout(copy);
                selected = app.layouts.indexOf(copy);
                name.setText(copy.name);
                status = "Layout duplicated.";
            }
        });
        button("Delete", x + 166, 94, 64, () -> {
            KeyLayout layout = selected();
            if (layout != null) try {
                app.storage.delete(layout);
                app.layouts.remove(layout);
                selected = Math.max(0, selected - 1);
                status = "Layout deleted.";
            } catch (Exception error) { status = "Delete failed: " + error.getMessage(); }
        });
        button("Apply", x + 236, 94, 74, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                var conflicts = BindingManager.conflicts(layout);
                BindingManager.ApplyResult result = app.activate(layout.id);
                status = result.applied() > 0
                        ? "Applied " + result.applied() + "/" + result.requested() + " bindings."
                        : "Apply failed: 0/" + result.requested() + " bindings applied.";
                if (!conflicts.isEmpty()) status += " " + conflicts.size() + " duplicate assignments.";
            }
        });

        button("Set Activation Key", x, height - 72, 150, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                // The click that opened capture is already being handled by this button.
                // Capture starts on the next input event, never on the initiating click.
                waitingLayoutId = layout.id;
                waitingForActivation = true;
                status = "Press a keyboard key or mouse button for '" + layout.name
                        + "'. Escape cancels; Backspace unbinds.";
            }
        });
        button("Copy Export", x + 160, height - 72, 150, () -> {
            KeyLayout layout = selected();
            if (layout != null) {
                String share = app.exportCode(layout);
                code.setText(share);
                MinecraftClient.getInstance().keyboard.setClipboard(share);
                status = share.isBlank() ? "Export failed." : "Share code copied to clipboard.";
            }
        });
        button("Import & Apply", x, height - 20, 150, () -> {
            status = app.importCode(code.getText().trim());
            if (app.config.activeLayoutId != null && !app.config.activeLayoutId.isBlank()) {
                KeyLayout active = app.find(app.config.activeLayoutId);
                if (active != null) {
                    selected = app.layouts.indexOf(active);
                    name.setText(active.name);
                }
            }
        });
        button("Restore Previous", x + 160, height - 20, 150, () -> {
            app.restorePrevious();
            status = "Previous layout restore requested.";
        });
        button("Restore Backup", x, height - 98, 150, () -> {
            app.restoreBackup();
            status = "Latest backup restore requested; see chat/log for any error.";
        });
        button("Paste Clipboard", x + 160, height - 98, 150, () -> {
            code.setText(MinecraftClient.getInstance().keyboard.getClipboard());
            status = "Clipboard pasted into share-code field.";
        });
    }

    private void button(String label, int x, int y, int width, Runnable action) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label), button -> action.run())
                .dimensions(x, y, width, 20).build());
    }

    private static String cleanName(String value, String fallback) {
        String result = value == null ? "" : value.trim();
        return result.isBlank() ? fallback : result.substring(0, Math.min(48, result.length()));
    }

    private KeyLayout selected() {
        return app.layouts.isEmpty() ? null : app.layouts.get(Math.max(0, Math.min(selected, app.layouts.size() - 1)));
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (waitingForActivation) {
            if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForActivation = false;
                waitingLayoutId = null;
                status = "Activation key assignment cancelled.";
                return true;
            }
            if (input.key() == GLFW.GLFW_KEY_BACKSPACE) {
                assignActivation(InputUtil.UNKNOWN_KEY);
                return true;
            }
            assignActivation(InputUtil.fromKeyCode(input));
            return true;
        }
        return super.keyPressed(input);
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        if (waitingForActivation) {
            // GLFW mouse-button events are also the input path used by Android launchers
            // that translate touchscreen taps into mouse clicks.
            assignActivation(InputUtil.Type.MOUSE.createFromCode(click.button()));
            return true;
        }
        int index = ((int) click.y() - 139) / 19;
        if (click.x() >= width / 2 - 145 && click.y() >= 139 && index >= 0 && index < app.layouts.size() && index < 9) {
            selected = index;
            name.setText(app.layouts.get(index).name);
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    private void assignActivation(InputUtil.Key key) {
        String targetId = waitingLayoutId;
        waitingForActivation = false;
        waitingLayoutId = null;
        KeyLayout layout = app.find(targetId);
        if (layout == null) {
            status = "Activation key assignment failed: layout no longer exists.";
            return;
        }
        try {
            LayoutActivationKeys.setBoundKey(layout, key);
            status = "Activation key for '" + layout.name + "': " + key.getLocalizedText().getString();
        } catch (RuntimeException error) {
            status = "Activation key assignment failed: " + error.getMessage();
        }
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        context.fill(width / 2 - 175, 10, width / 2 + 175, height - 8, 0xE91A1724);
        context.fill(width / 2 - 168, 14, width / 2 + 168, 37, 0xFF30213F);
        context.drawCenteredTextWithShadow(textRenderer, "ReKeys", width / 2, 19, 0xFFD5A5FF);
        KeyLayout active = app.find(app.config.activeLayoutId);
        context.drawCenteredTextWithShadow(textRenderer, "Active: " + (active == null ? "None" : active.name),
                width / 2, 29, 0xFFCDB8E8);
        super.render(context, mouseX, mouseY, delta);

        int y = 139;
        for (int i = 0; i < app.layouts.size() && i < 9; i++) {
            KeyLayout layout = app.layouts.get(i);
            String marker = i == selected ? "» " : "  ";
            String key = LayoutActivationKeys.getBoundKeyDisplay(layout.id);
            context.drawTextWithShadow(textRenderer, marker + layout.name, width / 2 - 145, y,
                    i == selected ? 0xFFD5A5FF : 0xFFE8E2EE);
            context.drawTextWithShadow(textRenderer, key, width / 2 + 12, y, 0xFFB8AFC2);
            y += 19;
        }
        String visibleStatus = textRenderer.trimToWidth(status, 320);
        context.drawCenteredTextWithShadow(textRenderer, visibleStatus, width / 2, height - 123, 0xFFE0C8FF);
    }

    @Override public boolean shouldPause() { return false; }
}
