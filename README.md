# Android Liquid Glass (Backdrop)

## Vormex Backend

Debug builds connect to the local backend by default:

- API: `http://localhost:5000/api`
- Socket.IO: `http://localhost:5000`

Release builds continue to use the Render backend.

### Local backend setup

Start the backend on port 5000, then expose that port to the connected phone.

Quick start for a connected Android phone:

```bash
cd ../vormex-backend
REDIS_URL= REDIS_REQUIRED=false PORT=5000 npm run dev:server
```

In another terminal:

```bash
cd ../vormex-android
./scripts/connect-device.sh
```

For a physical device connected with `adb reverse tcp:5000 tcp:5000`, the defaults work unchanged. For the emulator host bridge, override the debug URLs with `http://10.0.2.2:5000`:

You can override debug URLs with Gradle properties:

```properties
VORMEX_DEBUG_API_BASE_URL=http://10.0.2.2:5000/api
VORMEX_DEBUG_SOCKET_BASE_URL=http://10.0.2.2:5000
```

![frontPhoto](artworks/banner.jpg)

A customizable Liquid Glass effect library for Jetpack Compose.

## Docs

[![Maven Central](https://img.shields.io/maven-central/v/io.github.kyant0/backdrop)](https://central.sonatype.com/artifact/io.github.kyant0/backdrop)

[Documentation](https://kyant.gitbook.io/backdrop)

## Components

The library does not include any high-level components; you will need to create your own.
Below are some example components:

- [LiquidButton](/catalog/src/main/java/com/kyant/backdrop/catalog/components/LiquidButton.kt)
- [LiquidToggle](/catalog/src/main/java/com/kyant/backdrop/catalog/components/LiquidToggle.kt)
- [LiquidSlider](/catalog/src/main/java/com/kyant/backdrop/catalog/components/LiquidSlider.kt)
- [LiquidBottomTabs](/catalog/src/main/java/com/kyant/backdrop/catalog/components/LiquidBottomTabs.kt)

## Demos

- [Backdrop Catalog](./catalog/release/catalog-release.apk)

![Screenshots of Backdrop Catalog](artworks/catalog_app.jpg)

- **(Deprecated)** [Liquid Glass Playground](./app/release/app-release.apk) (Android 13+)

<img alt="Screenshots of Liquid Glass Playground" height="400" src="artworks/playground_app.jpg"/>
