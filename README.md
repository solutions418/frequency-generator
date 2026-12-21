# Frequency Generator

An Android tone generator. Pick a frequency from 1 to 22,000 Hz and play it as a sine, square, triangle or sawtooth wave. The frequency is shown big in the middle of the screen, with a moving drawing of the wave at the top. It keeps playing with the app in the background, with an icon in the status bar and Play/Stop in the notification. No ads, no tracking, and no network access.

<img src="docs/screenshot.png" alt="440 Hz sine wave playing" width="260"> <img src="docs/square.png" alt="441 Hz square wave at 80% volume" width="260"> <img src="docs/settings.png" alt="Settings: slider range, logarithmic or linear, plus/minus step" width="260">

<sub>Rendered off-device.</sub>

- **Frequency** shown large in the middle. Tap it to type an exact one.
- **Slider** from 1 Hz to 22 kHz. It's **logarithmic** by default, so each octave gets the same room and low notes aren't crammed into the first few millimetres. You can switch it to **linear** in Settings.
- **− and +** either side of the slider for fine tuning, 1 Hz a tap by default. Hold one to keep stepping.
- **Waves**: sine (the default), square, triangle and sawtooth. The square and sawtooth are band-limited, so high notes stay clean instead of aliasing.
- **Wave animation** at the top, slowed right down so you can see the shape. More cycles fit across for higher notes, and the height follows the volume.
- **Volume** slider for the tone, separate from the phone's volume (the phone's buttons still set the overall level).
- **No clicks**: Play and Stop fade in and out over 50 ms, frequency changes glide, and changing wave cross-fades.
- **Background play**: minimise the app and the tone keeps playing, with an icon in the status bar and **Stop** in the notification. Stop it there and the icon stays with **Play** on it. Minimising while stopped also leaves the icon, so you can start it again from there. Swiping the app away from Recents stops it and removes the icon. Unplugging headphones stops the tone, so it doesn't suddenly come out of the speaker.
- **Remembers** the last frequency, wave, volume and settings.
- A small **ⓘ** in the corner shows the version and a link to [github.com/solutions418](https://github.com/solutions418).

**Settings** (the gear):
- **Slider range**: the minimum and maximum, anywhere from 1 to 22,000 Hz. A narrow range makes the slider finer.
- **Slider movement**: logarithmic or linear.
- **Plus/minus step**: 0.1 to 10,000 Hz; 1 Hz by default.

Go easy on the volume, especially with headphones and very high or very low frequencies. Phone speakers can't reproduce much below about 100–300 Hz, and many people can't hear above about 15–17 kHz.

## Install

1. On your phone, open the [latest release](https://github.com/solutions418/frequency-generator/releases/latest) and download `frequency-generator-*.apk`.
2. Open the downloaded file. Android will ask you to allow your browser (or Files app) to install unknown apps. Allow it for that app, then go back and tap **Install**.
3. If Google Play Protect warns that it doesn't recognise the app, choose **Install anyway**. It only says this because the app isn't from the Play Store.
4. The first time you press Play, allow notifications so the icon and Play/Stop buttons can show. It plays either way.

Requires Android 10 or newer. Portrait only.

## Build from source

Needs JDK 17+ and the Android SDK (platform 36).

```
./gradlew testDebugUnitTest assembleRelease
```

The tests check the oscillator (exact frequency, levels, fade in and out with no clicks, glides and cross-fades, all four waves up to 22 kHz), the slider maths (log and linear, stepping, formatting), and drive the screens and the notification off-device with Robolectric, rendering them into `app/build/screenshots/`.

## License

GNU GPL v3. See [LICENSE](LICENSE).
