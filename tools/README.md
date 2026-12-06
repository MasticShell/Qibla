# Offline Geographic Data Generator

This directory contains `GeoDataGenerator.java`, a zero-dependency standalone JDK 21+ tool that builds Qibla's three offline gzip-compressed binary assets in `app/src/main/assets/` directly from official open datasets.

## Upstream Sources (Snapshot: 2026-12-05)

| File                               | Source URL                                                                                                       | License       | Input SHA-256                                                      |
|:-----------------------------------|:-----------------------------------------------------------------------------------------------------------------|:--------------|:-------------------------------------------------------------------|
| `cities500.zip`                    | `https://download.geonames.org/export/dump/cities500.zip`                                                        | CC BY 4.0     | `fd3ba9a56760a44244eac00a8be42a833e595a654894880e62b77064a82a6e3d` |
| `admin1CodesASCII.txt`             | `https://download.geonames.org/export/dump/admin1CodesASCII.txt`                                                 | CC BY 4.0     | `2e4867f5397acb056ea26377601b57af37cb4c81399770225018e9e439e91ad3` |
| `ne_50m_admin_0_countries.geojson` | `https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_50m_admin_0_countries.geojson` | Public Domain | `3e458fc036ad0a66411f2c1e6cac49c5d7bfb81cb1123bc513b22511a2b7fdeb` |

## Generated Assets

| Asset                                     | Contents                                                                                                                             |                  Size | SHA-256                                                            |
|:------------------------------------------|:-------------------------------------------------------------------------------------------------------------------------------------|----------------------:|:-------------------------------------------------------------------|
| `app/src/main/assets/cities_core.qbin`    | 237,637 settlements (`cities500`), 246 ISO-3166 countries, 3,518 `admin1` regions, sorted by population descending (`QBLC` v1, gzip) | 4,065,359 B (3.88 MB) | `c246ed180d2e922600485c23af48466c2537c88d4692322e770bc29fefafb670` |
| `app/src/main/assets/cities_aliases.qbin` | 890,594 deduplicated normalized multilingual search aliases across 50+ languages (`QBLA` v1, gzip)                                   | 6,110,740 B (5.83 MB) | `98dd1b51c3db26a560d32f5b0b7c1c60bb3b36691a6954247d3d6a6faca80ef8` |
| `app/src/main/assets/world_map_50m.qbin`  | 1,620 exterior country/island rings, 97,794 vertices quantized to 0.001° (~110 m), delta zigzag-varint (`QBLM` v1, gzip)             |   271,242 B (0.26 MB) | `ca5365b829ce4833e5a3ed928665033357fb6feb5f843ebdc18a6077ccc16cb8` |

> Note: The `.qbin` extension (instead of `.bin.gz`) prevents Android's AAPT2 from auto-gunzipping and stripping `.gz` during APK packaging; files are standard gzip streams stored uncompressed in the APK via `noCompress += listOf("qbin")`.

## Regenerating

Download the three upstream files into `tools/downloads/` (gitignored) and run:

```bash
java tools/GeoDataGenerator.java \
  tools/downloads/cities500.zip \
  tools/downloads/admin1CodesASCII.txt \
  tools/downloads/ne_50m_admin_0_countries.geojson \
  app/src/main/assets
```

Note: Normalization rules in `GeoDataGenerator.normalize` must remain strictly identical to `com.masticshell.android.qibla.util.TextNormalizer.normalize`.
