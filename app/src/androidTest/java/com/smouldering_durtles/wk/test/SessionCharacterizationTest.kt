package com.smouldering_durtles.wk.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smouldering_durtles.wk.WkApplication
import com.smouldering_durtles.wk.db.model.Subject
import com.smouldering_durtles.wk.enums.QuestionChoiceReason
import com.smouldering_durtles.wk.enums.SessionItemState
import com.smouldering_durtles.wk.enums.SessionType
import com.smouldering_durtles.wk.enums.SubjectType
import com.smouldering_durtles.wk.fragments.AbstractSessionFragment
import com.smouldering_durtles.wk.fragments.AnkiSessionFragment
import com.smouldering_durtles.wk.fragments.AnsweredSessionFragment
import com.smouldering_durtles.wk.fragments.LessonSessionFragment
import com.smouldering_durtles.wk.fragments.SummarySessionFragment
import com.smouldering_durtles.wk.fragments.UnansweredSessionFragment
import com.smouldering_durtles.wk.model.AnswerVerdict
import com.smouldering_durtles.wk.model.FloatingUiState
import com.smouldering_durtles.wk.model.Session
import com.smouldering_durtles.wk.model.TypefaceConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Characterization tests for the [Session] state machine: choosing, answering, undoing and ending.
 * Ordering and selection settings are in [SessionSettingsCharacterizationTest], reloading in
 * [SessionLoadCharacterizationTest].
 */
@RunWith(AndroidJUnit4::class)
class SessionCharacterizationTest : SessionTestBase() {
    // -------------------------------------------------------------------- Starting

    @Test
    fun startingWithoutSubjectsThrows() {
        assertThrows(IllegalArgumentException::class.java) { session.startNewReviewSession(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { session.startNewLessonSession(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { session.startNewSelfStudySession(emptyList()) }
        assertTrue(session.isInactive)
    }

    @Test
    fun aNewReviewSessionIsActiveWithoutACurrentQuestion() {
        session.startNewReviewSession(listOf(radical(1), kanji(2)))

        assertTrue(session.isActive)
        assertEquals(SessionType.REVIEW, session.type)
        assertEquals(2, session.numActiveItems)
        assertEquals(0, session.numStartedItems)
        assertEquals("0/2", session.progressText)
        assertNull(session.currentQuestion)
        assertNull(session.currentItem)
        assertEquals(-1L, session.lastFinishedSubjectId)
        assertFalse(session.canUndo())
        assertTrue(session.canBeAbandoned())
    }

    @Test
    fun itemsStartWithTheQuestionsTheyDoNotNeedMarkedDone() {
        session.startNewReviewSession(listOf(radical(1), kanji(2)))

        assertEquals(listOf(false, true, true, true), (1..4).map { item(1).isQuestionDone(it) })
        assertEquals(listOf(false, false, true, true), (1..4).map { item(2).isQuestionDone(it) })
        assertEquals(3L, item(1).getSrsStage().id)
    }

    @Test
    fun aSessionIsCutToItsMaximumSize() {
        setPref("max_review_session_size", "3")

        session.startNewReviewSession(radicals(8))

        assertEquals(3, session.items.size)
    }

    // --------------------------------------------------------- Choosing a question

    @Test
    fun choosingAgainKeepsTheCurrentQuestion() {
        session.startNewReviewSession(radicals(20))
        session.chooseQuestion()
        val chosen = question

        repeat(5) { session.chooseQuestion() }

        assertSame(chosen, session.currentQuestion)
        assertSame(chosen.item, session.currentItem)
    }

    @Test
    fun readingFirstAndMeaningFirstDecideTheFirstQuestionOfAnItem() {
        setPref("enable_advanced", true)
        for ((key, reading) in listOf("review_reading_first" to true, "review_meaning_first" to false)) {
            setPref(key, true)
            session.startNewReviewSession((1L..8L).map { kanji(it) })
            repeat(8) {
                session.chooseQuestion()
                assertEquals(key, reading, question.type.isReading)
                session.skip()
            }
            setPref(key, false)
        }
    }

    @Test
    fun backToBackStaysOnAStartedItem() {
        setPref("enable_advanced", true)
        setPref("review_back_to_back", true)
        session.startNewReviewSession((1L..8L).map { kanji(it) })

        repeat(8) {
            session.chooseQuestion()
            val first = question
            submitCorrect()
            session.advance()
            session.chooseQuestion()
            assertSame(first.item, question.item)
            assertNotSame(first, question)
            submitCorrect()
            session.advance()
        }
    }

    @Test
    fun noNewItemsAreStartedOnceTenAreInProgress() {
        session.startNewReviewSession(radicals(30))
        while (session.numStartedItems < 10) {
            answerAndAdvance(correct = false)
        }

        repeat(20) {
            session.chooseQuestion()
            assertTrue(question.item.isStarted())
            session.skip()
        }
    }

    @Test
    fun aSkippedItemWaitsForThreeOtherQuestions() {
        session.startNewReviewSession(radicals(6))
        session.chooseQuestion()
        val skipped = question.item

        session.skip()

        assertEquals(3, skipped.choiceDelay)
        repeat(3) {
            session.chooseQuestion()
            assertNotSame(skipped, question.item)
            submitCorrect()
            session.advance()
        }
        assertEquals(0, skipped.choiceDelay)
    }

    // ------------------------------------------------------------------- Answering

    @Test
    fun aCorrectAnswerFinishesTheQuestionButDoesNotAdvance() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()

        assertTrue(submitCorrect().isOk)

        assertTrue(session.isAnswered)
        assertTrue(session.isCorrect)
        assertTrue(question.isFinished)
        assertTrue(item(1).isPending())
        assertEquals(1, session.numPendingItems)
        assertEquals("1/1", session.progressText.removePrefix("Wrapup: "))
        assertTrue(session.isActive)
    }

    @Test
    fun anItemIsFinishedWhenAllItsQuestionsAre() {
        session.startNewReviewSession(listOf(kanji(1)))

        answerAndAdvance(correct = true)
        assertTrue(item(1).isStarted())
        assertTrue(session.isActive)
        assertEquals(-1L, session.lastFinishedSubjectId)

        answerAndAdvance(correct = true)
        assertTrue(item(1).isPending())
        assertEquals(1L, session.lastFinishedSubjectId)
        assertFinishing()
    }

    @Test
    fun anIncorrectAnswerIsCountedAndTheQuestionComesBack() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question

        val verdict = submitIncorrect()

        assertFalse(verdict.isOk)
        assertFalse(verdict.isRetry)
        assertTrue(session.isAnswered)
        assertFalse(session.isCorrect)
        assertEquals(1, item(1).question1Incorrect)
        assertEquals(1, item(1).numAnswers)

        session.advance()
        assertFalse(session.isAnswered)
        assertNull(session.currentQuestion)
        assertEquals(3, item(1).choiceDelay)
        assertTrue(session.isActive)

        session.chooseQuestion()
        assertSame(asked, session.currentQuestion)
    }

    @Test
    fun mistakesLowerTheNewStage() {
        session.startNewReviewSession(listOf(radical(1)))
        assertEquals(4L, item(1).getNewSrsStage().id)

        answerAndAdvance(correct = false)

        assertEquals(2L, item(1).getNewSrsStage().id)
    }

    @Test
    fun anEmptyAnswerCanBeRetriedAndIsNotCounted() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()

        assertSame(AnswerVerdict.NOK_WITH_RETRY, submit(""))

        assertFalse(session.isAnswered)
        assertEquals(0, item(1).numAnswers)
    }

    @Test
    fun submittingAnAnsweredQuestionAgainRepeatsTheResult() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        submitIncorrect()

        val verdict = submitCorrect()

        assertFalse(verdict.isOk)
        assertFalse(verdict.isRetry)
        assertEquals(1, item(1).numAnswers)
    }

    @Test
    fun advanceNeedsAnAnswer() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question

        session.advance()
        session.advanceQuietly()

        assertSame(asked, session.currentQuestion)
    }

    @Test
    fun aReadingAnswerThatIsNotKanaCanBeRetried() {
        chooseReadingQuestion()

        assertSame(AnswerVerdict.NOK_WITH_RETRY, submit("ichi"))
        assertSame(AnswerVerdict.NOK_WITH_RETRY, submit("一"))
        assertFalse(session.isAnswered)
    }

    @Test
    fun aTrailingNInAReadingBecomesKana() {
        chooseReadingQuestion()

        submit("にn")

        assertEquals("にん", FloatingUiState.getCurrentAnswer())
        assertTrue(session.isAnswered)
    }

    @Test
    fun aKnownReadingThatIsNotTheAcceptedOneCanBeRetried() {
        chooseReadingQuestion()

        assertTrue(submit("ひと").isRetry)
        assertFalse(session.isAnswered)
        assertTrue(submit("イチ").isOk)
    }

    @Test
    fun ankiAnswersAndDontKnowCountLikeTypedOnes() {
        session.startNewReviewSession(listOf(radical(1)))

        session.chooseQuestion()
        session.submitAnkiIncorrect()
        assertTrue(session.isAnswered)
        assertFalse(session.isCorrect)
        session.submitAnkiCorrect()
        assertFalse("already answered", session.isCorrect)
        session.advance()

        session.chooseQuestion()
        session.submitDontKnow()
        assertFalse(session.isCorrect)
        session.advance()
        assertEquals(2, item(1).question1Incorrect)

        session.chooseQuestion()
        session.submitAnkiCorrect()
        assertTrue(session.isCorrect)
        assertTrue(item(1).isPending())
        assertEquals(3, item(1).numAnswers)
    }

    @Test
    fun withoutDelayedUploadAFinishedItemIsReportedAndCannotBeUndone() {
        setPref("delay_result_upload", false)
        session.startNewReviewSession(listOf(radical(1)))
        assertFalse(session.isDelayed)
        session.chooseQuestion()

        submitCorrect()

        assertTrue(item(1).isReported())
        assertFalse(session.canUndo())
        session.advance()
        assertFalse(session.canUndo())
        assertEquals(1, session.numReportedItems)
    }

    @Test
    fun selfStudyIsAlwaysDelayed() {
        setPref("delay_result_upload", false)

        session.startNewSelfStudySession(listOf(radical(1)))

        assertEquals(SessionType.SELF_STUDY, session.type)
        assertTrue(session.isDelayed)
    }

    // ------------------------------------------------------------------------ Undo

    @Test
    fun undoAndRetryReopensTheAnsweredQuestion() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question
        assertFalse("not answered yet", session.canUndo())
        submitIncorrect()

        session.undoAndRetry()

        assertSame(asked, session.currentQuestion)
        assertFalse(session.isAnswered)
        assertEquals(0, item(1).question1Incorrect)
        assertEquals(0, item(1).numAnswers)
    }

    @Test
    fun undoAfterAdvancingReopensAFinishingSession() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question
        submitCorrect()
        session.advance()
        assertFinishing()

        session.undoAndRetry()

        assertTrue(session.isActive)
        assertSame(asked, session.currentQuestion)
        assertTrue(item(1).isActive())
        assertFalse(question.isFinished)
        assertFalse("history is used up", session.canUndo())
    }

    @Test
    fun undoAndPutBackClearsTheCurrentQuestion() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question
        submitCorrect()

        session.undoAndPutBack()

        assertNull(session.currentQuestion)
        assertFalse(session.isAnswered)
        assertTrue(item(1).isActive())
        assertEquals(0, item(1).numAnswers)
        session.chooseQuestion()
        assertSame(asked, session.currentQuestion)
    }

    @Test
    fun undoAndPutBackAfterAdvancingReopensAFinishingSession() {
        session.startNewReviewSession(listOf(radical(1)))
        answerAndAdvance(correct = true)
        assertFinishing()

        session.undoAndPutBack()

        assertTrue(session.isActive)
        assertNull(session.currentQuestion)
        assertEquals(3, item(1).choiceDelay)
        session.chooseQuestion()
        assertNotNull(session.currentQuestion)
    }

    @Test
    fun ignoreTurnsAnIncorrectAnswerIntoACorrectOne() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        submitIncorrect()

        session.ignore()

        assertTrue(session.isAnswered)
        assertTrue(session.isCorrect)
        assertEquals(0, item(1).question1Incorrect)
        assertEquals(1, item(1).numAnswers)
        assertTrue(item(1).isPending())
        session.advance()
        assertFinishing()
    }

    @Test
    fun skipLeavesAnAnsweredQuestionAlone() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        submitIncorrect()

        session.skip()

        assertNotNull(session.currentQuestion)
        assertTrue(session.isAnswered)
    }

    // ---------------------------------------------------------------------- Ending

    @Test
    fun wrapupAbandonsTheItemsThatWereNotStarted() {
        session.startNewReviewSession(radicals(3))
        session.chooseQuestion()
        val started = question.item
        submitIncorrect()
        session.advance()
        assertTrue(session.canBeWrappedUp())

        session.wrapup()

        assertEquals(listOf(started), session.items.filter { it.isActive() })
        assertEquals(2, session.items.count { it.state == SessionItemState.ABANDONED })
        assertTrue(session.isActive)
        assertFalse(session.canBeWrappedUp())
        assertEquals("Wrapup: 0/1", session.progressText)

        answerAndAdvance(correct = true)
        assertFinishing()
    }

    @Test
    fun wrapupBeforeAnyAnswerEndsTheSession() {
        session.startNewReviewSession(radicals(3))
        session.chooseQuestion()

        session.wrapup()

        assertNull(session.currentItem)
        assertTrue(session.items.all { it.isAbandoned() })
        assertFinishing()
    }

    @Test
    fun finishClearsTheSessionInMemoryAndInTheDatabase() {
        val db = WkApplication.getDatabase()
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        assertEquals(SessionType.REVIEW, db.propertiesDao().getSessionType())
        assertEquals(1L, db.propertiesDao().getCurrentItemId())
        assertEquals(listOf(1L), db.sessionItemDao().getAll().map { it.id })

        session.finish()

        assertTrue(session.isInactive)
        assertFalse(session.canBeAbandoned())
        assertTrue(session.items.isEmpty())
        assertNull(session.currentQuestion)
        // The type is not reset, only the state is.
        assertEquals(SessionType.REVIEW, session.type)
        waitUntil("the finish job has run") { db.propertiesDao().getCurrentItemId() == 0L }
        assertEquals(SessionType.NONE, db.propertiesDao().getSessionType())
        assertTrue(db.sessionItemDao().getAll().isEmpty())
    }

    // --------------------------------------------------------------------- Lessons

    @Test
    fun aLessonSessionPresentsItemsBeforeTheQuiz() {
        session.startNewLessonSession(radicals(3))
        assertFalse(session.isActive)
        assertFalse(session.isInactive)
        session.chooseQuestion()
        assertSame(session.items[0], session.currentItem)
        assertTrue(session.isOnFirstLessonItem)
        assertEquals("1/3", session.progressText)

        session.moveToPreviousLessonItem()
        assertSame("no item before the first", session.items[0], session.currentItem)

        repeat(5) { session.moveToNextLessonItem() }
        assertSame("stops at the last", session.items[2], session.currentItem)
        assertTrue(session.isOnLastLessonItem)
        session.moveToPreviousLessonItem()
        assertSame(session.items[1], session.currentItem)

        session.startQuiz()
        assertTrue(session.isActive)
        assertNull(session.currentQuestion)
        repeat(3) { answerAndAdvance(correct = true) }
        assertFinishing()
    }

    @Test
    fun goingBackToThePresentationShowsTheLastItem() {
        session.startNewLessonSession(radicals(3))
        session.chooseQuestion()
        session.startQuiz()
        session.chooseQuestion()

        session.goBackToPresentation()

        assertFalse(session.isActive)
        assertSame(session.items[2], session.currentItem)
        assertEquals("3/3", session.progressText)
    }

    @Test
    fun wrappingUpThePresentationFinishesTheSession() {
        session.startNewLessonSession(radicals(3))
        session.chooseQuestion()

        session.wrapup()

        assertTrue(session.isInactive)
        assertTrue(session.items.isEmpty())
        waitUntil("the finish job has run") { WkApplication.getDatabase().propertiesDao().getCurrentItemId() == 0L }
    }

    // ----------------------------------------------------- Subject changes

    @Test
    fun anItemThatIsNoLongerEligibleIsAbandoned() {
        session.startNewReviewSession(radicals(2))
        assertTrue(session.isInterestedInSubject(1))
        assertFalse(session.isInterestedInSubject(3))

        session.onSubjectChange(Subject(entity(1, SubjectType.WANIKANI_RADICAL).also { it.availableAt = 0 }))

        assertTrue(item(1).isAbandoned())
        assertTrue(item(2).isActive())
        assertTrue(session.isActive)
    }

    @Test
    fun aLocalChangeDoesNotAbandonTheItem() {
        session.startNewReviewSession(radicals(1))
        val changed = entity(1, SubjectType.WANIKANI_RADICAL).also {
            it.availableAt = 0
            it.assignmentPatched = true
        }

        session.onSubjectChange(Subject(changed))

        assertTrue(item(1).isActive())
        assertEquals(0L, item(1).subject?.getAvailableAt())
    }

    @Test
    fun losingTheCurrentItemClearsTheQuestionAndItsHistory() {
        session.startNewReviewSession(listOf(radical(1)))
        answerAndAdvance(correct = false)
        session.chooseQuestion()
        assertTrue(session.canUndo())

        session.onSubjectChange(radical(1) { availableAt = 0 })

        assertNull(session.currentQuestion)
        assertNull(session.currentItem)
        assertFalse(session.canUndo())
        assertFinishing()
    }

    @Test
    fun itemsAreNotAbandonedDuringTheLessonPresentation() {
        session.startNewLessonSession(radicals(1))

        session.onSubjectChange(radical(1) { startedAt = 1 })

        assertTrue(item(1).isActive())
    }

    // ------------------------------------------------------------ Answer handling

    @Test
    fun closeEnoughAnswersFollowTheSetting() {
        val three = radical(1) { meanings = """[{"meaning":"Three","primary":true,"accepted_answer":true}]""" }
        fun submitTypo(action: String): AnswerVerdict {
            setPref("close_enough_action", action)
            session.startNewReviewSession(listOf(three))
            session.chooseQuestion()
            return submit("thre")
        }

        assertTrue(submitTypo("ACCEPT_WITH_TOAST").isNearMatch)
        assertTrue(session.isCorrect)
        assertTrue(FloatingUiState.showCloseToast)

        assertTrue(submitTypo("SHAKE_AND_RETRY").isRetry)
        assertFalse(session.isAnswered)
        assertEquals(0, item(1).numAnswers)

        assertFalse(submitTypo("REJECT").isOk)
        assertTrue(session.isAnswered)
        assertFalse(session.isCorrect)
        assertFalse(FloatingUiState.showCloseToast)
    }

    @Test
    fun otherMeaningsAreOfferedAfterACorrectAnswer() {
        session.startNewReviewSession(
            listOf(
                radical(1) {
                    meanings = listOf("One", "The One", "Single", "the single", "Unit").joinToString(",", "[", "]") {
                        """{"meaning":"$it","primary":false,"accepted_answer":true}"""
                    }
                },
            ),
        )
        session.chooseQuestion()

        submit("one")

        // Without the given answer, and without doubles that only differ in case or a leading "the".
        assertEquals("Single, Unit", FloatingUiState.alternativesForLastCorrectAnswer)
        assertTrue(FloatingUiState.showAlternativesToast)
    }

    @Test
    fun otherAcceptedReadingsAreOfferedAfterACorrectAnswer() {
        chooseReadingQuestion(
            kanji(1) {
                readings = """[{"reading":"いち","accepted_answer":true,"type":"onyomi"},""" +
                    """{"reading":"いつ","accepted_answer":true,"type":"onyomi"},""" +
                    """{"reading":"ひと","accepted_answer":false,"type":"kunyomi"}]"""
            },
        )

        submit("いち")

        assertEquals("いつ", FloatingUiState.alternativesForLastCorrectAnswer)
    }

    @Test
    fun aSingleMeaningHasNoAlternatives() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()

        submitCorrect()

        assertNull(FloatingUiState.alternativesForLastCorrectAnswer)
    }

    @Test
    fun finishingAnItemAnnouncesItsNewStage() {
        for (finish in listOf({ submitCorrect(); Unit }, { session.submitAnkiCorrect() })) {
            session.startNewReviewSession(listOf(radical(1)))
            session.chooseQuestion()
            FloatingUiState.showSrsStageChangedToast = false

            finish()

            assertTrue(FloatingUiState.showSrsStageChangedToast)
            assertEquals(3L, FloatingUiState.toastOldSrsStage.id)
            assertEquals(4L, FloatingUiState.toastNewSrsStage.id)
        }
    }

    @Test
    fun aReadingMustContainTheKanaOfTheSubject() {
        chooseReadingQuestion(vocab(1, "一つ", "ひとつ"))

        assertSame(AnswerVerdict.NOK_WITH_RETRY, submit("ひと"))
        assertSame(AnswerVerdict.NOK_WITH_RETRY, submit("ひとり"))
        assertFalse(session.isAnswered)
        assertTrue(submit("ひとつ").isOk)
    }

    @Test
    fun theKanaCheckIgnoresTildesAndReadsSmallKeAsKa() {
        chooseReadingQuestion(vocab(1, "〜ヶ月", "かげつ"))
        assertTrue(submit("かげつ").isOk)

        // Katakana and hiragana are the same for this check, but not for grading.
        chooseReadingQuestion(vocab(1, "ビル一", "ビルいち"))
        assertFalse(submit("びるいち").isRetry)
        assertTrue(session.isAnswered)
        assertFalse(session.isCorrect)
    }

    private fun vocab(id: Long, text: String, reading: String) = subject(id, SubjectType.WANIKANI_VOCAB) {
        characters = text
        readings = """[{"reading":"$reading","primary":true,"accepted_answer":true}]"""
    }

    @Test
    fun answeringWithoutACurrentQuestionDoesNothing() {
        session.startNewReviewSession(listOf(radical(1)))

        assertSame(AnswerVerdict.NOK_WITHOUT_RETRY, submit("one"))
        session.submitAnkiCorrect()
        session.submitAnkiIncorrect()
        session.submitDontKnow()

        assertFalse(session.isAnswered)
        assertEquals(0, item(1).numAnswers)
    }

    @Test
    fun theNextButtonIsFrozenAfterATypedIncorrectAnswer() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        submitIncorrect()
        assertFalse("no delay by default", session.isNextButtonFrozen)

        setPref("next_button_delay", "600")

        assertTrue(session.isNextButtonFrozen)
    }

    // ----------------------------------------------------------- More transitions

    @Test
    fun advancingQuietlyLeavesNoHistoryAndKeepsAFinishedQuestion() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question
        submitCorrect()

        session.advanceQuietly()

        assertNull(session.currentQuestion)
        assertFalse(session.isAnswered)
        assertFalse(session.canUndo())
        assertTrue(session.isActive)
        session.chooseQuestion()
        assertSame("the finished question is asked again", asked, session.currentQuestion)
    }

    @Test
    fun ignoreAfterAdvancingCorrectsThePreviousQuestion() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question
        submitIncorrect()
        session.advance()

        session.ignore()

        assertSame(asked, session.currentQuestion)
        assertSame(asked.item, session.currentItem)
        assertTrue(session.isCorrect)
        assertEquals(0, item(1).question1Incorrect)
        assertTrue(item(1).isPending())
        session.advance()
        assertFinishing()
    }

    @Test
    fun ignoreReopensAFinishingSession() {
        session.startNewReviewSession(listOf(radical(1)))
        answerAndAdvance(correct = true)
        assertFinishing()

        session.ignore()

        assertTrue(session.isActive)
        assertTrue(session.isAnswered)
        session.advance()
        assertFinishing()
    }

    @Test
    fun undoActionsWithoutAnythingToUndoDoNothing() {
        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()
        val asked = question

        session.undoAndRetry()
        session.undoAndPutBack()
        session.ignore()

        assertSame(asked, session.currentQuestion)
        assertFalse(session.isAnswered)
        assertEquals(0, item(1).numAnswers)
    }

    @Test
    fun undoGoesBackThroughTheHistory() {
        session.startNewReviewSession(radicals(3))
        val asked = List(3) {
            session.chooseQuestion()
            question.also {
                submitCorrect()
                session.advance()
            }
        }

        for (expected in asked.reversed()) {
            session.undoAndRetry()
            assertSame(expected, session.currentQuestion)
        }
        assertFalse(session.canUndo())
        assertEquals(3, session.numActiveItems)
    }

    @Test
    fun movingBetweenLessonItemsDuringAQuizOnlyClearsTheAnsweredFlag() {
        session.startNewReviewSession(listOf(radical(1)))
        for (move in listOf(session::moveToNextLessonItem, session::moveToPreviousLessonItem)) {
            session.chooseQuestion()
            submitIncorrect()
            val asked = question

            move()

            assertSame(asked, session.currentQuestion)
            // The flag is cleared before the check for a presentation, so the question can be answered twice.
            assertFalse(session.isAnswered)
        }
    }

    @Test
    fun goingBackToThePresentationIsNotRefusedInAReview() {
        // It logs that this is not a lesson, then does it anyway. The menu only offers it in a lesson.
        session.startNewReviewSession(listOf(radical(1)))

        session.goBackToPresentation()

        assertFalse(session.isActive)
        assertSame(item(1), session.currentItem)
        assertEquals("1/1", session.progressText)
    }

    @Test
    fun everyQuestionChangeRecordsItsReason() {
        fun assertReason(reason: QuestionChoiceReason) = assertEquals(reason, session.questionChoiceReason)

        session.startNewLessonSession(radicals(2))
        assertReason(QuestionChoiceReason.STARTING_LESSON_SESSION)
        session.chooseQuestion()
        assertReason(QuestionChoiceReason.STARTING_LESSON_SESSION)
        session.moveToNextLessonItem()
        assertReason(QuestionChoiceReason.MOVE_TO_NEXT_LESSON_ITEM)
        session.moveToPreviousLessonItem()
        assertReason(QuestionChoiceReason.MOVE_TO_PREVIOUS_LESSON_ITEM)
        session.startQuiz()
        assertReason(QuestionChoiceReason.STARTING_QUIZ)
        session.goBackToPresentation()
        assertReason(QuestionChoiceReason.BACK_TO_PRESENTATION)

        session.startNewSelfStudySession(radicals(2))
        assertReason(QuestionChoiceReason.STARTING_SELF_STUDY_SESSION)
        session.startNewReviewSession(radicals(2))
        assertReason(QuestionChoiceReason.STARTING_REVIEW_SESSION)
        session.chooseQuestion()
        session.skip()
        assertReason(QuestionChoiceReason.SKIP)
        answerAndAdvance(correct = false)
        assertReason(QuestionChoiceReason.NEXT_NATURAL)
        session.undoAndRetry()
        assertReason(QuestionChoiceReason.UNDO_AND_RETRY)
        submitIncorrect()
        session.undoAndPutBack()
        assertReason(QuestionChoiceReason.UNDO_AND_PUT_BACK)
        session.chooseQuestion()
        submitIncorrect()
        session.advanceQuietly()
        assertReason(QuestionChoiceReason.NEXT_FORCED)
        session.startNewReviewSession(radicals(2))
        session.chooseQuestion()
        session.wrapup()
        assertReason(QuestionChoiceReason.WRAPUP)
    }

    @Test
    fun movingInThePresentationNeedsACurrentItem() {
        session.startNewLessonSession(radicals(2))

        session.moveToNextLessonItem()
        session.moveToPreviousLessonItem()

        assertNull(session.currentItem)
        assertFalse(session.isOnFirstLessonItem)
        assertFalse(session.isOnLastLessonItem)
    }

    @Test
    fun theLastFinishedSubjectIsForgottenWhenInactive() {
        session.startNewReviewSession(radicals(2))
        answerAndAdvance(correct = true)
        assertTrue(session.lastFinishedSubjectId in 1L..2L)

        session.reset()

        assertEquals(-1L, session.lastFinishedSubjectId)
    }

    // ------------------------------------------------------------------ Fragments

    @Test
    fun theFragmentFollowsTheState() {
        session.startNewLessonSession(radicals(1))
        session.chooseQuestion()
        assertFragment(LessonSessionFragment::class.java)

        session.startQuiz()
        session.chooseQuestion()
        assertFragment(UnansweredSessionFragment::class.java)
        assertFragment(AnkiSessionFragment::class.java, ankiMode = true)

        submitCorrect()
        assertFragment(AnsweredSessionFragment::class.java)
        assertFragment(AnkiSessionFragment::class.java, ankiMode = true)

        session.advance()
        assertFragment(SummarySessionFragment::class.java)
    }

    /** The state asks for this kind of fragment, and keeps it until something forces a new one. */
    private fun assertFragment(expected: Class<out AbstractSessionFragment>, ankiMode: Boolean = false) {
        val fragment = session.getNewFragment(null, ankiMode)
        assertEquals(expected, fragment.javaClass)
        // Reads the item and question from its arguments, as it would once attached.
        expected.getDeclaredMethod("onCreateLocal").apply { isAccessible = true }.invoke(fragment)
        assertSame(fragment, session.getNewFragment(fragment, ankiMode))
    }

    @Test
    fun undoingForcesANewFragmentOnce() {
        session.startNewReviewSession(listOf(radical(1)))
        answerAndAdvance(correct = true)
        val summary = session.getNewFragment(null, false)
        assertSame(summary, session.getNewFragment(summary, false))

        session.undoAndRetry()
        submitCorrect()
        session.advance()

        val newSummary = session.getNewFragment(summary, false)
        assertNotSame(summary, newSummary)
        assertSame(newSummary, session.getNewFragment(newSummary, false))
    }

    @Test
    fun theDefaultTypefaceIsUsedWithoutAnItemOrSelectedFonts() {
        assertSame(TypefaceConfiguration.DEFAULT, session.getCurrentTypefaceConfiguration("一"))

        session.startNewReviewSession(listOf(radical(1)))
        session.chooseQuestion()

        assertSame(TypefaceConfiguration.DEFAULT, session.getCurrentTypefaceConfiguration("一"))
    }
}
