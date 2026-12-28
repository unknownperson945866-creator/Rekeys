# ReKeys

ReKeys is a client-side Fabric mod for Minecraft Java Edition 1.21.11. It saves, applies, duplicates, deletes, imports, and exports complete registered keybinding layouts.

## Build
- Java 21
- Gradle 8.14.3 or compatible
- Run: `gradle --no-daemon clean build`
- Output: `build/libs/`

## Install
Install Fabric Loader for Minecraft 1.21.11, put the ReKeys JAR and Fabric API in the client's `mods` folder, and launch the game.

## Features in this development build
- Captures all registered keybindings by their translation-key identifiers, including registered mod keybindings.
- Applies saved layouts and refreshes Minecraft's keybinding map.
- Saves layouts in `.minecraft/config/rekeys/layouts/` using atomic file replacement.
- Generates self-contained compressed offline share codes with a CRC32 integrity check.
- Imports codes as a new local profile and backs up the current binding snapshot first.
- Includes a non-pausing dark purple profile screen.

## Current limitations
- Per-layout activation-key registration and editor are not yet implemented.
- The settings screen is opened through the in-code screen hook only; a dedicated Controls category entry still needs integration.
- Config loading, keybind editor conflict choices, and automatic restoration after crash need further work.
- CRC32 detects accidental corruption, not malicious tampering.
- The exact Yarn field/accessor names and Gradle dependency versions must be validated by CI.

## Verification
A source commit is not proof of compilation or in-game testing. Check the GitHub Actions run and test on a Fabric 1.21.11 client before treating this build as release-ready.
