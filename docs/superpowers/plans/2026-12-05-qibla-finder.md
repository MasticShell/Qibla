# Qibla Finder (v1.0.0) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Transform *Compass* v2.3.1 into **Qibla** (`com.masticshell.android.qibla`, v1.0.0), a 100% offline, 100% FOSS (~12 MB) Android Qibla finder with GPS (non-destructive drift detection ≥ 10 km / ≥ 1°), multilingual `cities500` search (50+ languages + `admin1`), interactive Natural Earth 50m vector map, radial `🕋` on `CompassRose`, `🕋` + off-screen edge arrows on `CompassStrip`, green ±2° alignment with single soft haptic pulse, and 43 localized languages (adding Urdu, removing Hebrew).

**Architecture:** Preserve *Compass*'s single-Activity MVVM Jetpack Compose + Material 3 Expressive + Hilt + DataStore architecture. Add a reproducible standalone Java tool (`tools/GeoDataGenerator.java`) generating three gzip-compressed binary assets (`cities_core.bin.gz`, `cities_aliases.bin.gz`, `world_map_50m.bin.gz`) read lazily into compact primitive arrays with a 2° × 2° spatial grid index. Isolate `SavedLocation` in a dedicated non-backed-up DataStore (`location.preferences_pb`) so GPS coordinates never leave the device; keep all math (`QiblaCalculator`, `TextNormalizer`, `GpsDriftDetector`, `QiblaAlignmentTracker`, `ManualCoordinateParser`) pure Kotlin for fast JVM unit tests.

**Tech Stack:** Kotlin 2.4.x, AGP 9.5.x, Jetpack Compose + Material 3 Expressive, Navigation Compose, Hilt + KSP, DataStore Preferences, Spotless (`ktfmt` 120 col.), Licensee, oss-licenses-plugin, Temurin JDK 21, Android SDK 37.2, JUnit 4, `kotlinx-coroutines-test`.

**Spec:** `docs/superpowers/specs/2026-12-05-qibla-finder-design.md`

## Global Constraints

- **100% offline:** Zero `INTERNET` permission in the merged `AndroidManifest.xml`; zero network calls at runtime.
- **100% FOSS / F-Droid ready:** No proprietary SDKs; `licensee` allows only `Apache-2.0`, `BSD-3-Clause`, `LGPL-3.0-or-later`; set `dependenciesInfo { includeInApk = false; includeInBundle = false }`.
- **Package & identity:** `applicationId` and `namespace` = `com.masticshell.android.qibla`, `rootProject.name = "Qibla"`, `app_name = "Qibla"` (`translatable="false"`), `versionCode = 1`, `versionName = "1.0.0"`, author `MasticShell` (`https://github.com/MasticShell`), source `https://github.com/MasticShell/Qibla`, upstream credit `Compass (Philipp Bobek)` (`https://github.com/Kr0oked/Compass`).
- **SDK floors:** `minSdk = 24`, `compileSdk = 37.2`, `targetSdk = 37`.
- **Target release APK size:** ~12 MB (`noCompress += listOf("gz")` to avoid double-compressing `.bin.gz` assets).
- **Magnetic declination:** Always compensated for `🕋` using live `System.currentTimeMillis()` (never `0L`), even when `trueNorth` is toggled off in Settings.
- **No silent overwrites:** Once `SavedLocation` is persisted, background GPS checks ONLY compare and set `DISCORDANT` (orange pill + `[↻]`); they never replace `SavedLocation`.
- **Secrets hygiene:** Keystore (`.jks`) and `keystore.properties` live outside Git tracking and are strictly gitignored.
- **Formatting:** Every `.kt`/`.kts` carries the updated dual-attribution GPLv3 license header and passes `./gradlew spotlessCheck`.
- **GitHub push held until user tests:** Initialize local Git and make clean commits during implementation, build signed release APK, do NOT create/push remote GitHub repo until user confirms testing.

## Review Focus

1. **Hindi/Devanagari & abugida vowel loss during normalization:** Stripping all Unicode `\p{M}` marks corrupts Hindi vowel *matras* (e.g. `दिल्ली` → `दलल`). Pinned by `TextNormalizerTest.preservesDevanagariVowelMatras`.
2. **`GeomagneticField` invoked with epoch `time = 0L` on city/map locations:** Android's `Location("")` defaults `time` to `0L` (year 1970), producing wrong magnetic declination (several degrees off in 2026). Pinned by `MathUtils` signature requiring explicit `timeMillis` defaulting to `System.currentTimeMillis()` and `CompassViewModelTest`.
3. **Coarse indoor `network` fix falsely clearing `< 50 km` warning or firing spurious orange drift near Mecca:** Checking only `fineGranted` ignores a 1500 m cell-tower fix. Pinned by `GpsDriftDetectorTest.ignoresImpreciseCandidateWhoseAccuracyExceedsThreshold` and `SavedLocation.computeIsPreciseGps` (`fineGranted && accuracyMeters != null && accuracyMeters <= 200f`).
4. **Haptic jitter burst around `±2°` and spurious buzz when toggling settings/regimes while already aligned:** Pinned by `QiblaAlignmentTrackerTest.doesNotRefireOnJitterInsideHysteresisBand` and `doesNotFireWhenReenabledWhileAlreadyAligned`.
5. **Broken XML escaping or mismatched format placeholders (`%1$s`, `%1$d`) across 43 localized `strings.xml` files (including new RTL `values-ur`):** Pinned by automated locale validation script in Task 8 + `./gradlew lint`.

---

## File Structure

- **Tools & metadata:**
  - `tools/GeoDataGenerator.java` — standalone JDK 21 converter producing `cities_core.bin.gz`, `cities_aliases.bin.gz`, `world_map_50m.bin.gz`.
  - `tools/README.md` — upstream URLs, snapshot date, SHA-256 checksums, exact regeneration command.
  - `app/src/main/assets/{cities_core,cities_aliases,world_map_50m}.bin.gz` — generated offline datasets.
- **License & backup resources:**
  - `app/src/main/res/raw/license_cc_by_4_0.txt`, `app/src/main/res/raw/license_natural_earth.txt`.
  - `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`.
- **Icons & vector drawables:**
  - `app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml` + `mipmap-*/ic_launcher*.png`.
  - `app/src/main/res/drawable/ic_{location_on,my_location,search,map,info,expand_more,expand_less,close,delete,add,remove,public,fork_right}.xml`.
- **Core package (`com.masticshell.android.qibla`):**
  - `data/`: `SavedLocation.kt`, `GpsCheckState.kt`, `QiblaReading.kt`, `CityModels.kt`, `WorldMapModels.kt` (+ renamed existing models).
  - `util/`: `QiblaCalculator.kt`, `TextNormalizer.kt`, `GpsDriftDetector.kt`, `QiblaAlignmentTracker.kt`, `ManualCoordinateParser.kt`, updated `MathUtils.kt`, updated `LocationProviderSelector.kt`.
  - `geo/`: `CityDatabase.kt`, `WorldMapDatabase.kt`, `GeoRepository.kt`, `GeoModule.kt`.
  - `settings/`: `LocationRepository.kt`, `DataStoreLocationRepository.kt`, updated `SettingsModule.kt` (two DataStores with qualifiers), updated `DataStoreSettingsRepository.kt` (`trueNorth` default `true`).
  - `licenses/`: updated `LicenseRepository.kt` (+ Compass, GeoNames, Natural Earth).
  - `ui/theme/`: updated `Color.kt` (semantic alignment green & warning orange for light/dark).
  - `ui/compass/`: updated `CompassViewModel.kt`, `CompassHaptics.kt`, `CompassRose.kt`, `CompassStrip.kt`, `CompassDisplay.kt`, `CompassScreen.kt`, new `QiblaLocationPill.kt`, `QiblaFormatters.kt`.
  - `ui/location/`: `LocationPickerViewModel.kt`, `LocationPickerScreen.kt`, `WorldMapCanvas.kt`.
  - `ui/settings/`: updated `SettingsScreen.kt` (True North + `ⓘ` dialog + orange unavailable state + Qibla About section).
  - `ui/MainContent.kt`, `ui/TestConstants.kt`, `MainActivity.kt`.

---

### Task 1: Repository Initialization, Upstream Cleanup & Signing Keystore

**Files:**
- Delete: `fastlane/`, `Gemfile`, `Gemfile.lock`, `app/src/main/res/values-iw/`
- Modify: `.gitignore`, `build.gradle.kts` (Spotless misc target)
- Create (outside repo): `../qibla-release.jks`
- Create (gitignored): `keystore.properties`

**Interfaces:**
- Produces: clean Git repository on branch `main`; local PKCS12 signing keystore referenced by `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`).

- [ ] **Step 1:** Remove `fastlane/`, `Gemfile`, `Gemfile.lock`, and `app/src/main/res/values-iw/`.
- [ ] **Step 2:** Update `.gitignore` to ignore `/keystore.properties`, `*.jks`, `*.keystore`, `/tools/downloads/`, `/app/build/`.
- [ ] **Step 3:** Update `build.gradle.kts` Spotless `misc` target and `flexmark` exclusion to remove deleted `fastlane/*` and `Gemfile` globs.
- [ ] **Step 4:** Generate PKCS12 keystore `<out-of-repo-dir>/qibla-release.jks` via Temurin `keytool` (`RSA` 4096-bit, validity 10000 days, alias `qibla`, strong random password) and write gitignored `keystore.properties`.
- [ ] **Step 5:** Create `local.properties` pointing `sdk.dir` to `<ANDROID_SDK_DIR>` (gitignored).
- [ ] **Step 6:** Run `git init -b main`, verify `git status` shows no `.jks` or `keystore.properties` or `local.properties` or `fastlane/`, and create initial commit (`chore: initialize Qibla repository from Compass 2.3.1`).

---

### Task 2: Fork Rebranding, Package Refactor, GPLv3 Headers, Adaptive Kaaba Icon & Licenses

**Files:**
- Modify: `settings.gradle.kts`, `app/build.gradle.kts`, `spotless/license-header.txt`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `README.md`, `CLAUDE.md`
- Move/Rename: `app/src/{main,test,androidTest}/java/com/bobek/compass/**` → `com/masticshell/android/qibla/**`
- Create: `app/src/main/res/raw/license_cc_by_4_0.txt`, `app/src/main/res/raw/license_natural_earth.txt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/licenses/LicenseRepository.kt`, `app/src/test/java/com/masticshell/android/qibla/licenses/LicenseRepositoryTest.kt`
- Modify/Replace: `app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml`, `app/src/main/res/mipmap-*/ic_launcher*.png` (deleting old `.webp`)

**Interfaces:**
- Produces: compiling & passing `com.masticshell.android.qibla` app baseline with `versionCode = 1`, `versionName = "1.0.0"`, `dependenciesInfo` disabled, `noCompress += listOf("gz")`, release `signingConfig`, Kaaba adaptive + legacy icons, and backup exclusion for `datastore/location.preferences_pb`.

- [ ] **Step 1:** Update `spotless/license-header.txt` with dual GPLv3 notice (`This file is part of Qibla, a fork of Compass.`, `Copyright (C) $YEAR MasticShell`, `Based on Compass, Copyright (C) 2021-2026 Philipp Bobek <philipp.bobek@mailbox.org>`).
- [ ] **Step 2:** Move all Kotlin source and test trees from `com/bobek/compass` to `com/masticshell/android/qibla` and update all `package` / `import` statements.
- [ ] **Step 3:** Update `settings.gradle.kts` (`rootProject.name = "Qibla"`) and `app/build.gradle.kts`: `namespace`/`applicationId = "com.masticshell.android.qibla"`, `versionCode = 1`, `versionName = "1.0.0"`, `dependenciesInfo { includeInApk = false; includeInBundle = false }`, `androidResources { generateLocaleConfig = true; noCompress += listOf("gz") }`, and `signingConfigs.release` reading env vars (`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) with fallback to root `keystore.properties`. Verify Java toolchain compiles cleanly with local Temurin JDK 21 (`compileOptions`/`kotlin.compilerOptions` targeting JVM 11 if needed, avoiding unnecessary JDK downloads).
- [ ] **Step 4:** Update `AndroidManifest.xml` (both `ACCESS_COARSE_LOCATION` and `ACCESS_FINE_LOCATION` without `maxSdkVersion="30"`, zero `INTERNET`, `android:label="@string/app_name"`), and add `<string name="app_name" translatable="false">Qibla</string>` to `values/strings.xml`.
- [ ] **Step 5:** Update `backup_rules.xml` and `data_extraction_rules.xml` to `<exclude domain="file" path="datastore/location.preferences_pb" />` in both `<cloud-backup>` and `<device-transfer>` (and `<full-backup-content>`).
- [ ] **Step 6:** Create `res/raw/license_cc_by_4_0.txt` (GeoNames attribution + CC BY 4.0) and `res/raw/license_natural_earth.txt` (Natural Earth public domain), and register `Compass`, `GeoNames`, `Natural Earth` in `LicenseRepository.kt` + update `LicenseRepositoryTest.kt`.
- [ ] **Step 7:** Design Material Design Kaaba adaptive icon vectors (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) and generate crisp legacy `ic_launcher.png` + `ic_launcher_round.png` for `mdpi` (48), `hdpi` (72), `xhdpi` (96), `xxhdpi` (144), `xxxhdpi` (192); remove upstream `.webp` icons.
- [ ] **Step 8:** Update `README.md` and `CLAUDE.md` for Qibla.
- [ ] **Step 9:** Run `./gradlew spotlessApply test spotlessCheck`. Expected: PASS.
- [ ] **Step 10:** Commit (`chore: rebrand fork to Qibla com.masticshell.android.qibla with Kaaba icon`).

---

### Task 3: Offline Geo Data Generator & Binary Assets

**Files:**
- Create: `tools/GeoDataGenerator.java`, `tools/README.md`
- Create: `app/src/main/assets/cities_core.bin.gz`, `app/src/main/assets/cities_aliases.bin.gz`, `app/src/main/assets/world_map_50m.bin.gz`

**Interfaces:**
- Produces exact binary formats:
  - `QBLC` v1 (`cities_core.bin.gz`): `"QBLC"` (4B), `u8` version=1, `u32` count, `u16` countryCount + `2B` ASCII each, `u16` admin1Count + (`u8` len + UTF-8), then `count` records sorted by `population` desc: `s24` `latE4`, `s24` `lonE4`, `u16` `countryIdx`, `u16` `admin1Idx`, `u32` `population`, `u8` `nameLen` + UTF-8 `name`.
  - `QBLA` v1 (`cities_aliases.bin.gz`): `"QBLA"` (4B), `u8` version=1, `u32` count, then `count` records: `u16` `byteLen` + UTF-8 `\0`-separated normalized deduplicated aliases (excluding URLs, pure numeric tokens, and 3-char ALL-CAPS IATA codes).
  - `QBLM` v1 (`world_map_50m.bin.gz`): `"QBLM"` (4B), `u8` version=1, `u32` ringCount, then `ringCount` records: `s32` `minLonE3`, `s32` `minLatE3`, `s32` `maxLonE3`, `s32` `maxLatE3`, `u32` `vertexCount`, `s32` `firstLonE3`, `s32` `firstLatE3`, followed by `(vertexCount - 1)` pairs of zigzag-varint `(dLonE3, dLatE3)`.

- [ ] **Step 1:** Download `admin1CodesASCII.txt` from `https://download.geonames.org/export/dump/admin1CodesASCII.txt` into scratch data directory alongside `cities500.zip` and `ne_50m.geojson`.
- [ ] **Step 2:** Implement `tools/GeoDataGenerator.java` (pure JDK 21) including exact selective Unicode normalization (matching `TextNormalizer.kt` in Task 4 — preserving Devanagari/Tamil/abugida vowel *matras*, stripping Latin/Greek/Cyrillic combining marks and Arabic/Persian/Urdu harakat + tatweel, unifying Arabic letters, Latin ligatures, punctuation → space) and full GeoJSON `Polygon` / `MultiPolygon` ring extraction.
- [ ] **Step 3:** Run `GeoDataGenerator.java` writing the 3 `.bin.gz` files into `app/src/main/assets/` and verify sizes (~3.2 MB, ~5.6 MB, ~0.24 MB; total ~9.0 MB) and print SHA-256 of inputs & outputs.
- [ ] **Step 4:** Write `tools/README.md` with upstream URLs, snapshot date (`2026-12-05`), input SHA-256 checksums, output sizes, and regeneration command.
- [ ] **Step 5:** Commit (`feat(geo): add reproducible generator and offline cities500 + NE 50m assets`).

---

### Task 4: Pure Kotlin Domain Models & Math Logic (TDD)

**Files:**
- Create: `app/src/main/java/com/masticshell/android/qibla/data/{SavedLocation,GpsCheckState,QiblaReading,CityModels,WorldMapModels}.kt`
- Create: `app/src/main/java/com/masticshell/android/qibla/util/{QiblaCalculator,TextNormalizer,GpsDriftDetector,QiblaAlignmentTracker,ManualCoordinateParser}.kt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/util/MathUtils.kt`
- Test: `app/src/test/java/com/masticshell/android/qibla/util/{QiblaCalculatorTest,TextNormalizerTest,GpsDriftDetectorTest,QiblaAlignmentTrackerTest,ManualCoordinateParserTest}.kt`

**Interfaces:**
- `QiblaCalculator.calculate(latitude: Double, longitude: Double): QiblaInfo` (`trueAzimuth: Azimuth`, `distanceMeters: Double`, `isAtKaaba: Boolean`)
- `QiblaCalculator.haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double`
- `QiblaCalculator.dialAzimuth(trueAzimuth: Azimuth, declinationDegrees: Float, trueNorthEnabled: Boolean): Azimuth`
- `QiblaCalculator.signedDelta(rawDegrees: Float): Float`
- `TextNormalizer.normalize(input: String): String`
- `GpsDriftDetector.evaluate(savedLat: Double, savedLon: Double, candidateLat: Double, candidateLon: Double, candidateAccuracyMeters: Float?): DriftEvaluation` (`MATCHING`, `DISCORDANT(distanceKm, qiblaDeltaDegrees)`, `INCONCLUSIVE`)
- `QiblaAlignmentTracker`: `update(enabled: Boolean, deltaDegrees: Float?): Boolean` (returns `true` on single soft haptic trigger)
- `ManualCoordinateParser.parse(latText: String, lonText: String): Pair<Double, Double>?` and `splitCombined(input: String): Pair<String, String>?`
- `SavedLocation.computeIsPreciseGps(source: LocationSource, fineGranted: Boolean, accuracyMeters: Float?): Boolean` (`source == GPS && fineGranted && accuracyMeters != null && accuracyMeters <= 200f`)
- `MathUtils.getMagneticDeclination(latitude: Double, longitude: Double, altitudeMeters: Double = 0.0, timeMillis: Long = System.currentTimeMillis()): Float`

- [ ] **Step 1:** Write failing JVM unit tests covering:
  - `QiblaCalculatorTest`: Paris (~119.2°, ~4496 km), Lyon (~118.2°, ~4114 km), New York (~58.5°, ~10305 km), Tokyo (~293.0°, ~9478 km), Sydney (~277.5°, ~13235 km), Jakarta (~295.1°, ~7918 km), Jeddah (~96–101°), at Kaaba (`< 100 m` → `isAtKaaba = true`), exact antipode (`-21.422487, -140.173794` → finite, non-NaN), `dialAzimuth` with positive (`+20°`), negative (`-13°`), zero declination, and `signedDelta` invariance across `trueNorth = true/false`.
  - `TextNormalizerTest`: `Saint-Étienne` → `saint etienne`, `München` → `munchen`, `Straße` → `strasse`, `مَكَّةَ` → `مكه`, `کراچی` → `كراچي`, `کابل` → `كابل`, `أبوظبي` → `ابوظبي`, `preservesDevanagariVowelMatras` (`दिल्ली` != `दलल` and retains `ि`/`ी`), `L'Aquila` → `l aquila`.
  - `GpsDriftDetectorTest`: `9.9 km` matching vs `10.0 km` discordant, `3 km` near Mecca with `≥ 1.0°` & `accuracy = 15 m` discordant, `ignoresImpreciseCandidateWhoseAccuracyExceedsThreshold` (`accuracy = 8000 m` at `10.5 km` → `INCONCLUSIVE`; `accuracy = 1200 m` near Mecca where angular uncertainty `≥ 0.5°` → `INCONCLUSIVE`).
  - `QiblaAlignmentTrackerTest`: fires once at `2.0°` and `-1.5°`, `doesNotRefireOnJitterInsideHysteresisBand` (`1.8° → 2.3° → 1.9° → 3.9° → 1.5°` → only 1 trigger), rearms after `4.1°`, `doesNotFireWhenReenabledWhileAlreadyAligned`.
  - `ManualCoordinateParserTest`: valid dot/comma decimals, out-of-range (`91`, `-181`), NaN/garbage, `splitCombined("48.8566, 2.3522")`.
- [ ] **Step 2:** Run `./gradlew test` to confirm compilation fails on missing classes.
- [ ] **Step 3:** Implement data models, pure Kotlin utilities, and `MathUtils` overload with live `timeMillis`.
- [ ] **Step 4:** Run `./gradlew spotlessApply test`. Expected: all new & existing tests PASS.
- [ ] **Step 5:** Commit (`feat(qibla): add pure Kotlin math, text normalizer, drift detector, and haptics logic`).

---

### Task 5: Offline Geo Binary Readers, Spatial Index, Search & Isolated Location DataStore (TDD)

**Files:**
- Create: `app/src/main/java/com/masticshell/android/qibla/geo/{CityDatabase,WorldMapDatabase,GeoRepository,GeoModule}.kt`
- Create: `app/src/main/java/com/masticshell/android/qibla/settings/{LocationRepository,DataStoreLocationRepository,DataStoreQualifiers}.kt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/settings/{SettingsModule,DataStoreSettingsRepository}.kt`
- Test: `app/src/test/java/com/masticshell/android/qibla/geo/{CityDatabaseTest,WorldMapDatabaseTest,RealAssetsSmokeTest}.kt`
- Test: `app/src/test/java/com/masticshell/android/qibla/settings/{DataStoreLocationRepositoryTest,DataStoreSettingsRepositoryTest}.kt`

**Interfaces:**
- `CityDatabase.loadCore(input: InputStream): CityDatabase`
- `CityDatabase.loadAliases(input: InputStream): CityAliasIndex`
- `CityDatabase.search(query: String, aliases: CityAliasIndex?, limit: Int = 50): List<CitySearchResult>`
- `CityDatabase.nearestCity(lat: Double, lon: Double): NearestCityMatch?`
- `CityDatabase.citiesInBounds(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double, maxCount: Int): List<MapCityMarker>`
- `WorldMapDatabase.load(input: InputStream): WorldMapDatabase`
- `GeoRepository` interface: `suspend fun searchCities(query: String, limit: Int = 50): List<CitySearchResult>`, `suspend fun reverseGeocode(lat: Double, lon: Double): ReverseGeocodeResult`, `suspend fun getWorldMap(): WorldMapDatabase`, `suspend fun getCitiesInBounds(minLon: Double, minLat: Double, maxLon: Double, maxLat: Double, maxCount: Int): List<MapCityMarker>`, `fun clearSearchCache()`.
- `LocationRepository` interface: `fun getSavedLocation(): Flow<SavedLocation?>`, `suspend fun setSavedLocation(location: SavedLocation)`, `suspend fun clearSavedLocation()`.

- [ ] **Step 1:** Write failing unit tests (`CityDatabaseTest`, `WorldMapDatabaseTest`, `DataStoreLocationRepositoryTest`, `RealAssetsSmokeTest` verifying real `cities_core.bin.gz`/`cities_aliases.bin.gz`/`world_map_50m.bin.gz` find `"Londres"` → `London`, `"کراچی"` → `Karachi`, `"दिल्ली"` → `Delhi`, reverse-geocode Paris/Lyon/mid-ocean) and update `DataStoreSettingsRepositoryTest` for `trueNorth` default `true`.
- [ ] **Step 2:** Run `./gradlew test` to confirm failure.
- [ ] **Step 3:** Implement `CityDatabase` (flat primitive arrays + 2° × 2° spatial grid + byte-level UTF-8 scan with exact > prefix > word-start > substring ranking), `WorldMapDatabase` (zigzag-varint delta decoding + bbox array), `GeoRepository` + `GeoModule`, `LocationRepository` + `DataStoreLocationRepository` (dedicated `location` DataStore, `@SettingsDataStore` / `@LocationDataStore` qualifiers), and update `DataStoreSettingsRepository` (`TRUE_NORTH_KEY` default `true`, remove legacy `com.bobek.compass_preferences` migration).
- [ ] **Step 4:** Run `./gradlew spotlessApply test`. Expected: PASS (including real-assets smoke test!).
- [ ] **Step 5:** Commit (`feat(geo): add binary city/map readers, spatial index, and private location DataStore`).

---

### Task 6: ViewModel, GPS Lifecycle, Compass Rendering, Haptics & Settings Screen

**Files:**
- Modify: `app/src/main/java/com/masticshell/android/qibla/ui/theme/Color.kt`
- Create: `app/src/main/res/drawable/ic_{location_on,my_location,search,map,info,expand_more,expand_less,close,delete,add,remove,public,fork_right}.xml`
- Modify: `app/src/main/java/com/masticshell/android/qibla/ui/compass/{CompassViewModel,CompassHaptics,CompassRose,CompassStrip,CompassDisplay,CompassScreen}.kt`
- Create: `app/src/main/java/com/masticshell/android/qibla/ui/compass/{QiblaLocationPill,QiblaFormatters}.kt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/ui/settings/SettingsScreen.kt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/ui/TestConstants.kt`, `MainActivity.kt`
- Modify tests: `CompassViewModelTest.kt`, `AppViewModelTest.kt`, `LocationProviderSelectorTest.kt`

**Interfaces:**
- `ICompassViewModel` gains: `getSavedLocationFlow(): StateFlow<SavedLocation?>`, `getQiblaReadingFlow(): StateFlow<QiblaReading?>`, `getGpsCheckStateFlow(): StateFlow<GpsCheckState>`, `getGpsRefreshInProgressFlow(): StateFlow<Boolean>`, `selectCity(city: CitySearchResult)`, `selectMapPoint(lat: Double, lon: Double)`, `selectManualCoordinates(lat: Double, lon: Double)`, `clearSavedLocation()`, `applyDiscordantGpsFix()`.
- `CompassRose(azimuth: Azimuth, qiblaDialAzimuth: Azimuth? = null, isQiblaAligned: Boolean = false, modifier: Modifier = Modifier)`
- `CompassStrip(bearing: Azimuth, qiblaDialAzimuth: Azimuth? = null, isQiblaAligned: Boolean = false, modifier: Modifier = Modifier)`
- `QiblaAlignmentHapticFeedback(enabled: Boolean, alignmentDeltaDegrees: Float?)`

- [ ] **Step 1:** Add semantic light/dark colors (`QiblaAligned*`, `LocationWarning*`) to `Color.kt` and Material Symbols vector drawables.
- [ ] **Step 2:** Write/update `CompassViewModelTest` covering: `trueNorth` default `true`, declination applied with live clock, `qiblaReadingFlow` null when no location, `qiblaDialAzimuth` compensated when `trueNorth = false`, silent GPS check setting `DISCORDANT` without overwriting `savedLocation`, `applyDiscordantGpsFix()` applying cached fix, `clearSavedLocation()` hiding Qibla, `isNearMeccaWithoutPreciseGps` flag `< 50 km`.
- [ ] **Step 3:** Implement `CompassViewModel`, `QiblaFormatters`, `QiblaAlignmentHapticFeedback` (removing old 2° tick completely), `CompassRose` (collision-free outer ring `qiblaRadius = 0.448f`, radial `🕋` with `+qiblaDialAzimuth` rotation, green highlight at `±2°`), `CompassStrip` (`🕋` + `◀ 🕋` / `🕋 ▶` off-screen indicators, green highlight at `±2°`), `CompassDisplay` (frozen `qiblaDialAzimuth` in `HINT`, no green highlight in `HINT`).
- [ ] **Step 4:** Implement `QiblaLocationPill` and adaptive `CompassScreen` (`BoxWithConstraints`: `Column` when `maxHeight >= 480.dp`, 2-column `Row` when `maxHeight < 480.dp`; top pill identical slot across empty/loading/ok/orange-discordant+`[↻]`; `< 50 km` proximity warning chip with precise-GPS action; bottom `🕋 119° · 4 312 km` or `🕋 Vous êtes à la Kaaba` turning green at `±2°`; no `TrueNorthToggleButton` or `LocationSection` on main screen).
- [ ] **Step 5:** Update `SettingsScreen`: `Nord géographique` switch with clickable `ⓘ` info button opening Material 3 `AlertDialog` and orange unavailable state when `trueNorth && savedLocation == null`; updated About section (`MasticShell`, `Basé sur : Compass (Philipp Bobek)`, `Code source`, `Licences tierces`, `Version 1.0.0`).
- [ ] **Step 6:** Update `MainActivity`: request `COARSE + FINE` simultaneously, 15 s timeout via coroutine job, `< 24 h` provisional `lastKnownLocation` on initial request, keep listening up to 15 s for `accuracy <= 200 m` when `fineGranted` and near Mecca (`< 50 km`), silent comparison-only check on resume when `savedLocation != null` (never overwrites, never prompts), explicit refresh with snackbar/error reporting, precise-GPS upgrade trigger from `< 50 km` chip.
- [ ] **Step 7:** Update `values/strings.xml` and `values-fr/strings.xml` with all new strings (Task 8 translates the remaining 41 locales).
- [ ] **Step 8:** Run `./gradlew spotlessApply test`. Expected: PASS.
- [ ] **Step 9:** Commit (`feat(ui): wire Qibla compass rendering, alignment haptics, GPS drift, and Settings`).

---

### Task 7: Offline Location Picker Screen & Interactive Natural Earth 50m Vector Map

**Files:**
- Create: `app/src/main/java/com/masticshell/android/qibla/ui/location/{LocationPickerViewModel,WorldMapCanvas,LocationPickerScreen}.kt`
- Modify: `app/src/main/java/com/masticshell/android/qibla/ui/MainContent.kt`
- Test: `app/src/test/java/com/masticshell/android/qibla/ui/location/LocationPickerViewModelTest.kt`

**Interfaces:**
- Route `"location"` in `MainContent` `NavHost`.
- `LocationPickerScreen(viewModel, currentSavedLocation, gpsLoading, gpsErrorMessage, onRequestGps, onLocationChosen, onClearLocation, onBackClick)`.

- [ ] **Step 1:** Write `LocationPickerViewModelTest` covering search debounce & ranking, manual coordinate validation & pasted `"lat, lon"` splitting, map selection reverse-geocode + Qibla preview, and `clearSearchCache()` on clear.
- [ ] **Step 2:** Implement `LocationPickerViewModel`.
- [ ] **Step 3:** Implement `WorldMapCanvas` (Web Mercator `±85°`, pan + pinch-to-zoom `1f..250f`, double-tap zoom, `+`/`−`/reset icon buttons, bbox culling, progressive `cities500` markers + anti-collision labels, Mecca `🕋` pin + dashed geodesic great-circle arc from selected point to Mecca, Material 3 light/dark native colors, tap to pick pin).
- [ ] **Step 4:** Implement `LocationPickerScreen` (TopAppBar, `[🎯 Utiliser ma position GPS]` button, `PrimaryTabRow` with `Rechercher` & `Carte`, collapsed expandable `Coordonnées manuelles` dropdown hidden by default, `Effacer la position` button when active) and wire `"location"` in `MainContent.kt`.
- [ ] **Step 5:** Add rich `@Preview` functions for `CompassScreen`, `SettingsScreen`, and `LocationPickerScreen` covering all key states + compact landscape + RTL (`ar`/`ur`).
- [ ] **Step 6:** Run `./gradlew spotlessApply test`. Expected: PASS.
- [ ] **Step 7:** Commit (`feat(location): add offline city search, Natural Earth 50m vector map, and manual coords dropdown`).

---

### Task 8: Complete 43-Locale Localization, Urdu Addition & `true_north` Audit

**Files:**
- Create: `app/src/main/res/values-ur/strings.xml`
- Modify: all 42 other `app/src/main/res/values*/strings.xml`

- [ ] **Step 1:** Create complete, natural **Urdu (`values-ur/strings.xml`)** translation covering every translatable key in `values/strings.xml`.
- [ ] **Step 2:** Audit and naturalize `true_north` and `true_north_summary` across all 43 locales so each uses the idiomatic spoken term for geographic north (keeping EN `True North`).
- [ ] **Step 3:** Translate all new Qibla strings (button `"Définir ma position pour trouver la Qibla"`, picker, map, collapsed manual coords, `< 50 km` warning, `"Vous êtes à la Kaaba"`, GPS drift/error, `ⓘ` info dialog, updated `haptic_feedback_summary`, `"Basé sur Compass"`) across all remaining 40 `values-*/strings.xml` files.
- [ ] **Step 4:** Run a validation script verifying across all 43 `strings.xml`: well-formed XML, exact key parity with `values/strings.xml`, identical `%N$s`/`%N$d` format specifiers, properly escaped apostrophes `\'`, and zero `values-iw` directories left.
- [ ] **Step 5:** Run `./gradlew spotlessApply lint test`. Expected: zero missing-translation / format-string errors, PASS.
- [ ] **Step 6:** Commit (`feat(i18n): add Urdu, remove Hebrew, audit true north, and translate all 43 locales`).

---

### Task 9: Final Verification, Visual Compose Previews, Code Review & Signed Release APK

**Files:**
- Modify: `app/src/androidTest/java/com/masticshell/android/qibla/**` (keep instrumented tests compiling cleanly with renamed package & updated UI tags)
- Output (outside repo): `<out-of-repo-dir>/Qibla-v1.0.0-release.apk`

- [ ] **Step 1:** Update `androidTest` sources for `com.masticshell.android.qibla` and run `./gradlew compileDebugAndroidTestKotlin`.
- [ ] **Step 2:** Run full verification: `./gradlew spotlessCheck check test lint assembleRelease`.
- [ ] **Step 3:** Verify merged release `AndroidManifest.xml` (zero `INTERNET`, both `COARSE` and `FINE` present), `apksigner verify` on `app-release.apk`, no `dependenciesInfo` block, and record exact release APK size.
- [ ] **Step 4:** Render Compose `@Preview` PNGs via `android-cli` (`compose-preview`) for `CompassRose`, `CompassStrip`, `CompassScreen` (empty, ok, discordant orange, aligned green, compact landscape, RTL), `SettingsScreen`, and `LocationPickerScreen`; visually inspect with `read_file` and fix any visual spacing/overlap defects.
- [ ] **Step 5:** Dispatch fresh independent code-review subagent checking the completed branch against `docs/superpowers/specs/2026-12-05-qibla-finder-design.md` and the `Review Focus` list; fix any genuine issues found and re-run affected checks.
- [ ] **Step 6:** Copy verified signed release APK to `<out-of-repo-dir>/Qibla-v1.0.0-release.apk`, confirm `git status` is clean (no keystore, no secrets, no raw dumps), and report exact paths, APK size, verification evidence, and keystore backup instructions to the user. Wait for user testing before creating `MasticShell/Qibla` on GitHub and pushing `v1.0.0`.
