/*
 * Chronal: Metronome app for Android
 * Copyright (C) 2026  cognitivity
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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cognitivity.chronal.R
import dev.cognitivity.chronal.tempotrack.TempoTrackData

@Composable
fun ImportMidiButton(viewModel: TempoTrackViewModel) {
    var help by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importMidi(uri)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { launcher.launch(arrayOf("*/*")) }, enabled = !viewModel.midiBusy) {
            Text(stringResource(R.string.midi_import))
        }
        TextButton(onClick = { help = true }) { Text(stringResource(R.string.midi_help)) }
    }
    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            title = { Text(stringResource(R.string.midi_title)) },
            text = { Text(stringResource(R.string.midi_help_description), modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = { help = false }) { Text(stringResource(R.string.generic_close)) }
            }
        )
    }
}

@Composable
fun ExportMidiButton(viewModel: TempoTrackViewModel, track: TempoTrackData) {
    var confirming by rememberSaveable(track.id) { mutableStateOf(false) }
    var guideNote by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/midi")) { uri ->
        viewModel.finishMidiExport(uri)
    }
    OutlinedButton(onClick = { confirming = true }, enabled = !viewModel.midiBusy) {
        Text(stringResource(R.string.midi_export))
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.midi_export)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.midi_export_description))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Checkbox(checked = guideNote, onCheckedChange = { guideNote = it })
                        Text(stringResource(R.string.midi_guide_note))
                    }
                    Text(stringResource(R.string.midi_guide_note_description))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    viewModel.prepareMidiExport(track, guideNote) { launcher.launch(it) }
                }) { Text(stringResource(R.string.generic_export)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.generic_cancel)) }
            }
        )
    }
}

@Composable
fun MidiNoticeDialog(viewModel: TempoTrackViewModel) {
    val notice = viewModel.midiNotice ?: return
    AlertDialog(
        onDismissRequest = viewModel::dismissMidiNotice,
        title = { Text(stringResource(R.string.midi_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(notice.messageRes))
                notice.details.forEach { Text(stringResource(it)) }
            }
        },
        confirmButton = {
            TextButton(onClick = viewModel::dismissMidiNotice) { Text(stringResource(R.string.generic_close)) }
        }
    )
}
