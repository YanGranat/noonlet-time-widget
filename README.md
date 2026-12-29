# Noonlet

Home-screen clock widgets for Android 8.0 and later.

[Download APK](https://github.com/YanGranat/noonlet-time-widget/releases/latest/download/Noonlet.apk)

- **Clock** shows the time and date, with optional weather and the next system alarm. Customize the text, colors, spacing and tap actions.
- **World clock** compares up to four places. Choose cities or countries with a single time zone. Day and night colors change with each place’s local time.

![Noonlet clock and weather widgets, customization, and world time](docs/preview.png)

[More screenshots](docs/screenshots/)

Each widget has its own settings. Both clocks work offline and use Android’s `TextClock` in the launcher. Optional weather uses Open-Meteo’s non-commercial API.

## Use

Install the APK, open Noonlet, choose **Clock** or **World clock**, then tap **Add to home screen**. You can also add a widget from the home screen’s **Widgets** menu.

<p align="center">
  <a href="docs/demo.mp4">
    <img src="docs/demo.gif" alt="Set up clock and world clock widgets" width="400">
  </a>
</p>

Choose a layout under the preview (2 × 1, 4 × 1, 2 × 2 or 4 × 2). The app requests that size when you add the widget. Your launcher controls placement and resizing.

Open **My widgets** to edit a placed widget. Changes apply automatically. **Save changes** refreshes the widget and returns to the home screen. By default, tapping **Clock** opens system alarms and tapping **World clock** opens its editor.

Use **Settings** to export or import configurations. Import updates matching widgets. Other configurations appear in **My widgets** for placement.

Weekday and month names follow the phone’s language. Weather, day/night colors and time differences refresh periodically. Battery restrictions can delay updates. Choose a weather location manually or grant approximate location access. Background updates use the last detected location while permission remains enabled.

## Build

Requirements: JDK 21, Android SDK Platform 36, Build Tools 35.0.0, and `ANDROID_HOME` or a local `local.properties` containing the SDK path.

```sh
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest :app:lintRelease
```

On Windows, use `.\gradlew.bat`. Release APKs are written to `app/build/outputs/apk/release/`.

For signing, place your keystore and `signing.properties` in the ignored `.signing/` directory:

```properties
storeFile=release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

`storeFile` is relative to `.signing/`. Without `signing.properties`, the release APK is unsigned. Keep signing keys private and retain the same key for future updates.

### Verify a rebuild

Use fresh checkouts of the release tag with separate `GRADLE_USER_HOME` directories and no signing settings. Use the tool versions specified above and the checked-in Gradle wrapper. Line endings are defined in `.gitattributes`.

```sh
./gradlew :app:assembleRelease --no-build-cache --rerun-tasks
```

With `apksigcopier` and Android's `apksigner` on `PATH`, compare the downloaded release with the unsigned rebuild from the same commit:

```sh
apksigcopier compare --unsigned Noonlet.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

On Windows, add `--verify-cmd "apksigner.bat verify"`.

This verifies the rebuild using the release's public signature. The private signing key is not required.

## Development

The app uses Kotlin and Android platform APIs. JUnit and Robolectric test widget layouts, settings, lifecycle, locales and launcher interactions.

To regenerate widget-picker artwork, install `fonttools==4.60.1` in an external Python environment and run:

```sh
python tools/generate_widget_picker_previews.py
```

Add `--check` to verify the checked-in artwork.

## License and privacy

[MIT](LICENSE).

See the [privacy policy](PRIVACY.md) for local storage, location and weather requests.
