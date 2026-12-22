<img src="metadata/en-US/images/featureGraphic.png" alt="Chronal logo">

# Chronal

Chronal is a metronome app for Android made for beginner and advanced musicians.

This is a personal fork of [Chronal by cognitivity](https://github.com/cognitivitydev/Chronal). It drops the instrument tuner and focuses purely on the metronome, with new practice tooling: tempo tracks, section loops, MIDI tempo-map interchange, a practice timer, and backups.

## Features

### Metronome
* Beat visualization
* Two synchronized metronomes for polyrhythms
* Conductor mode
* Notation editor for creating custom rhythms
* Fullscreen mode for easy peripheral viewing
* Seven custom sound packs (with more to come!)
* Play audio files with custom tempos
* Set the tempo directly with the Tap tempo button
* Real-time BPM detection from the microphone

### Tempo tracks
* Program tempo and meter changes section by section, with per-section sound and accents
* Speed a track up or slow it down with a BPM offset, for graded practice
* Loop a selected range of sections
* Count-in before playback starts, with its own optional sound
* Import and export MIDI tempo maps, including from/to DAWs ([usage and limitations](docs/MIDI.md))

### Practice tools
* Practice timer that stops the metronome when time is up
* Backup all settings, presets and tempo tracks to a file, or restore them from one

### Playback
* Keeps playing in the background, with lock screen controls for start/stop and tempo

## Differences from upstream

* Removed the tuner and its home screen widget
* Removed practice reminders
* Disabled all vibrations
* Added tap tempo, tempo tracks with section loops, MIDI import/export, the practice timer, backups and lock screen playback controls

## Screenshots

<p>
  <img src="metadata/en-US/images/phoneScreenshots/1.png" alt="See every beat, play every rhythm" height="288px"><img src="metadata/en-US/images/phoneScreenshots/3.png" alt="Play and perform with no ads" height="288px"><img src="metadata/en-US/images/phoneScreenshots/4.png" alt="Advanced built-in notation editor" height="288px">
  <br />
  <img src="metadata/en-US/images/phoneScreenshots/5.png" alt="Create any complex rhythm" height="288px"><img src="metadata/en-US/images/phoneScreenshots/6.png" alt="Live tempo from your microphone" height="288px">
</p>

## Building

Requires the Android SDK (API 36) and a JDK. Then:

```bash
./gradlew assembleDebug
```

The debug APK is output to `app/build/outputs/apk/debug/`.

## License

This project is licensed under the [GPL-3.0 License](LICENSE). It is based on [Chronal](https://github.com/cognitivitydev/Chronal) by [cognitivity](https://github.com/cognitivitydev).
