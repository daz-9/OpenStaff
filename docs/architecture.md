# OpenStaff — Architecture & Codebase Map

Concise map of every package, key symbol, data flow, and invariant so future agents and contributors can jump straight to the right file without reading the whole codebase.

---

## 1. End-to-End Data Flows

### Score Import & Rendering Pipeline
```text
File / content:// URI (in-app picker or Android ACTION_VIEW / ACTION_SEND)
  └─ ScoreRepository.importFromUri()  [auto-detects format by ext or magic bytes/ZIP]
       ├─ MidiFileImporter.import()      (.mid / .midi via ktmidi; CC64 pedals; velocity-ramp hairpins)
       ├─ MusicXmlImporter.import()      (.mxl / .musicxml / .xml; measures, ties, slurs, dynamics, wedges, pedals, articulations, repeats/voltas)
       └─ MuseScoreImporter.import()     (.mscz / .mscx; MuseScore 3 & 4 native XML)
            └─ Score (ScoreModels.kt)
                 └─ NotationMapper.prepare(score, trackAssignments, splitPoint)
                      └─ PreparedScore (List<PracticeStep>, List<MeasureInfo>)
                           ├─ PracticeEngine  (wait-for-note state, hand filter, measure loop, held-key protection)
                           └─ SheetMusicView  (4-bar systems, Bravura SMuFL Canvas, MeasureRestPlanner, chord offsets, gestures)
```

### Live MIDI Input & Audio Output Pipeline
```text
Roland FP-10 (BLE-MIDI GATT or USB MIDI)
  └─ MidiConnectionManager
       ├─ Input: openOutputPort(0) -> MidiMessageParser -> SharedFlow<MidiEvent> + StateFlow activeNotes / sustainPedal
       │    └─ PracticeScreen LaunchedEffect(engine, midiManager) -> PracticeSessionCoordinator:
       │         ├─ MidiRecorder.record(event)
       │         ├─ Velocity cutoff check (event.velocity < currentMinHitVelocity -> ignored on sheet)
       │         ├─ PracticeEngine.onNoteOn / onNoteOff
       │         ├─ RhythmTracker.recordHit (in Tempo Guide mode)
       │         └─ PracticeInsightsTracker -> PracticeHistoryRepository
       └─ Output: openInputPort(0) -> sendNoteOn / sendNoteOff / sendAllNotesOff (Out: FP-10)
                  or SimplePianoSynth (AudioTrack 44.1 kHz, 6 modular stereo voices [Salamander default] + Freeverb + woodblock click)
```

---

## 2. Package & File Map (`app/src/main/kotlin/dev/daz/pianotrainer/`)

### Root
- **`MainActivity.kt`** — Single-activity host (`fullUser` landscape/portrait, `configChanges`, `singleTop`). Owns `MidiConnectionManager`, `ScoreRepository`, `ScorePrefsRepository`, `FolderRepository`; handles `ACTION_VIEW` / `ACTION_SEND` / `ACTION_SEND_MULTIPLE` intents and batch multi-file imports; hosts `PianoTrainerTheme`, layered `PredictiveBackHandler`/`BackHandler`, `ScoreLibraryScreen`, `PracticeScreen`, `MidiConnectionSheet`, and `GlobalSettingsSheet`.

### `midi/`
- **`MidiEvent.kt`** — `MidiEvent` sealed hierarchy (`NoteOn`, `NoteOff`, `ControlChange`), `MidiConstants` (BLE-MIDI UUIDs, `noteName`, `isBlackKey`).
- **`MidiMessageParser.kt`** — Pure-Kotlin stateful MIDI 1.0 byte-stream parser (Running Status, Note-On vel 0 → Note-Off, multi-message packets, SysEx & real-time 0xF8–0xFF filtering).
- **`MidiConnectionManager.kt`** — Unified BLE-MIDI (`BluetoothLeScanner` + `openBluetoothDevice`) & USB MIDI (`DeviceCallback`) manager, auto-reconnect, live `activeNotes` / `sustainPedal`, and MIDI output (`openInputPort(0)`, `sendNoteOn/Off`, `sendAllNotesOff`).
- **`MidiRecorder.kt`** — Records live `MidiEvent` streams into Standard MIDI File Type 0 (`yyyy-MM-ddTHH-mm-ssZ_ScoreName.mid`).
- **`MidiRecordingRepository.kt`** — Stores, lists, renames, loads bytes, exports, and deletes saved `.mid` takes in `filesDir/recordings/`.

### `audio/`
- **`SynthPlugin.kt`** — `PianoSynthEngine` / `StereoAudioEffect` contracts, `BypassEffect`, and `SynthRegistry`.
- **`SimplePianoSynth.kt`** — Stereo `AudioTrack` host (`44.1 kHz`), cached asset loader, `PianoVoice` / `InstrumentFamily` enums, `playAuditionChord()`, and `playClick(accent)` woodblock metronome.
- **`PfPartialEngine.kt`** — Pure-Kotlin port of `pfsynth` (`pf_partial.c`, MIT) with bundled 42 KB Salamander Grand patch (default voice).
- **`MdaPianoEngine.kt` & `MdaEPianoEngine.kt`** — Pure-Kotlin ports of `mda Piano` & `mda EPiano` (MIT) with bundled PCM sample assets.
- **`FmEPianoEngine.kt`** — Zero-asset 4-op DX7-style FM electric piano engine.
- **`OrganEngine.kt`** — Zero-asset Cathedral Pipe Organ & 9-drawbar Hammond B3 Tonewheel + rotary engine.
- **`FreeverbEffect.kt`** — Pure-Kotlin public-domain stereo Freeverb room reverb.

### `score/`
- **`ScoreModels.kt`** — Format-agnostic models: `Score`, `ScorePart`, `NoteEvent` (pitch, tick, ms, fingering, tie/slur, staccato/accent/fermata), `TempoMap`, `TimeSigChange`, `KeySigChange`, `DynamicMarking`, `PedalMarking`, `HairpinMarking`, `MeasureBoundary`, `MeasureRepeatInfo`, `HandAssignment`.
- **`MidiFileImporter.kt`** — Parses `.mid`/`.midi` via `ktmidi:0.12.0`, deduplicates time/key sigs across tracks, parses CC 64 pedals, and infers `<`/`>` hairpins from monotonic velocity ramps (`inferHairpinsFromVelocity`).
- **`MusicXmlImporter.kt`** — Parses `.musicxml`/`.xml`/`.mxl` (ZIP): staff assignments, `<backup>`/`<forward>`, chords, exact `MeasureBoundary` (pickup bars), fingerings, ties/slurs, dynamics, pedals, wedges, articulations, repeat barlines & volta endings.
- **`MuseScoreImporter.kt`** — Parses `.mscz` (ZIP) & `.mscx` (MuseScore 3 & 4): exact MIDI pitches, multi-voice measures, pickup `len`, tuplets, fingerings, ties/slurs, dynamics, hairpins, pedals, articulations, repeat barlines & voltas.
- **`NotationModel.kt`** — `NotationMapper` (`prepare`, `spellPitch`, `NoteNamingOptions` / Fixed Do & Movable Do solfège, mid-measure accidental tracking, `chooseClef` cross-staff logic, `computeChordNoteheadOffsets`, `planOctavaShifts`), `NoteDurationClassifier` (incl. triplets), `MeasureRestPlanner` (per-staff gap rests + MuseScore gate snapping), `SystemVerticalLayout` (dynamic row height).
- **`PracticeEngine.kt`** — Non-gamified wait-for-note state machine: step progression, hand filtering (`BOTH`/`RIGHT`/`LEFT`), manual A–B measure loops, written repeat barline (`|: :|`) & `1.`/`2.` volta unrolling (`advanceForPlayback`), held-key protection, jump/reset.
- **`PracticeSessionCoordinator.kt`** — Pure-Kotlin coordinator extracted from `PracticeScreen`: processes live MIDI events (velocity cutoff, duration/sustain tracking, rhythm tracking, insights) and applies visual-only fingering overlays (`applyFingeringOverlays`) without mutating `PracticeEngine`.
- **`ChordDetector.kt`** — Pure-Kotlin live free-play interval and chord detector (root-position tie-breaking, slash inversions, compound intervals).
- **`DrillGenerator.kt`** — Pure-Kotlin generator for scales, arpeggios, and diatonic triad drills (outputs standard `Score`).
- **`AutoFingering.kt`** — Pure-Kotlin DP auto-fingering heuristic for `.mid` files. **Visual-only** via `AutoFingering.overlayFor(score)` so toggling it never resets `PracticeEngine`.
- **`RhythmTracker.kt`** — Tempo-mode onset delta tracker (`RhythmTracker`, `±85 ms` on-time window) and note-duration hold tracker (`DurationTracker`, CC 64 sustain aware, ignores `<60 ms` and `>4×` outliers).
- **`PracticeInsights.kt` & `PracticeHistoryRepository.kt` & `PracticeCoach.kt`** — Tracks per-score mistakes/hesitation, persists `practice_history.json`, and generates offline diagnoses + 1-tap drill prescriptions.
- **`ScoreRepository.kt`** — Manages `filesDir/scores/`, format auto-detection (extension + magic bytes/ZIP peek), `measureCount` metadata, filename prettification (`prettifyScoreTitle`), and non-destructive title overrides.
- **`ScorePrefsRepository.kt`** — SharedPreferences for per-score prefs (track assignments, split point, tempo %, fingering overrides, title overrides, last opened timestamp) and global prefs (`simple_mode`, `show_pedal_in_simple_mode`, `piano_voice`, `theme_mode`, `theme_palette`, `dark_sheet_music`, `note_naming_scheme` / Movable Do options, `min_hit_velocity`, `duration_tracking`, `library_sort`, and sheet-music gesture toggles).
- **`FolderTree.kt` & `FolderRepository.kt`** — Pure-Kotlin virtual nested folder tree + JSON persistence.
- **`SampleScore.kt`** — Built-in public-domain sample scores (*Ode to Joy*, *Minuet in G*, *Prelude in C*, *Für Elise*).

### `ui/`
- **`AppIcons.kt` & `MouseSupport.kt`** — Bundled Material vector icons (zero `material-icons-extended` bloat) and desktop/mouse secondary-click pointer helpers.
- **`AppTheme.kt`** — `ThemeMode` (`SYSTEM`, `DARK`, `LIGHT`), `ThemePalette` (`SLATE`, `SAGE`, `AMBER`, `PLUM`, `DYNAMIC`), and `PianoTrainerTheme`.
- **`ScoreLibraryScreen.kt`**, **`ScoreLibraryCards.kt`**, **`FolderDialogs.kt`**, & **`DrillsDialog.kt`** — Responsive M3E library grid (with drag-and-drop folder moving and multi-file `OpenMultipleDocuments` import), search/sort, card components (`FolderCard`, `ScoreCard`, `BreadcrumbChip`, `MidiStatusPill`), nested folder dialogs, and configurable drill generator dialog.
- **`PracticeScreen.kt`** — Practice screen state (keyed on `scoreId` so renames never reset progress; live `activeNotes`/`sustainPedal` isolated in leaf composables), live MIDI collector delegating to `PracticeSessionCoordinator`, Tempo Guide playback coroutine, audio/MIDI-out routing, and modal sheets/dialogs.
- **`PracticeChrome.kt`** — Responsive UI chrome for `PracticeScreen`: `PracticeTopBar` (segmented `[ ◀ | Repeat | ▶ ]` bar), `PracticeTempoBar` (with one-tap `✕` dismiss), `PracticeBottomReadout` (with live `ChordDetector` readout + `SustainPedalIndicator`), `EditFingeringDialog`, `RenameScoreDialog`, and in-window M3E `QuickPracticeSettingsDialog` overlay (GPU pop-in).
- **`SheetMusicView.kt`**, **`SheetMusicDrawing.kt`**, & **`SheetMusicStyle.kt`** — Responsive stationary grand-staff renderer (`2`/`3`/`4` bars per system, `Bravura.otf` SMuFL, curly brace) split into a GPU-cached static engraving `RenderNode` and a dynamic notes/playhead `RenderNode`, with cached layout maps/rests/grace notes and toggleable gestures.
- **`PianoKeyboardView.kt`** — Interactive 88-key visualizer (`C2`–`C7` octave labels) with velocity coloring & expected-note highlights.
- **`GlobalSettingsSheet.kt`** — Global settings bottom sheet (Minimum Hit Velocity cutoff slider, Note Duration Tracking toggle, Simple Mode Pedal Indicator toggle, Appearance mode, M3E palettes, White/Dark Sheet Paper), shared `SettingSwitchRow`, and `SettingsGearButton`.
- **`PracticeToolsSheet.kt`**, **`TrackAssignmentSheet.kt`**, **`TroubleSpotsSheet.kt`**, **`RecordingsSheet.kt`**, **`MidiConnectionSheet.kt`**, **`VoicePickerSheet.kt`** — Secondary modal bottom sheets.

---

## 3. "Where to Edit" Quick Lookup

| Task | Files to Touch |
|---|---|
| Add a new global setting | `ScorePrefsRepository.kt` → `MainActivity.kt` → `GlobalSettingsSheet.kt` (+ `PracticeScreen.kt` if live) |
| Add a new MusicXML / MuseScore notation element | `ScoreModels.kt` → `MusicXmlImporter.kt` + `MuseScoreImporter.kt` → `SheetMusicView.kt` + unit tests |
| Change sheet-music engraving or layout | `NotationModel.kt` (pure geometry/layout) + `SheetMusicDrawing.kt` (Canvas drawing) + `SheetMusicStyle.kt` (palettes/SMuFL) |
| Change sheet-music tap/press gestures | `SheetMusicView.kt` (`detectTapGestures` in `GrandStaffSystemRow`) + `PracticeScreen.kt` |
| Change wait-for-note / loop / hand rules | `PracticeEngine.kt` + `PracticeEngineTest.kt` |
| Change MIDI parsing or BLE/USB transport | `MidiMessageParser.kt` / `MidiConnectionManager.kt` |
| Change built-in audio synth or metronome | `SimplePianoSynth.kt` + `SimplePianoSynthTest.kt` |
| Add a new file extension / "Open With" type | `AndroidManifest.xml` + `ScoreRepository.kt` (`detectExtension` / `parseBytes`) |
| Bump app version / cut a GitHub Release | `app/build.gradle.kts` (`versionCode`, `versionName`) → commit → `git tag -a vX.Y.Z` → `git push origin vX.Y.Z` |

---

## 4. Critical Invariants & Gotchas

1. **Never rebuild `PracticeEngine` for visual-only toggles:** `AutoFingering` and `fingeringOverrides` are applied as display overlays via `PracticeSessionCoordinator.applyFingeringOverlays(...)` in `PracticeScreen.kt` (`displaySteps`), NOT baked into `PreparedScore`, so toggling them never resets jumps, active Repeat loops, or hand filters.
2. **Use `rememberUpdatedState` inside long-running `LaunchedEffect` loops:** Live settings like `minHitVelocity` (in `LaunchedEffect(engine, midiManager)`) and `tempoPercent` (in Tempo Guide playback and metronome loops) must be read through `rememberUpdatedState` so dragging a slider never restarts the collector or playback coroutine.
3. **Pause playback & silence audio on background:** Both `PracticeScreen` and `RecordingsSheet` observe `ON_PAUSE`/`ON_STOP` via `LifecycleEventObserver` to stop playback and call `SimplePianoSynth.silenceImmediately()` + `sendAllNotesOff()` so backgrounding never leaves notes stuck or loops firing.
4. **Android MIDI port naming is inverted from intuition:** `openOutputPort(0)` reads MIDI *from* the keyboard; `openInputPort(0)` sends MIDI *to* the keyboard's speakers.
5. **Material 3 `1.5.0` APIs & pure M3 chrome (zero deprecation warnings):**
   - Use `rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))` + `LaunchedEffect(Unit) { sheetState.expand() }` (not `rememberModalBottomSheetState`).
   - Use `Slider(state = sliderState, onValueChange = { sliderState.value = it; ... })` with `SliderState(value = ..., trackRange = ...)` (parameter is **`trackRange`**, not `valueRange`).
   - Keep all non-Canvas UI chrome on `MaterialTheme.colorScheme` tokens (no hardcoded dark-hex `Color(0x...)`), using `Switch` for binary toggles and `SingleChoiceSegmentedButtonRow` for mutually exclusive choices.
6. **BLE-MIDI survival across rotation & incoming intents:** `MainActivity` uses `fullUser` orientation with `configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"` and `launchMode="singleTop"`.
7. **Side-by-side Debug & Release installs:** `buildTypes.debug` sets `applicationIdSuffix = ".debug"` with `OpenStaff Debug` label (`src/debug/res/values/strings.xml`, signed with `ANDROID_DEBUG_KEYSTORE_B64`), while Release uses `dev.daz.pianotrainer` signed with `ANDROID_RELEASE_*`. Always update each in place with `pm install -r` (never `pm uninstall`) so user imports, folders, takes, and prefs survive upgrades.
8. **Tests & CI (`verify` → gated `release`):** 18 JUnit4 unit test suites under `app/src/test/` plus Compose `androidTest` suites under `app/src/androidTest/` (`dev.daz.pianotrainer.debug.test`). Every push runs `verify` (`./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon` + JUnit summary); `v*` tags / manual dispatch run gated `release` (`:app:lintRelease :app:assembleRelease` + `apksigner verify` + `SHA256SUMS.txt`).
