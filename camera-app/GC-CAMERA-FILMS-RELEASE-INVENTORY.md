# Release inventory — personal-use candidate

This is a source inventory, not a legal, reproducibility or firmware security certification.

| Component | Source/pin | Existing notice |
|---|---|---|
| GC Camera / Gallery / common / gccore | GalaxyCameraRevived; GC Films fork at current Git commit | Repository `LICENSES/GPL-3.0-or-later.txt` and existing notices |
| libjpeg-turbo | Vendored `third_party/libjpeg-turbo` | `LICENSE.md` in vendor tree |
| G'MIC/Pat David film look data | Packed film_luts assets; sources in `tools/film_luts.tsv` and asset NOTICE | `CC-BY-SA-4.0.txt`; source credits in NOTICE |
| Film-LUTs | As identified in asset NOTICE | `FILM-LUTS-MIT.txt` |
| Independently authored approximations | `tools/film_models.py` | GC Camera Films source and asset NOTICE |
| spektrafilm-derived M-Film tables | Pinned input hashes in `tools/spectral_sources.sha256`; adapted with `tools/adapt_spectral_luts.py` | `SPEKTRAFILM_LICENSE.txt`, upstream and GC adaptation changelogs, asset NOTICE |
| Android app dependencies | AGP 9.4.1; appcompat 1.7.1; preference 1.2.1; material 1.12.0; exifinterface 1.3.6; JUnit 4.13.2 (test) | Direct versions in `gradle/libs.versions.toml`; transitive license/dependency inventory not yet independently verified |
| Build tools | Gradle wrapper 9.8.1, compile SDK 37, NDK 30.0.16248370, CMake 4.1.2; Java source/target 17 | Existing wrapper/build files; downloads and transitive resolution not source-hash-locked |

Source/asset licenses are retained where already shipped. See `app/src/main/assets/film_luts/NOTICE.txt` for exact credits and distinctions between original G'MIC finished-photo looks, independent artistic approximations and adapted spectral tables. The app does not claim endorsement or measurement of film stocks. No external source is newly imported in this candidate.

Personal-use APK stays in the established filmTrial package and local-debug signing process. Keep a private copy of the matching signing key and known-good APK; do not distribute debug keys. A public release needs a separate review of license obligations and complete transitive dependencies, source/asset provenance, signing/update/migration, privacy, build hashes, known platform security issues, full hardware acceptance and backup/restore before distribution. No binary, new firmware, or public GitHub Release is created here.
