# Document de design — Qibla (v1.0.0)

**Date :** 2026-12-05
**Auteur / Mainteneur :** MasticShell (`https://github.com/MasticShell`)
**Dépôt cible :** `https://github.com/MasticShell/Qibla`
**Paquet / `applicationId` :** `com.masticshell.android.qibla`
**Base amont :** Fork de *Compass* v2.3.1 (Philipp Bobek, `https://github.com/Kr0oked/Compass`, GNU GPLv3)

---

## 1. Intention & Pourquoi

Transformer l'application libre Android **Compass** (Kotlin + Jetpack Compose + Material 3 Expressive) en une application dédiée **Qibla**, **100 % hors ligne**, légère (~12 Mo), respectueuse de la vie privée et utilisable partout sur Terre avec un minimum de friction.

L'utilisateur doit pouvoir :

- obtenir instantanément la direction de la Kaaba (`🕋`) sur une boussole ronde (à plat) **et** une boussole linéaire de visée (à la verticale), ainsi que l'azimut exact et la distance ;
- définir sa position par **GPS** (automatique au premier lancement), par **recherche de ville multilingue** (50+ langues, 237 637 localités), ou en **cliquant sur une carte du monde hors ligne** — sans aucune connexion Internet ;
- voir en permanence le **nom de la ville enregistrée** pour repérer immédiatement une ancienne position après un voyage, avec une **alerte orange** si la position diverge du GPS actuel (≥ 10 km ou ≥ 1°), sans jamais écraser silencieusement sa position.

---

## 2. Objectifs, Non-objectifs & Anti-objectifs

### Objectifs

- **100 % hors ligne** : aucune permission `INTERNET` dans le manifeste final ; zéro téléchargement à la demande.
- **Légèreté** : APK release final autour de **~12 Mo** malgré une base mondiale `cities500` multilingue et des contours pays 50m.
- **Fiabilité physique** : compensation systématique de la déclinaison magnétique (`GeomagneticField`) pour l'icône `🕋`, même quand la boussole affiche le nord magnétique.
- **Ergonomie épurée** : même esthétique sobre Material 3 Expressive que *Compass*, lisible en portrait, paysage, mode sombre/clair et langues RTL.
- **Conformité open source** : licence GNU GPLv3 respectée (attributions *Compass*, GeoNames CC BY 4.0, Natural Earth domaine public).
- **Multilingue complet** : 43 locales cohérentes, ajout complet de l'**ourdou (`ur`)**, retrait de l'**hébreu (`iw` / `iw-IL`)**, audit de la formulation naturelle de « Nord géographique » dans toutes les langues.

### Non-objectifs

- Horaires de prière, adhan, calendrier hégirien, mosquées proches.
- Mode caméra / réalité augmentée.
- Tuiles de cartes OpenStreetMap détaillées (rues, bâtiments, relief) ou téléchargement de régions.
- Dépendance à Google Play Services, publicités, analytique ou télémétrie.

### Anti-objectifs (ce qui ferait échouer le projet même s'il compile)

- Écraser silencieusement une position enregistrée (GPS ou manuelle) par un nouveau fix GPS.
- Redemander la permission GPS en boucle après un refus.
- Afficher l'icône `🕋` alors qu'aucune position n'est enregistrée.
- Conserver l'ancienne vibration continue tous les 2° de *Compass*.
- Placer `🕋` à l'azimut géographique sur un cadran en nord magnétique sans compenser la déclinaison.
- Embarquer une clé de signature (`.jks`) ou des mots de passe dans Git.

---

## 3. Contraintes

- **Plateforme :** Android `minSdk = 24` (Android 7.0), `compileSdk = 37.2`, `targetSdk = 37`.
- **Stack existante :** Kotlin, Jetpack Compose, Material 3 Expressive (`MaterialExpressiveTheme`, `MotionScheme.expressive()`), Hilt + KSP, DataStore Preferences, Navigation Compose, Spotless (`ktfmt` 120 col.), Licensee, oss-licenses-plugin.
- **Outillage local vérifié :** Android SDK `android-37.2`, Temurin JDK 21, Git, `gh`, Android CLI (`android-cli.exe`).
- **Emoji `🕋` (U+1F54B) :** natif dès Android 6.0 (API 23), donc garanti sans police additionnelle sur `minSdk = 24`.
- **Dépendances Maven & FOSS 100 % (GitHub Releases + F-Droid) :** respecter `licensee` (`Apache-2.0`, `BSD-3-Clause`, `LGPL-3.0-or-later`) ; **aucune nouvelle dépendance lourde** (ni SDK cartographique natif, ni moteur SQLite tiers, ni SDK propriétaire Google Play Services). Ajouter `dependenciesInfo { includeInApk = false; includeInBundle = false }` dans `app/build.gradle.kts` pour la conformité F-Droid / builds reproductibles.
- **Canaux de distribution :** GitHub Releases d'abord, puis F-Droid une fois l'app validée (pas de Google Play). Les ~49,8 Mo d'actifs amont *Compass* (`fastlane/`) sont supprimés avant le commit initial afin de garder un historique Git léger et propre *(seules des fiches texte minimales `en-US` et `fr-FR` pour Qibla peuvent être ajoutées au moment de la publication F-Droid ; pas de captures amont)* .

---

## 4. Approches étudiées

| Approche                                    | Modes inclus                                                                                                 | APK release estimé | Compromis                                                                                                                             |
|:--------------------------------------------|:-------------------------------------------------------------------------------------------------------------|:------------------:|:--------------------------------------------------------------------------------------------------------------------------------------|
| **1. Ultra-minimaliste**                    | GPS + recherche ville (sans carte)                                                                           |    ~7 – 11,8 Mo    | Zéro carte visuelle.                                                                                                                  |
| **2. Hybride vectorielle *(choisie)***      | **GPS + recherche `cities500` (50+ langues) + carte vectorielle Natural Earth 50m dans un `Canvas` Compose** |    **~12,0 Mo**    | **Les 3 modes**, 100 % hors ligne, 0 dépendance native, thème clair/sombre natif. Contours côtes/pays + villes (sans rues ni relief). |
| **3. Vraie carte OSM** (MapLibre + PMTiles) | GPS + recherche + tuiles OSM                                                                                 |  50 Mo à > 500 Mo  | Incompatible avec une app légère 100 % hors ligne (ou impose des téléchargements en ligne).                                           |

**Décision retenue (utilisateur) :** **Approche 2** avec **`cities500`** (237 637 localités, 923 003 variantes multilingues dédupliquées) + `admin1` (~50 Ko) + **Natural Earth 50m fidélité complète** (0,001° ≈ 110 m, 0,24 Mo compressé).

**Mesures réelles effectuées sur les dumps actuels :**

- APK release amont *Compass* v2.3.1 : **2,85 Mo** (+ ~0,15 Mo code Qibla/UI).
- `ne_50m_admin_0_countries.geojson` (99 613 sommets) delta-varint + gzip : **0,24 Mo**.
- `cities500.zip` nettoyé + compressé :
  - `cities_core` seul : **3,13 Mo** (5,01 Mo brut) ;
  - `cities_core` + `cities_aliases` (50+ langues dédupliquées) : **8,71 Mo** (18,31 Mo brut).
- `admin1CodesASCII.txt` (noms de régions/états) : **~0,05 Mo**.
- **Total APK release estimé : ~12,0 Mo.**

---

## 5. Identité du fork, icône & conformité GPLv3

### Rebranding *(décidé par l'utilisateur)*

- Nom de l'application : **`Qibla`** *(choix d'implémentation à confirmer : garder la marque `Qibla` non traduite ou localiser en écriture locale ; par défaut, `Qibla` partout en tant que nom propre de marque)*.
- `rootProject.name = "Qibla"`.
- `namespace` et `applicationId` : **`com.masticshell.android.qibla`** ; renommage complet des packages Kotlin dans `main`, `test` et `androidTest`.
- `versionCode = 1`, `versionName = "1.0.0"`.
- Écran *À propos* (`SettingsScreen`) :
  - **Auteur** : `MasticShell` → ouvre `https://github.com/MasticShell`.
  - **Basé sur** : `Compass (Philipp Bobek)` → ouvre `https://github.com/Kr0oked/Compass`.
  - **Code source** : `GitHub` → ouvre `https://github.com/MasticShell/Qibla`.
  - **Licence** : `GNU GPLv3` → `res/raw/license_gpl_3_0.txt`.
  - **Licences tierces** : ajoute dans `LicenseRepository` (`LICENSE_MANUAL_RESOURCES`) :
    - `Compass` (GPLv3 — attribution amont Philipp Bobek) ;
    - `GeoNames` (`res/raw/license_cc_by_4_0.txt`, attribution CC BY 4.0) ;
    - `Natural Earth` (`res/raw/license_natural_earth.txt`, domaine public) ;
    - `Material Symbols` (Apache 2.0, existant).
  - **Version** : `1.0.0`.

### Icône de l'application *(décidé par l'utilisateur)*

- Icône adaptative **Material Design** représentant la **Kaaba** stylisée :
  - `ic_launcher_background.xml` : fond émeraude (`@color/seed` `#008577`).
  - `ic_launcher_foreground.xml` : cube isométrique / frontal épuré noir/anthracite avec bandeau kiswa doré et porte stylisée, centré dans la zone de sécurité adaptative (`66dp` sur `108dp`).
  - `ic_launcher_monochrome.xml` : silhouette monochrome propre pour les icônes thématiques Material You (Android 13+).
  - Icônes legacy régénérées (`mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.webp` et `ic_launcher_round.webp`) pour API 24–25.

### En-têtes GPLv3 & Spotless *(choix d'implémentation)*

Pour honorer GPLv3 §5 (conserver les notices de copyright d'origine sur les fichiers dérivés + mentionner clairement la modification) tout en gardant `spotlessCheck` passant :

- Mettre à jour `spotless/license-header.txt` pour mentionner :
  - `This file is part of Qibla, a fork of Compass.`
  - `Copyright (C) $YEAR MasticShell`
  - `Based on Compass, Copyright (C) 2021-2026 Philipp Bobek <philipp.bobek@mailbox.org>`
  - Texte standard GNU GPLv3.
- *(Note : `LICENSE` reste la GNU GPLv3 complète. Mettre à jour `README.md` et `CLAUDE.md` pour refléter le fork Qibla.)*

### Permissions Android (`AndroidManifest.xml`)

- **Aucune permission `INTERNET`**.
- **Conserver** `<uses-feature android:name="android.hardware.sensor.compass" android:required="true" />`.
- **Déclarer** (sans `maxSdkVersion="30"`) :
  - `android.permission.ACCESS_COARSE_LOCATION`
  - `android.permission.ACCESS_FINE_LOCATION`
- À la demande de permission, demander les deux simultanément : sur Android 12+ (API 31+), le système propose nativement le choix **« Précise »** ou **« Approximative »**. L'app fonctionne dans les deux cas.

---

## 6. Architecture des données géographiques hors ligne

### Générateur reproductible (`tools/GeoDataGenerator.java`) & versionnement *(choix d'implémentation)*

Script Java autonome (JDK 21, zéro dépendance externe) prenant en entrée :

- `cities500.zip` (GeoNames, `https://download.geonames.org/export/dump/cities500.zip`) ;
- `admin1CodesASCII.txt` (GeoNames, `https://download.geonames.org/export/dump/admin1CodesASCII.txt`) ;
- `ne_50m_admin_0_countries.geojson` (Natural Earth via `nvkelso/natural-earth-vector`).

Un fichier `tools/README.md` consigne les URL exactes, la date de téléchargement, les empreintes **SHA-256** des fichiers sources et la commande de régénération (transparence F-Droid). Les dumps bruts sont exclus de Git ; les **3 fichiers générés** `app/src/main/assets/*.bin.gz` (~9 Mo au total) sont **committés directement dans Git** (sans Git LFS) afin que le build reste **100 % hors ligne et reproductible** dès `git clone` *(le nombre exact d'entrées suit le snapshot téléchargé lors de la génération — les mesures de §4 proviennent du snapshot téléchargé le 2026-12-05)*.

Dans `app/build.gradle.kts`, `androidResources { noCompress += listOf("gz") }` évite toute double compression AAPT2 :

1. **`cities_core.bin.gz` (~3,18 Mo)** — trié par **population décroissante** :
   - En-tête : magic `"QBLC"`, version `u8` (`1`), nombre de villes `u32`, table codes pays ISO-3166 (`u16` taille, entrées 2 octets ASCII), table régions `admin1` (`u16` taille, `u8` longueur + UTF-8).
   - Par ville `i` : `latE4` (`s24`, `round(lat * 10_000)`, ~11 m), `lonE4` (`s24`), `countryIdx` (`u16`, `65535` = inconnu), `admin1Idx` (`u16`, `65535` = aucune), `population` (`u32`), `name` (`u8` longueur + UTF-8).
2. **`cities_aliases.bin.gz` (~5,58 Mo)** — indexé 1:1 avec `cities_core` :
   - En-tête : magic `"QBLA"`, version `u8` (`1`), nombre de villes `u32`.
   - Par ville `i` : `u16` longueur + chaînes normalisées séparées par `\0` issues de `asciiname` (col. 2) et `alternatenames` (col. 3, 50+ langues), en excluant les URL (`http*`), les chaînes purement numériques et les codes IATA 3 lettres tout en majuscules, puis dédupliquées contre le `name` normalisé.
3. **`world_map_50m.bin.gz` (~0,24 Mo)** — fidélité complète Natural Earth 50m :
   - En-tête : magic `"QBLM"`, version `u8` (`1`), nombre d'anneaux (polygones extérieurs/trous) `u32`.
   - Par anneau : boîte englobante (`minLonE3`, `minLatE3`, `maxLonE3`, `maxLatE3` en `s32`, pour filtrage rapide hors écran), nombre de sommets `u32`, premier sommet `(lonE3, latE3)` (`round(deg * 1_000)`, ~110 m), puis sommets suivants encodés en delta + zigzag varint.

### Chargement paresseux & mémoire *(choix d'implémentation)*

- **Démarrage de la boussole :** **0 Mo chargé** si une position est déjà en DataStore.
- **Carte / géocodage inverse :** seul `cities_core.bin.gz` est chargé sur `Dispatchers.IO` dans des tableaux primitifs plats (`IntArray` / `ShortArray` / `ByteArray` compacté → ~7–9 Mo RAM au lieu de > 40 Mo d'objets JVM), avec un **index spatial en grille 2° × 2°** (180 × 90 cellules) construit en mémoire (< 20 ms) où chaque cellule stocke les indices triés par population décroissante.
- **Recherche texte :** `cities_aliases.bin.gz` est chargé paresseusement dans un `ByteArray` compacté + `IntArray` d'offsets (~12,5 Mo RAM) lors de l'ouverture de l'onglet Recherche, et libéré via `clearSearchCache()` quand l'utilisateur quitte l'écran de sélection de position (ou en cas de pression mémoire `onTrimMemory`).

### Normalisation multilingue (`TextNormalizer`, Kotlin pur)

Partagée entre le générateur et l'application (règles identiques) :

- Décomposition Unicode `NFD` et suppression **ciblée** des diacritiques :
  - marques combinantes latines (`U+0300..U+036F`, `U+1AB0..U+1AFF`, `U+1DC0..U+1DFF`), grecques et cyrilliques ;
  - **harakat / tashkeel** arabes, persans, ourdous et pachtos (`U+064B..U+065F`, `U+0670`, `U+06D6..U+06ED`) + suppression du tatweel (`ـ`, `U+0640`).
  - **Important :** ne **pas** supprimer les signes vocaliques (*matras*) du devanagari/hindi, tamoul ou autres écritures abugidas, afin de préserver l'intégrité des noms (ex. `दिल्ली`).
- Unification des variantes arabes/persanes/ourdoues : `أ إ آ ٱ → ا`, `ى ی ي → ي`, `ة → ه`, `ک → ك`, `ؤ → و`, `ئ → ي`.
- Pliages latins courants : `ß → ss`, `ø → o`, `ł → l`, `đ → d`, `œ → oe`, `æ → ae`.
- Ponctuation (`-`, `'`, `’`, `.`, `,`) repliée en espace simple, espaces multiples condensés, passage en minuscules `Locale.ROOT`.

### Classement des résultats de recherche

Recherche exécutée sur `Dispatchers.Default` (debounce 150 ms, annulation `flatMapLatest`, limite 50 résultats) :

1. Correspondance exacte sur `name` ou alias (tri population décroissante).
2. Correspondance par préfixe sur `name` ou alias (tri population décroissante).
3. Correspondance en début de mot (ex. `denis` → `Saint-Denis`, tri population décroissante).
4. Correspondance sous-chaîne si la requête fait ≥ 3 caractères (tri population décroissante).

Chaque résultat affiche : **Nom officiel** (`name`, UTF-8 propre et capitalisé) + sous-titre `Région, Pays` (via `admin1` + nom pays localisé via `Locale("", countryCode).displayCountry`). *(Choix d'implémentation : `cities_aliases.bin.gz` ne sert qu'à la correspondance normalisée afin de préserver le budget ~12 Mo et une recherche instantanée ; on n'**affiche pas** la chaîne normalisée brute pour ne jamais corrompre la graphie d'origine en ourdou `ک/ی`, persan, arabe `ة`, allemand `ü/ß` ou français accentué.)* À la sélection, on stocke le `name` officiel bien capitalisé + `countryCode`.

### Géocodage inverse hors ligne

Pour toute position issue du **GPS**, d'un **tap sur la carte** ou de **coordonnées manuelles** : recherche de la localité la plus proche dans la grille spatiale `cities_core` (distance Haversine exacte) :

- `distance ≤ 3 km` : `"{city}, {CC}"` (ex. `Lyon, FR`).
- `3 km < distance ≤ 100 km` : chaîne localisée `~{km} km · {city}, {CC}` (ex. en français `~8 km de Lyon, FR`), stockée de façon structurée (`cityName`, `countryCode`, `offsetKm`) pour rester traduite si l'utilisateur change la langue du téléphone.
- `distance > 100 km` (plein océan / zones inhabitées) : coordonnées arrondies à 2 décimales (`"48.86°, 2.35°"`).

---

## 7. Mathématiques Qibla & déclinaison magnétique

Module `QiblaCalculator` (Kotlin pur dans `util/`, testable sur JVM) :

- **Coordonnées de la Kaaba (WGS84) :** `KAABA_LAT = 21.422487`, `KAABA_LON = 39.826206`.
- **Azimut géographique vrai (`qiblaTrueAzimuth`) :** cap initial du grand cercle normalisé dans `[0°, 360°)` :
  - `atan2(sin(Δλ) * cos(φ2), cos(φ1) * sin(φ2) - sin(φ1) * cos(φ2) * cos(Δλ))`
  - Garde contre `atan2(0, 0)` (antipode exact `-21.422487, -140.173794` → `0°`, jamais `NaN`).
- **Distance (`distanceMeters`) :** formule de Haversine (`R = 6_371_008.8 m`).
- **Cas « à la Kaaba » :** si `distanceMeters < 100.0`, `isAtKaaba = true` (l'icône `🕋` directionnelle est masquée sur le cadran, aucune vibration, le texte sous la boussole affiche « Vous êtes à la Kaaba »).
- **Déclinaison magnétique (systématique pour `🕋`) :**
  - Calculée via `GeomagneticField(lat, lon, altitude = 0f, timeMillis = System.currentTimeMillis())`. **Ne jamais passer `time = 0L`** sur une position manuelle/ville.
  - Angle sur le cadran actif (`qiblaDialAzimuth`) :
    - si `trueNorth == true` (cadran en nord géographique) : `qiblaDialAzimuth = qiblaTrueAzimuth` ;
    - si `trueNorth == false` (cadran en nord magnétique) : `qiblaDialAzimuth = Azimuth(qiblaTrueAzimuth.degrees - declination)`.
  - **Vérification de signe :** à New York (`declination ≈ -13°`, `qiblaTrue ≈ 58°`), le compas magnétique lit `71°` face à la Kaaba ; `58 - (-13) = 71°`. En mode nord géographique, `CompassReadingCalculator` ajoute `declination` (`71 + (-13) = 58°`). Dans les deux modes, l'écart d'alignement `signedDelta(activeBearing - qiblaDialAzimuth)` est strictement identique.
  - **Texte affiché sous la boussole :** affiche toujours `qiblaTrueAzimuth` (l'azimut géographique de référence de la ville, ex. `119°` à Lyon) + la distance formatée (`NumberFormat` selon la locale : `km` arrondi à l'entier dès `≥ 10 km`, 1 décimale entre `1 km` et `10 km`, `m` sous `1 km`).

---

## 8. Gestion de la localisation, GPS & persistance

### Modèle persisté (`SavedLocation`) & vie privée *(choix d'implémentation)*

Stocké dans un **second fichier DataStore dédié** (`location.preferences_pb`), distinct des préférences d'interface (`settings.preferences_pb`), et **explicitement exclu** de `<cloud-backup>` (Google Drive) et `<device-transfer>` dans `backup_rules.xml` et `data_extraction_rules.xml`, afin qu'aucune coordonnée GPS ne quitte l'appareil.

| Champ                    | Type      | Rôle                                                                                                                                                                   |
|:-------------------------|:----------|:-----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `latitude` / `longitude` | `Double`  | Coordonnées actives (source unique pour Qibla **et** déclinaison)                                                                                                      |
| `cityName`               | `String?` | Nom de la ville sélectionnée ou géocodée (`null` si plein océan)                                                                                                       |
| `countryCode`            | `String?` | Code ISO-3166 2 lettres (`FR`, `MA`, `SA`…)                                                                                                                            |
| `offsetKm`               | `Int?`    | Distance arrondie à `cityName` si `> 3 km` et `≤ 100 km`, sinon `null`                                                                                                 |
| `source`                 | `enum`    | `GPS`, `CITY`, `MAP`, `MANUAL`                                                                                                                                         |
| `accuracyMeters`         | `Float?`  | Précision horizontale `Location.accuracy` reportée par Android (si `source == GPS`), sinon `null`                                                                      |
| `isPreciseGps`           | `Boolean` | `true` uniquement si `source == GPS`, `ACCESS_FINE_LOCATION` accordée, **et** précision mesurée `≤ 200 m` (évite les faux négatifs d'un fix cellulaire/Wi-Fi imprécis) |

Sauvegarde **immédiate** (pas de debounce d'1 s qui risquerait de perdre une sélection avant fermeture). L'action « Effacer la position » supprime toutes ces clés atomiquement.

### Précision GPS réelle & stratégie d'acquisition *(choix d'implémentation)*

- Quand `ACCESS_FINE_LOCATION` est accordée et qu'un premier fix imprécis (`accuracy > 200 m`, typiquement fournisseur `network`) arrive avant le fournisseur `gps`/`fused`, on **applique immédiatement** ce fix (en `isPreciseGps = false`) pour l'affichage réactif, tout en **gardant l'écoute ouverte jusqu'à expiration du timeout (15 s)** si l'utilisateur est à `< 50 km` de La Mecque (ou sur demande explicite de haute précision), afin de le remplacer dès qu'un fix précis (`≤ 200 m`) arrive.
- `getLastKnownLocation()` n'est utilisé au premier lancement qu'en tant que fix provisoire **si son âge est `< 24 h`** (sinon on attend le fix frais) ; il est toujours remplacé dès que le fix frais de la même requête arrive.

### Cycle de vie GPS & détection de discordance

1. **Premier lancement (`savedLocation == null`) :**
   - Demande automatique des permissions `ACCESS_COARSE_LOCATION` + `ACCESS_FINE_LOCATION` **une seule fois** par lancement (conservation du garde anti-boucle de *Compass*).
   - Pendant le fix (timeout **15 s**), la pilule haute affiche un spinner discret mais reste cliquable pour ouvrir le sélecteur sans attendre.
   - Si accordé : le fix reçu devient la `SavedLocation` (`source = GPS`, `accuracyMeters`, `isPreciseGps`), géocodée localement.
   - Si refusé / localisation désactivée / timeout : reste sans position (pas de `🕋`), bouton `[📍 Définir ma position pour trouver la Qibla]` visible ; la boussole fonctionne sur le nord magnétique (dans *Paramètres*, l'option `Nord géographique`, activée par défaut, affiche son état indisponible en **orange**).
2. **Lancements & reprises suivants (`savedLocation != null`) :**
   - **Jamais d'écrasement automatique** de la position sauvegardée (qu'elle vienne du GPS, d'une ville, de la carte ou de coordonnées manuelles).
   - **Vérification silencieuse uniquement** : si la permission GPS est déjà accordée **et** la localisation système est activée, un fix ponctuel est demandé (timeout 15 s) pour comparer avec `savedLocation`.
   - **Critère de discordance *(seuil 10 km décidé par l'utilisateur ; garde d'incertitude en choix d'implémentation)* :**
     - On vérifie que l'incertitude du fix candidat (`gps.accuracy`, si connue) reste compatible avec la comparaison :
       - écart distance : `distance(saved, gps) ≥ 10,0 km` **et** `distance > gps.accuracy * 1,5` ;
       - **OU** écart angle Qibla : `|signedDelta(qibla(saved) - qibla(gps))| ≥ 1,0°` **et** l'incertitude angulaire maximale induite par `gps.accuracy` (`atan(accuracy / distToKaaba)`) est `< 0,5°` *(évite qu'un fix cellulaire flou à Djeddah ou La Mecque ne déclenche de fausses alertes orange ni n'écrase une position précise)*.
   - **Résultat :**
     - **Concordant :** pilule normale (`MATCHING`).
     - **Discordant :** pilule **orange** + icône **`↻`** à côté (`DISCORDANT`, conserve le `gpsLocation` prêt à être appliqué).
     - **Échec de la vérification silencieuse** (mode avion, pas de signal en intérieur, fix trop imprécis pour conclure) : la pilule reste **normale** (`IDLE`, pas de fausse alerte).
     - **GPS désactivé ou permission non accordée :** aucune popup ; la pilule reste **normale** (`IDLE`).
3. **Actualisation explicite (tap sur `[↻]` ou bouton « Utiliser mon GPS ») :**
   - Si un fix discordant vient d'être capté (`< 60 s`) et fiable, `[↻]` l'applique instantanément après géocodage inverse ; sinon `[↻]` lance un nouveau fix (l'icône `↻` tourne en continu pendant le chargement, timeout 15 s).
   - En cas d'échec d'une demande explicite (permission refusée, localisation désactivée, aucun fournisseur, timeout) : si une position est déjà enregistrée, la pilule passe en **orange** (`ERROR`) avec `[↻]` et un message explicatif discret (snackbar/dialogue).
4. **Avertissement de proximité (`< 50 km` de La Mecque) :**
   - Affiché lorsque `savedLocation != null && distanceMeters < 50_000 && !isAtKaaba && !savedLocation.isPreciseGps`.
   - Bandeau / puce discret **orange** expliquant qu'à moins de 50 km de La Mecque, une position approximative réduit la précision de la Qibla.
   - Action directe intégrée : si `ACCESS_FINE_LOCATION` n'est pas accordée, propose d'activer la localisation précise (demande la permission ou ouvre les paramètres système si refusée définitivement) ; sinon propose d'actualiser via le GPS.
5. **« Nord géographique » + pastille info `ⓘ` (déplacé dans *Paramètres*) *(décidé par l'utilisateur)* :**
   - **Retiré de l'écran principal** pour garder une interface Qibla ultra-épurée (plus de `TrueNorthToggleButton` ni de `LocationSection` en bas de `CompassScreen`).
   - **Dans *Paramètres → Boussole* :** interrupteur `Nord géographique` **activé par défaut (`trueNorth = true`)** accompagné d'une **petite pastille `ⓘ` cliquable** (ouvre un court dialogue explicatif Material 3).
   - **Physique exacte :** la déclinaison magnétique est calculée localement via le modèle géomagnétique mondial Android (`GeomagneticField`) à partir de `(latitude, longitude, date)`. Elle s'active **automatiquement, sans GPS ni Internet**, dès qu'une position est connue (GPS, **ville**, **carte** ou **coordonnées manuelles**).
   - **Disponible (`savedLocation != null`) :** le cadran affiche le nord géographique (degrés alignés sur `🕋 azimut`). Si un utilisateur avancé désactive manuellement l'interrupteur dans *Paramètres*, le cadran affiche le nord magnétique **tout en continuant à compenser la déclinaison pour `🕋`** (direction vers la Kaaba toujours exacte).
   - **Indisponible → état orange (`trueNorth == true && savedLocation == null`) :** sans aucune position (ex. GPS refusé/introuvable et aucune ville saisie), la déclinaison ne peut pas être calculée ; la boussole reste sur le nord magnétique et la ligne/état `Nord géographique` dans *Paramètres* s'affiche en **orange** pour le signaler.
   - **Message de la pastille `ⓘ`** *(adapté dans les 43 locales)* : explique que le nord géographique corrige l'écart du nord magnétique hors ligne dès qu'une position est définie (GPS, ville ou carte) — et que sans position (ou en nord magnétique), l'écart magnétique peut fausser la direction de plusieurs degrés selon la région du monde.

---

## 9. Interface utilisateur, design & ergonomie

### Couleurs sémantiques fixes (`Color.kt`)

Le thème Material 3 / Material You dynamique (graine `#008577` émeraude) est conservé, complété par deux familles de couleurs sémantiques **indépendantes du fond d'écran** (contrastes WCAG AA en clair et en sombre) :

| Rôle                              | Clair (accent / fond / texte sur fond) | Sombre (accent / fond / texte sur fond) |
|:----------------------------------|:---------------------------------------|:----------------------------------------|
| **Alignement Qibla (vert)**       | `#1B873F` / `#D4F5DF` / `#00210B`      | `#56E082` / `#005222` / `#D4F5DF`       |
| **Alerte / Discordance (orange)** | `#B25E00` / `#FFE5C2` / `#381B00`      | `#FFB74D` / `#663400` / `#FFE5C2`       |

### Écran principal (`CompassScreen`)

```text
┌─────────────────────────────┐      ┌─────────────────────────────┐
│ Qibla          [🔒] [◉] [⚙] │      │ Qibla          [🔒] [◉] [⚙] │
├─────────────────────────────┤      ├─────────────────────────────┤
│ [📍 Définir ma position     │      │   [⚠ Lyon, FR]  [↻]         │ ← même emplacement (orange si discordant)
│     pour trouver la Qibla]  │      │   (bandeau < 50 km si req.) │
│                             │      │                             │
│             ▲               │      │             ▲               │ ← vert à ±2°
│         ╭───┴───╮           │      │         ╭───┴───╮ 🕋        │ ← radial, anneau dédié
│        │  119°   │          │      │        │  119°   │          │
│        │ Sud-Est │          │      │        │ Sud-Est │          │
│         ╰───────╯           │      │         ╰───────╯           │
│                             │      │   🕋 119° · 4 312 km        │ ← vert à ±2°
└─────────────────────────────┘      └─────────────────────────────┘
      (Aucune position)               (Position enregistrée / alerte)
```

*(L'interrupteur « Nord géographique » + sa pastille info `ⓘ` vivent dans **Paramètres → Boussole**.)*

- **Disposition adaptative *(choix d'implémentation)* :**
  - **Portrait / écrans hauts (`maxHeight ≥ 480.dp`) :** `Column` verticale — pilule haute (+ bandeau `< 50 km` si applicable), puis `Box(Modifier.weight(1f))` pour `CompassDisplay` (avec `MagneticFieldStrengthReadout` en `TopEnd` si activé), puis `🕋 119° · 4 312 km` centré en bas (si position définie). Aucun chevauchement possible.
  - **Paysage sur téléphone compact (`maxHeight < 480.dp`) :** `Row` à deux colonnes — grande boussole bien lisible côté *start* (`weight(1f)`), et colonne scrollable côté *end* regroupant la pilule haute, le bandeau `< 50 km` éventuel et `🕋 119° · 4 312 km`. Garantit une rose confortable même sur `360 dp` de hauteur.
- **États de la pilule haute (toujours au même endroit) :**
  1. `savedLocation == null` & inactif : bouton tonal `[📍 Définir ma position pour trouver la Qibla]`.
  2. `savedLocation == null` & GPS en cours : bouton tonal avec mini spinner `[↻ Définir ma position pour trouver la Qibla]` (reste cliquable).
  3. `savedLocation != null` & normal : puce cliquable `[📍 Lyon, FR]`.
  4. `savedLocation != null` & discordant ou erreur GPS : puce **orange** `[⚠ Lyon, FR]` + bouton icône **`[↻]`** adjacent (rotation continue pendant un rafraîchissement ; tap sur la puce → ouvre le sélecteur ; tap sur `[↻]` → rafraîchit via GPS).

### Cadran circulaire (`CompassRose`)

- **Anneaux sans collision** (aucun chevauchement avec `N/E/S/O` ni `0, 30, 60…` quel que soit l'azimut Qibla 0–359°) :
  - `cardinalRadius = canvasSize * 0.250f` (`N`, `E`, `S`, `O`) ;
  - `outerRadius = canvasSize * 0.305f` (graduations vers l'extérieur jusqu'à `0.348f`) ;
  - `labelRadius = canvasSize * 0.388f` (chiffres `0, 30, 60…`) ;
  - `qiblaRadius = canvasSize * 0.448f` (anneau dédié `🕋`).
  - Flèche de visée fixe en haut positionnée proprement sans masquer `🕋` lors de l'alignement (validé visuellement par Compose Preview).
- **Orientation radiale de `🕋` *(décidé par l'utilisateur)* :** à l'intérieur du bloc rotatif `rotate(-azimuthDegrees, pivot = center)`, traduire vers `(qiblaRadius * sin(q), -qiblaRadius * cos(q))` puis appliquer `rotate(+qiblaDialAzimuth.degrees, pivot = Offset.Zero)`. La base de `🕋` pointe toujours vers le centre du cercle ; quand l'utilisateur vise la Qibla, `🕋` arrive à 12 h parfaitement droite.
- **Trait de repère fin** sur la graduation à `qiblaDialAzimuth`.
- **Quand `|delta| ≤ 2°` :** flèche de visée, trait de repère Qibla et halo discret autour de `🕋` passent en **vert**.
- **`HoldLevelHint` (face cachée) :** conserve la rose figée et grisée avec `🕋` (sans accent vert).

### Règle linéaire de visée (`CompassStrip`)

- Fenêtre de `90°` forcée en **LTR** (inchangée).
- Si `|delta| ≤ 45°` : trait de repère sur la règle à `x = centerX + delta * pixelsPerDegree` + `🕋` au-dessus de la ligne de graduations.
- Si `delta < -45°` : indicateur bord gauche **`◀ 🕋`**.
- Si `delta > +45°` : indicateur bord droit **`🕋 ▶`**.
- Quand `|delta| ≤ 2°` : réticule central et trait Qibla passent en **vert**.

### Retour haptique (`CompassHaptics`)

- **Suppression totale** du tic continu tous les 2° de *Compass*.
- **Vibration douce unique** uniquement à l'entrée dans **`|delta| ≤ 2,0°`** autour de la Qibla :
  - `HapticFeedbackConstants.CONFIRM` sur API 30+, `HapticFeedbackConstants.CLOCK_TICK` sur API 24–29.
  - **Hystérésis de réarmement à `|delta| > 4,0°`** (empêche les rafales si le capteur oscille autour de 2°).
  - Désactivée si le paramètre haptique est off, aucune position, `isAtKaaba`, lecture `!reliable`, régime `HINT`, ou `regimeSettling` (~250 ms après transition rose ↔ visée). En réactivation alors qu'on est déjà aligné, réinitialisation silencieuse sans faux déclenchement.
- Description du paramètre dans *Paramètres* mise à jour dans toutes les langues.

### Écran de sélection de position (`LocationPickerScreen`)

Route Navigation Compose `"location"` (mêmes transitions Material 3 Expressive que `settings`) :

1. **Barre supérieure** : bouton retour + titre « Choisir la position ».
2. **Bouton rapide principal** : **`[🎯 Utiliser ma position GPS]`** (avec état chargement / erreur clair).
3. **Deux onglets (`PrimaryTabRow`)** :
   - **Onglet « Rechercher »** : champ texte insensible à la casse/accents sur `cities500` (50+ langues), liste des résultats (nom, région, pays, alias si pertinent) ; un tap sélectionne et revient immédiatement à la boussole.
   - **Onglet « Carte »** : `Canvas` Compose **Natural Earth 50m** (projection Web Mercator bornée à `±85°`), gestes *pan* + *pinch-to-zoom* (1× à ~250×) + double-tap zoom + boutons accessibles `+` / `−` / recentrer. Villes `cities500` affichées progressivement selon le zoom sans chevauchement d'étiquettes. Marqueur `🕋` sur La Mecque + léger arc géodésique pointillé entre le point choisi et La Mecque. Un tap pose/déplace le repère (affiche en bas la ville géocodée + `🕋 azimut · distance` + bouton « Confirmer »).
4. **Menu déroulant replié par défaut *(décidé par l'utilisateur)*** : `▸ Coordonnées manuelles` (fermé par défaut, discret) contenant deux champs validés `Latitude (−90 à 90)` et `Longitude (−180 à 180)` + bouton « Valider ». Accepte aussi le collage virgule/point.
5. **Action « Effacer la position »** : visible uniquement si une position est actuellement enregistrée ; réinitialise la position et revient à la boussole sans `🕋`.

---

## 10. Localisation (43 locales)

- **Retirer :** `app/src/main/res/values-iw/` (ainsi que tout l'ancien dossier `fastlane/` amont *Compass*, ~49,8 Mo, incluant `iw-IL`).
- **Ajouter (traduction intégrale) :** `app/src/main/res/values-ur/strings.xml` (ourdou, RTL).
- **Conserver & compléter :** `values` (EN) + les 41 autres locales existantes (`ar`, `bg`, `bs`, `cs`, `da`, `de`, `el`, `es`, `et`, `eu`, `fa`, `fi`, `fr`, `gl`, `hi`, `hr`, `hu`, `in`, `it`, `ja`, `ln`, `mk`, `ms`, `nb`, `ne`, `nl`, `pl`, `ps`, `pt`, `pt-rBR`, `ru`, `sr`, `sv`, `ta`, `tr`, `uk`, `uz`, `vi`, `zh`, `zh-rHK`, `zh-rTW`).
  - Traduire toutes les nouvelles chaînes Qibla dans **les 43 locales** (notamment « Définir ma position pour trouver la Qibla », sélecteur de position, carte, coordonnées manuelles repliées, avertissement `< 50 km`, « Vous êtes à la Kaaba », discordance GPS, info-bulle/dialogue `ⓘ` sur le nord géographique et le nord magnétique, nouveau résumé du retour haptique, « Basé sur Compass »).
- **Audit de `true_north` dans les 43 locales *(décidé par l'utilisateur)* :** vérifier chaque `strings.xml` pour utiliser l'expression courante et naturelle désignant le nord géographique (ex. FR `Nord géographique`, EN `True North`, AR `الشمال الجغرافي`, FA `شمال جغرافیایی`, UR `جغرافیائی شمال`, PS `جغرافیایي شمال`, HI `भौगोलिक उत्तर`, ES/PT `Norte geográfico`, IT `Nord geografico`, DE `Geografischer Norden`, TR `Coğrafi kuzey`, RU `Географический север`, NL `Geografisch noorden`, PL `Północ geograficzna`, ID `Utara geografis`, MS `Utara geografi`, etc.).
- **RTL (`ar`, `fa`, `ur`, `ps`) :** l'UI Compose s'inverse naturellement ; `CompassStrip` reste forcé en LTR pour la règle physique.

---

## 11. Signature APK, Git & livraison

1. **Keystore de signature local (géré automatiquement) :**
   - Générer un keystore PKCS12 via `keytool` (Temurin JDK 21) **en dehors du dépôt Git** : `<out-of-repo-dir>/qibla-release.jks` + configuration locale `keystore.properties` (explicitement ajoutée au `.gitignore`).
   - `app/build.gradle.kts` charge `signingConfigs.release` depuis les variables d'environnement (`KEYSTORE_*`) ou `keystore.properties` si présent.
   - Rappeler clairement à l'utilisateur l'emplacement et l'importance de sauvegarder `qibla-release.jks` + mots de passe pour les futures mises à jour Android.
2. **Dépôt Git local :**
   - Initialiser Git dans `<workspace>/Compass-2.3.1` (branche `main`), exclure keystores, dumps bruts et fichiers de build dans `.gitignore`.
   - Commits propres et progressifs tout au long de l'implémentation.
3. **Phase test avant publication :**
   - Construire et vérifier l'APK release signé (`app-release.apk`), vérifier l'absence de permission `INTERNET`, la signature (`apksigner verify`), la taille finale (~12 Mo), tous les tests unitaires, `spotlessCheck`, `lint`, et les rendus visuels Compose Preview (Android CLI).
   - Remettre l'APK release à l'utilisateur pour test sur son téléphone.
4. **Publication GitHub (après validation de l'utilisateur) :**
   - Créer le dépôt `https://github.com/MasticShell/Qibla` (via `gh`), pousser `main`, créer le tag annoté `v1.0.0` et la GitHub Release associée.

---

## 12. Stratégie de vérification

- **Tests unitaires JVM (`./gradlew test`) :**
  - `QiblaCalculatorTest` : villes de référence (Paris, Lyon, New York, Tokyo, Sydney, Jakarta, Djeddah), `< 100 m` (Kaaba), antipode, signe de déclinaison (`+20°`, `-15°`, `0°`), invariance de l'écart d'alignement entre nord vrai et nord magnétique.
  - `TextNormalizerTest` : accents latins, harakat arabes/persans/ourdous, unification `أ/إ/آ/ا` et `ی/ي` et `ک/ك`, **préservation des voyelles hindi/devanagari**, `ß → ss`, tirets/apostrophes.
  - `GeoRepositoryTest` : format binaire round-trip, classement de recherche (exact > préfixe > début de mot > sous-chaîne), alias multilingues, géocodage inverse (`≤ 3 km`, `3–100 km`, `> 100 km`).
  - `GpsDriftDetectorTest` : `9,9 km` (concordant) vs `10,0 km` (discordant), `≥ 1,0°` près de La Mecque même à `< 10 km`, filtrage des fixes à `accuracy` trop faible (`distance ≤ accuracy × 1,5` ou incertitude angulaire `≥ 0,5°`).
  - `QiblaAlignmentHapticsTest` : entrée à `±2°`, jitter `1,9° ↔ 2,1°` sans répétition, réarmement à `> 4°`, réactivation silencieuse.
  - Mise à jour de `CompassViewModelTest`, `AppViewModelTest`, `LocationProviderSelectorTest`.
- **Vérification visuelle (`compose-preview`) :**
  - `CompassScreen` : vide, position OK, discordance orange + `[↻]`, aligné vert, `< 50 km` La Mecque, mode visée (`🕋` visible + `◀ 🕋` hors champ), paysage compact 2 colonnes, RTL (`ar` / `ur`).
  - `SettingsScreen` : ligne `Nord géographique` + pastille `ⓘ` (état disponible et état orange sans position), section *À propos*.
  - `LocationPickerScreen` : onglet recherche, onglet carte (monde + zoom Europe/Moyen-Orient), menu coordonnées manuelles déplié.
  - Icône de lancement (normale + monochrome).
- **Contrôles build :** `./gradlew spotlessCheck lint test check assembleRelease` + inspection manifeste fusionné (0 `INTERNET`) + `apksigner verify` + taille APK mesurée.

---

## 13. Points laissés à l'implémenteur

- Découpage interne exact des sous-packages sous `com.masticshell.android.qibla`.
- Seuils de population par niveau de zoom et boîtes anti-collision d'étiquettes sur la carte vectorielle (ajustés via previews).
- Chemins vectoriels exacts (`pathData`) de l'icône adaptative Kaaba (ajustés via previews).
- Durées/courbes fines d'animation (rotation de `[↻]`, transition de couleur vert/orange, arc géodésique sur la carte) alignées sur `MaterialTheme.motionScheme`.
- Détails mineurs de `contentDescription` d'accessibilité.

