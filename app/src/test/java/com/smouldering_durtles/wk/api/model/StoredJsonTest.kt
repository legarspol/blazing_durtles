package com.smouldering_durtles.wk.api.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Some DTOs are also a storage format: `SubjectSyncDao` and `GetSrsSystemsTask` write lists of them
 * into text columns as JSON. Rows written by the old library must stay readable by the new one, and
 * the Room schema check cannot see a change here.
 *
 * Each test pins the exact JSON written today, then reads that same literal back. The exception is
 * pronunciation audio, where existing rows contain two keys that do not have to be written.
 */
class StoredJsonTest {
    private inline fun <reified T> checkStored(value: List<T>, stored: String, check: (List<T>) -> Unit) {
        assertJsonEquals(stored, encode(value))
        check(decode(stored))
    }

    @Test
    fun `meanings`() {
        val meaning = Meaning()
        meaning.meaning = "One"
        meaning.isPrimary = true

        checkStored(
            listOf(meaning),
            """[{"meaning": "One", "primary": true, "accepted_answer": false}]"""
        ) {
            assertEquals("One", it.single().meaning)
            assertTrue(it.single().isPrimary)
            assertFalse(it.single().isAcceptedAnswer)
        }
    }

    @Test
    fun `auxiliary meanings`() {
        val meaning = AuxiliaryMeaning()
        meaning.meaning = "1"
        meaning.type = "whitelist"

        checkStored(listOf(meaning), """[{"meaning": "1", "type": "whitelist"}]""") {
            assertEquals("1", it.single().meaning)
            assertTrue(it.single().isWhiteList)
            assertFalse(it.single().isBlackList)
        }
    }

    @Test
    fun `readings`() {
        val kanji = Reading()
        kanji.reading = "いち"
        kanji.type = "onyomi"
        kanji.isAcceptedAnswer = true
        val vocabulary = Reading()
        vocabulary.reading = "ひと"

        checkStored(
            listOf(kanji, vocabulary),
            """
            [
              {"reading": "いち", "primary": false, "accepted_answer": true, "type": "onyomi"},
              {"reading": "ひと", "primary": false, "accepted_answer": false, "type": null}
            ]
            """
        ) {
            assertEquals("いち", it[0].reading)
            assertTrue(it[0].isOnYomi)
            assertTrue(it[0].isAcceptedAnswer)
            assertEquals("ひと", it[1].reading)
            assertNull(it[1].type)
        }
    }

    @Test
    fun `context sentences`() {
        val sentence = ContextSentence()
        sentence.english = "One."
        sentence.japanese = "一。"

        checkStored(listOf(sentence), """[{"en": "One.", "ja": "一。"}]""") {
            assertEquals("One.", it.single().english)
            assertEquals("一。", it.single().japanese)
        }
    }

    private fun storedAudio(extraMetadata: String = ""): String =
        """
        [{
          "url": "https://cdn.wanikani.com/audios/3020.mp3",
          "content_type": "audio/mpeg",
          "metadata": {
            "gender": "male",
            "pronunciation": "いち",
            "source_id": 2711,
            "voice_actor_id": 2,
            "voice_actor_name": "Kenichi",
            "voice_description": "Tokyo accent"
            $extraMetadata
          }
        }]
        """

    /**
     * Jackson takes isMale() and isFemale() for properties and writes them. Nothing reads them back,
     * so a replacement is free to leave them out.
     */
    private fun withoutGenderFlags(json: String): String {
        val audio = Json.parseToJsonElement(json).jsonArray.single().jsonObject
        val metadata = JsonObject(audio.getValue("metadata").jsonObject - setOf("male", "female"))
        return JsonArray(listOf(JsonObject(audio + ("metadata" to metadata)))).toString()
    }

    @Test
    fun `pronunciation audios`() {
        val audio = PronunciationAudio()
        audio.url = "https://cdn.wanikani.com/audios/3020.mp3"
        audio.contentType = "audio/mpeg"
        audio.metadata.gender = "male"
        audio.metadata.sourceId = 2711
        audio.metadata.pronunciation = "いち"
        audio.metadata.voiceActorId = 2
        audio.metadata.voiceActorName = "Kenichi"
        audio.metadata.voiceDescription = "Tokyo accent"

        assertJsonEquals(storedAudio(), withoutGenderFlags(encode(listOf(audio))))

        // Existing rows have the two extra keys, so reading must tolerate them.
        decode<List<PronunciationAudio>>(storedAudio(""", "male": true, "female": false""")).let {
            assertEquals("https://cdn.wanikani.com/audios/3020.mp3", it.single().url)
            assertEquals("audio/mpeg", it.single().contentType)
            val metadata = it.single().metadata
            assertTrue(metadata.isMale)
            assertEquals(2711L, metadata.sourceId)
            assertEquals("いち", metadata.pronunciation)
            assertEquals(2L, metadata.voiceActorId)
            assertEquals("Kenichi", metadata.voiceActorName)
            assertEquals("Tokyo accent", metadata.voiceDescription)
        }
    }

    @Test
    fun `srs stages`() {
        val locked = ApiStage()
        val apprentice = ApiStage()
        apprentice.position = 1
        apprentice.interval = 14400
        apprentice.intervalUnit = "seconds"

        checkStored(
            listOf(locked, apprentice),
            """
            [
              {"position": 0, "interval": 0, "interval_unit": null},
              {"position": 1, "interval": 14400, "interval_unit": "seconds"}
            ]
            """
        ) {
            assertEquals(0L, it[0].position)
            assertNull(it[0].intervalUnit)
            assertEquals(1L, it[1].position)
            assertEquals(14400L, it[1].interval)
            assertEquals("seconds", it[1].intervalUnit)
        }
    }
}
