<div align="center">

# Earthlight

**A live Earth for your Android home and lock screens.**

[Download v2.0.0 · 14.6 MiB](https://github.com/shuknuk/Earthlight/releases/download/v2.0.0/Earthlight-v2.0.0.apk) &nbsp; · &nbsp; [Release notes](https://github.com/shuknuk/Earthlight/releases/tag/v2.0.0) &nbsp; · &nbsp; [Build from source](#build-from-source)

<img src="docs/images/japan.png" alt="Earthlight showing the Pacific in sunlight over Tokyo" width="31%"> <img src="docs/images/uslock.png" alt="First light lock preview showing the United States outlined under the stars" width="31%"> <img src="docs/images/newyork.png" alt="New York after dark with amber city lights and a green aurora" width="31%">

*Tokyo in daylight &nbsp; · &nbsp; First light &nbsp; · &nbsp; New York at night*

</div>

Earthlight is the standalone home of **Marvelous Earth**. Choose a city and watch the terminator move across the globe, or let Earth turn slowly in Orbit. When you unlock, the sunlit edge fills with color and the camera moves toward the surface. The stars stay in view.

## Take it for a spin

1. Install the [signed APK](https://github.com/shuknuk/Earthlight/releases/latest) on a device with Android 10 or later, OpenGL ES 3.0 and live wallpaper support.
2. Tap the **city name** to choose one of eight cities or request an approximate device location. Tap the globe to hide or restore the controls.
3. Try **Home**, **Lock** and **AOD**. Tap **Unlock** to play the transition. Open **Studio** to change motion, lock style, the always-on outline or auroras.
4. Tap **Set wallpaper** and confirm in Android's preview. Choose Home and Lock together where supported to see the complete transition.

Android controls which screens are available. Some phones hide live wallpaper during doze even if the AOD preview works. Once Earthlight is active, saved style and location changes apply live.

## Inside Studio

<div align="center">
<img src="docs/images/times.png" alt="Studio with the preview clock set to noon and motion controls below" width="29%"> <img src="docs/images/winter.png" alt="Snow and clouds across North America in a simulated midday view" width="29%"> <img src="docs/images/usaod.png" alt="Living Earth always-on preview with a narrow luminous rim and faint city lights" width="29%">
</div>

The **preview time** slider explores today's light using your phone's time zone. It leaves your phone clock and active wallpaper alone. **Reset** returns to the present. Weather layers still use the latest cached observations.

| Layer | What you see |
| --- | --- |
| Surface | Twelve NASA Blue Marble composites from 2004 blend across the year. Snow and vegetation show seasonal patterns. Night lights come from Black Marble. |
| Sky | 8,920 HYG stars, an illustrated Milky Way and a phase-lit Moon. The Moon appears only when its orbit brings it into frame. Moonlight can still reach the oceans when it's offscreen. |
| Atmosphere | Sunlight, relief, ocean reflections, cloud shadows and city light filtered through clouds. Cloud motion is estimated between infrared observations when available. |
| Space weather | Optional NOAA OVATION aurora forecasts. Lightning flashes visualize regional storm density and do not represent individual observed strikes. |
| Camera | Your location stays fixed or Earth turns once every 10, 20 or 60 minutes. Camera framing follows the phone's local time. Swiping launcher pages does not steer the globe. |

Screenshots above are from the Earthlight app running on a Galaxy S26+ with Android 17. Lock and AOD images show in-app previews.

## Data and privacy

- **Location is optional.** Device mode requests a foreground approximate fix, rounds it to 0.1° and saves it on the phone. There is no continuous location tracking. Open-Meteo receives the selected coordinates for forecasts.
- **Offline by design.** The globe, terrain, star catalog, lunar map, borders and seasonal imagery ship inside the APK. A bundled cloud map is available before the first satellite download.
- **Network layers** use [EUMETView](https://view.eumetsat.int/) for clouds, [NOAA SWPC](https://www.swpc.noaa.gov/) for aurora forecasts, [NOAA nowCOAST](https://nowcoast.noaa.gov/) for lightning density and [Open-Meteo](https://open-meteo.com/) for local forecasts. Availability and freshness depend on the providers.

## Build from source

Install JDK 17 or later compatible with Gradle 9.6.0, Android SDK Platform 37 and Android SDK Build Tools 37.0.0. Set `ANDROID_HOME` or open the project in Android Studio. The repository includes the Gradle wrapper and prepared Earth assets. No Pixel APKs or decoded resources are needed.

```sh
git clone https://github.com/shuknuk/Earthlight.git
cd Earthlight
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The package is `com.shuknuk.earthlight`. A local debug build signed by a different key cannot update the published APK in place. It can coexist with Pixel Live Wallpapers.

Run `./tools/check.sh` with Python 3 to test lunar positions, calendar boundaries, geographic masks and weather fields, build the release APK, run Android lint and check the packaged assets byte for byte. It also links the shaders if `glslangValidator` is installed.

- [Android app and renderer](app/src/main/java/com/shuknuk/earthlight)
- [GLSL and offline maps](app/src/main/assets/marvelous)
- [Data preparation tools](tools) and [tests](tests)

## Origins and credits

Earthlight starts at **v2.0.0**. Its Git history preserves the original 24 commits and 17 version tags through [Starlight v1.7.2](https://github.com/shuknuk/pixel-live-wallpapers/releases/tag/v1.7.2). Those older tags describe the Pixel collection. [Pixel Live Wallpapers](https://github.com/shuknuk/pixel-live-wallpapers) still includes Marvelous Earth. The apps keep separate preferences and caches.

Original code is [MIT licensed](LICENSE). Imagery and data retain their individual terms. See [data credits](app/src/main/assets/marvelous/CREDITS.txt) for NASA, LRO and David Nash's HYG catalog. The adapted star map is [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Additional credits include Natural Earth borders, SRTM15+ via GMT (Tozer et al., 2019), modified EUMETSAT data, Live Cloud Maps, NOAA and Open-Meteo.
