# Qibla

A lightweight, **100% offline**, 100% free and open-source Qibla finder and compass for Android, built with Kotlin, Jetpack Compose, and Material 3 Expressive.

Forked from [Compass](https://github.com/Kr0oked/Compass) (v2.3.1) by Philipp Bobek.

## Features

- **100% offline — zero `INTERNET` permission**
- **Three offline ways to set your location:**
  - **GPS** (automatic on first launch; supports both approximate and precise Android permissions)
  - **Multilingual city search** across ~237,000 GeoNames `cities500` settlements and 50+ languages (case- and diacritic-insensitive)
  - **Interactive offline vector world map** (Natural Earth 1:50m boundaries + progressive city markers and geodesic arc to Mecca)
  - Collapsed **manual latitude/longitude** input for advanced users
- **Non-destructive GPS verification:** displays your saved city name prominently and turns orange with a refresh button if the current GPS fix differs by ≥ 10 km or ≥ 1° Qibla bearing — never silently overwrites your chosen city
- **Two compass visualizations:**
  - Flat rotating compass rose with a radially oriented Kaaba (`🕋`) indicator
  - Upright linear sighting strip with off-screen directional edge indicators (`◀ 🕋` / `🕋 ▶`)
- **Exact true-north math:** automatic magnetic declination compensation via Android's `GeomagneticField` whenever any location is set (even from city/map), plus exact Qibla azimuth and distance readout
- **Alignment feedback:** green highlight and a single soft haptic pulse when aligned within ±2° of the Kaaba
- **Near-Mecca accuracy warning:** notifies users within 50 km of Mecca when approximate location reduces precision
- **Privacy first:** saved coordinates live in an isolated DataStore excluded from Android cloud backup and device transfer; no ads, no trackers, no proprietary SDKs
- **43 languages** with full RTL support (including Arabic, Persian, Urdu, and Pashto)

## Building & Reproducing Offline Data

Offline geographic data lives in `app/src/main/assets/` and can be regenerated with `tools/GeoDataGenerator.java` (see [tools/README.md](tools/README.md) for upstream URLs, SHA-256 checksums, and instructions).

```bash
./gradlew test spotlessCheck lint assembleRelease
```

## License & Attributions

- **Qibla** is licensed under the [GNU GPLv3](LICENSE).
  - Copyright (C) 2026 [MasticShell](https://github.com/MasticShell)
  - Fork of [Compass](https://github.com/Kr0oked/Compass), Copyright (C) 2021–2026 Philipp Bobek
- **City & region data:** [GeoNames](https://www.geonames.org/) (`cities500`, `admin1CodesASCII`), licensed under CC BY 4.0.
- **World map boundaries:** [Natural Earth](https://www.naturalearthdata.com/) (1:50m Admin 0 Countries), Public Domain.
- **Icons:** Material Symbols, licensed under Apache 2.0.

