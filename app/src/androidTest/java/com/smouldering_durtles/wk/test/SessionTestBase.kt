package com.smouldering_durtles.wk.test

import android.content.ContentValues
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.preference.PreferenceManager
import com.smouldering_durtles.wk.WkApplication
import com.smouldering_durtles.wk.db.model.SessionItem
import com.smouldering_durtles.wk.db.model.Subject
import com.smouldering_durtles.wk.db.model.SubjectEntity
import com.smouldering_durtles.wk.enums.SubjectType
import com.smouldering_durtles.wk.model.AnswerVerdict
import com.smouldering_durtles.wk.model.FloatingUiState
import com.smouldering_durtles.wk.model.Question
import com.smouldering_durtles.wk.model.Session
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before

/**
 * Fixtures for the [Session] tests.
 *
 * They are instrumented because [Session] is a singleton wired to the application, its database and its
 * settings. Questions are chosen at random, so tests either use one item or assert what holds for any choice.
 *
 * Result upload is delayed by default here: finished items then stay PENDING, and no job is started that
 * would report them to the API.
 */
abstract class SessionTestBase {
    protected val session: Session = Session.getInstance()
    private lateinit var prefs: SharedPreferences
    private lateinit var savedPrefs: Map<String, *>

    @Before
    fun setUpSession() {
        waitUntil("the app has loaded its session") { session.isLoaded }
        prefs = PreferenceManager.getDefaultSharedPreferences(WkApplication.getInstance())
        savedPrefs = prefs.all
        prefs.edit().clear().commit()
        setPref("delay_result_upload", true)
        setPref("auto_download_audio", false)
        session.reset()
    }

    @After
    fun tearDownSession() {
        session.reset()
        prefs.edit().clear().commit()
        savedPrefs.forEach { (key, value) -> setPref(key, value) }
    }

    protected fun setPref(key: String, value: Any?) {
        val editor = prefs.edit()
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
            else -> error("unexpected type for $key: $value")
        }
        editor.commit()
    }

    /** The settings under "advanced" are ignored unless that is enabled as a whole. */
    protected fun setAdvancedPref(key: String, value: Any) {
        setPref("enable_advanced", true)
        setPref(key, value)
    }

    protected fun waitUntil(what: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30_000
        while (!condition()) {
            assertTrue("timed out waiting until $what", SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(20)
        }
    }

    protected fun entity(id: Long, type: SubjectType) = SubjectEntity().also {
        it.id = id
        it.type = type
        it.level = 1
        it.characters = "一"
        it.srsSystemId = 1
        it.srsStageId = 3
        it.meanings = """[{"meaning":"One","primary":true,"accepted_answer":true}]"""
        it.unlockedAt = 1
        it.availableAt = 1
        if (type == SubjectType.WANIKANI_KANJI) {
            it.readings = """[{"reading":"いち","primary":true,"accepted_answer":true,"type":"onyomi"},""" +
                """{"reading":"ひと","primary":false,"accepted_answer":false,"type":"kunyomi"}]"""
        }
    }

    protected fun subject(id: Long, type: SubjectType, change: SubjectEntity.() -> Unit = {}) =
        Subject(entity(id, type).apply(change))

    /** One question: meaning. */
    protected fun radical(id: Long, change: SubjectEntity.() -> Unit = {}) =
        subject(id, SubjectType.WANIKANI_RADICAL, change)

    /** Two questions: meaning and reading. */
    protected fun kanji(id: Long, change: SubjectEntity.() -> Unit = {}) =
        subject(id, SubjectType.WANIKANI_KANJI, change)

    protected fun radicals(count: Int) = (1L..count).map { radical(it) }

    protected val question: Question get() = requireNotNull(session.currentQuestion) { "no current question" }

    protected fun item(id: Long): SessionItem = requireNotNull(session.findItemBySubjectId(id))

    protected fun submit(answer: String): AnswerVerdict {
        FloatingUiState.setCurrentAnswer(answer)
        return session.submit(null)
    }

    protected fun submitCorrect(): AnswerVerdict = submit(if (question.type.isReading) "いち" else "one")

    protected fun submitIncorrect(): AnswerVerdict = submit(if (question.type.isReading) "に" else "wrong")

    protected fun answerAndAdvance(correct: Boolean) {
        session.chooseQuestion()
        if (correct) submitCorrect() else submitIncorrect()
        session.advance()
    }

    /** Start a review of one subject, with its reading as the current question. */
    protected fun chooseReadingQuestion(subject: Subject = kanji(1)) {
        setAdvancedPref("review_reading_first", true)
        session.startNewReviewSession(listOf(subject))
        session.chooseQuestion()
        assertTrue(question.type.isReading)
    }

    protected fun assertFinishing() {
        // There is no public getter for the state itself; FINISHING is the only one left.
        assertFalse(session.isActive)
        assertFalse(session.isInactive)
        session.chooseQuestion()
        assertNull(session.currentQuestion)
    }

    /** A row for the subject table. The columns left out by the fixtures are 0, "not set" in this table. */
    protected fun subjectRow(entity: SubjectEntity) = ContentValues().apply {
        for (column in NOT_NULL_COLUMNS) {
            put(column, 0)
        }
        put("id", entity.id)
        put("object", requireNotNull(entity.type).dbTypeName)
        put("level", entity.level)
        put("characters", entity.characters)
        put("srsSystemId", entity.srsSystemId)
        put("srsStage", entity.srsStageId)
        put("meanings", entity.meanings)
        put("readings", entity.readings)
        put("componentSubjectIds", entity.componentSubjectIds)
        put("unlockedAt", entity.unlockedAt)
        put("availableAt", entity.availableAt)
    }

    private companion object {
        val NOT_NULL_COLUMNS = listOf(
            "numStars", "hiddenAt", "lessonPosition", "assignmentId", "burnedAt", "passedAt", "resurrectedAt",
            "startedAt", "lastIncorrectAnswer", "assignmentPatched", "studyMaterialId", "studyMaterialPatched",
            "reviewStatisticId", "meaningCorrect", "meaningIncorrect", "meaningMaxStreak", "meaningCurrentStreak",
            "readingCorrect", "readingIncorrect", "readingMaxStreak", "readingCurrentStreak", "percentageCorrect",
            "leechScore", "statisticPatched", "frequency", "joyoGrade", "jlptLevel",
        )
    }
}
