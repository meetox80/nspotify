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

## Third-party code

[uBlock Origin](https://github.com/gorhill/uBlock) 1.78.2, by Raymond Hill and contributors, is included unmodified under the [GPLv3](app/src/main/assets/ublock/LICENSE.txt).

Offline downloads use the matcher from [spotDL](https://github.com/spotDL/spotify-downloader) ([MIT](app/src/main/python/spotdl/LICENSE)) and run it with [QuickJS-ng](https://github.com/quickjs-ng/quickjs) ([MIT](app/licenses/quickjs-ng-LICENSE)). The bundled [RapidFuzz](https://github.com/rapidfuzz/RapidFuzz) wheel is [MIT](app/wheels/rapidfuzz-LICENSE) too.
