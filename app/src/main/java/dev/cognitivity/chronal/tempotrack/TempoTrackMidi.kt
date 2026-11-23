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

package dev.cognitivity.chronal.tempotrack

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.util.TreeMap
import kotlin.math.roundToInt

enum class MidiProblem { INVALID_FILE, FORMAT, SMPTE, MID_BAR_CHANGE, METER, TEMPO, TOO_LARGE, NO_DURATION }

class TempoTrackMidiException(val problem: MidiProblem) : Exception(problem.name)

data class MidiImportResult(
    val track: TempoTrackData,
    val paddedLastBar: Boolean,
    val usedDefaultTempo: Boolean,
    val usedDefaultMeter: Boolean,
)

/** Standard MIDI File interchange. All timing calculations use integer PPQ ticks. */
object TempoTrackMidi {
    const val MAX_FILE_BYTES = 16 * 1024 * 1024
    private const val MAX_EVENTS = 250_000
    private const val MAX_BEATS = 100_000L
    private const val MAX_SECTIONS = 2048
    private const val PPQ = 960
    private val denominators = listOf(2, 4, 8, 16)

    private fun fail(problem: MidiProblem): Nothing = throw TempoTrackMidiException(problem)
    private fun requireMidi(condition: Boolean, problem: MidiProblem = MidiProblem.INVALID_FILE) {
        if (!condition) fail(problem)
    }

    fun read(input: InputStream, name: String): MidiImportResult {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            requireMidi(bytes.size().toLong() + count <= MAX_FILE_BYTES, MidiProblem.TOO_LARGE)
            bytes.write(buffer, 0, count)
        }
        return decode(bytes.toByteArray(), name)
    }

    private class Reader(private val bytes: ByteArray, private var position: Int = 0, private val end: Int = bytes.size) {
        val remaining get() = end - position
        fun byte(): Int {
            requireMidi(position < end)
            return bytes[position++].toInt() and 255
        }
        fun peek(): Int {
            requireMidi(position < end)
            return bytes[position].toInt() and 255
        }
        fun short() = (byte() shl 8) or byte()
        fun int(): Long = (byte().toLong() shl 24) or (byte().toLong() shl 16) or (byte().toLong() shl 8) or byte().toLong()
        fun tag() = CharArray(4) { byte().toChar() }.concatToString()
        fun slice(length: Long): Reader {
            requireMidi(length in 0..remaining.toLong())
            val reader = Reader(bytes, position, position + length.toInt())
            position += length.toInt()
            return reader
        }
        fun variable(): Long {
            var value = 0L
            repeat(4) {
                val next = byte()
                value = (value shl 7) or (next and 127).toLong()
                if (next and 128 == 0) return value
            }
            fail(MidiProblem.INVALID_FILE)
        }
        fun dataByte(): Int = byte().also { requireMidi(it < 128) }
    }

    private data class Change(var tempo: Int? = null, var meter: Pair<Int, Int>? = null)

    fun decode(bytes: ByteArray, name: String): MidiImportResult {
        requireMidi(bytes.size <= MAX_FILE_BYTES, MidiProblem.TOO_LARGE)
        val file = Reader(bytes)
        requireMidi(file.tag() == "MThd")
        val header = file.slice(file.int())
        val format = header.short()
        requireMidi(format in 0..1, MidiProblem.FORMAT)
        val trackCount = header.short()
        requireMidi(trackCount <= 256, MidiProblem.TOO_LARGE)
        requireMidi(trackCount >= 1 && (format != 0 || trackCount == 1))
        val division = header.short()
        requireMidi(division and 0x8000 == 0, MidiProblem.SMPTE)
        requireMidi(division > 0)
        val changes = TreeMap<Long, Change>()
        var endTick = 0L
        var eventCount = 0
        var parsedTracks = 0
        while (file.remaining > 0) {
            val tag = file.tag()
            val chunk = file.slice(file.int())
            if (tag != "MTrk") continue
            requireMidi(++parsedTracks <= trackCount)
            var tick = 0L
            var runningStatus = 0
            var ended = false
            while (chunk.remaining > 0) {
                requireMidi(++eventCount <= MAX_EVENTS, MidiProblem.TOO_LARGE)
                tick += chunk.variable()
                val status = if (chunk.peek() >= 128) chunk.byte() else runningStatus
                requireMidi(status >= 128)
                when (status) {
                    in 0x80..0xef -> {
                        runningStatus = status
                        chunk.dataByte()
                        if (status and 0xf0 != 0xc0 && status and 0xf0 != 0xd0) chunk.dataByte()
                    }
                    0xff -> {
                        runningStatus = 0
                        val type = chunk.byte()
                        requireMidi(type < 128)
                        val data = chunk.slice(chunk.variable())
                        when (type) {
                            0x51 -> {
                                requireMidi(data.remaining == 3)
                                val tempo = (data.byte() shl 16) or (data.byte() shl 8) or data.byte()
                                requireMidi(tempo > 0)
                                changes.getOrPut(tick) { Change() }.tempo = tempo
                            }
                            0x58 -> {
                                requireMidi(data.remaining == 4)
                                val numerator = data.byte()
                                val exponent = data.byte()
                                requireMidi(numerator in 1..32 && exponent in 1..4, MidiProblem.METER)
                                data.byte() // Metronome clocks per click do not change the meter.
                                requireMidi(data.byte() == 8, MidiProblem.METER)
                                changes.getOrPut(tick) { Change() }.meter = numerator to (1 shl exponent)
                            }
                            0x2f -> {
                                requireMidi(data.remaining == 0 && chunk.remaining == 0)
                                ended = true
                            }
                        }
                    }
                    0xf0, 0xf7 -> {
                        runningStatus = 0
                        chunk.slice(chunk.variable())
                    }
                    else -> fail(MidiProblem.INVALID_FILE)
                }
                if (ended) break
            }
            requireMidi(ended)
            endTick = maxOf(endTick, tick)
        }
        requireMidi(parsedTracks == trackCount)
        requireMidi(endTick > 0, MidiProblem.NO_DURATION)

        val sections = ArrayList<TempoSection>()
        var tempo = 500_000
        var meter = 4 to 4
        var startTick = 0L
        var totalBeats = 0L
        fun appendBars(bars: Long) {
            val bpm = (60_000_000.0 / tempo * meter.second / 4).toFloat()
            requireMidi(bpm.isFinite() && bpm in 1f..1000f, MidiProblem.TEMPO)
            totalBeats += bars * meter.first
            requireMidi(totalBeats <= MAX_BEATS, MidiProblem.TOO_LARGE)
            var remaining = bars
            while (remaining > 0) {
                requireMidi(sections.size < MAX_SECTIONS, MidiProblem.TOO_LARGE)
                val count = minOf(remaining, 999L).toInt()
                sections.add(TempoSection(bpm = bpm, bars = count, timeSignature = meter))
                remaining -= count
            }
        }
        changes.forEach { (tick, change) ->
            if (tick >= endTick) return@forEach
            val barUnits = division.toLong() * 4 * meter.first
            val elapsedUnits = (tick - startTick) * meter.second
            val changed = (change.tempo != null && change.tempo != tempo) || (change.meter != null && change.meter != meter)
            // Some DAWs emit redundant tempo messages away from bar lines.
            if (!changed && elapsedUnits % barUnits != 0L) return@forEach
            requireMidi(elapsedUnits % barUnits == 0L, MidiProblem.MID_BAR_CHANGE)
            appendBars(elapsedUnits / barUnits)
            startTick = tick
            tempo = change.tempo ?: tempo
            meter = change.meter ?: meter
        }
        val barUnits = division.toLong() * 4 * meter.first
        val finalUnits = (endTick - startTick) * meter.second
        val padded = finalUnits % barUnits != 0L
        appendBars((finalUnits + barUnits - 1) / barUnits)
        return MidiImportResult(
            TempoTrackData(name = name, sections = sections, countInEnabled = false),
            paddedLastBar = padded,
            usedDefaultTempo = changes[0L]?.tempo == null,
            usedDefaultMeter = changes[0L]?.meter == null,
        )
    }

    /** Exports the whole arrangement once, with its current BPM offset but no practice count-in. */
    fun encode(track: TempoTrackData, includeGuideNote: Boolean = false): ByteArray {
        requireMidi(track.sections.isNotEmpty())
        requireMidi(track.bpmOffset.isFinite(), MidiProblem.TEMPO)
        requireMidi(track.sections.size <= MAX_SECTIONS, MidiProblem.TOO_LARGE)
        var totalBeats = 0L
        val conductor = ByteArrayOutputStream()
        val output = DataOutputStream(conductor)
        output.meta(0, 0x03, track.name.take(200).toByteArray(Charsets.UTF_8))
        var pendingTicks = 0L
        var totalTicks = 0L
        track.sections.forEachIndexed { index, section ->
            val (numerator, denominator) = section.timeSignature
            requireMidi(numerator in 1..32 && denominator in denominators, MidiProblem.METER)
            requireMidi(section.bars > 0)
            requireMidi(section.bpm.isFinite() && section.bpm > 0, MidiProblem.TEMPO)
            totalBeats += section.bars.toLong() * numerator
            requireMidi(totalBeats <= MAX_BEATS, MidiProblem.TOO_LARGE)
            val bpm = (section.bpm + track.bpmOffset).coerceAtLeast(1f)
            requireMidi(bpm.isFinite() && bpm in 1f..1000f, MidiProblem.TEMPO)
            // MIDI tempos always use quarter notes; Chronal uses the meter's denominator.
            val micros = 60_000_000.0 * denominator / (bpm * 4.0)
            requireMidi(micros in 1.0..0xffffff.toDouble(), MidiProblem.TEMPO)
            val tempo = micros.roundToInt()
            output.meta(pendingTicks, 0x51, byteArrayOf((tempo shr 16).toByte(), (tempo shr 8).toByte(), tempo.toByte()))
            output.meta(0, 0x58, byteArrayOf(numerator.toByte(), Integer.numberOfTrailingZeros(denominator).toByte(), 24, 8))
            output.meta(0, 0x06, "Section ${index + 1}".toByteArray(Charsets.UTF_8))
            pendingTicks = section.bars.toLong() * numerator * PPQ * 4 / denominator
            totalTicks += pendingTicks
        }
        output.meta(pendingTicks, 0x2f, byteArrayOf())

        val file = ByteArrayOutputStream()
        DataOutputStream(file).use { midi ->
            midi.writeBytes("MThd")
            midi.writeInt(6)
            midi.writeShort(1)
            midi.writeShort(if (includeGuideNote) 2 else 1)
            midi.writeShort(PPQ)
            midi.chunk(conductor.toByteArray())
            if (includeGuideNote) {
                val guide = ByteArrayOutputStream()
                DataOutputStream(guide).apply {
                    meta(0, 0x03, "Guide note - mute this track".toByteArray(Charsets.UTF_8))
                    variable(0)
                    write(byteArrayOf(0x90.toByte(), 60, 1))
                    variable(totalTicks)
                    write(byteArrayOf(0x80.toByte(), 60, 0))
                    meta(0, 0x2f, byteArrayOf())
                }
                midi.chunk(guide.toByteArray())
            }
        }
        return file.toByteArray()
    }

    private fun DataOutputStream.variable(value: Long) {
        requireMidi(value in 0..0x0fffffffL, MidiProblem.TOO_LARGE)
        var buffer = value and 127
        var remaining = value shr 7
        while (remaining > 0) {
            buffer = (buffer shl 8) or ((remaining and 127) or 128)
            remaining = remaining shr 7
        }
        while (true) {
            writeByte(buffer.toInt() and 255)
            if (buffer and 128 == 0L) break
            buffer = buffer shr 8
        }
    }

    private fun DataOutputStream.meta(delta: Long, type: Int, bytes: ByteArray) {
        variable(delta)
        writeByte(0xff)
        writeByte(type)
        variable(bytes.size.toLong())
        write(bytes)
    }

    private fun DataOutputStream.chunk(bytes: ByteArray) {
        writeBytes("MTrk")
        writeInt(bytes.size)
        write(bytes)
    }
}
