# Qibla

A lightweight, **100% offline**, **100% free and open-source (FOSS)** Qibla finder and compass for Android, built with Kotlin, Jetpack Compose, and Material 3 Expressive.

Forked from [Compass](https://github.com/Kr0oked/Compass) (v2.3.1) by Philipp Bobek.

<p align="center">
  <img src="docs/screenshots/1-compass.jpg" width="23%" alt="Compass rose pointing toward Qibla" />
  <img src="docs/screenshots/2-aligned.jpg" width="23%" alt="Green alignment highlight and Kaaba halo" />
  <img src="docs/screenshots/3-search.jpg" width="23%" alt="Offline multilingual city search" />
  <img src="docs/screenshots/4-map.jpg" width="23%" alt="Offline vector world map with geodesic arc to Mecca" />
</p>

## Features

- **100% offline -- zero `INTERNET` permission:** no network requests, no ads, no trackers, no analytics, and no proprietary SDKs (verified with `licensee`: 160/160 runtime dependencies under Apache-2.0, BSD-3-Clause, or LGPL-3.0-or-later; Google Play `dependenciesInfo` block disabled).
- **Three offline ways to set your location:**
  - **GPS:** automatic one-shot request on first launch; supports both Android approximate and precise location permissions natively.
  - **Multilingual city search:** 237,637 GeoNames `cities500` settlements with 890,594 deduplicated aliases across 50+ languages (case- and diacritic-insensitive while preserving abugida vowel marks).
  - **Interactive offline vector world map:** Natural Earth 1:50m country and island boundaries rendered in Web Mercator with pan, pinch-to-zoom, double-tap zoom, progressive city markers, Mecca pin, and a dashed geodesic arc to the Kaaba.
  - Collapsed **manual latitude/longitude** panel for advanced users.
- **Non-destructive GPS verification:** displays your saved city name in the top pill and highlights it in orange with a refresh button if the current GPS fix differs by 10 km or more (or by 1 degree or more in Qibla bearing), without silently overwriting your chosen location.
- **Two compass modes:**
  - Flat rotating compass rose with an unobstructed center, bold heading arrow, radially oriented Kaaba indicator, and a centered two-line heading readout placed midway between the rose and the Qibla readout pill.
  - Upright linear sighting strip with off-screen directional edge indicators (kept left-to-right even in RTL locales).
- **True North and magnetic declination:** enabled by default whenever any location is known (GPS, city, map, or manual coordinates), compensating magnetic declination offline via Android's `GeomagneticField`. Configurable in Settings with an explanatory info dialog and an unavailable status when no location is set.
- **Alignment feedback:** fixed semantic green highlight (with a pixel-centered halo around the Kaaba marker) and a single gentle haptic pulse on entering +/-2 degrees of the Qibla (with exit hysteresis). Continuous per-degree heading ticks are removed.
- **Near-Mecca precision notice:** displays a subtle banner within 50 km of Mecca when approximate location reduces directional accuracy, with a shortcut to request precise GPS. Handles positions inside 100 m of the Kaaba cleanly.
- **Privacy first:** saved coordinates are stored in a dedicated DataStore (`location.preferences_pb`) excluded from Android cloud backup and device-to-device transfer via a strict allow-list.
- **43 languages** with full RTL support (including Arabic, Persian, Urdu, Pashto, and Hindi).

## Download

Prebuilt signed APKs are published on the [Releases](https://github.com/MasticShell/Qibla/releases) page.

- Minimum Android version: Android 7.0 (API 24)
- Target SDK: 37
- Package ID: `com.masticshell.android.qibla`

## Building and Reproducing Offline Data

Offline geographic assets live in `app/src/main/assets/` (`cities_core.qbin`, `cities_aliases.qbin`, `world_map_50m.qbin` -- standard gzip streams stored uncompressed in the APK to prevent AAPT2 from auto-decompressing `.gz` files) and can be regenerated cleanly from upstream datasets using the standalone JDK 21 tool `tools/GeoDataGenerator.java`. See [tools/README.md](tools/README.md) for upstream URLs, SHA-256 checksums, and regeneration steps.

```bash
./gradlew spotlessCheck test lintDebug assembleRelease
```

For signed release builds, supply `storeFile`, `storePassword`, `keyAlias`, and `keyPassword` in an untracked `keystore.properties` file at the repository root (or via environment variables `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

## License and Attributions

- **Qibla** is licensed under the [GNU GPLv3](LICENSE).
  - Copyright (C) 2026 [MasticShell](https://github.com/MasticShell)
  - Fork of [Compass](https://github.com/Kr0oked/Compass), Copyright (C) 2021-2026 Philipp Bobek
- **City and region data:** [GeoNames](https://www.geonames.org/) (`cities500`, `admin1CodesASCII`), licensed under CC BY 4.0.
- **World map boundaries:** [Natural Earth](https://www.naturalearthdata.com/) (1:50m Admin 0 Countries), Public Domain.
- **Icons:** Material Symbols, licensed under Apache 2.0.

