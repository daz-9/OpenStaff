# F-Droid Submission Guide

OpenStaff is GPL-3.0-only, 100% FOSS dependencies (no Play Services, no trackers, no ads, no `INTERNET` or `RECORD_AUDIO` permissions), bundles `Bravura.otf` alongside `OFL.txt` and MIT synth assets (`pf_salamander.bin`, `mda_piano.pcm`, `mda_epiano.pcm`) alongside `app/src/main/assets/synth/LICENSES.txt`, strips AGP's `dependenciesInfo` block in release APKs, and ships Fastlane metadata under `fastlane/metadata/android/en-US/`.

## Draft `fdroiddata` Recipe

Save as `metadata/dev.daz.pianotrainer.yml` in a fork of `https://gitlab.com/fdroid/fdroiddata`:

```yaml
Categories:
  - Multimedia
  - Education
License: GPL-3.0-only
AuthorName: daz-9
SourceCode: https://github.com/daz-9/OpenStaff
IssueTracker: https://github.com/daz-9/OpenStaff/issues
Changelog: https://github.com/daz-9/OpenStaff/releases

AutoName: OpenStaff

RepoType: git
Repo: https://github.com/daz-9/OpenStaff.git

Builds:
  - versionName: 0.12.0
    versionCode: 24
    commit: v0.12.0
    subdir: app
    gradle:
      - yes

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$
CurrentVersion: 0.12.0
CurrentVersionCode: 24
```

## Notes Before Opening the Merge Request
- **Release tag:** `v0.12.0` (`versionCode = 24`) includes `dependenciesInfo { includeInApk = false; includeInBundle = false }` and `fastlane/metadata/android/en-US/`. Keep `versionName`, `versionCode`, `commit`, `CurrentVersion`, and `CurrentVersionCode` in sync on future releases.
- **SDK / AGP / Gradle compatibility:** Verify the F-Droid buildserver supports the repo's `compileSdk = 37`, AGP `9.1.0`, and committed Gradle wrapper (`9.3.1` in `gradle/wrapper/gradle-wrapper.properties`).
- **Signing:** F-Droid builds from source and signs APKs with F-Droid's release key automatically.
- **Local check (optional):** `fdroid lint dev.daz.pianotrainer` and `fdroid build -v -l dev.daz.pianotrainer`.
