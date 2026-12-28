package com.rekeys.gui;

import com.rekeys.ReKeysClient;
import com.rekeys.keybind.BindingManager;
import com.rekeys.keybind.LayoutActivationKeys;
import com.rekeys.layout.KeyLayout;
import com.rekeys.sharing.ShareCode;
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

import java.util.ArrayList;
import java.util.List;

public final class ReKeysScreen extends Screen {
    private final ReKeysClient app = ReKeysClient.INSTANCE;
    private final Screen returnScreen;
    private int selected;
    private int scrollOffset;
    private TextFieldWidget name, code;
    private final List<ButtonWidget> selectionButtons = new ArrayList<>();
    private String status = "Select a layout. Save Current captures your controls.";
    private boolean waitingForActivation;
    private String waitingLayoutId;

    public ReKeysScreen() { this(null); }

    public ReKeysScreen(Screen returnScreen) {
        super(Text.literal("ReKeys"));
        this.returnScreen = returnScreen;
    }

    @Override public void close() {
        MinecraftClient.getInstance().setScreen(returnScreen);
    }

    @Override protected void init() {
        selectionButtons.clear();
        int x = width / 2 - 155;
        name = new TextFieldWidget(textRenderer, x, 42, 310, 20, Text.literal("Layout name"));
        name.setMaxLength(48);
        name.setPlaceholder(Text.literal("Layout name"));
        addDrawableChild(name);

        code = new TextFieldWidget(textRenderer, x, height - 46, 310, 20, Text.literal("Share code"));
        code.setMaxLength(ShareCode.MAX_CODE_LENGTH);
        code.setPlaceholder(Text.literal("Paste a REKEYS1 share code"));
        addDrawableChild(code);

        button("Create / Save Current", x, 68, 150, false, () -> {
            String title = cleanName(name.getText(), "Layout " + (app.layouts.size() + 1));
            KeyLayout layout = BindingManager.capture(title);
            try {
                app.saveLayoutOrThrow(layout);
                selected = app.layouts.indexOf(layout);
                name.setText(layout.name);
                status = "Created and saved " + title + ".";
            } catch (RuntimeException error) { status = "Create failed: " + error.getMessage(); }
            refreshSelectionButtons();
        });
        button("Edit from Current", x + 160, 68, 150, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            var captured = BindingManager.capture(layout.name);
            var previous = new java.util.LinkedHashMap<>(layout.bindings);
            layout.bindings.clear();
            layout.bindings.putAll(captured.bindings);
            try {
                app.saveLayoutOrThrow(layout);
                status = "Saved current controls into '" + layout.name + "'.";
            } catch (RuntimeException error) {
                layout.bindings.clear();
                layout.bindings.putAll(previous);
                status = "Edit failed: " + error.getMessage();
            }
        });
        button("Rename", x, 94, 72, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            String oldName = layout.name;
            layout.name = cleanName(name.getText(), oldName);
            try {
                app.saveLayoutOrThrow(layout);
                status = "Renamed '" + oldName + "' to '" + layout.name + "'.";
            } catch (RuntimeException error) { layout.name = oldName; status = "Rename failed: " + error.getMessage(); }
        });
        button("Duplicate", x + 78, 94, 82, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            KeyLayout copy = layout.copy(layout.name + " Copy");
            try {
                app.saveLayoutOrThrow(copy);
                selected = app.layouts.indexOf(copy);
                name.setText(copy.name);
                status = "Duplicated layout. Activation key starts unassigned.";
            } catch (RuntimeException error) { status = "Duplicate failed: " + error.getMessage(); }
            refreshSelectionButtons();
        });
        button("Delete", x + 166, 94, 64, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            try {
                app.removeLayout(layout);
                selected = Math.max(0, Math.min(selected, app.layouts.size() - 1));
                scrollOffset = Math.min(scrollOffset, Math.max(0, app.layouts.size() - visibleRows()));
                name.setText(selected() == null ? "" : selected().name);
                status = "Layout deleted.";
            } catch (RuntimeException error) { status = "Delete failed: " + error.getMessage(); }
            refreshSelectionButtons();
        });
        button("Apply", x + 236, 94, 74, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            var conflicts = BindingManager.conflicts(layout);
            BindingManager.ApplyResult result = app.activate(layout.id);
            status = "Apply: " + result.applied() + " changed, " + result.unchanged()
                    + " unchanged, " + result.missing() + " missing, " + result.invalid() + " invalid.";
            if (!conflicts.isEmpty()) status += " " + conflicts.size() + " duplicate key assignments.";
            if (!result.errors().isEmpty()) status += " " + String.join("; ", result.errors());
        });

        button("Set Activation Key", x, height - 72, 150, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            waitingLayoutId = layout.id;
            waitingForActivation = true;
            status = "Press a keyboard key or mouse button for '" + layout.name
                    + "'. Escape cancels; Backspace unbinds.";
        });
        button("Copy Export", x + 160, height - 72, 150, true, () -> {
            KeyLayout layout = selected();
            if (layout == null) return;
            String share = app.exportCode(layout);
            if (share.isBlank()) { status = "Export failed; clipboard was not changed."; return; }
            code.setText(share);
            MinecraftClient.getInstance().keyboard.setClipboard(share);
            status = "Complete share code copied (" + share.length() + " characters).";
        });
        button("Import & Apply", x, height - 20, 150, false, () -> {
            status = app.importCode(code.getText().trim());
            KeyLayout active = app.find(app.config.activeLayoutId);
            if (active != null) {
                selected = app.layouts.indexOf(active);
                name.setText(active.name);
            }
            refreshSelectionButtons();
        });
        button("Restore Previous", x + 160, height - 20, 150, false, () -> {
            BindingManager.ApplyResult result = app.restorePrevious();
            status = "Restore previous: " + result.applied() + " changed, " + result.unchanged()
                    + " unchanged, " + result.missing() + " missing, " + result.invalid() + " invalid.";
        });
        button("Restore Backup", x, height - 98, 150, false, () -> status = app.restoreBackup());
        button("Paste Clipboard", x + 160, height - 98, 150, false, () -> {
            String clipboard = MinecraftClient.getInstance().keyboard.getClipboard();
            if (clipboard.length() > ShareCode.MAX_CODE_LENGTH) {
                code.setText("");
                status = "Clipboard code is too large (" + clipboard.length()
                        + " characters; limit " + ShareCode.MAX_CODE_LENGTH + ").";
            } else {
                code.setText(clipboard);
                status = "Pasted complete clipboard content (" + clipboard.length() + " characters).";
            }
        });
        refreshSelectionButtons();
    }

    private void button(String label, int x, int y, int width, boolean needsSelection, Runnable action) {
        ButtonWidget widget = ButtonWidget.builder(Text.literal(label), button -> action.run())
                .dimensions(x, y, width, 20).build();
        if (needsSelection) {
            widget.active = selected() != null;
            selectionButtons.add(widget);
        }
        addDrawableChild(widget);
    }

    private void refreshSelectionButtons() {
        boolean enabled = selected() != null;
        for (ButtonWidget widget : selectionButtons) widget.active = enabled;
    }

    private static String cleanName(String value, String fallback) {
        String result = value == null ? "" : value.trim();
        return result.isBlank() ? fallback : result.substring(0, Math.min(48, result.length()));
    }

    private KeyLayout selected() {
        return app.layouts.isEmpty() ? null
                : app.layouts.get(Math.max(0, Math.min(selected, app.layouts.size() - 1)));
    }

    private int visibleRows() { return Math.max(1, (height - 264) / 19); }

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
            assignActivation(InputUtil.Type.MOUSE.createFromCode(click.button()));
            return true;
        }
        int listTop = 139;
        int listBottom = listTop + visibleRows() * 19;
        if (click.x() >= width / 2 - 155 && click.x() <= width / 2 + 155
                && click.y() >= listTop && click.y() < listBottom) {
            int index = scrollOffset + ((int) click.y() - listTop) / 19;
            if (index >= 0 && index < app.layouts.size()) {
                selected = index;
                name.setText(app.layouts.get(index).name);
                refreshSelectionButtons();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX >= width / 2 - 160 && mouseX <= width / 2 + 160 && mouseY >= 130
                && mouseY < 139 + visibleRows() * 19) {
            int max = Math.max(0, app.layouts.size() - visibleRows());
            scrollOffset = Math.max(0, Math.min(max, scrollOffset - (int) Math.signum(verticalAmount) * 3));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void assignActivation(InputUtil.Key key) {
        String targetId = waitingLayoutId;
        waitingForActivation = false;
        waitingLayoutId = null;
        KeyLayout layout = app.find(targetId);
        if (layout == null) { status = "Activation assignment failed: layout no longer exists."; return; }
        try {
            LayoutActivationKeys.setBoundKey(layout, key);
            status = "Activation key for '" + layout.name + "': " + key.getLocalizedText().getString();
        } catch (RuntimeException error) { status = "Activation assignment failed: " + error.getMessage(); }
    }

    @Override public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Draw a plain overlay instead of invoking Minecraft's background blur.
        // The screen may already have a blur pass in this frame.
        context.fill(0, 0, width, height, 0xA0100C19);
        context.fill(width / 2 - 175, 10, width / 2 + 175, height - 8, 0xE91A1724);
        context.fill(width / 2 - 168, 14, width / 2 + 168, 37, 0xFF30213F);
        context.drawCenteredTextWithShadow(textRenderer, "ReKeys", width / 2, 19, 0xFFD5A5FF);
        KeyLayout active = app.find(app.config.activeLayoutId);
        context.drawCenteredTextWithShadow(textRenderer, "Active: " + (active == null ? "None" : active.name),
                width / 2, 29, 0xFFCDB8E8);
        super.render(context, mouseX, mouseY, delta);

        for (int row = 0; row < visibleRows(); row++) {
            int index = scrollOffset + row;
            if (index >= app.layouts.size()) break;
            KeyLayout layout = app.layouts.get(index);
            int y = 139 + row * 19;
            if (index == selected) context.fill(width / 2 - 155, y - 2, width / 2 + 155, y + 16, 0x884B3264);
            String key = LayoutActivationKeys.getBoundKeyDisplay(layout.id);
            context.drawTextWithShadow(textRenderer, (index == selected ? "» " : "  ") + layout.name,
                    width / 2 - 145, y, index == selected ? 0xFFD5A5FF : 0xFFE8E2EE);
            context.drawTextWithShadow(textRenderer, key, width / 2 + 12, y, 0xFFB8AFC2);
        }
        if (app.layouts.size() > visibleRows()) {
            context.drawCenteredTextWithShadow(textRenderer,
                    "Scroll to view layouts (" + (scrollOffset + 1) + "-" +
                            Math.min(app.layouts.size(), scrollOffset + visibleRows()) + "/" + app.layouts.size() + ")",
                    width / 2, 139 + visibleRows() * 19 + 2, 0xFFB8AFC2);
        }
        List<net.minecraft.text.OrderedText> lines = textRenderer.wrapLines(Text.literal(status), 320);
        int statusY = height - 123;
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            context.drawCenteredTextWithShadow(textRenderer, lines.get(i), width / 2, statusY + i * 10, 0xFFE0C8FF);
        }
    }

    @Override public boolean shouldPause() { return false; }
}
