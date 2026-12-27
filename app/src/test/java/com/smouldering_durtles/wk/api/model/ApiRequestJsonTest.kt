package com.smouldering_durtles.wk.api.model

import org.junit.Test
import java.time.Instant

/**
 * Locks in the exact JSON of every request body. A decode-and-compare round trip is not enough
 * here: it still passes when a zero or null field is left out, but WaniKani would notice.
 */
class ApiRequestJsonTest {
    private val timestamp = Instant.parse("2017-09-05T23:41:28.980Z").toEpochMilli()

    @Test
    fun `create review`() {
        val request = ApiCreateReview()
        request.review.subjectId = 8761
        request.review.incorrectMeaningAnswers = 1
        request.review.incorrectReadingAnswers = 2
        request.review.createdAt = timestamp

        assertJsonEquals(
            """
            {"review": {
              "subject_id": 8761,
              "incorrect_meaning_answers": 1,
              "incorrect_reading_answers": 2,
              "created_at": "2017-09-05T23:41:28.98Z"
            }}
            """,
            encode(request)
        )
    }

    @Test
    fun `create review with no mistakes and no timestamp still sends every field`() {
        val request = ApiCreateReview()
        request.review.subjectId = 8761

        assertJsonEquals(
            """
            {"review": {
              "subject_id": 8761,
              "incorrect_meaning_answers": 0,
              "incorrect_reading_answers": 0,
              "created_at": null
            }}
            """,
            encode(request)
        )
    }

    @Test
    fun `start assignment`() {
        val request = ApiStartAssignment()
        assertJsonEquals("""{"started_at": null}""", encode(request))

        request.startedAt = timestamp
        assertJsonEquals("""{"started_at": "2017-09-05T23:41:28.98Z"}""", encode(request))
    }

    @Test
    fun `a timestamp on a whole second has no fraction`() {
        val request = ApiStartAssignment()
        request.startedAt = Instant.parse("2017-09-05T23:41:00Z").toEpochMilli()
        assertJsonEquals("""{"started_at": "2017-09-05T23:41:00Z"}""", encode(request))
    }

    @Test
    fun `update study material leaves out the id`() {
        val request = ApiUpdateStudyMaterial()
        request.studyMaterial.setId(99)
        request.studyMaterial.subjectId = 241
        request.studyMaterial.meaningNote = "note \"quoted\"\nsecond line"
        request.studyMaterial.readingNote = "いち"
        request.studyMaterial.meaningSynonyms = listOf("burn", "sizzle")

        assertJsonEquals(
            """
            {"study_material": {
              "subject_id": 241,
              "meaning_note": "note \"quoted\"\nsecond line",
              "reading_note": "いち",
              "meaning_synonyms": ["burn", "sizzle"]
            }}
            """,
            encode(request)
        )
    }

    @Test
    fun `clearing a study material sends nulls and an empty list`() {
        val request = ApiUpdateStudyMaterial()
        request.studyMaterial.subjectId = 241

        assertJsonEquals(
            """
            {"study_material": {
              "subject_id": 241,
              "meaning_note": null,
              "reading_note": null,
              "meaning_synonyms": []
            }}
            """,
            encode(request)
        )
    }
}
