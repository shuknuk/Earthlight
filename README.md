# Pixel Live Wallpapers (Unified Pixel 1 - Pixel 6)

A unified, standalone Android live wallpaper setter and engine port combining official Google Pixel 1 through Pixel 6 live wallpapers into a single installable `arm64-v8a` APK for Android 10 through Android 16+ (`minSdk 29`, `targetSdk 35`).

## Overview

- **46 Live Wallpapers** organized by debut Pixel generation (Pixel 1 through Pixel 6).
- **Material You Setter UI**: Edge-to-edge dark interface with Android 12+ dynamic system colors, real-time search, generation filter pills, custom vector Pixel phone silhouettes, and async thumbnail caching.
- **Built-in Interactive Customizer**: Binds `SliceProvider` settings directly inside the detail sheet for supported wallpapers (Doodle themes and DIY mode, Moving Shadows, Stepping Stones, Compass, Sights From The Sun, Marvelous Marble, Bloom, Spark, Burst, Groove, and more).
- **Non-Pixel & Modern Android Compatibility**:
  - Uses package name `com.pixel.livewallpapers.unified` and unified `ContentProvider` authorities so it installs alongside stock Pixel Live Wallpapers without conflicts.
  - Removes the `com.google.android.feature.PIXEL_2019_EXPERIENCE` `<uses-feature>` restriction.
  - Adds `android:exported="true"` on exported components and `POST_NOTIFICATIONS` / `ACCESS_FINE_LOCATION` runtime permission support for Live Earth weather, clouds, and sunlight.

## Included Collections

- **Pixel 1 (2016) - Live Earth & Horizons**: Whitehaven Beach, Garden (Kent), Half Dome, Horizon, Arches National Park (Moab), Shinjuku (Tokyo), Pantheon, World comes to you.
- **Pixel 2 (2017) - Living Universe**: A walk in the clouds (Hawaii), Hidden fires (Mount Vesuvius), Calming coastline (Lagos), Hint of salt (Salar de Uyuni), Flying above (Monument Valley), Gooey, Planet red, Your whirled.
- **Pixel 3 (2018) - Come Alive**: Groove, Bubble Up, Bloom, Spark, Burst, Pixie, Glimmer, A Drop in the Ocean, City Silhouette (San Francisco & New York), Marvelous Marble, Moon Shot, New Horizons, Tropical Voyage (Fiji), White Sands (Sonoran Desert), Bird's-Eye View (Zion), Light the Way (Schwyz).
- **Pixel 4 (2019) - Motion & Doodle**: Doodle, Compass, Sights From The Sun, Uluru (Australia), Tarout Bay (Saudi Arabia), Garden (Leafy, Rocky, Prickly), Pokemon Sidekick.
- **Pixel 5 (2020) - Moving Shadows & Rhythm**: Moving Shadows, Stepping Stones, Conveyor Belt.
- **Pixel 6 (2021) - Material You & Play**: Pinball, plus the updated `arm64-v8a` Android 14 `oriole` rendering engine.

## Repository Structure

- `work/picker_src/com/pixel/livewallpapers/unified/` - Original Java source for the Material You setter UI (`MainActivity`, `PixelCatalog`, `ThemePalette`, `PixelPhoneBadgeView`, `ThumbnailLoader`, `SliceHelper`, `WallpaperDetailSheet`).
- `work/merge_p4_p5.py` - Script to shade colliding smali packages, remap `0x7f` resource IDs, and merge Pixel 4 and Pixel 5 resources/assets into the Pixel 6 base engine.
- `work/fix_providers_and_authorities.py` - Script to register Pixel 4/5 `SliceProvider` and `BroadcastReceiver` components and rewrite `ContentProvider` authorities to `com.pixel.livewallpapers.unified.*`.

Prebuilt APKs are not committed to the Git tree; see the **Releases** section for signed APK builds.

## Sources and Upstream Ports

This project combines original UI/build tooling with assets and engines sourced from the following community ports and firmware dumps:

- **Pixel 1 (`WallpapersBReel`)**: Extracted from `lscambo13/PissalWallz` (`marlin` Android 9 firmware dump).
- **Pixel 2 & Pixel 3 (`PixelWallpapers_6.0`, `PixelWallpapers18`)**: Community ports by Pranav Pandey (XDA Developers / APKMirror).
- **Pixel 4 (`WallpapersBReel2019`)**: Extracted from `PixelExperienceArchive/packages_apps_pixellivewallpaper` (`ten` branch).
- **Pixel 5 (`WallpapersBReel2020`)**: Extracted from `DroidDumps/google_redfin_dump` (`redfin` Android 11 firmware dump).
- **Pixel 6 (`PixelLiveWallpaperPrebuilt`)**: Extracted from `gm-stuffs/google_oriole_dump` (`oriole` Android 14 firmware dump).

## Licensing and Disclaimers

- **Original Code**: The custom setter UI (`work/picker_src/`) and build/merge scripts (`work/*.py`) are licensed under the MIT License (see `LICENSE`).
- **Google Proprietary Assets**: All live wallpaper rendering engines, shaders, native libraries (`libgdx.so`, `libwallpapers-breel-2018-jni.so`), artwork, and strings belong to **Google LLC** and **B-Reel**. They are not covered by the MIT License and are not hosted in the Git source tree.
- **No Affiliation**: This project is an independent, non-commercial community port for personal and educational use. It is not affiliated with, endorsed by, or supported by Google LLC.
