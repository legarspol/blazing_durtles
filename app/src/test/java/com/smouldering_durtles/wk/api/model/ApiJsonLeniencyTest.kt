package com.smouldering_durtles.wk.api.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Locks in what the DTOs tolerate. kotlinx.serialization is stricter than Jackson by default, so
 * each of these turns into a failed sync if the replacement is not configured to match.
 */
class ApiJsonLeniencyTest {
    private fun startedAt(jsonValue: String): Long =
        decode<ApiStartAssignment>("""{"started_at": $jsonValue}""").startedAt

    @Test
    fun `unknown fields are ignored at every depth`() {
        val user = decode<ApiUser>(
            """{"level": 5, "new_field": {"a": [1]}, "subscription": {"max_level_granted": 60, "new_field": 1}}"""
        )
        assertEquals(5, user.level)
        assertEquals(60, user.subscription!!.maxLevelGranted)
    }

    @Test
    fun `an empty object gives the defaults`() {
        val assignment = decode<ApiAssignment>("{}")
        assertEquals(0L, assignment.subjectId)
        assertEquals(0L, assignment.startedAt)

        val user = decode<ApiUser>("{}")
        assertNull(user.id)
        assertNull(user.subscription)

        val metadata = decode<PronunciationAudio>("{}").metadata
        assertNull(metadata.gender)
        // Not 0: -1 means that the API did not say.
        assertEquals(-1L, metadata.sourceId)
        assertEquals(-1L, metadata.voiceActorId)
    }

    @Test
    fun `an explicit null for a number or boolean gives zero or false`() {
        val assignment = decode<ApiAssignment>("""{"srs_stage": null, "subject_id": null}""")
        assertEquals(0L, assignment.srsStageId)
        assertEquals(0L, assignment.subjectId)
        assertEquals(false, decode<Meaning>("""{"primary": null}""").isPrimary)
        // Null gives 0 even where a missing field gives -1.
        assertEquals(0L, decode<PronunciationAudioMeta>("""{"source_id": null}""").sourceId)
    }

    @Test
    fun `an explicit null for audio metadata gives default metadata`() {
        assertEquals(-1L, decode<PronunciationAudio>("""{"metadata": null}""").metadata.sourceId)
    }

    @Test
    fun `an explicit null for a list is accepted`() {
        // Jackson leaves a null in the field and callers store it as []. An empty list is as good.
        val subject = decode<ApiSubject>("""{"level": 1, "readings": null, "component_subject_ids": null}""")
        assertEquals(1, subject.level)
        assertTrue(subject.readings.isNullOrEmpty())
        assertTrue(subject.componentSubjectIds.isNullOrEmpty())
    }

    @Test
    fun `a missing timestamp reads as zero in all its forms`() {
        assertEquals(0L, startedAt("null"))
        assertEquals(0L, startedAt("\"\""))
        assertEquals(0L, startedAt("\"  \""))
        // Anything that is not a string is not a timestamp, even a plausible epoch value.
        assertEquals(0L, startedAt("1504654888980"))
    }

    @Test
    fun `timestamps keep milliseconds and drop the rest`() {
        val expected = Instant.parse("2017-09-05T23:41:28.980Z").toEpochMilli()
        assertEquals(expected, startedAt("\"2017-09-05T23:41:28.980679Z\""))
        assertEquals(expected, startedAt("\"2017-09-05T23:41:28.98Z\""))
        assertEquals(expected, startedAt("\" 2017-09-05T23:41:28.980Z \""))
    }

    @Test
    fun `timestamps honour a non-UTC offset`() {
        val expected = Instant.parse("2017-09-05T23:41:28Z").toEpochMilli()
        assertEquals(expected, startedAt("\"2017-09-06T08:41:28+09:00\""))
    }
}
