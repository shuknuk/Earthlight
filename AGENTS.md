# Earthlight

This is the independent Android app, package `com.shuknuk.earthlight`. The 24 inherited commits and 17 tags through v1.7.2 are from Pixel Live Wallpapers. Preserve them. Never rewrite the old tags or remove Marvelous Earth from the original collection. Earthlight builds entirely from this checkout. The two engines share ancestry and have independent source trees. Port fixes deliberately between the projects.

## Project layout

- Java code lives under `app/src/main/java/com/shuknuk/earthlight/`. MainActivity owns the standalone UI, Studio, system preview intent and one-shot approximate location flow. EarthControls owns preferences and forecasts.
- MarvelousEarth and EarthPreview share Globe and the GLSL under `app/src/main/assets/marvelous/`. Keep location independent of launcher gestures. Only Orbit turns the planet. Use UTC for lighting and local time for camera framing. Keep simulated time local to EarthPreview. Cloud and forecast freshness follow real time.
- Preserve the First light star projection, 1,800 ms color fill and 2,800 ms zoom. Use Choreographer during active transitions only. Stop rendering after doze settles. Each preview texture owns its render thread through the final swap and cleanup.
- Leave privileged ambient metadata out of wallpaper XML. Some Samsung builds reject it even when preview works. Check AOD on hardware separately from the Studio preview.
- The country atlas is gzip data named countries.bin. A .gz extension makes the Android build unpack and rename it, causing a blank preview. Keep all 22 required assets and the star map license. Generation scripts are in tools.
- Never commit keystores, private location data, APKs, notification screenshots or device credentials. Use public city presets for screenshots. Keep location optional and foreground-only.

## Verification and releases

Run `./tools/check.sh`. Check the signed package, version, alignment and certificate. Verify city changes, Orbit, Studio time reset, all preview tabs, Android preview and Back, and repeated exits during unlock playback. Check logs for renderer resets or AndroidRuntime failures. Confirm the intended screens before changing a user's active wallpaper.

Publish each completed update through GitHub Releases on shuknuk/Earthlight. Attach the signed APK to its own version tag on the tested commit. Document package, signer, SHA-256, compatibility, hardware checks and limitations. Use a prerelease for builds awaiting device tests. Confirm the remote tag and asset digest after upload. The v2.0.0 GitHub build uses the existing local Android debug certificate, SHA-256 6929770e2416c10633adc21efc89a9006e301765a6f72fccb2dd3247a24a75a2. Preserve signature continuity for updates.

## v2.0.0

Standalone Gradle app with adaptive icon, direct globe preview, city selection, Home, Lock, AOD, unlock playback, Studio time scrubber and system preview. Galaxy S26+ on Android 17 verified side-by-side installation, previews, Tokyo and New York, Orbit, Aurora, preview time and return from Android preview. The original collection remained active. Standalone wallpaper assignment, physical doze, fresh location consent, other devices and long-term battery use were not tested.
