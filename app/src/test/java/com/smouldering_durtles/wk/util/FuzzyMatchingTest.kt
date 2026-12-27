package com.smouldering_durtles.wk.util

import com.smouldering_durtles.wk.enums.CloseEnoughAction
import com.smouldering_durtles.wk.enums.CloseEnoughAction.ACCEPT_WITH_TOAST
import com.smouldering_durtles.wk.enums.CloseEnoughAction.ACCEPT_WITH_TOAST_NO_LM
import com.smouldering_durtles.wk.enums.CloseEnoughAction.REJECT
import com.smouldering_durtles.wk.enums.CloseEnoughAction.SHAKE_AND_RETRY
import com.smouldering_durtles.wk.enums.CloseEnoughAction.SILENTLY_ACCEPT
import com.smouldering_durtles.wk.model.AnswerVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Characterization tests for [FuzzyMatching], which grades every typed meaning. */
class FuzzyMatchingTest {
    private fun match(
        answer: String,
        accepted: List<String>,
        rejected: List<String> = emptyList(),
        action: CloseEnoughAction = SILENTLY_ACCEPT,
    ): AnswerVerdict = FuzzyMatching.matches(answer, accepted, rejected, action)

    /** REJECT only passes a distance of 0, so this tells whether both strings clean up to the same text. */
    private fun cleansToSame(answer: String, reference: String): Boolean =
        match(answer, listOf(reference), action = REJECT).isOk

    // -------------------------------------------------------------------- Verdicts

    @Test
    fun `an exact answer is ok for every close enough action`() {
        for (action in CloseEnoughAction.values()) {
            val verdict = match("water", listOf("Water"), action = action)

            assertTrue("$action", verdict.isOk)
            assertFalse("$action", verdict.isRetry)
            assertFalse("$action", verdict.isNearMatch)
            assertEquals("water", verdict.givenAnswer)
            assertEquals("Water", verdict.matchedAnswer)
            assertNull(verdict.digraphMatch)
        }
    }

    @Test
    fun `a wrong answer is not ok and can't be retried for every close enough action`() {
        for (action in CloseEnoughAction.values()) {
            assertSame("$action", AnswerVerdict.NOK_WITHOUT_RETRY, match("fire", listOf("Water"), action = action))
        }
    }

    @Test
    fun `the accepting actions let a typo through as a near match`() {
        for (action in listOf(SILENTLY_ACCEPT, ACCEPT_WITH_TOAST, ACCEPT_WITH_TOAST_NO_LM)) {
            val verdict = match("watre", listOf("Water"), action = action)

            assertTrue("$action", verdict.isOk)
            assertTrue("$action", verdict.isNearMatch)
            assertEquals("watre", verdict.givenAnswer)
            assertEquals("Water", verdict.matchedAnswer)
        }
    }

    @Test
    fun `shake and retry turns a typo into a retry`() {
        assertSame(AnswerVerdict.NOK_WITH_RETRY, match("watre", listOf("Water"), action = SHAKE_AND_RETRY))
    }

    @Test
    fun `reject turns a typo into a wrong answer`() {
        assertSame(AnswerVerdict.NOK_WITHOUT_RETRY, match("watre", listOf("Water"), action = REJECT))
    }

    @Test
    fun `the verdict keeps the answer as typed, before clean up`() {
        assertEquals("  WATER ", match("  WATER ", listOf("Water")).givenAnswer)
    }

    // ------------------------------------------------------------------- Thresholds

    @Test
    fun `the number of allowed typos depends on the length of the reference`() {
        val allowedByLength = mapOf(
            1 to 0, 2 to 0, 3 to 0,
            4 to 1, 5 to 1,
            6 to 2, 7 to 2,
            8 to 3, 13 to 3,
            14 to 4, 20 to 4,
            21 to 5,
        )
        for ((length, allowed) in allowedByLength) {
            val reference = "a".repeat(length)
            assertTrue("length $length, $allowed typos", match(reference + "z".repeat(allowed), listOf(reference)).isOk)
            assertFalse(
                "length $length, ${allowed + 1} typos",
                match(reference + "z".repeat(allowed + 1), listOf(reference)).isOk,
            )
        }
    }

    @Test
    fun `the length of the answer does not affect the number of allowed typos`() {
        assertTrue(match("wate", listOf("water")).isOk)
        assertFalse(match("wat", listOf("water")).isOk)
    }

    @Test
    fun `an empty reference accepts up to two characters`() {
        // Length 0 has no case of its own and falls through to the long string formula.
        assertTrue(match("ab", listOf("")).isOk)
        assertFalse(match("abc", listOf("")).isOk)
    }

    // --------------------------------------------------------- Several candidates

    @Test
    fun `nothing matches an empty accepted list`() {
        assertSame(AnswerVerdict.NOK_WITHOUT_RETRY, match("water", emptyList()))
    }

    @Test
    fun `the closest accepted answer wins, whatever the order`() {
        assertEquals("waters", match("waters", listOf("water", "waters")).matchedAnswer)
        assertEquals("waters", match("waters", listOf("waters", "water")).matchedAnswer)
    }

    @Test
    fun `the first accepted answer wins a tie`() {
        assertEquals("wager", match("waxer", listOf("wager", "water")).matchedAnswer)
        assertEquals("water", match("waxer", listOf("water", "wager")).matchedAnswer)
    }

    @Test
    fun `a rejected answer that is a better match makes the answer wrong`() {
        for (action in CloseEnoughAction.values()) {
            assertSame(
                "$action",
                AnswerVerdict.NOK_WITHOUT_RETRY,
                match("wafer", listOf("water"), listOf("wafer"), action),
            )
        }
    }

    @Test
    fun `an accepted answer wins a tie with a rejected one`() {
        assertTrue(match("water", listOf("water"), listOf("water")).isOk)
        assertTrue(match("waxer", listOf("water"), listOf("wafer")).isOk)
    }

    @Test
    fun `a rejected answer outside its own threshold does not count`() {
        assertTrue(match("cats", listOf("cars"), listOf("cat")).isOk)
    }

    // -------------------------------------------------------------------- Clean up

    @Test
    fun `case is ignored`() {
        assertTrue(cleansToSame("BIG Water", "big wATER"))
    }

    @Test
    fun `white space is trimmed and collapsed`() {
        assertTrue(cleansToSame("  big \t\n  water ", "big water"))
        assertTrue(cleansToSame("big\u3000water", "big water"))
        assertTrue(cleansToSame("big\u00A0water", "big water"))
        assertFalse(cleansToSame("bigwater", "big water"))
    }

    @Test
    fun `control, format and unassigned characters count as white space`() {
        assertTrue(cleansToSame("big\u0000water", "big water"))
        assertTrue(cleansToSame("big\u200Bwater", "big water"))
        assertTrue(cleansToSame("big\u0378water", "big water"))
    }

    @Test
    fun `digits of other scripts become ascii digits`() {
        // The zero of every script in the replacement table.
        val zeroes = listOf(
            0x0660, 0x06F0, 0x07C0, 0x0966, 0x09E6, 0x0A66, 0x0AE6, 0x0B66, 0x0BE6, 0x0C66, 0x0CE6, 0x0D66,
            0x0E50, 0x0ED0, 0x0F20, 0x1040, 0x1090, 0x17E0, 0x1810, 0x1946, 0x19D0, 0x1A80, 0x1A90, 0x1B50,
            0x1BB0, 0x1C40, 0x1C50, 0xA620, 0xA8D0, 0xA900, 0xA9D0, 0xAA50, 0xABF0, 0xFF10, 0x104A0, 0x11066,
            0x110F0, 0x11136, 0x111D0, 0x116C0, 0x1D7CE, 0x1D7D8, 0x1D7E2, 0x1D7EC, 0x1D7F6,
        )
        for (zero in zeroes) {
            for (digit in 0..9) {
                val typed = String(Character.toChars(zero + digit))
                assertTrue("U+%04X".format(zero + digit), cleansToSame(typed, digit.toString()))
            }
        }
    }

    @Test
    fun `typographic punctuation becomes ascii punctuation`() {
        val replacements = mapOf(
            '-' to "\u05BE\u1400\u2010\u2011\u2012\u2013\u2014\u2015\u2E3A\u2E3B\uFE58\uFE63\uFF0D\u2043\u058A",
            '\'' to "\u201A\u055A\u055B\u05F3\u2032\u2035\uFF07\u00B4\u02F4\uFF40\u2018\u201B\u2019",
            '"' to "\u201E\u301D\u301E\u301F\u05F4\u2033\u2036\u02DD\u02F5\u02F6\u201C\u201F\u201D",
            '.' to "\u066B\uFE12\uFE52\uFF0E\uFF61\uFF65",
            ',' to "\u066C\uFE10\uFE11\uFE50\uFE51\uFF0C\uFF64",
            '?' to "\uFE16\uFE56\uFF1F",
            '!' to "\uFE57\uFF01",
            ';' to "\uFE54\uFF1B",
            ':' to "\uFE55\uFF1A",
            '#' to "\uFE5F\uFF03",
            '&' to "\uFE60\uFF06",
            '*' to "\uFE61\uFF0A",
            '\\' to "\uFE68\uFF3C",
            '%' to "\uFE6A\uFF05",
            '@' to "\uFE6B\uFF20",
            '/' to "\uFF0F",
        )
        for ((ascii, variants) in replacements) {
            for (typed in variants) {
                assertTrue("U+%04X".format(typed.code), cleansToSame("a${typed}b", "a${ascii}b"))
            }
        }
    }

    @Test
    fun `punctuation outside the table is left alone`() {
        assertFalse(cleansToSame("a\u3001b", "a,b"))
        assertFalse(cleansToSame("a\u3002b", "a.b"))
    }

    @Test
    fun `a fullwidth quotation mark becomes a question mark`() {
        // Looks like a slip in the replacement table, locked in as is.
        assertTrue(cleansToSame("a\uFF02b", "a?b"))
        assertFalse(cleansToSame("a\uFF02b", "a\"b"))
    }

    @Test
    fun `the kana long vowel mark is left alone`() {
        // The table maps it to '-', but it is a letter and letters never reach the table.
        assertFalse(cleansToSame("a\u30FCb", "a-b"))
        assertTrue(cleansToSame("a\u30FCb", "a\u30FCb"))
    }

    @Test
    fun `punctuation is kept and counts as a typo`() {
        assertFalse(cleansToSame("father-in-law", "father in law"))
        assertTrue(match("father in law", listOf("father-in-law")).isNearMatch)
    }

    @Test
    fun `references are cleaned up too`() {
        val verdict = match("don't", listOf(" Don\u2019t "), action = REJECT)

        assertTrue(verdict.isOk)
        assertEquals(" Don\u2019t ", verdict.matchedAnswer)
    }
}
