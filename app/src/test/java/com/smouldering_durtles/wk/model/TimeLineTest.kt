package com.smouldering_durtles.wk.model

import com.smouldering_durtles.wk.Constants.HOUR
import com.smouldering_durtles.wk.db.model.Subject
import com.smouldering_durtles.wk.db.model.SubjectEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Characterization tests for [TimeLine]. It reads the clock when created, so times are relative to its
 * first slot: anything before that slot is in the past, and slot 1 on is in the future.
 */
class TimeLineTest {
    private val timeLine = TimeLine(4)

    private fun subject(availableAt: Long) = Subject(SubjectEntity().also { it.availableAt = availableAt })

    /** Add a review that becomes available [minutes] after the start of slot [slot]. */
    private fun addReview(slot: Int, minutes: Int = 0, requiredForLevelUp: Boolean = false): Subject {
        val subject = subject(timeLine.firstSlot + slot * HOUR + minutes * 60_000L)
        timeLine.addReview(subject, requiredForLevelUp)
        return subject
    }

    @Test
    fun `the first slot is the top of the current hour`() {
        val before = System.currentTimeMillis()
        val firstSlot = TimeLine(1).firstSlot
        val after = System.currentTimeMillis()

        assertEquals(0L, firstSlot % HOUR)
        assertTrue(firstSlot in (before - before % HOUR)..after)
    }

    @Test
    fun `a new time line is empty`() {
        assertEquals(4, timeLine.size)
        assertEquals(List(4) { emptyList<Subject>() }, timeLine.timeLine)
        assertEquals(List(4) { 0 }, timeLine.numRequiredForLevelUp)
        assertFalse(timeLine.hasAvailableLessons())
        assertFalse(timeLine.hasAvailableReviews())
        assertFalse(timeLine.hasUpcomingReviews())
        assertFalse(timeLine.hasLongTermUpcomingReviews())
        assertEquals(0, timeLine.numUpcomingReviews)
        assertEquals(0, timeLine.numSingleSlotUpcomingReviews)
        assertEquals(0L, timeLine.upcomingReviewDate)
    }

    @Test
    fun `lessons are kept in the order added`() {
        val lessons = listOf(subject(0), subject(0))
        lessons.forEach(timeLine::addLesson)

        assertTrue(timeLine.hasAvailableLessons())
        assertEquals(2, timeLine.numAvailableLessons)
        assertEquals(lessons, timeLine.availableLessons)
    }

    @Test
    fun `past reviews are available and land in the first slot`() {
        val reviews = listOf(addReview(slot = -1), addReview(slot = -1000))

        assertTrue(timeLine.hasAvailableReviews())
        assertEquals(2, timeLine.numAvailableReviews)
        assertEquals(reviews, timeLine.availableReviews)
        assertEquals(reviews, timeLine.timeLine[0])
        assertFalse(timeLine.hasUpcomingReviews())
    }

    @Test
    fun `future reviews land in the slot of their hour`() {
        val start = addReview(slot = 1)
        val end = addReview(slot = 1, minutes = 59)
        val last = addReview(slot = 3)

        assertEquals(listOf(emptyList(), listOf(start, end), emptyList(), listOf(last)), timeLine.timeLine)
        assertFalse(timeLine.hasAvailableReviews())
        assertTrue(timeLine.hasUpcomingReviews())
        assertEquals(3, timeLine.numUpcomingReviews)
    }

    @Test
    fun `the first slot never counts as upcoming`() {
        // So a review due later in the current hour is neither available nor upcoming.
        timeLine.addReview(subject(timeLine.firstSlot + HOUR - 1), false)

        assertEquals(1, timeLine.timeLine[0].size)
        assertFalse(timeLine.hasUpcomingReviews())
        assertEquals(0, timeLine.numUpcomingReviews)
        assertEquals(0L, timeLine.upcomingReviewDate)
    }

    @Test
    fun `reviews without a date or beyond the last slot are dropped`() {
        timeLine.addReview(subject(0), true)
        addReview(slot = 4, requiredForLevelUp = true)

        assertFalse(timeLine.hasAvailableReviews())
        assertFalse(timeLine.hasUpcomingReviews())
        assertTrue(timeLine.timeLine.all { it.isEmpty() })
        assertEquals(List(4) { 0 }, timeLine.numRequiredForLevelUp)
    }

    @Test
    fun `items required for level up are counted per slot`() {
        addReview(slot = -5, requiredForLevelUp = true)
        addReview(slot = 2, requiredForLevelUp = true)
        addReview(slot = 2, requiredForLevelUp = true)
        addReview(slot = 2)

        assertEquals(listOf(1, 0, 2, 0), timeLine.numRequiredForLevelUp)
    }

    @Test
    fun `the next batch is the first upcoming slot with reviews`() {
        addReview(slot = 3)
        val first = addReview(slot = 2, minutes = 30)
        addReview(slot = 2, minutes = 10)

        assertEquals(2, timeLine.numSingleSlotUpcomingReviews)
        // The date of the review added first, not the earliest one in the slot.
        assertEquals(first.getAvailableAt(), timeLine.upcomingReviewDate)
    }

    @Test
    fun `long term reviews are whatever was set`() {
        timeLine.longTermUpcomingReviewDate = 123L
        timeLine.numLongTermUpcomingReviews = 7

        assertTrue(timeLine.hasLongTermUpcomingReviews())
        assertEquals(123L, timeLine.longTermUpcomingReviewDate)
        assertEquals(7, timeLine.numLongTermUpcomingReviews)
    }

    @Test
    fun `the lists are read only`() {
        val subject = subject(1)
        assertThrows(UnsupportedOperationException::class.java) { timeLine.availableLessons.add(subject) }
        assertThrows(UnsupportedOperationException::class.java) { timeLine.availableReviews.add(subject) }
        assertThrows(UnsupportedOperationException::class.java) { timeLine.timeLine.add(mutableListOf(subject)) }
        assertThrows(UnsupportedOperationException::class.java) { timeLine.numRequiredForLevelUp.add(1) }
    }
}
