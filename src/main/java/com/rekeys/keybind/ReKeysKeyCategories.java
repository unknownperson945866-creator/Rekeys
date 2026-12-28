package com.rekeys.keybind;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;

/** Shared category instances for every ReKeys-owned keybinding. */
public final class ReKeysKeyCategories {
    public static final KeyBinding.Category MAIN =
            KeyBinding.Category.create(Identifier.of("rekeys", "main"));

    private ReKeysKeyCategories() { }
}
