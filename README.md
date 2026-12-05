# Singularity Recompiled (Android ARM64)

English | [Русский](README_RU.md)

Native ARM64 Android port of **Singularity (2010)** created via static recompilation of the original Windows x86 executable.

> **Legal notice:** This project does **not** include any game assets, binaries, or copyrighted data from *Singularity*. You must supply your own legally owned PC copy of the game.

---

## Overview

Unlike x86 emulators or translation layers such as Wine or Box64, **Singularity Recompiled** statically lifts the original 32-bit x86 game code into portable C and compiles it directly to native `arm64-v8a` machine code (`libmepc.so`).

### How It Works

1. **Static Recompilation (`x86 -> C -> ARM64`)**
   The Windows x86 executable is disassembled and lifted to C using **[sp00nznet/pcrecomp](https://github.com/sp00nznet/pcrecomp)**, then compiled with Android NDK / Clang into a native ARM64 shared library.
2. **Win32 & Middleware Runtime**
   A lightweight native runtime implements the Win32, DirectInput, XAudio2, and memory/threading APIs required by Unreal Engine 3 and PhysX 2.8.3.
3. **Graphics Pipeline (`Direct3D 9 -> Vulkan`)**
   Direct3D 9 calls are translated to Vulkan via **DXVK Native**, with built-in **Mesa PanVK** (ARM Mali) and **Turnip** (Qualcomm Adreno) drivers as well as custom **AdrenoTools** `.zip` driver import.
4. **Native Android Launcher & Touch Controls**
   Includes a portrait Android launcher (auto-detecting English / Russian from system language), live UE3 graphics presets & tweaks, GitHub release update checker, gamepad support, and customizable on-screen touch controls.

---

## Required Game Version

- **Tested on:** PC **GOG** version of *Singularity (2010)* (`RvGame` / `Binaries` directory structure).
- Other PC releases (such as Steam) may work if the binaries and directory layout match, but have not been verified.
- **Game files are not bundled** in the repository or the APK.

---

## Installation and Launch

1. Download the latest `Singularity_v*.apk` from the [Releases](https://github.com/cosmo-jar/Singularity-recompiled/releases) page and install it on your Android ARM64 device.
2. Copy the installed **Singularity (GOG)** folder from your PC to your phone:
   ```text
   /sdcard/Games/Singularity/
   ```
   The folder must contain the `Binaries/` and `RvGame/` subdirectories (or you can place it anywhere and select it via **Game folder...** in the launcher).
3. Open **Singularity**, grant **All files access** when prompted, and verify that the launcher detects the game folder.
4. *(Recommended)* In **Settings**:
   - **FPS Limit:** `60` (best balance of smoothness and device thermals)
   - **UE3 Graphics Preset:** `Max FPS`
   - **Upscaler:** `Off` by default (can be switched to `FSR` or `SGSR` if desired)
5. Tap **PLAY**. The launcher stays in portrait orientation and switches to full-screen landscape automatically when the game starts.

---

## Touch Controls & Layout Editor

- **Left half:** Floating movement stick with auto-sprint when pushed to the top edge (re-pushing to the top resumes sprint automatically).
- **Right half:** Free 1:1 camera look + combat buttons (`FIRE`, `AIM`, `RUN`, `JUMP`, `CROUCH`, `USE/R`, `WEAPON`) and TMD abilities (`AGE [Q]`, `IMPULSE [M3]`, `GRAV. [E]`).
- **Customizing Controls:** **Hold `MENU (Esc)`** in-game (~0.5 s) to open the translucent controls menu:
  - **Edit Controls Layout:** Drag any button or the movement stick anywhere on screen, resize elements (`-` / `+`), and save across launches.
  - **Button Color Style:** Switch between the default neutral **Singularity** palette and **Colorful (Classic)**.
- **Physical Gamepads:** Xbox, PlayStation, and Nintendo controllers are supported automatically.

---

## Hardware Compatibility & Vulkan Drivers

### Testing Status

- **ARM Mali (MediaTek):** Tested on **MediaTek Dimensity 8350 (Mali-G615 MC6)** — playable at steady 60 FPS with `Max FPS` preset.
- **Qualcomm Snapdragon (Adreno):** **tested.** Snapdragon 8 Gen 2, Qualcomm Snapdragon 7 Gen 3 (with [Last driver](https://github.com/K11MCH1/AdrenoToolsDrivers/releases)), Qualcomm Snapdragon 8 Elite - work. The APK bundles a Turnip Vulkan driver and supports loading custom AdrenoTools `.zip` drivers in **Settings -> Vulkan Driver -> Custom .zip**. Feedback and logs from Snapdragon devices are welcome in [Issues](https://github.com/cosmo-jar/Singularity-recompiled/issues).

### Recommended Custom Vulkan Drivers for Mali

If the game fails to launch or renders incorrectly with the built-in **PanVK** / **PanVK-JM** / **System Vulkan** driver on your Mali GPU, download one of the following AdrenoTools packages and import it in **Settings -> Vulkan Driver -> Import .zip**:

| Driver Package | GitHub Releases |
| :--- | :--- |
| `Mesa-PanVK-Android-v26.3.1-795ca7ff-adrenotools.zip` | [zenithblue-oss/panvk-kbase-android](https://github.com/zenithblue-oss/panvk-kbase-android/releases) |
| `mali-panvk-27.0.0-devel-r10.zip` | [JimVulkan/mali-panvk](https://github.com/JimVulkan/mali-panvk/releases) |
| `panvk_faux123_v1.1.9.adpkg.zip` | [faux123/panvk-faux123-driver-rg556](https://github.com/faux123/panvk-faux123-driver-rg556/releases) |


FOR ANDENO IF GAME DONT WORK: [Last driver](https://github.com/K11MCH1/AdrenoToolsDrivers/releases)
---

## Tools & Credits

- **[sp00nznet/pcrecomp](https://github.com/sp00nznet/pcrecomp)** — The unified toolbox for static recompilation of classic PC software (`x86 -> C -> native ARM64`).
- **DXVK Native**, **Mesa PanVK**, **Freedreno Turnip**, and **AdrenoTools** — Graphics translation and user-space Vulkan driver loading on Android.
- Port & Android launcher by **[cosmo-jar](https://github.com/cosmo-jar)**.
