# Pixel Live Wallpapers

This repository combines Pixel 1–5 wallpaper engines with the original Marvelous Earth wallpaper and a custom Android picker. Engine assets and decompiled inputs are local build prerequisites and are not stored in Git.

## Source and builds

- `work/build_unified_v2.py` merges decoded inputs, remaps resources, shades libraries, isolates wallpaper processes, and applies compatibility fixes.
- `work/picker_src/com/pixel/livewallpapers/unified/` contains the picker and Marvelous Earth Java code.
- `work/earth/` contains Marvelous Earth shaders, artwork and wallpaper metadata.
- `work/package_local.sh` builds the locally signed APK using decoded inputs, Android SDK build tools, apktool, Java and the Android debug keystore.
- `work/verify_wallpapers.py` checks compiled wallpaper metadata, provider authorities, shader files and DEX headers. It is not a substitute for runtime testing.

Run `./work/package_local.sh` from the repository root to rebuild. The local package is `com.pixel.livewallpapers.unified.test`. It uses the machine's debug key and can update an installed copy only when the signing certificate matches. The earlier releases use `com.pixel.livewallpapers.unified` and a different signing certificate.

## Compatibility

Pixel 3 wallpaper metadata must not advertise ambient wallpaper support. Samsung rejects the wallpaper without the privileged ambient wallpaper permission. Pixel 5 provider URIs must match their merged authorities. Pixel 2 Imprint's receiver requires explicit registration flags on current Android. The Pixel 2 Earth superclass is required by World Comes to You even though the duplicate Earth service is not registered.

The engine uses a dedicated libGDX DEX, shader compatibility patches and separate processes for generation-specific engines. Preserve these when rebuilding. Large thumbnails need downsampling in the picker.

## Marvelous Earth

Marvelous Earth uses OpenGL ES 3, NASA Blue Marble and Black Marble imagery, satellite cloud maps from Live Cloud Maps, and NOAA nowCOAST regional lightning density. Flashes are animated visualizations of density, not individual observed strikes. Open-Meteo supplies cached forecasts. Users may choose a city or request a foreground location fix, rounded to 0.1 degree for weather requests. Location is not continuously tracked. Cloud and lightning freshness depends on upstream availability.

Version 1.4.0 uses perspective projection, sunlight on water, cloud shadows, twilight, and softer storm illumination. MarvelousEarth.java listens for display and keyguard changes. When the wallpaper is visible during doze it draws a static rim, then reveals the globe on wake and zooms toward Home after unlock. Keep the ambient permission workaround intact. On the S26+ with AOD wallpaper enabled, confirm the ring with a screenshot while dumpsys power reports Dozing. Other launchers and devices may hide the surface. The optional outline switch also keeps the ring on the awake lock screen.

Version 1.4.1 draws a stationary star field behind Earth and fades both layers to a 94%-width outline on doze. The reverse transition restores the scene on wake. Test a mid-fade wake and check a launcher page swipe. Keep touch, offsets and launcher zoom disconnected from the camera. In Your Location mode the coordinates stay fixed and solar illumination follows UTC time and longitude. Only an explicitly selected Orbit mode should rotate the globe.

Version 1.4.2 replaces the fixed stars with two layers that spread at different rates on wake and unlock, then contract as the scene fades to a brighter 98.4%-width outline. Framing follows the phone clock independently of the selected city. Morning enters from the left, afternoon is close and centered, and night is wider. Keep the shader blends and Java refresh windows aligned around 05:00, 12:00 and 17:00 local time. Check all three shader views with simulated hours instead of changing the phone clock. Verify that AOD settles to a static outline.

Validate on an attached device with `adb devices -l`. Check the preview, location permission, city and orbit controls, lifecycle after locking and unlocking, and Home and Lock screen assignment. Check logcat for crashes and renderer errors. Check the current wallpaper before replacing it.

## Releases

Publish new APKs as GitHub Releases with the APK attached as a release asset, rather than committing binaries. Use a versioned tag pointing to the exact tested source commit. Document the signing certificate, package ID, installation compatibility, device tests and remaining limitations in release notes. Verify the uploaded asset and release page after publishing. Keep keystores and credentials out of Git. Existing Pixel engines and artwork have upstream ownership as described in README.
