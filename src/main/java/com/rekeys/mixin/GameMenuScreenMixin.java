package com.rekeys.mixin;

import com.rekeys.ReKeysClient;
import com.rekeys.gui.ReKeysScreen;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds a single ReKeys entry to the native pause menu without changing vanilla widgets. */
@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin extends Screen {
    protected GameMenuScreenMixin(Text title) { super(title); }

    @Shadow
    protected abstract <T extends Element & net.minecraft.client.gui.Drawable & net.minecraft.client.gui.Selectable>
    T addDrawableChild(T drawableElement);

    @Inject(method = "init", at = @At("TAIL"))
    private void rekeys$addPauseMenuButton(CallbackInfo ci) {
        for (Element element : this.children()) {
            if (element instanceof ButtonWidget button && button.getMessage().getString().equals("ReKeys")) {
                return;
            }
        }

        final int buttonWidth = 100;
        final int buttonHeight = 20;
        final int x = Math.max(4, (this.width - buttonWidth) / 2);
        int y = this.height - buttonHeight - 8;
        boolean found = false;

        // Find a free centered slot, working upward if the vanilla layout reaches the bottom.
        while (y >= 8) {
            boolean overlaps = false;
            for (Element element : this.children()) {
                if (element instanceof ClickableWidget widget
                        && x < widget.getX() + widget.getWidth()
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

        this.addDrawableChild(ButtonWidget.builder(Text.literal("ReKeys"), button ->
                MinecraftClient.getInstance().setScreen(new ReKeysScreen((Screen) (Object) this)))
                .dimensions(x, y, buttonWidth, buttonHeight).build());
    }
}
