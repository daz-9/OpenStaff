# OpenStaff — Documentation & Roadmap

Non-gamified, Kotlin-first, MIDI-only (BLE-MIDI primary + USB MIDI), tested on **Roland FP-10** and **Samsung Galaxy Tab S9 FE+ (SM-X610, `2560×1600 @ 60 Hz`)**.

> See [docs/architecture.md](architecture.md) for the full file-by-file codebase map and invariants.

---

## Implemented Features (through `v0.10.0`)

### MIDI Transport, Input & Hardware
- **BLE-MIDI & USB MIDI** (`MidiConnectionManager`) — in-app BLE-MIDI scanner/connector with auto-reconnect, USB MIDI hot-plug, Running Status, Note-On velocity `0` as Note-Off, CC 64 sustain pedal, system real-time filtering, raw MIDI debug log, and `fullUser` + `configChanges` orientation handling so rotating between landscape and portrait never drops BLE.
- **Minimum Hit Velocity Cutoff** (`GlobalSettingsSheet`) — configurable `1`–`64` slider to ignore accidental light key brushes on weighted keyboards.
- **MIDI Output to Piano** — `openInputPort(0)` sends live Note-On/Off + All Notes Off (CC 123 / CC 64 = 0) so both Tempo Guide and saved Takes can play through the **FP-10 speakers** (`Out: FP-10`) or the tablet (`Out: Tablet`).
- **Live 88-key Visualizer** (`PianoKeyboardView`) — velocity-colored active keys, `C2`–`C7` octave labels, and `Ped.` sustain indicator.

### Score Library, Formats & Organization
- **M3E Score Library** (`ScoreLibraryScreen` / `ScoreLibraryCards`) with responsive landscape & portrait layout, uniform tonal cards (`FlowRow` metadata chips: time sig, key, BPM, bar count, note count), 4 built-in public-domain samples (*Ode to Joy*, *Minuet in G*, *Prelude in C*, *Für Elise*), filename cleanup, search, sorting (`Recent` / `Title` / `BPM` / `Key`), nested virtual folders (`FolderTree` / `FolderRepository`), **long-press drag-and-drop moving** of scores into folders, **multi-file import** (`OpenMultipleDocuments`), and non-destructive score rename (`Title ✎`, preserving live play progress).
- **Importers** — Standard MIDI Files (`.mid`/`.midi`), MusicXML (`.musicxml`/`.xml`), compressed MusicXML (`.mxl`), and direct **MuseScore (`.mscz`/`.mscx`, v2, v3 & v4)** with magic-byte/ZIP auto-detection.
- **Android "Open With" & Share Integration** — `ACTION_VIEW` + `ACTION_SEND` + `ACTION_SEND_MULTIPLE` (`singleTop`) opens single files directly into practice and batch-imports multiple shared files.
- **Track & Hand Assignment** (`TrackAssignmentSheet`) — Right Hand, Left Hand, Both (with split point), or Mute.

### Sheet-Music Rendering & Engraving
- **Stationary white-paper (or optional dark-paper) grand staff** (`SheetMusicView`, `Bravura.otf` SMuFL, curly brace) with responsive `2`/`3`/`4` bars per system across portrait & landscape (`FLAG_KEEP_SCREEN_ON`), wide-meter (`12/8`, `9/8`, `6/4`) spacing, density-aware system breaking, accidental-aware clearance & chord staggering, dedicated bottom pedal lane, dual-`RenderNode` static/dynamic layer caching, and precomputed layout maps/rests for fluid 60–90 fps playback and scrolling.
- **Rhythmic beat spacing, per-staff rest planning (`MeasureRestPlanner`), & pickup/anacrusis measures** (`MeasureBoundary`), plus empty-measure preservation.
- **Dynamic staff layout & cross-staff cleffing** (`NotationMapper.chooseClef`, `SystemVerticalLayout.compute`), **second-interval chord notehead offsetting** (`computeChordNoteheadOffsets`), and automatic **`8va` / `8vb`** octave brackets.
- **Eighth/sixteenth beaming & triplet detection** (`3` numerals), mid-measure accidental tracking + natural signs, mid-piece key/time signature changes.
- **Expressive markings** — ties, slurs, dynamics, **staccato dots, accents (`>`), fermatas (`𝄐`)**, **multi-voice per-voice stem directions, cue-sized slashed grace notes, trill (`tr`) & mordent ornaments**, **hairpin wedges** (`<`/`>` from MusicXML/MuseScore or inferred from MIDI velocity ramps), collision-free **sustain pedal markings** (`Ped.`/`*`), and **repeat barlines (`|: :|`) + volta ending brackets (`1.`, `2.`)**.
- **Fingering** — MusicXML & MuseScore fingerings, visual-only DP **Auto-Fingering** overlay for `.mid`, and **long-press any note** to edit/clear `1`–`5` overrides persisted per score.

### Practice Engine, Gestures, Audio & Themes
- **Wait-for-note verification** with held-key protection, configurable **Chord Timing Window (`Off`–`500 ms`)**, **key-signature-accurate mistake accidentals & note names**, **written repeat barline (`|: :|`) & volta (`1.`, `2.`) unrolling** in both Wait-for-Note and Tempo Guide, toggleable **Note Duration Tracking** (respecting CC 64 sustain pedal), Simple Mode (sheet only, with optional `Ped.` indicator), segmented `[ ◀ | Repeat | ▶ ]` bar navigation, top-bar **Reset** button (tap = bar/loop start, double-tap = beginning), & multi-bar manual Repeat loops, dismissible Tempo Guide bar (`25%`–`120%` smooth live tempo slider, visual beat pulse, woodblock **Click**, `RhythmTracker` timing readout), direct top-bar **Play / ■ Stop**, and automatic pause/silence on background.
- **Settings Gear Icon (`SettingsGearButton`)** — Material `Settings` vector icon opening **Global Settings** (`GlobalSettingsSheet`) from the Score Library top bar, Score Viewer top bar, and Quick Settings header.
- **Sheet-Music Gestures** *(individually toggleable in Global Settings)* — **Single tap** = instant 0 ms jump to measure (or pick loop bars), **Two-finger tap** (fires on first finger lift) / **Long press empty paper** = in-window M3E **Quick Settings** overlay (GPU pop-in, 2×3 toggle grid, hand switch preserves play progress), **Long press note** = edit note fingering.
- **Modular stereo offline synth & voice modal** (`SimplePianoSynth`, `SynthPlugin`, `FreeverbEffect`, `VoicePickerSheet`) — 6 pure-Kotlin stereo voices grouped by family (**Acoustic Piano:** `Salamander` default via `pfsynth`, `MDA Piano`; **Electric Piano:** `Rhodes EP` via `mda EPiano`, `DX7 FM EP`; **Organ:** `Pipe Organ`, `Tonewheel B3`), Freeverb room reverb toggle, one-tap chord audition, and Android **AudioFocus** handling (`AUDIOFOCUS_GAIN` / ducking / pause on loss).
- **Pure Material 3 Expressive Chrome & Themes** (`AppTheme`, `GlobalSettingsSheet`) — every non-Canvas screen, sheet, dialog, and control uses `MaterialTheme.colorScheme` tokens (`Switch` + `SingleChoiceSegmentedButtonRow`) across `System` / `Dark` / `Light` modes, 5 M3E palettes (`Slate`, `Sage`, `Amber`, `Plum`, Android 12+ `Dynamic`), plus independent White/Dark Sheet Paper toggle.
- **Note Naming & Solfège** (`NotationModel`, `GlobalSettingsSheet`) — `Anglo` (`C/D/E`), `Fixed Do`, and `Movable Do` (with M3E-animated **Minor Key Tonic** `La-based`/`Do-based` and **Solfège Accidentals** `# / b` vs `Di / Me` controls) applied consistently across practice readouts, chord detector, drill titles, insights, and coach.
- **Gated CI & Side-by-Side Builds** — `verify` job runs 18 unit test suites, publishes a JUnit summary, uploads Debug & AndroidTest APKs, and updates the rolling `nightly` pre-release (`dev.daz.pianotrainer.debug`, `OpenStaff Debug`); `v*` tags run gated `release` (`:app:lintRelease`, signed R8 Release APK, `apksigner verify`, `SHA256SUMS.txt`, and GitHub Release).
- **MIDI Recording & Takes** (`RecordingsSheet`) — record SMF Type 0 takes (`yyyy-MM-ddTHH-mm-ssZ_ScoreName.mid`), rename, export, delete, and preview with synced keyboard + Tablet/FP-10 audio.
- **Live free-play chord & interval detector** (`ChordDetector` in `PracticeBottomReadout`) — quiet real-time readout with root-position tie-breaking and slash inversions.
- **Scales, arpeggios & diatonic triad drills** (`DrillGenerator` + `DrillsDialog`) — configurable root, mode, octave range, and hands (RH / LH / Both).
- **Practice Insights & Offline Coach** (`PracticeInsights`, `PracticeHistoryRepository`, `PracticeCoach`, `TroubleSpotsSheet`) — includes **chord-spread & RH–LH sync timing (`ms`)** and an **Across All Pieces** cross-piece summary.

---

## Remaining Roadmap

1. **Real SoundFont (`.sf2`) playback & optional BYO-key LLM tips** — low priority.
2. **Compose UI / instrumentation tests** — optional polish.
