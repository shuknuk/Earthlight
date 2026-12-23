# Pixel Live Wallpapers (Unified Pixel 1 - Pixel 5)

A unified, standalone Android live wallpaper setter and engine port combining Google Pixel 1 through Pixel 5 live wallpapers (72 wallpaper services and variations) into a single installable `arm64-v8a` APK for Android 10 through Android 16+ (`minSdk 29`, `targetSdk 35`).

## Marvelous Earth · Celestial

The original Marvelous Earth wallpaper is included alongside the Pixel collection. Its orbital camera sees a phase-lit Moon only when the viewing geometry allows. Moonlight can illuminate the oceans and clouds while the Moon is outside the frame. The sky uses 8,920 catalog stars and an illustrated Milky Way. Seasons blend twelve NASA Blue Marble composites from 2004. The seasonal maps, Moon and stars work offline.

[Celestial data credits and licenses](work/earth/assets/marvelous/CREDITS.txt) include NASA imagery and David Nash’s HYG v4.0. The adapted star texture is licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).

## Overview

- **72 Live Wallpaper Variations** across Pixel 1, Pixel 2, Pixel 3 (U18), Pixel 4, Pixel 4a (Eclipse), and Pixel 5, built from standalone full-asset ports rather than Play Store dynamic-feature stubs.
- **Material You Setter UI**: Edge-to-edge dark interface with Android 12+ dynamic system colors, real-time search, generation filter pills, custom vector Pixel phone silhouettes, and async thumbnail caching.
- **Material You Adaptive Icon**: Vector-based adaptive icon (`ic_launcher_unified`) with `values-v31` dynamic accents and an Android 13+ `<monochrome>` layer.
- **Mali GPU and Modern Android Stability Fixes**:
  - Upgraded all `lowp` GLSL qualifiers to `highp` across 57 shaders so modern Mali and strict OpenGL ES drivers do not fail compilation or collapse geometry.
  - Fixed `surfandturf/composed.frag` local variable `map` shadowing `map(...)`, and fixed `sights/planet/planet.vert` `u_light` type mismatch (`mat4` to `vec3`).
  - Set libGDX `ShaderProgram.pedantic = false` to avoid fatal runtime errors on unused uniforms.
  - Patched `AndroidLiveWallpaperService$AndroidWallpaperEngine.onPause()` to check `app` instead of `linkedEngine`, preventing `NullPointerException` crashes on exit/switch.
  - Isolated each Pixel generation in its own `android:process` (`:p1`, `:p2`, base `:p3`, `:p4`, `:p4a`, `:p5`) with shaded support libraries (`p1x`, `p2x`, `p4x`, `p4ax`, `p5x`) and XML layout class shading.

## Included Collections

- **Pixel 1 (2016) - Live Earth & Horizons** (`8` services): Your World (Live Earth), Whitehaven Beach, Garden (Kent), Half Dome, Horizon, Arches National Park (Moab), Shinjuku (Tokyo), Pantheon.
- **Pixel 2 (2017) - Living Universe** (`25` variations): A walk in the clouds (Hawaii), Hidden fires (Mount Vesuvius), Calming coastline (Lagos), Hint of salt (Salar de Uyuni), Flying above (Monument Valley), Gooey (6 variants), Glimmer (6 variants), World comes to you, Planet red, Your whirled (3 variants).
- **Pixel 3 (2018) - Come Alive** (`27` variations): Groove (3 variants), Bubble Up (3 variants), Bloom / Spark / Burst (6 Tactile variants), Pixie (3 variants), A Drop in the Ocean (3 variants), City Silhouette (San Francisco & New York), Marvelous Marble, Moon Shot, New Horizons, Tropical Voyage (Fiji), White Sands (Sonoran Desert), Bird's-Eye View (Zion), Light the Way (Schwyz).
- **Pixel 4 & 4a (2019-2020) - Motion & Doodle** (`9` services): Doodle, Compass, Sights From The Sun, Uluru (Australia), Tarout Bay (Saudi Arabia), Garden (Leafy, Rocky, Prickly), Eclipse (Pixel 4a).
- **Pixel 5 (2020) - Moving Shadows & Rhythm** (`3` services): Moving Shadows, Stepping Stones, Conveyor Belt.

Note on Pixel 6: Pixel 6 shipped primarily with static Material You collections (`PixelWallpapers2021`), while `PixelLiveWallpaperPrebuilt` (`oriole`) is a Play Store dynamic-feature base stub (`android:enabled="false"` with color-extractor thumbnails only). It was removed in `v1.1.0` so every wallpaper included in the app has full local assets.

## Setting and verifying a wallpaper

Select **Pixel 3 → Marvelous Marble → Preview & Set Wallpaper**, then choose **Set wallpaper → Home screen and lock screen** in Samsung’s preview to apply it to both. Choose **Home screen** or **Lock screen** to change just one. Google Wallpapers is optional. The Pixel 3 Earth engine uses its fallback location if location access is unavailable.

On a Galaxy S26+ running Android 17, v1.1.4 rendered the preview but failed at confirmation because the 27 Pixel 3 descriptors advertised ambient mode. Android requires the privileged `AMBIENT_WALLPAPER` permission for that feature. The merge now removes the flag. The v1.1.5 test package successfully applied Pixel 3 Marvelous Marble to Home with location disabled. Compass and Glimmer also rendered in preview after restoring the postprocessing shaders and updating receiver registration.

With Android SDK Build Tools on PATH, run `python3 work/verify_wallpapers.py path/to/app.apk` on a packaged build. It checks compiled wallpaper metadata, thumbnail provider references, base shaders and DEX headers. To confirm the active component on the phone, use `adb shell dumpsys wallpaper`. A successful preview alone does not establish that Android accepted the wallpaper.

## Local Android build

Run `./work/package_local.sh` from the repository root with the decoded inputs in `work/{p1_ik,p2,p3,p4_ik,p4a_ik,p5_ik}`. This rebuilds `work/unified2_local` and packages the picker and engines together in a single APK. It uses apktool, Python 3, a JDK, zip, Android SDK Build Tools 36.0.0, platform android-37.0, and the existing Android debug keystore. Set `ANDROID_HOME`, `BUILD_TOOLS`, or `ANDROID_PLATFORM` to override the SDK defaults.

The local app **Pixel Live Wallpapers 1–5** retains the package ID `com.pixel.livewallpapers.unified.test` so it can update the v1.1.5 test app signed by the same key. Keep it installed while using its wallpapers. The original release package remains independent.

## Repository Structure

- `work/picker_src/com/pixel/livewallpapers/unified/` - Original Java source for the Material You setter UI (`MainActivity`, `PixelCatalog`, `ThemePalette`, `PixelPhoneBadgeView`, `ThumbnailLoader`, `SliceHelper`, `WallpaperDetailSheet`).
- `work/icon_src/` - Vector Adaptive Icon and Material You monochrome icon XMLs.
- `work/build_unified_v2.py` - Master script to merge the standalone Pixel 1-5 engines, shade smali and XML layout references, remap `0x7f` resource IDs, isolate assets, and apply Mali/libGDX fixes.

Prebuilt APKs are not committed to the Git tree; see the **Releases** section for signed APK builds.

## Sources and Upstream Ports

This project combines original UI/build tooling with assets and engines sourced from the following community ports and research:

- **Pixel 1 (`WallpapersBReel`), Pixel 4 (`WallpapersBReel19`), Pixel 4a (`WallpapersBReel2020a`), Pixel 5 (`WallpapersBReel2020`)**: Community ports by iKirby (XDA Developers).
- **Pixel 2 (`PixelWallpapers_6.0`) and Pixel 3 (`PixelWallpapers18` / U18)**: Community ports by Pranav Pandey (XDA Developers / APKMirror).
- **Mali GPU and Modern Android LibGDX/Shader Fixes**: Patch methodology documented by `RodiAda/pixel-live-wallpapers-mali` (MIT).

## Licensing and Disclaimers

- **Original Code**: The custom setter UI (`work/picker_src/`), icon resources (`work/icon_src/`), and build/merge scripts (`work/*.py`) are licensed under the MIT License (see `LICENSE`).
- **Google Proprietary Assets**: All live wallpaper rendering engines, shaders, native libraries (`libgdx.so`, `libgeswallpapers-jni.so`, `libwallpapers-breel-jni.so`, `libwallpapers-breel-2018-jni.so`), artwork, and strings belong to **Google LLC** and **B-Reel**. They are not covered by the MIT License and are not hosted in the Git source tree.
- **No Affiliation**: This project is an independent, non-commercial community port for personal and educational use. It is not affiliated with, endorsed by, or supported by Google LLC.
