# MIDI tempo tracks

Chronal can import tempo maps from Standard MIDI Files (`.mid` or `.midi`) and
export its tempo tracks as Type 1 `.mid` files. This is **tempo-map interchange**,
not MIDI instrument playback or a full DAW project converter.

## Import a DAW tempo map into Chronal

1. In your DAW, export a Standard MIDI File with the **tempo map and time
   signatures included**. Select the full song/arrangement, starting at bar 1.
   Exporting a single clip does not necessarily include the song's tempo map.
2. Make sure a MIDI region, track, or end-of-track time spans the entire song,
   including any final bars after the last tempo change. Chronal uses the longest
   MIDI track's end time as the arrangement's duration.
3. Transfer the file to your Android device or a location available in its file
   picker.
4. Open **Track → Import MIDI** and select the file.
5. Chronal creates a **new track** and opens its player. Read any import notices,
   then press **Start**, edit its sections, or enable **Loop sections** for practice.

Existing tracks are not replaced. Imported tracks start with count-in disabled,
zero BPM adjustment, the default sound and first-beat accents. MIDI notes,
controllers and instrument assignments are ignored.

### Supported files

- Standard MIDI File Types **0 and 1**, using musical **PPQ** timing.
- Constant tempos and step changes at **bar boundaries**.
- Meters with numerators **1–32** and denominators **2, 4, 8 or 16**, using the
  standard MIDI mapping of eight notated 32nd notes per MIDI quarter note.
- **1–1000 BPM in the meter's denominator note value**, subject to MIDI's tempo
  encoding range.
- Tempo and meter events are collected from all MIDI tracks. At the same tick,
  the last event of each kind in file/track order wins.

Chronal uses the MIDI defaults of **120 quarter notes per minute** and **4/4**
when these are not specified at the beginning. An import notice identifies each
default used. A file containing only notes cannot reconstruct a tempo map that
the exporting DAW omitted.

### Why BPM may look different

MIDI tempo is always expressed in **quarter notes per minute**. Chronal's tempo
sections use the time signature's **denominator note value**. Conversion preserves
the playback timing:

| DAW/MIDI quarter-note BPM | Meter | Chronal BPM |
| --- | --- | --- |
| 120 | 4/4 | 120 |
| 120 | 6/8 | 240 |
| 120 | 3/2 | 60 |

Chronal BPM = MIDI quarter-note BPM × denominator ÷ 4. Export applies the inverse.

## Export Chronal to a DAW

1. Open a saved track under **Track**.
2. Tap **Export MIDI**.
3. For Ableton Live, enable **Include Ableton Live guide note**. Leave it off for
   applications that can read a tempo-only MIDI file.
4. Tap **Export**, choose a destination and save the `.mid` file.
5. Open/import it in your DAW **at the beginning of the arrangement**, enabling
   the option to import its tempo and time signature map. Test in a new project
   first; importing a map may replace the receiving project's current tempo map.

Exports contain the **entire track once**, not just the selected practice loop.
The current BPM adjustment is baked into the exported tempos, matching playback
(including the playback minimum of 1 BPM, where representable in MIDI). The
practice count-in is not added. The MIDI file includes tempo events, time
signatures, generic `Section 1`, `Section 2`, … markers and a timed end-of-track.
Marker support in the receiving DAW varies. Section names from a source MIDI
file are not retained by Chronal.

### DAW notes

- **Logic Pro:** supports Type 0/1 MIDI import/export. Opening a MIDI file as a new
  project imports its global tempo information; importing into an existing
  project depends on the import workflow/options.
- **Cubase/Nuendo:** use **MIDI File** export with tempo-track information, not
  Steinberg's separate `.smt` tempo-track format.
- **REAPER:** use **Export project MIDI** with the tempo/time signature map
  included, rather than only exporting one MIDI item.
- **Ableton Live:** can import MIDI tempo maps in **Arrangement View**; accept
  the prompt to import tempo/time signature data. Live requires MIDI notes
  spanning the map, so enable Chronal's guide-note option. It adds a separate
  track containing one very low-velocity, sustained middle-C note. **Mute or
  delete that track in your DAW**; it is not guaranteed to be silent. Live's
  standard MIDI clip export does **not** export its arrangement tempo map, so
  Live → Chronal requires an additional external extraction/conversion workflow.

Exact menus and options vary by DAW version. These workflows are based on the
vendor documentation; individual DAW versions have not all been tested with
Chronal.

## Limitations and safeguards

- **No tempo ramps or mid-bar changes:** Chronal currently represents whole-bar,
  constant-tempo sections. If an actual tempo/meter change falls inside a bar,
  import is rejected with an explanation, rather than silently quantizing it.
  DAW ramps are usually exported as many small tempo steps and will generally
  be rejected. Simplify a copy to bar-aligned step changes in the source DAW.
- **Partial last bar:** only the final partial bar is padded to the next complete
  bar, and an import notice tells you this happened. No earlier changes are moved.
- **Duration matters:** a tempo-only file whose end-of-track time is zero is
  rejected. A file ending at its last tempo event cannot communicate how long
  the last tempo should continue; export a region covering those final bars.
- **Not all Chronal settings fit MIDI:** sound packs, accents, count-in settings,
  practice loops and the original unadjusted BPM/offset split are not preserved.
  Use Chronal's JSON backup for complete app settings, not MIDI.
- **Precision:** MIDI stores integer microseconds per quarter note. Fractional
  BPM values may have a very small rounding difference after a round trip.
- **Very slow tempos:** MIDI's maximum tempo value limits the minimum to about
  **3.58 quarter notes per minute**. An unrepresentable export is rejected.
- **Unsupported formats:** Type 2 patterns, SMPTE timing, native DAW project
  files, `.smt`, MusicXML and live MIDI clock are not supported.
- **Size limits:** 16 MiB input, 256 MIDI tracks, 250,000 MIDI events, 2,048
  generated Chronal sections and 100,000 metronome beats. Long sections are split
  into blocks of at most 999 bars so they remain editable. Export also enforces
  the section and metronome-beat limits.
- **File access:** cancelling a picker does nothing. If Android terminates the
  app during an export, retry the export. A write failure may leave an incomplete
  file at the chosen destination; do not use that file.

## References

- [Logic Pro: Standard MIDI files](https://support.apple.com/en-ca/guide/logicpro/lgcpdf6a3851/mac)
- [Cubase: Exporting MIDI tracks](https://www.steinberg.help/r/cubase-pro/16.0/en/cubase_nuendo/topics/track_handling/track_handling_exporting_midi_tracks_as_standard_midi_file_t.html)
- [REAPER User Guide](https://www.reaper.fm/userguide.php)
- [Ableton: Importing a tempo map](https://help.ableton.com/hc/en-us/articles/360003387979-Importing-a-tempo-map)
