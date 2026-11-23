/*
 * Chronal: Metronome app for Android
 * Copyright (C) 2025-2026  cognitivity
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package dev.cognitivity.chronal.ui.tempotrack

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.cognitivity.chronal.ChronalApp
import dev.cognitivity.chronal.R
import dev.cognitivity.chronal.metronome.TempoPlan
import dev.cognitivity.chronal.metronome.sound.SoundPack
import dev.cognitivity.chronal.metronome.tracks.ClickTrack
import dev.cognitivity.chronal.settings.Settings
import dev.cognitivity.chronal.tempotrack.TempoTrackData
import dev.cognitivity.chronal.tempotrack.MidiProblem
import dev.cognitivity.chronal.tempotrack.TempoTrackMidi
import dev.cognitivity.chronal.tempotrack.TempoTrackMidiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed class TempoTrackScreen {
    data object List : TempoTrackScreen()
    data class Player(val id: String) : TempoTrackScreen()
    data class Editor(val track: TempoTrackData, val isNew: Boolean) : TempoTrackScreen()
}

data class MidiNotice(val messageRes: Int, val details: List<Int> = emptyList())

class TempoTrackViewModel : ViewModel() {
    private val metronome get() = ChronalApp.getInstance().metronome

    var tracks by mutableStateOf(Settings.TEMPO_TRACKS.get())
        private set
    var screen: TempoTrackScreen by mutableStateOf(TempoTrackScreen.List)
        private set
    var midiBusy by mutableStateOf(false)
        private set
    var midiNotice by mutableStateOf<MidiNotice?>(null)
        private set
    private var pendingMidiExport: ByteArray? = null

    init {
        metronome.onPlanOffsetChanged = { id, offset ->
            tracks.find { it.id == id }?.let { save(it.copy(bpmOffset = offset)) }
        }
    }

    fun adjustTempo(track: TempoTrackData, delta: Float) {
        val offset = (track.bpmOffset + delta).coerceIn(-500f, 500f)
        if (metronome.activePlan?.trackId == track.id) metronome.setPlanBpmOffset(track.id, offset)
        else save(track.copy(bpmOffset = offset))
    }

    fun show(newScreen: TempoTrackScreen) { screen = newScreen }

    fun save(track: TempoTrackData) {
        tracks = if (tracks.any { it.id == track.id }) tracks.map { if (it.id == track.id) track else it } else tracks + track
        persist()
    }

    fun delete(id: String) {
        tracks = tracks.filter { it.id != id }
        persist()
    }

    private fun persist() {
        Settings.TEMPO_TRACKS.set(tracks)
        CoroutineScope(Dispatchers.Main).launch { Settings.TEMPO_TRACKS.save() }
    }

    fun play(track: TempoTrackData) {
        val defaultPack = metronome.tracks.filterIsInstance<ClickTrack>().firstOrNull()?.soundPack ?: SoundPack.default()
        metronome.startPlan(TempoPlan.from(track, defaultPack), track.bpmOffset)
    }

    fun stop() = metronome.stop()

    fun dismissMidiNotice() { midiNotice = null }

    fun importMidi(uri: Uri) {
        if (midiBusy) return
        viewModelScope.launch {
            midiBusy = true
            try {
                val result = withContext(Dispatchers.IO) {
                    val app = ChronalApp.getInstance()
                    val resolver = app.contentResolver
                    val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    val name = fileName?.substringBeforeLast('.')?.take(200)?.takeIf { it.isNotBlank() }
                        ?: app.getString(R.string.tempo_track_default_name)
                    resolver.openInputStream(uri)?.use { TempoTrackMidi.read(it, name) } ?: throw IOException()
                }
                save(result.track)
                show(TempoTrackScreen.Player(result.track.id))
                midiNotice = MidiNotice(R.string.midi_import_success, buildList {
                    if (result.paddedLastBar) add(R.string.midi_import_padded)
                    if (result.usedDefaultTempo) add(R.string.midi_import_default_tempo)
                    if (result.usedDefaultMeter) add(R.string.midi_import_default_meter)
                })
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                midiNotice = MidiNotice(R.string.midi_import_failed, listOf(midiErrorResource(error)))
            } finally {
                midiBusy = false
            }
        }
    }

    fun prepareMidiExport(track: TempoTrackData, guideNote: Boolean, onReady: (String) -> Unit) {
        if (midiBusy) return
        viewModelScope.launch {
            midiBusy = true
            try {
                pendingMidiExport = withContext(Dispatchers.Default) { TempoTrackMidi.encode(track, guideNote) }
                val name = track.name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(80).ifBlank { "chronal-tempo" }
                onReady("$name.mid")
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                pendingMidiExport = null
                midiNotice = MidiNotice(R.string.midi_export_failed, listOf(midiErrorResource(error)))
            } finally {
                midiBusy = false
            }
        }
    }

    fun finishMidiExport(uri: Uri?) {
        val bytes = pendingMidiExport
        pendingMidiExport = null
        if (uri == null) return
        if (bytes == null) {
            midiNotice = MidiNotice(R.string.midi_export_failed, listOf(R.string.midi_export_retry))
            return
        }
        viewModelScope.launch {
            midiBusy = true
            try {
                withContext(Dispatchers.IO) {
                    val stream = ChronalApp.getInstance().contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                    stream.use { it.write(bytes) }
                }
                midiNotice = MidiNotice(R.string.midi_export_success)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                midiNotice = MidiNotice(R.string.midi_export_failed, listOf(midiErrorResource(error)))
            } finally {
                midiBusy = false
            }
        }
    }

    private fun midiErrorResource(error: Exception): Int = when ((error as? TempoTrackMidiException)?.problem) {
        MidiProblem.INVALID_FILE -> R.string.midi_error_invalid
        MidiProblem.FORMAT -> R.string.midi_error_format
        MidiProblem.SMPTE -> R.string.midi_error_smpte
        MidiProblem.MID_BAR_CHANGE -> R.string.midi_error_mid_bar
        MidiProblem.METER -> R.string.midi_error_meter
        MidiProblem.TEMPO -> R.string.midi_error_tempo
        MidiProblem.TOO_LARGE -> R.string.midi_error_large
        MidiProblem.NO_DURATION -> R.string.midi_error_duration
        null -> R.string.midi_error_io
    }
}
