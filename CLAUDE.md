# CLAUDE.md

Guidance for working in the **Qibla** Android repository.

## Project Overview

Lightweight, **100% offline**, 100% FOSS Qibla finder and compass for Android (Kotlin + Jetpack Compose + Material 3 Expressive), forked from [Compass](https://github.com/Kr0oked/Compass) v2.3.1 (GNU GPLv3).

- Package / `applicationId`: `com.masticshell.android.qibla`
- Author: MasticShell (`https://github.com/MasticShell`)
- Source: `https://github.com/MasticShell/Qibla`
- Permissions: `ACCESS_COARSE_LOCATION` and `ACCESS_FINE_LOCATION` (no `INTERNET` permission).

## Build & Test Commands

```bash
./gradlew test                        # JVM unit tests (includes real-assets smoke test)
./gradlew compileDebugAndroidTestKotlin
./gradlew spotlessCheck               # ktfmt (120 cols) + dual GPLv3 header + XML/MD formatting
./gradlew spotlessApply
./gradlew lint
./gradlew assembleRelease             # Signed via KEYSTORE_* env vars or gitignored keystore.properties
```

## Architecture

Single-Activity MVVM Compose setup with Hilt + KSP and two isolated DataStores:

- `settings.preferences_pb` (`@SettingsDataStore`): UI preferences (`trueNorth` defaults to `true`).
- `location.preferences_pb` (`@LocationDataStore`): `SavedLocation` — explicitly excluded from `<cloud-backup>` and `<device-transfer>` in `backup_rules.xml` and `data_extraction_rules.xml`.

### Key Packages (`com.masticshell.android.qibla`)

- `data/`: `SavedLocation`, `GpsCheckState`, `QiblaReading`, `GeoModels`, `CompassReading`, `Azimuth`, etc.
- `util/`: Pure Kotlin unit-testable math & logic (`QiblaCalculator`, `TextNormalizer`, `GpsDriftDetector`, `QiblaAlignmentTracker`, `ManualCoordinateParser`, `CompassReadingCalculator`, `MagneticFieldStrengthFilter`, `LocationProviderSelector`) plus Android `MathUtils` (`GeomagneticField` always receives a live epoch timestamp, never `0L`).
- `geo/`: Lazy binary asset readers (`CityDatabase` with flat primitive arrays + 2° × 2° spatial grid, `WorldMapDatabase`) and `AssetGeoRepository` reading `app/src/main/assets/{cities_core,cities_aliases,world_map_50m}.qbin` (gzip-compressed, stored with `noCompress += listOf("qbin")` so AAPT2 does not auto-gunzip `.gz` assets).
- `ui/compass/`: `CompassViewModel`, `CompassScreen` (adaptive portrait `Column` / compact landscape 2-column `Row`), `QiblaLocationPill`, `CompassRose` (radial `🕋` on collision-free outer ring), `CompassStrip` (`🕋` + off-screen `◀ 🕋` / `🕋 ▶`), `CompassDisplay`, `CompassHaptics` (single soft pulse on `±2°` alignment, `±4°` exit hysteresis).
- `ui/location/`: `LocationPickerViewModel`, `LocationPickerScreen` (GPS button, Search & Map tabs, collapsed manual lat/lon dropdown, clear location), `WorldMapCanvas` (Natural Earth 1:50m Web Mercator vector map + progressive `cities500` markers + geodesic arc to Mecca).
- `ui/settings/`: `SettingsScreen` (`Nord géographique` switch + `ⓘ` info dialog + orange unavailable state + Qibla About section).
- `licenses/`: `LicenseRepository` (includes manual attributions for `Compass (Philipp Bobek)`, `GeoNames`, `Natural Earth`, and `Material Symbols`).

## Offline Data Pipeline

See `tools/README.md` and `tools/GeoDataGenerator.java`. Keep `GeoDataGenerator.normalize` strictly synchronized with `TextNormalizer.normalize` (notably preserving Devanagari/abugida vowel *matras*).
