<p align="center">
  <img src="docs/banner.svg" alt="nspotify" width="100%">
</p>

<p align="center">
  A native m3ui Android client for Spotify, built with Jetpack Compose
</p>

<p align="center">
  <img src="docs/showcase.png" alt="The artist page for glaive, the player with synced lyrics, the album Y’all and the browse screen" width="100%">
</p>

## Build it

You need JDK 17, the Android SDK (platform 37.2) and `python3.13` on your `PATH`. The app runs on Android 10 or newer.

Point Gradle at the SDK with `ANDROID_HOME`, or put the path in `local.properties`:

```properties
sdk.dir=/path/to/Android/Sdk
```

Then run:

```sh
./gradlew assembleDebug
./gradlew lintArm64Debug
```

The APKs end up in `app/build/outputs/apk/`, one for `arm64-v8a` and one for `x86_64`. Release builds are signed with the debug key.

## Linux

You need Firefox, mpv, PipeWire with `pactl`, Python 3, `gsettings` and JDK 21 or newer. Then run:

```sh
desktop/install.sh
```

This installs nspotify for your user and adds it to your app launcher. Spotify runs in a hidden Firefox with its own profile in `~/.local/share/nspotify`, so your normal Firefox is left alone. A Firefox window opens only for a captcha, the web player or the uBlock Origin settings.

With [gnomelyrics](https://github.com/meetox80/gnomelyrics) installed, the song and its synced lyrics show in the GNOME top bar. Its Chromium extension isn't needed for nspotify.

The screens live in `desktop/`. Everything else is compiled from the Android app's sources.

## Third-party code

[uBlock Origin](https://github.com/gorhill/uBlock), by Raymond Hill and contributors, is downloaded from [addons.mozilla.org](https://addons.mozilla.org/firefox/addon/ublock-origin/) on first launch and kept up to date. It is licensed under the [GPLv3](https://github.com/gorhill/uBlock/blob/master/LICENSE.txt).

Offline downloads use the matcher from [spotDL](https://github.com/spotDL/spotify-downloader) ([MIT](https://github.com/spotDL/spotify-downloader/blob/master/LICENSE)) and run it with [deno](https://github.com/denoland/deno) ([MIT](https://github.com/denoland/deno/blob/main/LICENSE.md)) on Linux or [QuickJS-ng](https://github.com/quickjs-ng/quickjs) ([MIT](app/licenses/quickjs-ng-LICENSE)) on Android. The bundled [RapidFuzz](https://github.com/rapidfuzz/RapidFuzz) wheel is [MIT](app/wheels/rapidfuzz-LICENSE) too.
