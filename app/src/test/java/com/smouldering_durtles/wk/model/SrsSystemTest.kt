package com.smouldering_durtles.wk.model

import com.smouldering_durtles.wk.livedata.LiveSrsSystems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Characterization tests for [SrsSystem], which decides the stage an item moves to after a review. */
class SrsSystemTest {
    private val classic = system(prePassed = 4, passed = 4)

    /** A system laid out like WaniKani's: 0 initial, then the pre-passed stages, the passed stages and burned. */
    private fun system(prePassed: Int, passed: Int, id: Long = 1): SrsSystem {
        val burned = prePassed + passed + 1L
        val system = SrsSystem(id, "Test", 0, 1, prePassed + 1L, burned)
        for (stage in 0..burned) {
            system.addStage(stage, stage * 1000)
        }
        system.finish()
        return system
    }

    private fun <T> SrsSystem.eachStage(value: (SrsSystem.Stage) -> T): List<T> = stages.map(value)

    private fun newStage(from: Long, numIncorrect: Int): Long = classic.getStage(from).getNewStage(numIncorrect).id

    // ----------------------------------------------------------------- Progression

    @Test
    fun `a review without mistakes moves up one stage`() {
        for (stage in 1L..8L) {
            assertEquals("from $stage", stage + 1, newStage(stage, 0))
        }
    }

    @Test
    fun `locked and initial items go to the first started stage`() {
        assertEquals(1L, newStage(-999, 0))
        assertEquals(1L, newStage(0, 0))
        assertEquals(1L, newStage(0, 5))
    }

    @Test
    fun `burned items stay burned without mistakes`() {
        assertEquals(9L, newStage(9, 0))
    }

    @Test
    fun `mistakes in apprentice cost one stage per started pair`() {
        assertEquals(listOf(3L, 3L, 2L, 2L, 1L, 1L), (1..6).map { newStage(4, it) })
    }

    @Test
    fun `mistakes from guru on cost two stages per started pair`() {
        assertEquals(listOf(3L, 3L, 1L, 1L), (1..4).map { newStage(5, it) })
        assertEquals(listOf(6L, 6L, 4L, 4L, 2L, 2L, 1L), (1..7).map { newStage(8, it) })
        assertEquals(listOf(7L, 7L, 5L), (1..3).map { newStage(9, it) })
    }

    @Test
    fun `mistakes never go below the first started stage`() {
        assertEquals(1L, newStage(1, 1))
        assertEquals(1L, newStage(2, 100))
        assertEquals(1L, newStage(8, 100))
    }

    // -------------------------------------------------------------- Stage metadata

    @Test
    fun `stage names`() {
        assertEquals(
            listOf(
                "Locked", "Initiate", "Apprentice I", "Apprentice II", "Apprentice III", "Apprentice IV",
                "Guru I", "Guru II", "Master", "Enlightened", "Burned",
            ),
            classic.eachStage { it.name },
        )
        assertEquals(
            listOf(
                "", "Initiate", "Appr I", "Appr II", "Appr III", "Appr IV",
                "Guru I", "Guru II", "Master", "Enl", "Burned",
            ),
            classic.eachStage { it.shortName },
        )
        assertEquals("LIAAAAGGMEB", classic.eachStage { it.nameLetter }.joinToString(""))
    }

    @Test
    fun `advanced search tags`() {
        assertEquals(
            listOf(
                "locked", "initial", "prepass:0", "prepass:1", "prepass:2", "prepass:3",
                "pass:0", "pass:1", "master", "enlightened", "burned",
            ),
            classic.eachStage { it.advancedSearchTag },
        )
    }

    @Test
    fun `chart buckets`() {
        assertEquals(listOf(9, 8, 7, 5, 3, 1, 0, 0, 0, 0, 0), classic.eachStage { it.levelProgressBucket })
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10), classic.eachStage { it.post60DeepBucket })
        assertEquals(listOf(0, 1, 2, 2, 2, 2, 3, 3, 4, 5, 6), classic.eachStage { it.post60ShallowBucket })
        assertEquals(listOf(-1, 0, 0, 0, 0, 0, 1, 1, 2, 3, 4), classic.eachStage { it.srsBreakdownBucket })
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1, 1, 2, 3, 4), classic.eachStage { it.timeLineBarChartBucket })
        assertEquals(listOf(0, 1, 2, 2, 2, 2, 3, 3, 4, 5, 6), classic.eachStage { it.generalStageBucket })
    }

    @Test
    fun `level progress buckets spread over the number of apprentice stages`() {
        val expected = mapOf(
            1 to listOf(1),
            2 to listOf(7, 1),
            3 to listOf(7, 4, 1),
            4 to listOf(7, 5, 3, 1),
            5 to listOf(7, 5, 3, 2, 1),
            6 to listOf(7, 5, 4, 3, 2, 1),
            7 to listOf(7, 6, 5, 4, 3, 2, 1),
            8 to listOf(7, 6, 5, 4, 3, 2, 1, 1),
        )
        for ((prePassed, buckets) in expected) {
            val stages = system(prePassed, passed = 4).stages.filter { !it.isLocked && !it.isInitial && !it.isPassed }
            assertEquals("$prePassed apprentice stages", buckets, stages.map { it.levelProgressBucket })
        }
    }

    @Test
    fun `extra apprentice and guru stages share the last deep bucket`() {
        val system = system(prePassed = 6, passed = 5)

        assertEquals(listOf(0, 1, 2, 3, 4, 5, 5, 5, 6, 7, 7, 8, 9, 10), system.eachStage { it.post60DeepBucket })
    }

    @Test
    fun `with few passed stages, enlightened is named before master and master before guru`() {
        assertEquals(listOf("Enlightened"), passedNames(system(prePassed = 4, passed = 1)))
        assertEquals(listOf("Master", "Enlightened"), passedNames(system(prePassed = 4, passed = 2)))
        assertEquals(listOf("Guru I", "Master", "Enlightened"), passedNames(system(prePassed = 4, passed = 3)))
    }

    private fun passedNames(system: SrsSystem) =
        system.stages.filter { it.isPassed && !it.isCompleted }.map { it.name }

    // ---------------------------------------------------------------------- Lookup

    @Test
    fun `stage counts leave out locked, initial and burned`() {
        assertEquals(4, classic.numPrePassedStages)
        assertEquals(4, classic.numPassedStages)
    }

    @Test
    fun `special stages`() {
        assertEquals(-999L, classic.lockedStage.id)
        assertEquals(0L, classic.initialStage.id)
        assertEquals(1L, classic.firstStartedStage.id)
        assertEquals(9L, classic.completedStage.id)
        assertTrue("burned counts as passed", classic.completedStage.isPassed)
    }

    @Test
    fun `an unknown stage id falls back to locked`() {
        assertTrue(classic.getStage(42).isLocked)
    }

    @Test
    fun `finish sorts the stages`() {
        val system = SrsSystem(1, "Test", 0, 1, 2, 3)
        for (stage in listOf(3L, 1L, 0L, 2L)) {
            system.addStage(stage, 0)
        }
        system.finish()

        assertEquals(listOf(-999L, 0L, 1L, 2L, 3L), system.eachStage { it.id })
    }

    @Test
    fun `sql filters`() {
        assertEquals("(srsSystemId = 1 AND srsStage >= 1 AND srsStage < 5)", classic.criticalConditionFilter)
        assertEquals("(srsSystemId = 1 AND srsStage = 9)", classic.burnedFilter)
        assertEquals("(srsSystemId = 1 AND srsStage > 0 AND srsStage < 9)", classic.leechFilter)
    }

    // -------------------------------------------------------- Equality and ordering

    @Test
    fun `systems are equal by id only`() {
        assertEquals(classic, system(prePassed = 2, passed = 3, id = 1))
        assertNotEquals(classic, system(prePassed = 4, passed = 4, id = 2))
    }

    @Test
    fun `stages sort by progress, also across systems`() {
        val other = system(prePassed = 2, passed = 3, id = 2)

        assertEquals(classic.stages, classic.stages.shuffled().sorted())
        assertTrue("last apprentice before first guru", other.getStage(2) < classic.getStage(5))
        assertTrue("guru before master, whatever the id", classic.getStage(6) < other.getStage(4))
        assertEquals("both master", 0, classic.getStage(7).compareTo(other.getStage(4)))
        assertNotEquals("same rank is not equal", classic.getStage(7), other.getStage(4))
    }

    @Test
    fun `systems sort by id, after null`() {
        val other = system(prePassed = 4, passed = 4, id = 2)

        assertEquals(listOf(classic, other), listOf(other, classic).sorted())
        assertEquals(1, classic.compareTo(null))
    }

    @Test
    fun `stages are equal by system id and stage id`() {
        val same = system(prePassed = 2, passed = 3, id = 1)

        assertEquals(classic.getStage(3), same.getStage(3))
        assertEquals(classic.getStage(3).hashCode(), same.getStage(3).hashCode())
        assertEquals(classic.hashCode(), same.hashCode())
        assertNotEquals(classic.getStage(3), classic.getStage(4))
        assertSame(classic, classic.getStage(3).system)
    }

    // ------------------------------------------------------------- Built in systems

    @Test
    fun `built in intervals, in hours`() {
        val (classic, accelerated) = LiveSrsSystems.getInstance().defaultValue

        assertEquals(1L, classic.id)
        assertEquals("Classic", classic.name)
        assertEquals(listOf(0, 0, 4, 8, 23, 47, 167, 335, 719, 2879, 0), classic.eachStage { hours(it) })
        assertEquals(2L, accelerated.id)
        assertEquals(listOf(0, 0, 2, 4, 8, 23, 167, 335, 719, 2879, 0), accelerated.eachStage { hours(it) })
    }

    private fun hours(stage: SrsSystem.Stage): Int {
        assertEquals("whole hours", 0L, stage.interval % 3_600_000)
        return (stage.interval / 3_600_000).toInt()
    }
}
