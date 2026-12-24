# Pixel Live Wallpapers

This repository combines Pixel 1–5 wallpaper engines with the original Marvelous Earth wallpaper and a custom Android picker. Engine assets and decompiled inputs are local build prerequisites and are not stored in Git.

## Source and builds

- `work/build_unified_v2.py` merges decoded inputs, remaps resources, shades libraries, isolates wallpaper processes, and applies compatibility fixes.
- `work/picker_src/com/pixel/livewallpapers/unified/` contains the picker and Marvelous Earth Java code.
- `work/earth/` contains Marvelous Earth shaders, artwork and wallpaper metadata.
- `work/package_local.sh` builds the locally signed APK using decoded inputs, Android SDK build tools, apktool, Java and the Android debug keystore.
- `work/verify_wallpapers.py` checks compiled wallpaper metadata, provider authorities, shader files and DEX headers. It is not a substitute for runtime testing.

Run `./work/package_local.sh` from the repository root to rebuild. The local package is `com.pixel.livewallpapers.unified.test`. It uses the machine's debug key and can update an installed copy only when the signing certificate matches. The original v1.1.4 release uses `com.pixel.livewallpapers.unified` and a different signing certificate.

## Compatibility

Pixel 3 wallpaper metadata must not advertise ambient wallpaper support. Samsung rejects the wallpaper without the privileged ambient wallpaper permission. Pixel 5 provider URIs must match their merged authorities. Pixel 2 Imprint's receiver requires explicit registration flags on current Android. The Pixel 2 Earth superclass is required by World Comes to You even though the duplicate Earth service is not registered.

The engine uses a dedicated libGDX DEX, shader compatibility patches and separate processes for generation-specific engines. Preserve these when rebuilding. Large thumbnails need downsampling in the picker.

## Marvelous Earth

Marvelous Earth uses OpenGL ES 3, NASA Blue Marble and Black Marble imagery, EUMETView infrared maps with a Live Cloud Maps fallback, NOAA OVATION aurora forecasts and NOAA nowCOAST regional lightning density. Flashes are animated visualizations of density, not individual observed strikes. Open-Meteo supplies cached forecasts. Users may choose a city or request a foreground location fix, rounded to 0.1 degree for weather requests. Location is not continuously tracked. Cloud and lightning freshness depends on upstream availability.

### Starlight v1.7.2 · shukdex/starlight

- First light uses the Home catalog projection behind the awake Lock silhouette. Stars expand slightly during unlock. Keep the early AOD return star-free. The sun-facing edge leads the color reveal over 1,800 ms as the camera settles over 2,800 ms. Keep the timing shared between EarthPreview and MarvelousEarth.
- Use Choreographer on each render thread during active transitions only. Keep idle refresh delays and stop scheduling in settled doze. NOAA density now gates local, independently timed cloud illumination. Avoid the old sweeping pulse across the globe.
- Galaxy S26+ Android 17 verified the in-place update, First light preview, Play unlock, Android preview and exit, Dozing ring, awake stars and outline, unlock fill and both screen assignments. Seven-second captures of the system preview showed less intense transient highlights. These are short checks, not a battery or sustained frame-rate benchmark.

### Celestial v1.7.1 · shukdex/celestial

- On a Galaxy S26+ running Android 17, v1.7.0 crashed after returning from Android preview and tapping Done. TextureView can call onSurfaceTextureDestroyed after onDetachedFromWindow cleared the old worker. Keep each texture’s render queue alive until the final swap completes, then release EGL, Surface and SurfaceTexture on its own queue before quitting.
- Verified the signed v1.7.1 in-place update (16000701), picker and system preview return, Done, five repeated closes during unlock playback, Tokyo and saved device location, Aurora toggle, AOD while Dozing, First Light lock and unlock, and continued Home and Lock assignment. The process stayed alive and the preview threads exited after each close. All eight preset cities, all motion and Lock/AOD choices were exercised on v1.7.0. Long-term power use, a fresh permission flow, and live lunar disk visibility remain unverified.
- Repeat the system preview → Back → Done → Home test and check the process ID and AndroidRuntime logs. The wallpaper service can restart automatically and hide a crash.

### Celestial v1.7.0 · shukdex/celestial

- Both the picker and wallpaper use Celestial.java and Globe.java. Keep Greenwich sidereal rotation continuous. The approximate lunar orbit updates once per UTC minute, without a network request. The disk is true angular size and can be offscreen or behind Earth. Moonlight varies with phase, altitude and distance. Exposure is artistic. No eclipse shadows or lunar libration are simulated.
- Star positions use HYG v4.0 (8,920 stars through magnitude 6.5), with approximate precession and a procedural Milky Way aligned to the Galactic plane. This replaces the old two synthetic star layers. Camera perspective drives the star motion. Preserve the early AOD return and First Light reveal.
- Blend NASA 2004 monthly surface composites between successive 15ths UTC. Only two adjacent seasonal maps reside on the GPU. These are typical seasonal colors and snow, independent of the current satellite cloud layer. Texture units 0 and 10 hold these maps, 11 holds stars, 12 holds lunar albedo.
- Regenerate offline assets with `python3 work/build_celestial.py <cache-directory>` using Pillow and NumPy. Include assets/marvelous/CREDITS.txt and keep the adapted star texture under CC BY-SA 4.0.
- Run CelestialTest with assertions enabled for JPL Horizons comparisons and leap-year and December rollover checks. Desktop shader simulations covered January, July, moonlit night, full disk and crescent. See the v1.7.1 notes for subsequent device testing.

### First Light v1.6.2 · shukdex/first-light

- Lock style 2 is now First light. It replaces Country trace in place. Keep Full Earth and AOD outline selections intact. Aurora remains independent.
- AOD uses a fine directional rim. Wake reveals a near-black globe with a silver edge and a soft country contour where available. On unlock, the same projected surface fills from the sunlit edge. Keep the color transition (1,500 ms) separate from camera travel (3,000 ms for First light, 2,600 ms otherwise). Both the picker and wallpaper use EarthControls timing. Reverse live transitions from the sampled state.
- Verified shader linking, desktop day and night simulations, CountryMaskTest and EarthFieldTest. Check brightness, interrupted wake and relock, and actual One UI doze on the S26+ before promoting this prerelease.

### Horizon Trace v1.6.1 (historical) · shukdex/horizon-trace

- The Aurora switch defaults on and controls both preview and wallpaper rendering. When disabled, skip new OVATION requests. Leave lightning and clouds independent.
- Lock style chooses Full Earth, AOD outline or Country trace. Trace is the new default, including for legacy outline users. Preserve an explicit legacy full-globe choice. The AOD setting is independent. On the awake lock screen, trace part of the selected country and a little over half of the globe. Both lines complete on unlock, then fade out before the Home camera stops. Use Play unlock for a local preview. Test fast reversals, AOD, unlock and return from Android preview on device.
- The selected location is resolved offline using [Natural Earth admin-0 countries](https://www.naturalearthdata.com/downloads/50m-cultural-vectors/50m-admin-0-countries-2/) v5.1.1. These generalized boundaries can miss islands and coastal points. Orbit can put the selected country behind Earth. Recreate `countries.gz` with `python3 work/build_earth_borders.py ne_50m_admin_0_countries.zip` (pyshp and Pillow). From the repository root run `javac -d /tmp/earth-tests work/picker_src/com/pixel/livewallpapers/unified/CountryMask.java work/tests/CountryMaskTest.java && java -ea -cp /tmp/earth-tests com.pixel.livewallpapers.unified.CountryMaskTest`.
- The desktop checks include a shader simulation of New York and Tokyo, all eight city lookups and APK verification. S26+ validation is pending.

### Living Atmosphere v1.6.0 · shukdex/living-atmosphere

- `EarthAtmosphere.java` validates the [NOAA SWPC OVATION grid](https://services.swpc.noaa.gov/json/ovation_aurora_latest.json) before replacing the cached map. Check every ten minutes while active. Use all 360 × 181 points, shift longitude by 180 degrees, and put north at the top. Reject duplicate cells and incomplete grids. The forecast time is the grid file timestamp. Suppress the effect over daylight, zero-intensity cells, and forecasts over 45 minutes past their valid time. Colors and folds are artistic. See [NOAA's description](https://www.swpc.noaa.gov/products/aurora-30-minute-forecast).
- The [EUMETView WMS](https://view.eumetsat.int/geoserver/mumi/ows?service=WMS&request=GetCapabilities&version=1.3.0) publishes `worldcloudmap_ir108` on a three-hour cadence. Check capabilities twice an hour while active, request the latest timestamped 4096 × 2048 JPEG and reuse the prior map or fetch a smaller previous frame. Keep the modified EUMETSAT attribution. IR brightness is a cloud proxy. Fade out the polar gaps.
- `EarthField.java` matches cloud patches across longitude, skipping polar cells. Motion vectors warp the two maps during a three-minute blend. Subsequent small displacements illustrate drift. With no usable pair, use the labeled fallback. After 12 hours the last IR map can still render but the flow field expires. Run `javac -d /tmp/earth-tests work/picker_src/com/pixel/livewallpapers/unified/EarthField.java work/tests/EarthFieldTest.java && java -ea -cp /tmp/earth-tests com.pixel.livewallpapers.unified.EarthFieldTest`.
- `EarthControls.java` owns the Marvelous Earth sheet. The fixed `EarthPreview` renders the wallpaper shader into a TextureView with reduced texture sizes. Home, Lock, AOD and Fit are preview-only controls. City, one-shot device location, motion, outline and AOD style update shared preferences immediately. Test changing location and style, reopening the editor, switching to system preview and returning. Restore the original selections after device tests.

### Camera and lighting

- `MarvelousEarth.java` reads the phone’s local clock for framing. `Globe.java` passes `localHour` to `work/earth/assets/marvelous/globe.frag`. Keep the Java `changingView` refresh windows and the shader’s `smoothstep` boundaries in sync. During a blend the visible globe refreshes at least every two seconds.
- `globe.frag` uses linear-space lighting, ACES filmic tone mapping, interleaved gradient noise dithering, single-pass Rayleigh/Mie/Ozone atmospheric scattering, 557.7 nm night-limb airglow, Schlick Fresnel ocean reflections, cloud bump relief, cloud-diffused night city lights, and a subtle Milky Way backdrop.
- `Globe.java` caches uniform locations once on `open()`, throttles `File.lastModified()` map checks to 5 s, enables up to 4× anisotropic filtering when supported, and samples a 2 px `aodShift` on AOD redraws.
- Solar lighting uses UTC and geographic coordinates independently of framing. In Your Location mode keep the selected point fixed on Earth. Only Orbit should rotate the globe. Keep launcher touch events, page offsets and launcher zoom disconnected from the camera.

| Phone-local time | View |
| --- | --- |
| 04:30–05:30 | Blend into oblique dawn close-up from the left |
| 05:30–09:30 | Morning close-up with oblique orbital horizon tilt |
| 09:30–10:30 | Blend toward centered afternoon macro view |
| 10:30–16:00 | Centered afternoon macro view (lowered slightly in portrait) |
| 16:00–17:00 | Blend toward golden-hour terminator framing |
| 17:00–19:30 | Sunset/dusk orbital view with subtle tilt |
| 19:30–20:30 | Pull back to show the full night globe |
| 20:30–04:30 | Wide, centered night view |

### Shader data

- The generated textures are bundled. Rebuild only when the model changes. Run `python3 work/build_earth_sunlight.py` with NumPy and Pillow to integrate atmospheric transmission. Keep radii and scattering constants synchronized with `globe.frag`.
- Run `python3 work/build_earth_terrain.py TILE_DIRECTORY` with both original S90W180 and S90E000 JP2 tiles from [GMT Earth Relief](https://www.generic-mapping-tools.org/remote-datasets/earth-relief.html) at 04m pixel registration. The script packs tangent slopes and a sea-level mask from SRTM15+ v2.7 ([Tozer et al., 2019](https://doi.org/10.1029/2019EA000658)). Below-sea-level land can be misclassified. Neither JP2 file belongs in the APK.
- Keep v1.4.2 as the visual reference. Verify GLSL ES with `glslangValidator -l work/earth/assets/marvelous/globe.vert work/earth/assets/marvelous/globe.frag`. Avoid reversed smoothstep edges and negative pow bases.

### Lock, wake and unlock

- On lock, Earth, Milky Way and both star layers contract and fade over 650 ms into a 98.4%-width rim. The `aod_style` preference selects Classic Halo (0), Solar Crescent (1) or Living Earth (2, default, complete rim and faint city lights). An explicit v1.5.0 `aod_cities` preference maps to Crescent or Living Earth. Stop scheduling frames once doze settles.
- On wake, reveal Earth over 1,250 ms. The optional outline switch keeps the rim visible while the phone remains locked. Unlock zooms toward Home over 2,600 ms. Nearby stars spread farther than distant stars. Reverse interrupted transitions from the current frame.

## Verification

1. Check `adb devices -l` and `adb shell dumpsys wallpaper`. Confirm authorization for the intended screens before replacing a wallpaper.
2. Check preview, city selection, location permission, Orbit, Home and Lock assignment. Swipe between launcher pages and confirm the scene stays put.
3. Test lock, wake, unlock and waking mid-fade. With AOD wallpaper enabled, confirm the ring visually while `adb shell dumpsys power` reports Dozing. Some devices hide the wallpaper surface. If an update installs during doze and the ring is missing, wake and lock once, then repeat the check.
4. Render simulated local hours in a shader harness without changing the phone clock. Check all four views and their boundaries. Review logcat for renderer resets and fatal errors.

The local v1.6.0 review build (16000600) updated v1.5.1 on a Galaxy S26+. Device logs confirmed a complete NOAA grid and two EUMETSAT observations. Verified the device-location and Tokyo views, Orbit, AOD styles, Lock, Fit, switching to Android preview and returning. Home and Lock assignments persisted. The existing saved device fix was used. A new permission request, a full three-hour refresh cycle and sustained battery use were not tested. A desktop run with consecutive satellite images found motion in 881 of 2,048 cells. Published as [v1.6.0](https://github.com/shuknuk/pixel-live-wallpapers/releases/tag/v1.6.0) at `205ecf9` with verified APK SHA-256 `db06d896093fd08d5c2e37907bc7922ecf3cdff69c2f9b5f880ef3d8db50f532`.

For the local v1.5.1 review build (16000501), the signed APK updated v1.5.0 on the Galaxy S26+. Verified both wallpaper assignments, New York and Tokyo preview, Orbit selection, three style choices in the picker, Living Earth doze, interrupted wake and unlock. Restored New York and Your Location. The last wallpaper buffer timestamp stayed unchanged between settled doze samples. One SurfaceFlinger wake sample per build showed 16.7 ms median and 20.8 ms p90 presentation intervals on both v1.5.0 and v1.5.1. This is a spot check. Sustained performance and battery impact are unknown. Desktop shader tests covered all four views, their blend boundaries and all three AOD styles. Aurora was a separate concept render only. Superseded by v1.6.0.

For v1.4.2, the Galaxy S26+ ran Home and Lock during the evening blend. Repeated doze, wake and unlock checks showed the larger ring and moving stars. The first doze capture immediately after installation was blank. The ring returned after waking and locking. Morning, afternoon and night were rendered with simulated hours. Other devices and long-term battery impact remain unverified.

## Releases

Publish every completed APK update automatically as a new GitHub Release with the APK attached as a release asset, rather than committing binaries. For builds awaiting physical testing, mark the release as a prerelease and document what remains unverified. Use a versioned tag pointing to the exact tested source commit. Document the signing certificate, package ID, installation compatibility, device tests and remaining limitations in release notes. Verify the uploaded asset and release page after publishing. Keep keystores and credentials out of Git. Existing Pixel engines and artwork have upstream ownership as described in README.

### Verified release reference

[Marvelous Earth v1.4.2 — Daybreak](https://github.com/shuknuk/pixel-live-wallpapers/releases/tag/v1.4.2) is a GitHub prerelease from commit `2c0c38e` on `shukdex/marvelous-earth`. Version code `16000442` updates matching test builds including v1.4.1.

- Asset `PixelLiveWallpapers_1-5_v1.4.2.apk`
- APK SHA-256 `99eea37012ef23f799711f2c7a553ed0893f150a44a4c58821fdae88773e2dc4`
- Signing certificate SHA-256 `6929770e2416c10633adc21efc89a9006e301765a6f72fccb2dd3247a24a75a2`

For each release, compare the GitHub asset digest against the tested APK and verify the remote tag resolves to the tested commit. Keep device screenshots, private notifications and unlock credentials out of Git and release assets.
