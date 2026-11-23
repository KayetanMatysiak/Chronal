package dev.cognitivity.chronal.tempotrack

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class TempoTrackMidiTest {
    private data class Event(val tick: Long, val bytes: ByteArray)

    private fun tempo(tick: Long, micros: Int) = Event(tick, byteArrayOf(
        0xff.toByte(), 0x51, 3, (micros shr 16).toByte(), (micros shr 8).toByte(), micros.toByte()
    ))

    private fun meter(tick: Long, numerator: Int, exponent: Int) = Event(tick, byteArrayOf(
        0xff.toByte(), 0x58, 4, numerator.toByte(), exponent.toByte(), 24, 8
    ))

    // Independent fixture writer: no production MIDI-writing helpers are used.
    private fun ByteArrayOutputStream.vlq(value: Long) {
        for (shift in listOf(21, 14, 7, 0).dropWhile { it != 0 && value shr it == 0L }) {
            write(((value shr shift).toInt() and 127) or if (shift == 0) 0 else 128)
        }
    }

    private fun track(end: Long, vararg events: Event): ByteArray = ByteArrayOutputStream().apply {
        var previous = 0L
        events.sortedBy { it.tick }.forEach {
            vlq(it.tick - previous)
            write(it.bytes)
            previous = it.tick
        }
        vlq(end - previous)
        write(byteArrayOf(0xff.toByte(), 0x2f, 0))
    }.toByteArray()

    private fun file(vararg tracks: ByteArray, format: Int = 1, division: Int = 480): ByteArray = ByteArrayOutputStream().apply {
        DataOutputStream(this).apply {
            writeBytes("MThd")
            writeInt(6)
            writeShort(format)
            writeShort(tracks.size)
            writeShort(division)
            tracks.forEach {
                writeBytes("MTrk")
                writeInt(it.size)
                write(it)
            }
        }
    }.toByteArray()

    private fun problem(expected: MidiProblem, action: () -> Unit) {
        try {
            action()
            fail("Expected $expected")
        } catch (error: TempoTrackMidiException) {
            assertEquals(expected, error.problem)
        }
    }

    @Test fun roundTripsWholeBarTempoAndMeterChangesIncludingOffset() {
        val source = TempoTrackData(
            name = "Métronome",
            sections = listOf(
                TempoSection(120f, 2),
                TempoSection(180f, 3, 6 to 8, accent = Accent.ALL),
                TempoSection(90f, 1, 7 to 8)
            ),
            bpmOffset = 5f,
            loopEnabled = true,
            loopStartSection = 1,
            loopEndSection = 1
        )
        val bytes = TempoTrackMidi.encode(source)
        val result = TempoTrackMidi.decode(bytes, "Imported")
        assertEquals(1, bytes[9].toInt()) // Type 1
        assertEquals(1, bytes[11].toInt()) // conductor only
        assertEquals(3, result.track.sections.size)
        source.sections.zip(result.track.sections).forEach { (original, imported) ->
            assertEquals(original.bpm + 5, imported.bpm, 0.002f)
            assertEquals(original.bars, imported.bars)
            assertEquals(original.timeSignature, imported.timeSignature)
        }
        assertFalse(result.paddedLastBar)
        assertFalse(result.track.countInEnabled)
        assertFalse(result.track.loopEnabled)
        assertEquals(0f, result.track.bpmOffset, 0f)
        assertEquals("Imported", result.track.name)
    }

    @Test fun importsTypeZeroRunningStatusAndDefaultTempoAndMeter() {
        val bytes = file(track(1920,
            Event(0, byteArrayOf(0x90.toByte(), 60, 100)),
            Event(480, byteArrayOf(64, 100)),
            Event(960, byteArrayOf(60, 0)),
            Event(1440, byteArrayOf(64, 0))
        ), format = 0)
        val result = TempoTrackMidi.decode(bytes, "Notes")
        assertEquals(listOf(TempoSection(120f, 1)), result.track.sections)
        assertTrue(result.usedDefaultTempo)
        assertTrue(result.usedDefaultMeter)
    }

    @Test fun mergesTempoEventsAcrossTracksAndUsesLongestTrackDuration() {
        val bytes = file(
            track(1920, tempo(0, 600_000)),
            track(3840, tempo(1920, 500_000))
        )
        val sections = TempoTrackMidi.decode(bytes, "Song").track.sections
        assertEquals(listOf(100f, 120f), sections.map { it.bpm })
        assertEquals(listOf(1, 1), sections.map { it.bars })
    }

    @Test fun convertsQuarterNoteTempoToDenominatorBasedBpm() {
        val bytes = file(track(1440, tempo(0, 500_000), meter(0, 6, 3)))
        val result = TempoTrackMidi.decode(bytes, "6-8")
        assertFalse(result.usedDefaultTempo)
        assertFalse(result.usedDefaultMeter)
        val section = result.track.sections.single()
        assertEquals(6 to 8, section.timeSignature)
        assertEquals(240f, section.bpm, 0.001f)
        assertEquals(1, section.bars)
    }

    @Test fun padsOnlyTheFinalPartialBar() {
        val result = TempoTrackMidi.decode(file(track(2400)), "Partial")
        assertTrue(result.paddedLastBar)
        assertEquals(2, result.track.totalBars)
    }

    @Test fun rejectsMidBarTempoAndMeterChangesRatherThanQuantizing() {
        problem(MidiProblem.MID_BAR_CHANGE) {
            TempoTrackMidi.decode(file(track(3840, tempo(480, 600_000))), "Ramp")
        }
        problem(MidiProblem.MID_BAR_CHANGE) {
            TempoTrackMidi.decode(file(track(3840, meter(480, 3, 2))), "Meter")
        }
    }

    @Test fun ignoresRedundantMidBarTempoEvents() {
        val result = TempoTrackMidi.decode(file(track(1920, tempo(480, 500_000))), "Redundant")
        assertEquals(listOf(TempoSection(120f, 1)), result.track.sections)
    }

    @Test fun splitsVeryLongSectionsIntoEditableLengths() {
        val result = TempoTrackMidi.decode(file(track(1920L * 1000)), "Long")
        assertEquals(listOf(999, 1), result.track.sections.map { it.bars })
    }

    @Test fun canIncludeLiveGuideNoteWithoutChangingTempoOrLength() {
        val source = TempoTrackData(name = "Live", sections = listOf(TempoSection(120f, 2), TempoSection(150f, 3)))
        val bytes = TempoTrackMidi.encode(source, includeGuideNote = true)
        assertEquals(2, bytes[11].toInt())
        assertEquals(source.sections, TempoTrackMidi.decode(bytes, "Live").track.sections)
    }

    @Test fun ignoresUnknownMetadataAndSysex() {
        val bytes = file(track(1920,
            Event(0, byteArrayOf(0xff.toByte(), 1, 3, 65, 66, 67)),
            Event(0, byteArrayOf(0xf0.toByte(), 3, 0x7d, 1, 0xf7.toByte())),
            tempo(0, 500_000)
        ))
        assertEquals(1, TempoTrackMidi.decode(bytes, "Metadata").track.totalBars)
    }

    @Test fun rejectsUnsupportedTimingAndFormats() {
        problem(MidiProblem.FORMAT) { TempoTrackMidi.decode(file(track(1920), format = 2), "Type 2") }
        problem(MidiProblem.SMPTE) { TempoTrackMidi.decode(file(track(1920), division = 0xe728), "SMPTE") }
        problem(MidiProblem.METER) { TempoTrackMidi.decode(file(track(1920, meter(0, 4, 0))), "4-1") }
        problem(MidiProblem.METER) { TempoTrackMidi.decode(file(track(1920, meter(0, 33, 2))), "33-4") }
        problem(MidiProblem.METER) {
            val unusualMeter = Event(0, byteArrayOf(0xff.toByte(), 0x58, 4, 4, 2, 24, 16))
            TempoTrackMidi.decode(file(track(1920, unusualMeter)), "Nonstandard note mapping")
        }
        problem(MidiProblem.NO_DURATION) { TempoTrackMidi.decode(file(track(0, tempo(0, 500_000))), "Empty") }
    }

    @Test fun rejectsTruncatedAndMalformedFiles() {
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode("not MIDI".toByteArray(), "Text") }
        val valid = file(track(1920))
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode(valid.copyOf(valid.size - 1), "Truncated") }
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode(file(track(1920, tempo(0, 0))), "Zero tempo") }
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode(file(track(1920, Event(0, byteArrayOf(60, 100)))), "Bad status") }
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode(file(track(1920), track(1920), format = 0), "Bad type 0") }
        problem(MidiProblem.INVALID_FILE) {
            TempoTrackMidi.decode(file(byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0)), "Long VLQ")
        }
    }

    @Test fun rejectsTemposOutsideChronalOrMidiRanges() {
        problem(MidiProblem.TEMPO) { TempoTrackMidi.decode(file(track(1920, tempo(0, 1000))), "Too fast") }
        problem(MidiProblem.TEMPO) { TempoTrackMidi.encode(TempoTrackData(name = "Too slow", sections = listOf(TempoSection(1f)))) }
        problem(MidiProblem.TEMPO) { TempoTrackMidi.encode(TempoTrackData(name = "Offset", bpmOffset = 900f)) }
    }

    @Test fun boundsMemoryAndGeneratedPlaybackSize() {
        problem(MidiProblem.TOO_LARGE) { TempoTrackMidi.decode(ByteArray(TempoTrackMidi.MAX_FILE_BYTES + 1), "Large") }
        problem(MidiProblem.TOO_LARGE) { TempoTrackMidi.decode(file(track(0x0fffffff), division = 1), "Huge duration") }
        problem(MidiProblem.TOO_LARGE) {
            TempoTrackMidi.encode(TempoTrackData(name = "Too many", sections = List(2049) { TempoSection() }))
        }
    }

    @Test fun supportsStreamReading() {
        val result = TempoTrackMidi.read(file(track(1920)).inputStream(), "Stream")
        assertEquals(1, result.track.totalBars)
    }

    @Test fun writesTheExpectedStandardMidiBytes() {
        val source = TempoTrackData(name = "Test", sections = listOf(TempoSection(120f, 1)))
        val expected = file(track(3840,
            Event(0, byteArrayOf(0xff.toByte(), 3, 4, 84, 101, 115, 116)),
            tempo(0, 500_000),
            meter(0, 4, 2),
            Event(0, byteArrayOf(0xff.toByte(), 6, 9) + "Section 1".toByteArray())
        ), division = 960)
        assertArrayEquals(expected, TempoTrackMidi.encode(source))
    }

    @Test fun usesDefaultsUntilTheFirstLaterTempoEvent() {
        val result = TempoTrackMidi.decode(file(track(3840, tempo(1920, 600_000))), "Late tempo")
        assertTrue(result.usedDefaultTempo)
        assertEquals(listOf(120f, 100f), result.track.sections.map { it.bpm })
    }

    @Test fun rejectsMissingEndOfTrackAndInvalidChannelData() {
        problem(MidiProblem.INVALID_FILE) { TempoTrackMidi.decode(file(byteArrayOf(0, 0x90.toByte(), 60, 100)), "No end") }
        problem(MidiProblem.INVALID_FILE) {
            TempoTrackMidi.decode(file(track(1920, Event(0, byteArrayOf(0x90.toByte(), 60, 0xff.toByte())))), "Bad data")
        }
    }

    @Test fun lastTempoAtTheSameTickWins() {
        val result = TempoTrackMidi.decode(file(track(1920, tempo(0, 600_000)), track(1920, tempo(0, 500_000))), "Conflict")
        assertEquals(120f, result.track.sections.single().bpm, 0f)
    }

    @Test fun enforcesEventCountLimitEvenForIgnoredMidiData() {
        val events = ByteArrayOutputStream().apply {
            repeat(250_001) { write(byteArrayOf(0, 0xc0.toByte(), 0)) }
            write(byteArrayOf(1, 0xff.toByte(), 0x2f, 0))
        }.toByteArray()
        problem(MidiProblem.TOO_LARGE) { TempoTrackMidi.decode(file(events), "Too many events") }
    }

    @Test fun rejectsNonFiniteExportTemposAndOffsets() {
        problem(MidiProblem.TEMPO) { TempoTrackMidi.encode(TempoTrackData(name = "NaN", bpmOffset = Float.NaN)) }
        problem(MidiProblem.TEMPO) {
            TempoTrackMidi.encode(TempoTrackData(name = "Infinity", sections = listOf(TempoSection(Float.NEGATIVE_INFINITY))))
        }
    }
}
