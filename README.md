# OpenStaff

A non-gamified, Kotlin-first Android piano learning app focused on **Bluetooth LE MIDI** (with **USB MIDI** support), designed and tested with a **Roland FP-10** and a **Samsung Galaxy Tab S9 FE+ (SM-X610)**.

> **Note:** This app is designed for **tablets** (landscape & portrait, tested on `2560×1600`) and has **not** been tested on phones.

| Full Practice View | Simple Mode (Sheet Only) |
|---|---|
| ![Full Practice View](docs/screenshots/practice-full.png) | ![Simple Mode](docs/screenshots/practice-simple.png) |

![Score Library](docs/screenshots/score-library.png)

- **MIDI only** — no microphone/audio input listening (`RECORD_AUDIO` is never requested).
- **No gamification** — calm, honest, distraction-free practice.
- **No falling-note bars** — stationary white-paper (or optional dark-paper) grand-staff sheet music (`Bravura` SMuFL) with live right/wrong MIDI feedback.
- **Primary transport:** Bluetooth LE MIDI (secondary: USB MIDI), with `configChanges` handling so rotating between landscape and portrait never drops your BLE connection.

## Highlights
- **Sheet-Music Practice:** Grand staff with curly brace, rhythmic beat spacing, proportional & wide-meter (`12/8`, `9/8`, `6/4`) layout, density-aware system breaking, accidental-aware clearance & chord staggering, per-staff rest planning, pickup/anacrusis measures, beaming, triplets, mid-measure accidentals, `8va`/`8vb` brackets, ties/slurs, dynamics, hairpins (`<`/`>` from MusicXML/MuseScore or inferred from MIDI velocity ramps), dedicated collision-free sustain pedal lane (`Ped.`/`*`), DP auto-fingering for `.mid`, and long-press fingering overrides (`1`–`5`).
- **Practice Tools:** Wait-for-note mode with configurable Chord Timing Window (`Off`–`500 ms`) and key-signature-accurate mistake accidentals & note names, written repeat barline (`|: :|`) & volta (`1.`, `2.`) unrolling, toggleable note-duration tracking (CC 64 sustain aware), minimum hit velocity cutoff, Simple Mode (sheet only, with optional `Ped.` indicator), Dark Sheet mode, segmented `[ ◀ | Repeat | ▶ ]` bar navigation, top-bar Reset button (tap = bar/loop start, double-tap = beginning), & multi-bar Repeat loops, hand separation (Both / Right / Left + split point), dismissible Tempo Guide bar (`25%`–`120%` live tempo slider, woodblock click, millisecond timing/hold readouts), direct top-bar Play/Stop, and automatic pause/silence when backgrounded.
- **Sheet-Music Gestures** *(individually toggleable in Global Settings)*:
  - **Single tap** on a measure — instant 0 ms jump directly to that bar (or select start/end bars while in Repeat mode)
  - **Two-finger tap** anywhere on the sheet — open **Quick Settings** (in-window M3E overlay: hands, tempo, play, simple mode, dark sheet, auto-finger, repeat, reset)
  - **Long press** on empty paper — open **Quick Settings** (desktop right-click supported too)
  - **Long press** on any note — edit or clear its fingering (`1`–`5`)
- **Built-in Audio & MIDI Out:** Categorized Instrument Voice modal (`VoicePickerSheet`) with 6 pure-Kotlin stereo synth engines (**Acoustic Piano:** pfsynth Salamander *(default)*, MDA Piano; **Electric Piano:** Rhodes EP `mda EPiano`, DX7 FM EP; **Organ:** Cathedral Pipe Organ, 9-drawbar Tonewheel B3 + rotary) with **Freeverb** room reverb toggle, one-tap chord audition, and Android **AudioFocus** handling, plus direct MIDI output back to the FP-10 (`Out: FP-10`).
- **Themes & Appearance:** Pure Material 3 Expressive (`M3E`) chrome across all screens, sheets, and dialogs with **System / Dark / Light** modes, 5 color palettes (`Slate`, `Sage`, `Amber`, `Plum`, and Android 12+ `Dynamic` Material You), **Anglo / Fixed Do / Movable Do** note naming (with animated minor tonic & solfège accidental options), plus an independent Dark Sheet toggle, all accessed via the **Settings gear icon**.
- **Library, Formats & Recordings:** M3E score library with uniform tonal cards (time sig, key, BPM, bar count, note count), 4 built-in public-domain samples (*Ode to Joy*, *Minuet in G*, *Prelude in C*, *Für Elise*), filename cleanup, search, sorting (`Recent` / `Title` / `BPM` / `Key`), nested folders, non-destructive score rename, **multi-file import** of **`.mid`/`.midi`**, **MusicXML (`.musicxml`/`.xml`/`.mxl`)**, and **MuseScore 2/3/4 (`.mscz`/`.mscx`)**, Android **"Open with OpenStaff"** & multi-file Share integration, SMF Type 0 recording/playback/export, and persistent Practice Insights (incl. chord-spread / RH–LH sync timing & cross-piece summary) + offline Practice Coach.

See [AGENTS.md](AGENTS.md) for architecture, device facts, Roland FP-10 BLE-MIDI notes, and engineering rules.
See [docs/architecture.md](docs/architecture.md) for the complete file-by-file codebase map, data flows, and invariants.
See [docs/roadmap.md](docs/roadmap.md) for the full implemented feature list and remaining roadmap.
See [docs/file-formats.md](docs/file-formats.md) for supported MIDI, MusicXML, and MuseScore formats.
See [docs/fdroid.md](docs/fdroid.md) for F-Droid packaging notes.

## License
- App source code: **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
- Bundled `Bravura.otf` music font: **SIL Open Font License 1.1** (Copyright © Steinberg Media Technologies GmbH) — see [OFL.txt](app/src/main/assets/fonts/OFL.txt).
- Bundled synth ports & data (`app/src/main/assets/synth/`): **mda Piano** & **mda EPiano** (MIT, Paul Kellett / M.I. Hollemans), **pfsynth** Salamander patch (MIT, John O'Laughlin), and **Freeverb** (Public Domain) — see [LICENSES.txt](app/src/main/assets/synth/LICENSES.txt).
- Key dependencies: `dev.atsushieno:ktmidi` (MIT), AndroidX / Jetpack Compose / Material 3 / Kotlin Coroutines (Apache 2.0).
