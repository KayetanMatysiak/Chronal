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

package dev.cognitivity.chronal.ui.metronome.components

import android.os.SystemClock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.cognitivity.chronal.R
import dev.cognitivity.chronal.metronome.TapTempo
import kotlin.math.roundToInt

@Composable
fun TapTempoButton(onBpm: (Float) -> Unit, modifier: Modifier = Modifier) {
    val tapper = remember { TapTempo() }
    val haptic = LocalHapticFeedback.current
    OutlinedButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            tapper.tap(SystemClock.elapsedRealtime())?.let { onBpm(it.roundToInt().toFloat()) }
        },
        modifier = modifier
    ) {
        Icon(painterResource(R.drawable.baseline_touch_triple_24), contentDescription = null)
        Text(stringResource(R.string.metronome_tap_tempo))
    }
}
