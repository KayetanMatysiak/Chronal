package dev.cognitivity.chronal.metronome

import dev.cognitivity.chronal.metronome.sound.SoundPack
import dev.cognitivity.chronal.tempotrack.TempoSection
import dev.cognitivity.chronal.tempotrack.TempoTrackData
import org.junit.Assert.*
import org.junit.Test

class TempoPlanTest {
    private val track = TempoTrackData(
        name = "Practice",
        sections = listOf(
            TempoSection(bpm = 100f, bars = 2),
            TempoSection(bpm = 120f, bars = 1, timeSignature = 3 to 4),
            TempoSection(bpm = 140f, bars = 2, timeSignature = 6 to 8),
            TempoSection(bpm = 160f, bars = 1)
        )
    )

    @Test fun normalTrackPlaysAllSectionsAndFinishes() {
        val plan = TempoPlan.from(track, SoundPack.default())
        assertEquals(listOf(0, 1, 2, 3), plan.beats.filterNot { it.isCountIn }.map { it.sectionIndex }.distinct())
        assertNull(plan.loopStartIndex)
        assertEquals(plan.beats.size, plan.nextBeatIndex(plan.beats.lastIndex))
    }

    @Test fun loopsSelectedSectionsWithoutRepeatingCountIn() {
        val plan = TempoPlan.from(track.copy(loopEnabled = true, loopStartSection = 1, loopEndSection = 2), SoundPack.default())
        assertEquals(4, plan.beats.count { it.isCountIn })
        assertEquals(120f, plan.beats.first().bpm, 0f)
        assertEquals(listOf(1, 2), plan.beats.filterNot { it.isCountIn }.map { it.sectionIndex }.distinct())
        assertEquals(6, plan.totalBars)
        assertEquals(3, plan.beats[4].bar)
        assertEquals(4, plan.nextBeatIndex(plan.beats.lastIndex))
        assertFalse(plan.beats[plan.nextBeatIndex(plan.beats.lastIndex)].isCountIn)
    }

    @Test fun supportsSingleSectionLoopWithoutCountIn() {
        val plan = TempoPlan.from(track.copy(countInEnabled = false, loopEnabled = true, loopStartSection = 2, loopEndSection = 2), SoundPack.default())
        assertTrue(plan.beats.all { it.sectionIndex == 2 && !it.isCountIn })
        assertEquals(0, plan.nextBeatIndex(plan.beats.lastIndex))
    }

    @Test fun repeatedlyWrapsToTheFirstSelectedBeat() {
        val plan = TempoPlan.from(track.copy(loopEnabled = true, loopStartSection = 1, loopEndSection = 2), SoundPack.default())
        var index = 0
        var countInBeats = 0
        var wraps = 0
        repeat(200) {
            if (plan.beats[index].isCountIn) countInBeats++
            val next = plan.nextBeatIndex(index)
            if (next < index) wraps++
            index = next
        }
        assertEquals(4, countInBeats)
        assertTrue(wraps > 1)
    }

    @Test fun defaultLoopIncludesTheEntireTrack() {
        val looping = track.copy(loopEnabled = true, countInEnabled = false)
        assertEquals(track.sections.indices, looping.loopRange)
        val plan = TempoPlan.from(looping, SoundPack.default())
        assertEquals(listOf(0, 1, 2, 3), plan.beats.map { it.sectionIndex }.distinct())
        assertEquals(0, plan.nextBeatIndex(plan.beats.lastIndex))
    }

    @Test fun loopSettingsRoundTripAndOldTracksDefaultToNoLoop() {
        val looping = track.copy(loopEnabled = true, loopStartSection = 1, loopEndSection = 2)
        assertEquals(looping, TempoTrackData.fromJson(looping.toJson()))
        val oldJson = track.toJson().apply {
            remove("loopEnabled")
            remove("loopStartSection")
            remove("loopEndSection")
        }
        assertFalse(TempoTrackData.fromJson(oldJson).loopEnabled)
    }

    @Test fun clampsRangeAfterSectionsAreDeleted() {
        val shortened = track.copy(sections = track.sections.take(1), loopEnabled = true, loopStartSection = 2, loopEndSection = 3)
        assertEquals(0..0, shortened.loopRange)
        assertTrue(TempoPlan.from(shortened, SoundPack.default()).beats.isNotEmpty())
    }
}
