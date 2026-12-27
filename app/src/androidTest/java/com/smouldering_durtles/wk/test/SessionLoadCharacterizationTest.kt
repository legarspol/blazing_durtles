package com.smouldering_durtles.wk.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smouldering_durtles.wk.WkApplication
import com.smouldering_durtles.wk.enums.QuestionChoiceReason
import com.smouldering_durtles.wk.enums.SessionType
import com.smouldering_durtles.wk.enums.SubjectType
import com.smouldering_durtles.wk.model.Session
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Characterization tests for [Session.load], which restores the session after the process was killed. */
@RunWith(AndroidJUnit4::class)
class SessionLoadCharacterizationTest : SessionTestBase() {
    private val db = WkApplication.getDatabase()

    // Ids no other test uses, so a late job of an earlier test can't touch these rows.
    private val ids = listOf(990_001L, 990_002L)

    @Before
    fun insertSubjects() {
        // Only finishing a session clears this, and other tests don't all finish theirs.
        db.propertiesDao().setCurrentItemId(0)
        for (id in ids) {
            db.openHelper.writableDatabase.insert("subject", 0, subjectRow(entity(id, SubjectType.WANIKANI_KANJI)))
        }
    }

    @After
    fun deleteSubjects() {
        db.openHelper.writableDatabase.delete("subject", "id IN (${ids.joinToString()})", null)
        db.sessionItemDao().deleteAll()
        db.propertiesDao().setSessionType(SessionType.NONE)
    }

    private val subjects get() = ids.map { kanji(it) }

    /** What a new process starts with. The constructor is private because [Session] is a singleton. */
    private fun loadInNewProcess(): Session {
        val constructor = Session::class.java.getDeclaredConstructor().apply { isAccessible = true }
        return constructor.newInstance().also { it.load() }
    }

    private fun waitUntilSaved(id: Long) {
        waitUntil("the answer is saved") { db.sessionItemDao().getById(id)?.numAnswers == item(id).numAnswers }
    }

    @Test
    fun withoutASavedSessionItStaysInactive() {
        db.propertiesDao().setSessionType(SessionType.NONE)

        val restored = loadInNewProcess()

        assertTrue(restored.isLoaded)
        assertTrue(restored.isInactive)
        assertEquals(SessionType.NONE, restored.type)
    }

    @Test
    fun aReviewIsRestoredAtItsCurrentQuestion() {
        session.startNewReviewSession(subjects)
        session.chooseQuestion()

        val restored = loadInNewProcess()

        assertTrue(restored.isActive)
        assertEquals(SessionType.REVIEW, restored.type)
        assertEquals(session.items.map { it.id }, restored.items.map { it.id })
        assertEquals(session.currentItem?.id, restored.currentItem?.id)
        assertEquals(session.currentQuestion?.type, restored.currentQuestion?.type)
        assertEquals(QuestionChoiceReason.LOAD, restored.questionChoiceReason)
        assertNotSame(session.currentItem, restored.currentItem)
        assertFalse(restored.canUndo())
    }

    @Test
    fun answersAreRestoredAndAFinishedQuestionIsNotCurrent() {
        session.startNewReviewSession(subjects.take(1))
        session.chooseQuestion()
        val answeredSlot = question.type.slot
        submitCorrect()
        waitUntilSaved(ids[0])

        val restored = loadInNewProcess()

        assertNull(restored.currentQuestion)
        assertEquals(1, restored.numStartedItems)
        restored.chooseQuestion()
        assertEquals(3 - answeredSlot, restored.currentQuestion?.type?.slot)
    }

    @Test
    fun aSessionWithOnlyPendingItemsIsRestoredAsFinishing() {
        session.startNewReviewSession(subjects.take(1))
        repeat(2) { answerAndAdvance(correct = true) }
        waitUntilSaved(ids[0])

        val restored = loadInNewProcess()

        assertFalse(restored.isActive)
        assertFalse(restored.isInactive)
        assertEquals(1, restored.numPendingItems)
    }

    @Test
    fun aLessonIsRestoredInItsPresentation() {
        session.startNewLessonSession(subjects)
        session.chooseQuestion()
        session.moveToNextLessonItem()

        val restored = loadInNewProcess()

        assertFalse(restored.isActive)
        assertFalse(restored.isInactive)
        assertEquals(session.currentItem?.id, restored.currentItem?.id)
        assertEquals("2/2", restored.progressText)
    }

    @Test
    fun aLessonQuizIsOnlyRestoredAsAQuizAfterTheFirstAnswer() {
        session.startNewLessonSession(subjects)
        session.chooseQuestion()
        session.startQuiz()
        session.chooseQuestion()
        assertFalse("back in the presentation", loadInNewProcess().isActive)

        val answered = question.item.id
        submitIncorrect()
        waitUntilSaved(answered)

        assertTrue(loadInNewProcess().isActive)
    }

    /** Finish the first of two items, and make the second one current without answering it. */
    private fun finishFirstItem() {
        repeat(2) { answerAndAdvance(correct = true) }
        session.chooseQuestion()
        assertEquals(ids[1], session.currentItem?.id)
        waitUntil("the first item is saved as pending") { db.sessionItemDao().getById(ids[0])?.isPending() == true }
    }

    /** Different levels, so that sorting by level puts the first item in front. */
    private val subjectsByLevel get() = ids.mapIndexed { i, id -> kanji(id) { level = i + 1 } }

    @Test
    fun aReviewIsRestoredAtTheItemAfterAFinishedOne() {
        setAdvancedPref("review_order", "LEVEL")
        session.startNewReviewSession(subjectsByLevel)
        finishFirstItem()

        val restored = loadInNewProcess()

        assertTrue(restored.isActive)
        assertEquals(1, restored.numPendingItems)
        assertEquals(ids[1], restored.currentItem?.id)
        assertEquals(session.currentQuestion?.type, restored.currentQuestion?.type)
    }

    @Test
    fun aLessonQuizIsRestoredInThePresentationWhenNoUnfinishedItemIsStarted() {
        session.startNewLessonSession(subjectsByLevel)
        session.chooseQuestion()
        session.startQuiz()
        finishFirstItem()
        assertTrue(session.isActive)

        val restored = loadInNewProcess()

        assertFalse(restored.isActive)
        assertFalse(restored.isInactive)
        assertEquals(1, restored.numPendingItems)
        assertEquals(ids[1], restored.currentItem?.id)
    }

    @Test
    fun itemsThatAreGoneOrNoLongerEligibleAreLeftOut() {
        session.startNewReviewSession(subjects + kanji(990_003))
        db.openHelper.writableDatabase.execSQL("UPDATE subject SET availableAt = 0 WHERE id = ${ids[0]}")

        val restored = loadInNewProcess()

        assertEquals(listOf(ids[1]), restored.items.map { it.id })
    }

    @Test
    fun withoutAnyItemLeftTheSessionIsInactiveButKeepsItsType() {
        session.startNewReviewSession(listOf(kanji(990_003)))

        val restored = loadInNewProcess()

        assertTrue(restored.isInactive)
        assertEquals(SessionType.REVIEW, restored.type)
    }

    @Test
    fun loadingASecondTimeDoesNothing() {
        session.startNewReviewSession(subjects)
        val restored = loadInNewProcess()
        val items = restored.items.toList()
        db.sessionItemDao().deleteAll()

        restored.load()

        assertEquals(items, restored.items)
    }

    @Test
    fun orderSettingsAreReadAgainWithoutReorderingTheItems() {
        session.startNewSelfStudySession(subjects)
        val order = session.items.map { it.id }
        setAdvancedPref("self_study_order", "LEVEL")
        setPref("self_study_order_reversed", true)
        setPref("self_study_order_overdue_first", true)
        setPref("self_study_reading_first", true)

        val restored = loadInNewProcess()

        assertEquals(order, restored.items.map { it.id })
        restored.chooseQuestion()
        assertNotNull(restored.currentQuestion)
        assertTrue(restored.currentQuestion!!.type.isReading)
    }
}
