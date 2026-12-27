package com.smouldering_durtles.wk.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** Characterization tests for [OptimalStringAlignmentDistance]. */
class OptimalStringAlignmentDistanceTest {
    private fun assertDistance(expected: Int, a: String, b: String) {
        assertEquals("'$a' -> '$b'", expected, OptimalStringAlignmentDistance.getDistance(a, b))
        assertEquals("'$b' -> '$a'", expected, OptimalStringAlignmentDistance.getDistance(b, a))
    }

    @Test
    fun `identical strings have no distance`() {
        assertDistance(0, "", "")
        assertDistance(0, "water", "water")
    }

    @Test
    fun `distance to the empty string is the length`() {
        assertDistance(5, "", "water")
    }

    @Test
    fun `one insertion, deletion, substitution or adjacent transposition costs one`() {
        assertDistance(1, "water", "waters")
        assertDistance(1, "water", "wate")
        assertDistance(1, "water", "wafer")
        assertDistance(1, "water", "wtaer")
        assertDistance(1, "ab", "ba")
    }

    @Test
    fun `edits add up`() {
        assertDistance(3, "kitten", "sitting")
        assertDistance(2, "abcd", "badc")
    }

    @Test
    fun `a transposed pair is not edited again`() {
        // This is what separates OSA from true Damerau-Levenshtein, which would give 2.
        assertDistance(3, "ca", "abc")
    }

    @Test
    fun `comparison is case sensitive`() {
        assertDistance(1, "Water", "water")
    }
}
