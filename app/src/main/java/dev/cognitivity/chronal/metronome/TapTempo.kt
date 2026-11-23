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

package dev.cognitivity.chronal.metronome

/** A short rolling average; timestamps must come from a monotonic clock. */
class TapTempo {
    private var lastTap: Long? = null
    private val intervals = ArrayDeque<Long>()

    fun tap(timeMillis: Long): Float? {
        val previous = lastTap
        if (previous == null || timeMillis - previous > 3000 || timeMillis <= previous) {
            intervals.clear()
            lastTap = timeMillis
            return null
        }
        val interval = timeMillis - previous
        // Ignore accidental double taps without moving the previous beat.
        if (interval < 80) return null
        lastTap = timeMillis
        intervals.addLast(interval)
        if (intervals.size > 8) intervals.removeFirst()
        return (60_000.0 / intervals.average()).toFloat()
    }
}
