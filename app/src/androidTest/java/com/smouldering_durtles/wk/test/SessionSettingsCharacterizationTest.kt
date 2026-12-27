package com.smouldering_durtles.wk.test

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smouldering_durtles.wk.WkApplication
import com.smouldering_durtles.wk.db.model.Subject
import com.smouldering_durtles.wk.enums.LessonOrder
import com.smouldering_durtles.wk.enums.ReviewOrder
import com.smouldering_durtles.wk.enums.SubjectType
import com.smouldering_durtles.wk.enums.SubjectType.WANIKANI_KANA_VOCAB
import com.smouldering_durtles.wk.enums.SubjectType.WANIKANI_KANJI
import com.smouldering_durtles.wk.enums.SubjectType.WANIKANI_RADICAL
import com.smouldering_durtles.wk.enums.SubjectType.WANIKANI_VOCAB
import com.smouldering_durtles.wk.model.Session
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Characterization tests for how the settings decide which items a [Session] gets, and in what order. */
@RunWith(AndroidJUnit4::class)
class SessionSettingsCharacterizationTest : SessionTestBase() {
    private val properties = WkApplication.getDatabase().propertiesDao()
    private var savedLevel = 0
    private var savedMaxLevel = 0

    /** The prefix of the settings of each session type, and how to start one. */
    private val starters = mapOf<String, (List<Subject>) -> Unit>(
        "lesson" to session::startNewLessonSession,
        "review" to session::startNewReviewSession,
        "self_study" to session::startNewSelfStudySession,
    )

    @Before
    fun setUpLevels() {
        savedLevel = properties.getUserLevel()
        savedMaxLevel = properties.getUserMaxLevelGranted()
        properties.setUserLevel(2)
        properties.setUserMaxLevelGranted(60)
    }

    @After
    fun tearDownLevels() {
        properties.setUserLevel(savedLevel)
        properties.setUserMaxLevelGranted(savedMaxLevel)
    }

    private fun startReview(vararg subjects: Subject): List<Long> {
        session.startNewReviewSession(subjects.toList())
        return session.items.map { it.id }
    }

    private fun subject(id: Long, type: SubjectType, level: Int) = subject(id, type) { this.level = level }

    // -------------------------------------------------------------------- Ordering

    /** Every combination of two levels, two types and two SRS stages. */
    private val mixed = listOf(1, 2).flatMap { level ->
        listOf(WANIKANI_RADICAL, WANIKANI_KANJI).flatMap { type ->
            listOf(2L, 3L).map { stage ->
                val id = level * 100L + type.order + stage
                subject(id, type) {
                    this.level = level
                    srsStageId = stage
                }
            }
        }
    }

    /** What an order sorts by, taken from its name: LEVEL_THEN_TYPE is level, then type. */
    private fun sortKey(order: String, subject: Subject): List<Int> = order.split("_THEN_").mapNotNull {
        when (it) {
            "LEVEL" -> subject.level
            "TYPE" -> subject.getTypeOrder()
            "SRS" -> subject.getSrsStage().id.toInt()
            "RADICALS" -> if (subject.getType().isRadical) 0 else 1
            "SHUFFLE" -> null
            else -> error("unknown order: $order")
        }
    }

    private fun assertSortedBy(order: String) {
        val keys = session.items.map { sortKey(order, it.subject!!) }
        assertEquals("$order: all items", mixed.map { it.id }.toSet(), session.items.map { it.id }.toSet())
        assertEquals(order, keys.sortedWith(compareBy({ it.getOrNull(0) }, { it.getOrNull(1) }, { it.getOrNull(2) })), keys)
        val ranks = keys.distinct()
        assertEquals("$order: one bucket per rank", keys.map { ranks.indexOf(it) }, session.items.map { it.bucket })
    }

    @Test
    fun reviewsAndSelfStudyFollowTheChosenOrder() {
        for (type in listOf("review", "self_study")) {
            for (order in ReviewOrder.values()) {
                setAdvancedPref("${type}_order", order.name)
                starters.getValue(type)(mixed.shuffled())
                assertSortedBy(order.name)
            }
        }
    }

    @Test
    fun lessonsFollowTheChosenOrder() {
        setPref("max_lesson_session_size", "8")
        for (order in LessonOrder.values()) {
            setAdvancedPref("lesson_order", order.name)
            session.startNewLessonSession(mixed.shuffled())
            assertSortedBy(order.name)
        }
    }

    @Test
    fun withoutAdvancedSettingsLessonsGoByLevelThenTypeAndReviewsAreShuffled() {
        setPref("max_lesson_session_size", "8")
        setPref("lesson_order", "TYPE_THEN_LEVEL")
        setPref("review_order", "LEVEL")

        session.startNewLessonSession(mixed.shuffled())
        assertSortedBy("LEVEL_THEN_TYPE")

        session.startNewReviewSession(mixed.shuffled())
        assertSortedBy("SHUFFLE")
    }

    @Test
    fun anOrderCanBeReversed() {
        for ((type, start) in starters) {
            setAdvancedPref("${type}_order", if (type == "lesson") "LEVEL_THEN_SHUFFLE" else "LEVEL")
            setPref("${type}_order_reversed", true)

            start(listOf(1, 3, 2).map { radical(it.toLong()) { level = it } })

            assertEquals(type, listOf(3L, 2L, 1L), session.items.map { it.id })
        }
    }

    @Test
    fun overdueItemsCanGoFirst() {
        val now = System.currentTimeMillis()
        for (type in listOf("review", "self_study")) {
            setAdvancedPref("${type}_order", "LEVEL")
            setPref("${type}_order_overdue_first", true)

            starters.getValue(type)(
                listOf(
                    radical(1) { level = 1; availableAt = now - 1 },
                    radical(2) { level = 2 },
                    radical(3) { level = 3 },
                ),
            )

            assertEquals(type, listOf(2L, 3L, 1L), session.items.map { it.id })
        }
    }

    @Test
    fun priorityItemsGoBeforeTheChosenOrder() {
        // The user is at level 2.
        val subjects = arrayOf(
            subject(1, WANIKANI_VOCAB, level = 1),
            subject(2, WANIKANI_KANJI, level = 2),
            subject(3, WANIKANI_VOCAB, level = 2),
            subject(4, WANIKANI_RADICAL, level = 3),
        )
        val expected = mapOf(
            "NONE" to listOf(1L, 2L, 3L, 4L),
            "RADICALS_FIRST" to listOf(4L, 1L, 2L, 3L),
            "CURRENT_LEVEL_FIRST" to listOf(2L, 3L, 1L, 4L),
            "CURRENT_LEVEL_RADICAL_KANJI_FIRST" to listOf(2L, 1L, 3L, 4L),
        )
        for ((priority, ids) in expected) {
            for ((type, start) in starters) {
                setAdvancedPref("${type}_order", "LEVEL_THEN_TYPE")
                setPref("${type}_order_priority", priority)
                start(subjects.toList().shuffled())
                assertEquals("$type $priority", ids, session.items.map { it.id })
            }
        }
    }

    @Test
    fun kanaVocabularyCountsAsRadicalOrKanjiForTheCurrentLevelPriority() {
        // The rule is "not vocabulary", and kana vocabulary has a flag of its own.
        setAdvancedPref("review_order", "LEVEL")
        setPref("review_order_priority", "CURRENT_LEVEL_RADICAL_KANJI_FIRST")

        assertEquals(
            listOf(2L, 1L),
            startReview(subject(1, WANIKANI_VOCAB, level = 1), subject(2, WANIKANI_KANA_VOCAB, level = 2)),
        )
    }

    @Test
    fun levelUpItemsAreTheUnpassedKanjiOfTheLevelAndTheirRadicals() {
        val kanjiId = 990_011L
        val database = WkApplication.getDatabase().openHelper.writableDatabase
        database.insert("subject", 0, subjectRow(entity(kanjiId, WANIKANI_KANJI).also {
            it.level = 2
            it.componentSubjectIds = "[990012]"
        }))
        try {
            setAdvancedPref("review_order", "LEVEL")
            setPref("review_order_priority", "LEVEL_UP_FIRST")
            val subjects = arrayOf(
                radical(1) { level = 1 },
                kanji(kanjiId) { level = 2 },
                radical(990_012) { level = 3 },
            )
            assertEquals(listOf(kanjiId, 990_012L, 1L), startReview(*subjects))

            // Passed items no longer hold up the level.
            subjects[1] = kanji(kanjiId) { level = 2; passedAt = 1 }
            assertEquals(listOf(990_012L, 1L, kanjiId), startReview(*subjects))

            // At the highest level of the subscription there is no next level to work towards.
            properties.setUserMaxLevelGranted(2)
            subjects[1] = kanji(kanjiId) { level = 2 }
            assertEquals(listOf(1L, kanjiId, 990_012L), startReview(*subjects))
        } finally {
            database.delete("subject", "id = $kanjiId", null)
        }
    }

    // ------------------------------------------------------------------- Selection

    @Test
    fun theOrderDecidesWhichItemsAreKept() {
        for ((type, start) in starters) {
            setAdvancedPref("${type}_order", if (type == "lesson") "LEVEL_THEN_SHUFFLE" else "LEVEL")
            setPref("max_${type}_session_size", "3")

            start((1L..8L).map { radical(it) { level = it.toInt() } }.shuffled())

            assertEquals(type, listOf(1L, 2L, 3L), session.items.map { it.id })
            assertEquals(type, listOf(0, 1, 2), session.items.map { it.bucket })
        }
    }

    @Test
    fun shufflingAfterSelectionKeepsTheSelectionInOneBucket() {
        for ((type, start) in starters) {
            setAdvancedPref("${type}_order", if (type == "lesson") "LEVEL_THEN_SHUFFLE" else "LEVEL")
            setPref("${type}_shuffle_after_selection", true)
            setPref("max_${type}_session_size", "3")

            start((1L..8L).map { radical(it) { level = it.toInt() } }.shuffled())

            assertEquals(type, setOf(1L, 2L, 3L), session.items.map { it.id }.toSet())
            assertEquals(type, listOf(0, 0, 0), session.items.map { it.bucket })
        }
    }

    @Test
    fun withoutAdvancedSettingsTheFirstItemsAreKeptAndSelectionRulesAreIgnored() {
        val radicals = (1L..4L).map { radical(it) }
        val kanji = (11L..14L).map { kanji(it) }
        for ((type, start) in starters) {
            setPref("max_${type}_session_size", "3")
            setPref("${type}_subjects_radical_max", 0)

            start(kanji + radicals)

            assertEquals(type, 3, session.items.size)
            if (type == "lesson") {
                // Lessons go by level, then type. The others are shuffled, so any three items are right.
                assertTrue("only radicals", session.items.all { it.subject!!.getType().isRadical })
            }
        }
    }

    /** Select 4 of 12 items, by level: 3 radicals and 3 kanji of level 1, then the same of level 2. */
    private fun selectWithRule(rule: String, value: Int): List<Subject> {
        setAdvancedPref("review_order", "LEVEL_THEN_TYPE")
        setPref("max_review_session_size", "4")
        setPref("review_subjects_$rule", value)
        val subjects = listOf(1, 2).flatMap { level ->
            listOf(WANIKANI_RADICAL, WANIKANI_KANJI).flatMap { type ->
                (1..3).map { subject(level * 100L + type.order + it, type, level) }
            }
        }
        session.startNewReviewSession(subjects.shuffled())
        setPref("review_subjects_$rule", -1)
        assertEquals(4, session.items.size)
        return session.items.map { it.subject!! }
    }

    @Test
    fun minimumsPullItemsIntoTheSelection() {
        assertEquals("no rule", 0, selectWithRule("current_min", -1).count { it.level == 2 })
        assertEquals(2, selectWithRule("current_min", 2).count { it.level == 2 })
        assertEquals(4, selectWithRule("earlier_min", 4).count { it.level == 1 })
        assertEquals("no rule", 1, selectWithRule("kanji_min", -1).count { it.getType().isKanji })
        assertEquals(3, selectWithRule("kanji_min", 3).count { it.getType().isKanji })
        assertEquals(4, selectWithRule("radical_min", 4).count { it.getType().isRadical })
    }

    @Test
    fun maximumsKeepItemsOutOfTheSelection() {
        assertEquals(1, selectWithRule("earlier_max", 1).count { it.level == 1 })
        assertEquals(1, selectWithRule("radical_max", 1).count { it.getType().isRadical })
        assertEquals(0, selectWithRule("kanji_max", 0).count { it.getType().isKanji })
    }

    @Test
    fun maximumsGiveWayToAFullSession() {
        setPref("review_subjects_radical_max", 0)

        assertEquals(1, selectWithRule("kanji_max", 1).count { it.getType().isKanji })
    }

    private fun selectVocabulary(type: SubjectType, rule: String, value: Int): Int {
        setAdvancedPref("review_order", "LEVEL")
        setPref("max_review_session_size", "4")
        setPref(rule, value)
        val others = (1L..4L).map { radical(it) { level = 2 } }
        session.startNewReviewSession((11L..14L).map { subject(it, type, level = 1) } + others)
        return session.items.count { it.subject!!.getType() == type }
    }

    @Test
    fun theVocabularyMaximumLimitsVocabulary() {
        assertEquals(1, selectVocabulary(WANIKANI_VOCAB, "review_subjects_vocabulary_max", 1))
    }

    @Test
    fun theKanaVocabularyMaximumDoesNotLimitKanaVocabulary() {
        // Selected kana vocabulary is never counted, so only a maximum of 0 has any effect.
        assertEquals(4, selectVocabulary(WANIKANI_KANA_VOCAB, "review_subjects_kana_vocabulary_max", 1))
        assertEquals(0, selectVocabulary(WANIKANI_KANA_VOCAB, "review_subjects_kana_vocabulary_max", 0))
    }

    // ------------------------------------------------------------------- Questions

    @Test
    fun questionsAreAskedBucketByBucket() {
        setAdvancedPref("review_order", "LEVEL")
        session.startNewReviewSession((1L..9L).map { radical(it) { level = (it.toInt() + 2) / 3 } }.shuffled())

        val levels = List(9) {
            session.chooseQuestion()
            question.item.level.also {
                submitCorrect()
                session.advance()
            }
        }

        assertEquals(listOf(1, 1, 1, 2, 2, 2, 3, 3, 3), levels)
    }

    @Test
    fun anUndoneQuestionOfAnEarlierBucketGoesToTheBackOfTheQueue() {
        // The comparison that looks for its place is the wrong way around for a queue in bucket order.
        setAdvancedPref("review_order", "LEVEL")
        session.startNewReviewSession((1L..3L).map { radical(it) { level = it.toInt() } })
        answerAndAdvance(correct = true)
        session.undoAndPutBack()

        val asked = List(3) {
            session.chooseQuestion()
            question.item.id.also {
                submitCorrect()
                session.advance()
            }
        }

        assertEquals(listOf(2L, 3L, 1L), asked)
    }

    @Test
    fun eachSessionTypeHasItsOwnQuestionOrderSettings() {
        for ((type, start) in starters) {
            for ((setting, reading) in listOf("reading_first" to true, "meaning_first" to false)) {
                setAdvancedPref("${type}_$setting", true)
                setPref("${type}_back_to_back", true)
                start((1L..4L).map { kanji(it) })
                if (type == "lesson") session.startQuiz()

                repeat(4) {
                    session.chooseQuestion()
                    val first = question
                    assertEquals("$type $setting", reading, first.type.isReading)
                    submitCorrect()
                    session.advance()

                    session.chooseQuestion()
                    assertSame("$type back to back", first.item, question.item)
                    assertNotSame(first, question)
                    submitCorrect()
                    session.advance()
                }
                setPref("${type}_$setting", false)
            }
        }
    }

    @Test
    fun onAndKunCanBeAskedSeparately() {
        setAdvancedPref("kanji_mode_onkun", true)
        session.startNewReviewSession(listOf(kanji(1)))
        assertTrue(session.isOnkun)
        assertEquals(listOf(false, true, false, false), (1..4).map { item(1).isQuestionDone(it) })

        val answers = mapOf(1 to "one", 3 to "いち", 4 to "ひと")
        val asked = List(3) {
            session.chooseQuestion()
            question.type.slot.also {
                assertTrue("slot $it", submit(answers.getValue(it)).isOk)
                session.advance()
            }
        }

        assertEquals(setOf(1, 3, 4), asked.toSet())
        assertFinishing()
    }

    @Test
    fun theOtherReadingCanBeRetriedWhenOnAndKunAreSeparate() {
        setAdvancedPref("kanji_mode_onkun", true)
        chooseReadingQuestion()

        assertTrue(submit(if (question.type.slot == 3) "ひと" else "いち").isRetry)
        assertFalse(session.isAnswered)
    }

    @Test
    fun aKanjiWithoutKunReadingsHasNoKunQuestion() {
        setAdvancedPref("kanji_mode_onkun", true)
        session.startNewReviewSession(
            listOf(kanji(1) { readings = """[{"reading":"いち","accepted_answer":true,"type":"onyomi"}]""" }),
        )
        assertTrue(item(1).isQuestionDone(4))

        repeat(2) { answerAndAdvance(correct = true) }

        assertFinishing()
    }
}
