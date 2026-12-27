package com.smouldering_durtles.wk.api.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Locks in how every response DTO reads the `data` object of a WaniKani API response. Every field
 * has a distinct value, so that two swapped fields fail as well as a missing one.
 */
class ApiResponseRoundTripTest {
    private fun millis(timestamp: String): Long = Instant.parse(timestamp).toEpochMilli()

    @Test
    fun `assignment`() {
        checkRoundTrip<ApiAssignment>(
            """
            {
              "created_at": "2017-09-04T20:15:30.123456Z",
              "subject_id": 8761,
              "subject_type": "radical",
              "srs_stage": 8,
              "unlocked_at": "2017-09-05T23:38:10.695133Z",
              "started_at": "2017-09-05T23:41:28.980679Z",
              "passed_at": "2017-09-07T17:14:14.491889Z",
              "burned_at": "2018-03-01T10:00:00.000000Z",
              "available_at": "2018-02-27T00:00:00.000000Z",
              "resurrected_at": "2018-04-02T11:30:15.250000Z",
              "hidden": false
            }
            """
        ) {
            assertEquals(8761L, it.subjectId)
            assertEquals(8L, it.srsStageId)
            assertEquals(millis("2017-09-05T23:38:10.695Z"), it.unlockedAt)
            assertEquals(millis("2017-09-05T23:41:28.980Z"), it.startedAt)
            assertEquals(millis("2017-09-07T17:14:14.491Z"), it.passedAt)
            assertEquals(millis("2018-03-01T10:00:00Z"), it.burnedAt)
            assertEquals(millis("2018-02-27T00:00:00Z"), it.availableAt)
            assertEquals(millis("2018-04-02T11:30:15.250Z"), it.resurrectedAt)
        }
    }

    @Test
    fun `level progression`() {
        checkRoundTrip<ApiLevelProgression>(
            """
            {
              "level": 42,
              "created_at": "2017-03-30T11:31:20.438432Z",
              "unlocked_at": "2017-03-30T11:31:21.438432Z",
              "started_at": "2017-03-30T11:31:22.438432Z",
              "passed_at": "2017-04-30T11:31:23.438432Z",
              "completed_at": "2017-05-30T11:31:24.438432Z",
              "abandoned_at": "2017-06-30T11:31:25.438432Z"
            }
            """
        ) {
            assertEquals(42, it.level)
            assertEquals(millis("2017-03-30T11:31:20.438Z"), it.createdAt)
            assertEquals(millis("2017-03-30T11:31:21.438Z"), it.unlockedAt)
            assertEquals(millis("2017-03-30T11:31:22.438Z"), it.startedAt)
            assertEquals(millis("2017-04-30T11:31:23.438Z"), it.passedAt)
            assertEquals(millis("2017-05-30T11:31:24.438Z"), it.completedAt)
            assertEquals(millis("2017-06-30T11:31:25.438Z"), it.abandonedAt)
        }
    }

    @Test
    fun `review statistic`() {
        checkRoundTrip<ApiReviewStatistic>(
            """
            {
              "created_at": "2017-09-05T23:38:10.964821Z",
              "subject_id": 8761,
              "subject_type": "radical",
              "meaning_correct": 1,
              "meaning_incorrect": 2,
              "meaning_max_streak": 3,
              "meaning_current_streak": 4,
              "reading_correct": 5,
              "reading_incorrect": 6,
              "reading_max_streak": 7,
              "reading_current_streak": 8,
              "percentage_correct": 9,
              "hidden": false
            }
            """
        ) {
            assertEquals(8761L, it.subjectId)
            assertEquals(1, it.meaningCorrect)
            assertEquals(2, it.meaningIncorrect)
            assertEquals(3, it.meaningMaxStreak)
            assertEquals(4, it.meaningCurrentStreak)
            assertEquals(5, it.readingCorrect)
            assertEquals(6, it.readingIncorrect)
            assertEquals(7, it.readingMaxStreak)
            assertEquals(8, it.readingCurrentStreak)
            assertEquals(9, it.percentageCorrect)
        }
    }

    @Test
    fun `srs system`() {
        checkRoundTrip<ApiSrsSystem>(
            """
            {
              "created_at": "2020-05-21T20:46:06.464460Z",
              "name": "Test system",
              "description": "The original SRS",
              "unlocking_stage_position": 10,
              "starting_stage_position": 11,
              "passing_stage_position": 15,
              "burning_stage_position": 19,
              "stages": [
                {"interval": null, "position": 10, "interval_unit": null},
                {"interval": 14400, "position": 11, "interval_unit": "seconds"}
              ]
            }
            """
        ) {
            assertEquals("Test system", it.name)
            assertEquals("The original SRS", it.description)
            assertEquals(10L, it.unlockingStagePosition)
            assertEquals(11L, it.startingStagePosition)
            assertEquals(15L, it.passingStagePosition)
            assertEquals(19L, it.burningStagePosition)
            val stages = it.stages.toList()
            assertEquals(2, stages.size)
            // The API sends null for the stages without an interval, which must read as 0.
            assertEquals(0L, stages[0].interval)
            assertEquals(10L, stages[0].position)
            assertNull(stages[0].intervalUnit)
            assertEquals(14400L, stages[1].interval)
            assertEquals(11L, stages[1].position)
            assertEquals("seconds", stages[1].intervalUnit)
        }
    }

    @Test
    fun `study material`() {
        checkRoundTrip<ApiStudyMaterial>(
            """
            {
              "created_at": "2017-09-30T01:42:13.453291Z",
              "subject_id": 241,
              "subject_type": "radical",
              "meaning_note": "I like turtles",
              "reading_note": "I like durtles",
              "meaning_synonyms": ["burn", "sizzle"],
              "hidden": false
            }
            """
        ) {
            assertEquals(241L, it.subjectId)
            assertEquals("I like turtles", it.meaningNote)
            assertEquals("I like durtles", it.readingNote)
            assertEquals(listOf("burn", "sizzle"), it.meaningSynonyms)
        }
    }

    @Test
    fun `summary`() {
        checkRoundTrip<ApiSummary>(
            """
            {
              "lessons": [
                {"available_at": "2018-04-11T21:00:00.000000Z", "subject_ids": [25, 26]}
              ],
              "next_reviews_at": "2018-04-11T21:00:00.000000Z",
              "reviews": [
                {"available_at": "2018-04-11T22:00:00.000000Z", "subject_ids": [21, 23, 24]},
                {"available_at": "2018-04-11T23:00:00.000000Z", "subject_ids": []}
              ]
            }
            """
        ) {
            assertEquals(1, it.lessons.size)
            assertEquals(millis("2018-04-11T21:00:00Z"), it.lessons[0].availableAt)
            assertEquals(listOf(25L, 26L), it.lessons[0].subjectIds)
            assertEquals(2, it.reviews.size)
            assertEquals(millis("2018-04-11T22:00:00Z"), it.reviews[0].availableAt)
            assertEquals(listOf(21L, 23L, 24L), it.reviews[0].subjectIds)
            assertEquals(millis("2018-04-11T23:00:00Z"), it.reviews[1].availableAt)
            assertEquals(emptyList<Long>(), it.reviews[1].subjectIds)
        }
    }

    @Test
    fun `user`() {
        checkRoundTrip<ApiUser>(
            """
            {
              "id": "5a6a5234-a392-4a87-8f3f-33342afe8a42",
              "username": "example_user",
              "level": 5,
              "max_level_granted_by_subscription": 3,
              "profile_url": "https://www.wanikani.com/users/example_user",
              "started_at": "2012-05-11T00:52:18.958466Z",
              "current_vacation_started_at": "2019-01-02T03:04:05.678901Z",
              "subscription": {
                "active": true,
                "type": "recurring",
                "max_level_granted": 60,
                "period_ends_at": "2018-12-11T13:32:19.485748Z"
              },
              "preferences": {"lessons_batch_size": 10}
            }
            """
        ) {
            // The only DTO whose data object carries its own ID, and it is a string.
            assertEquals("5a6a5234-a392-4a87-8f3f-33342afe8a42", it.id)
            assertEquals("example_user", it.username)
            assertEquals(5, it.level)
            assertEquals(3, it.maxLevelGrantedBySubscription)
            assertEquals(millis("2019-01-02T03:04:05.678Z"), it.currentVacationStartedAt)
            assertEquals(60, it.subscription!!.maxLevelGranted)
        }
    }

    @Test
    fun `vocabulary subject`() {
        checkRoundTrip<ApiSubject>(
            """
            {
              "created_at": "2012-02-28T08:04:47.000000Z",
              "hidden_at": "2020-01-02T03:04:05.000000Z",
              "document_url": "https://www.wanikani.com/vocabulary/one",
              "lesson_position": 7,
              "spaced_repetition_system_id": 2,
              "level": 3,
              "characters": "一",
              "slug": "one-slug",
              "meanings": [
                {"meaning": "One", "primary": true, "accepted_answer": false},
                {"meaning": "Single", "primary": false, "accepted_answer": true}
              ],
              "auxiliary_meanings": [
                {"meaning": "1", "type": "whitelist"},
                {"meaning": "Two", "type": "blacklist"}
              ],
              "readings": [
                {"reading": "いち", "primary": true, "accepted_answer": false},
                {"reading": "ひと", "primary": false, "accepted_answer": true}
              ],
              "meaning_mnemonic": "meaning <vocabulary>mnemonic</vocabulary>",
              "meaning_hint": "meaning hint",
              "reading_mnemonic": "reading mnemonic",
              "reading_hint": "reading hint",
              "component_subject_ids": [440, 441],
              "amalgamation_subject_ids": [2467, 2468],
              "visually_similar_subject_ids": [500],
              "parts_of_speech": ["numeral", "する verb"],
              "context_sentences": [
                {"en": "Let's meet up once.", "ja": "一ど、あいましょう。"}
              ],
              "pronunciation_audios": [
                {
                  "url": "https://cdn.wanikani.com/audios/3020.mp3",
                  "content_type": "audio/mpeg",
                  "metadata": {
                    "gender": "male",
                    "source_id": 2711,
                    "pronunciation": "いち",
                    "voice_actor_id": 2,
                    "voice_actor_name": "Kenichi",
                    "voice_description": "Tokyo accent"
                  }
                }
              ]
            }
            """
        ) {
            assertEquals(millis("2012-02-28T08:04:47Z"), it.createdAt)
            assertEquals(millis("2020-01-02T03:04:05Z"), it.hiddenAt)
            assertEquals("https://www.wanikani.com/vocabulary/one", it.documentUrl)
            assertEquals(7, it.lessonPosition)
            assertEquals(2L, it.srsSystemId)
            assertEquals(3, it.level)
            assertEquals("一", it.characters)
            assertEquals("one-slug", it.slug)
            assertEquals("meaning <vocabulary>mnemonic</vocabulary>", it.meaningMnemonic)
            assertEquals("meaning hint", it.meaningHint)
            assertEquals("reading mnemonic", it.readingMnemonic)
            assertEquals("reading hint", it.readingHint)
            assertEquals(listOf(440L, 441L), it.componentSubjectIds)
            assertEquals(listOf(2467L, 2468L), it.amalgamationSubjectIds)
            assertEquals(listOf(500L), it.visuallySimilarSubjectIds)
            assertEquals(listOf("numeral", "する verb"), it.partsOfSpeech)

            assertEquals(2, it.meanings.size)
            assertEquals("One", it.meanings[0].meaning)
            assertTrue(it.meanings[0].isPrimary)
            assertFalse(it.meanings[0].isAcceptedAnswer)
            assertEquals("Single", it.meanings[1].meaning)
            assertFalse(it.meanings[1].isPrimary)
            assertTrue(it.meanings[1].isAcceptedAnswer)

            assertEquals(2, it.auxiliaryMeanings.size)
            assertEquals("1", it.auxiliaryMeanings[0].meaning)
            assertEquals("whitelist", it.auxiliaryMeanings[0].type)
            assertEquals("Two", it.auxiliaryMeanings[1].meaning)
            assertEquals("blacklist", it.auxiliaryMeanings[1].type)

            assertEquals(2, it.readings.size)
            assertEquals("いち", it.readings[0].reading)
            assertTrue(it.readings[0].isPrimary)
            assertFalse(it.readings[0].isAcceptedAnswer)
            // Vocabulary readings have no type; only kanji readings do.
            assertNull(it.readings[0].type)
            assertEquals("ひと", it.readings[1].reading)
            assertFalse(it.readings[1].isPrimary)
            assertTrue(it.readings[1].isAcceptedAnswer)

            assertEquals(1, it.contextSentences.size)
            assertEquals("Let's meet up once.", it.contextSentences[0].english)
            assertEquals("一ど、あいましょう。", it.contextSentences[0].japanese)

            assertEquals(1, it.pronunciationAudios.size)
            val audio = it.pronunciationAudios[0]
            assertEquals("https://cdn.wanikani.com/audios/3020.mp3", audio.url)
            assertEquals("audio/mpeg", audio.contentType)
            assertEquals("male", audio.metadata.gender)
            assertEquals(2711L, audio.metadata.sourceId)
            assertEquals("いち", audio.metadata.pronunciation)
            assertEquals(2L, audio.metadata.voiceActorId)
            assertEquals("Kenichi", audio.metadata.voiceActorName)
            assertEquals("Tokyo accent", audio.metadata.voiceDescription)
        }
    }

    @Test
    fun `kanji reading types`() {
        checkRoundTrip<ApiSubject>(
            """
            {
              "readings": [
                {"type": "onyomi", "primary": true, "accepted_answer": true, "reading": "いち"},
                {"type": "kunyomi", "primary": false, "accepted_answer": false, "reading": "ひと"},
                {"type": "nanori", "primary": false, "accepted_answer": false, "reading": "かず"}
              ]
            }
            """
        ) {
            assertEquals(listOf("onyomi", "kunyomi", "nanori"), it.readings.map { reading -> reading.type })
        }
    }

    @Test
    fun `radical subject without characters or vocabulary-only fields`() {
        checkRoundTrip<ApiSubject>(
            """
            {
              "level": 1,
              "slug": "gun",
              "characters": null,
              "hidden_at": null,
              "character_images": [{"url": "https://cdn.wanikani.com/images/1.svg", "content_type": "image/svg+xml"}],
              "meanings": [{"meaning": "Gun", "primary": true, "accepted_answer": true}]
            }
            """
        ) {
            assertEquals("gun", it.slug)
            assertNull(it.characters)
            assertNull(it.readingMnemonic)
            assertEquals(0L, it.hiddenAt)
            assertEquals(emptyList<Reading>(), it.readings)
            assertEquals(emptyList<ContextSentence>(), it.contextSentences)
            assertEquals(emptyList<PronunciationAudio>(), it.pronunciationAudios)
            assertEquals(emptyList<Long>(), it.componentSubjectIds)
            assertEquals(emptyList<String>(), it.partsOfSpeech)
        }
    }
}
