<p align="center"><img src="branding/crystall-icon.png" width="160" alt="Crystall icon"></p>

# Crystall (Android)
[![Build Crystall](https://github.com/Nichtpio1/Crystall-android/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/Nichtpio1/Crystall-android/actions/workflows/build.yml)

Crystall is a Minecraft: Java Edition launcher for Android phones and tablets: the Android version of
[Crystall for iPhone and iPad](https://github.com/Nichtpio1/crystall-ios).

> **Early beta:** the pages are checked in an emulator with every build, but nobody has confirmed the game on a real
> phone yet. What works and what is still missing is listed below.

* Plays Minecraft: Java Edition, from old betas to new snapshots.
* Supports Fabric, Quilt, Forge, NeoForge and OptiFine, so you can play with mods.
* On-screen controls you can customize, plus keyboard, mouse and game controller support.
* Microsoft account login.
* No JIT tricks and no re-signing every week: Android lets Java run at full speed by itself.

## How far it is
| Feature of Crystall | On Android |
| --- | --- |
| Playing Minecraft, versions, mod loaders, Java 8 to 25 | in, from Amethyst-Android |
| Touch controls, controller, mouse, keyboard, gyro | in, from Amethyst-Android |
| Crystall's Home, mod browser, profiles and settings | in |
| World Viewer, looks for the events, live wallpapers, app icons, loading screen | in |
| Crystall for Windows, Mac and Linux: worlds, screenshots, mods, starting a version | in |
| Streaming to and from a PC, playing from another device | planned |
| Benchmark (Fabric, 1.21.6 to 1.21.11) | in |
| Updates itself: loads new versions in the Wi-Fi; from Android 12 on without a tap | in |
| Reports after a crash, with the log | in; Crystall asks at the next start from Android 11 on. [What others reported](https://nichtpio1.github.io/crystall-ios/reports.html) |
| Crystall Metal | on Android it is **Crystall Vulkan** (beta): draws Minecraft 1.21.6 to 1.21.11 with Fabric without OpenGL and plays shader packs without Iris. Everything else uses MobileGlues, Zink and others |
| Minecraft Legends and Dungeons | not planned yet: they need a whole Windows engine for Android |

## Requirements
- Android 8 or newer is recommended (it may start from Android 5), with a 64-bit processor.
- 4 GB of memory or more; new Minecraft versions want 6 GB.
- A Minecraft: Java Edition account that you own.

## Install
Crystall is in **beta**: expect bugs, and keep a backup of worlds you care about.

From the newest [release](https://github.com/Nichtpio1/Crystall-android/releases) take the `arm64-v8a` file for nearly
every phone, open it and allow the installation. `armeabi-v7a` is for old 32-bit phones and `x86_64` for emulators and
Chromebooks.

## Building it yourself
Every push builds the APKs on GitHub's machines (see [`.github/workflows/build.yml`](.github/workflows/build.yml)).
Locally you need JDK 21, the Android SDK and NDK, and the submodules (`git clone --recursive`), then run
`./gradlew :app_pojavlauncher:assembleRelease`. The build takes the Java 8 runtime from
[angelauramc-openjdk-build](https://github.com/AngelAuraMC/angelauramc-openjdk-build).

## Credits and license
Crystall for Android is a modified version of [Amethyst-Android](https://github.com/AngelAuraMC/Amethyst-Android) by
AngelAuraMC, which itself grew out of [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher) and zhuowei's
[Boardwalk](https://github.com/zhuowei/Boardwalk). It is not made or approved by them.

Crystall for Android as a whole is licensed under the [GNU GPL v3](LICENSE). The code from Amethyst-Android is also
available under its own licence, the [GNU LGPL v3](LICENSES/LGPL-3.0.txt).

**Forks:** Crystall needs a Minecraft account you own. Forks that add offline accounts or other piracy are not
Crystall and get no support, and the name and icon may not be used for any fork: see [FORKS.md](FORKS.md).

Minecraft is a trademark of Mojang and Microsoft. Crystall is not connected to them.

## Third party components and their licenses
* [Boardwalk](https://github.com/zhuowei/Boardwalk) (JVM Launcher): Unknown License/[Apache License 2.0](https://github.com/zhuowei/Boardwalk/blob/master/LICENSE) or GNU GPLv2.
* [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher): [GLGPL](https://github.com/PojavLauncherTeam/PojavLauncher/blob/v3_openjdk/LICENSE)
* Android Support Libraries: [Apache License 2.0](https://android.googlesource.com/platform/prebuilts/maven_repo/android/+/master/NOTICE.txt).
* [GL4ES](https://github.com/AngelAuraMC/gl4es): [MIT License](https://github.com/ptitSeb/gl4es/blob/master/LICENSE).
* [Shaderc](https://github.com/google/shaderc) with glslang and SPIRV-Tools, in Crystall Vulkan: [Apache License 2.0](https://github.com/google/shaderc/blob/main/LICENSE).
* [Vulkan Memory Allocator](https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator), in Crystall Vulkan: [MIT License](https://github.com/GPUOpen-LibrariesAndSDKs/VulkanMemoryAllocator/blob/master/LICENSE.txt).
* [MobileGlues](https://github.com/MobileGL-Dev/MobileGlues): [LGPL-2.1 License](https://github.com/MobileGL-Dev/MobileGlues/blob/dev-es/LICENSE).
* [Krypton Wrapper](https://github.com/BZLZHH/NG-GL4ES): [MIT License](https://github.com/BZLZHH/NG-GL4ES/blob/main/LICENSE)
* [ANGLE](https://chromium.googlesource.com/angle/angle): [All Rights Reserved](app_pojavlauncher/src/main/assets/licenses/ANGLE_LICENSE).
* [OpenJDK](https://github.com/AngelAuraMC/openjdk-multiarch-jdk8u): [GNU GPLv2 License](https://openjdk.java.net/legal/gplv2+ce.html).
* [LWJGL3](https://github.com/AngelAuraMC/lwjgl3): [BSD-3 License](https://github.com/LWJGL/lwjgl3/blob/master/LICENSE.md).
* [LWJGLX](https://github.com/AngelAuraMC/lwjglx) (LWJGL2 API compatibility layer for LWJGL3): unknown license.
* [Mesa 3D Graphics Library](https://gitlab.freedesktop.org/mesa/mesa): [MIT License](https://docs.mesa3d.org/license.html).
* [bhook](https://github.com/bytedance/bhook) (Used for exit code trapping): [MIT license](https://github.com/bytedance/bhook/blob/main/LICENSE).
* [libepoxy](https://github.com/anholt/libepoxy): [MIT License](https://github.com/anholt/libepoxy/blob/master/COPYING).
* [virglrenderer](https://github.com/AngelAuraMC/virglrenderer): [MIT License](https://gitlab.freedesktop.org/virgl/virglrenderer/-/blob/master/COPYING).
* [OpenAL-Soft](https://github.com/kcat/openal-soft): [GNU GPLv2](app_pojavlauncher/src/main/assets/licenses/OPENAL-SOFT_GPL2)
  * [oboe](https://github.com/google/oboe): [Apache License 2.0](app_pojavlauncher/src/main/assets/licenses/OBOE_APACHE2).
  * [pfffft](https://bitbucket.org/jpommier/pffft/src/master/): [ARR](app_pojavlauncher/src/main/assets/licenses/PFFFT_LICENSE)
* [SDL3](https://github.com/libsdl-org/SDL): [zlib License](https://github.com/libsdl-org/SDL/blob/main/LICENSE.txt)
* [sdl2-compat](https://github.com/libsdl-org/sdl2-compat): [zlib License](https://github.com/libsdl-org/sdl2-compat/blob/main/LICENSE.txt)
* Thanks to [MCHeads](https://mc-heads.net) for providing Minecraft avatars.
- Thanks to [MCHeads](https://mc-heads.net) for providing Minecraft avatars.
