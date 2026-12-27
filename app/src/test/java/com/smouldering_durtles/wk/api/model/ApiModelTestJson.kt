package com.smouldering_durtles.wk.api.model

import com.fasterxml.jackson.core.type.TypeReference
import com.smouldering_durtles.wk.db.Converters
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals

/**
 * The only place the `api/model` tests touch the JSON library. The Jackson removal (#58, #59)
 * should change [decode] and [encode] and leave every assertion as it is: a test that has to
 * change along with the library is a change in behaviour.
 */
internal inline fun <reified T> decode(json: String): T =
    Converters.getObjectMapper().readValue(json, object : TypeReference<T>() {})

internal inline fun <reified T> encode(value: T): String =
    Converters.getObjectMapper().writeValueAsString(value)

/**
 * Runs [check] on the decoded [json], then again after encoding and decoding it once more. The
 * first run catches a field that is misread; the second catches one that is lost on the way out.
 */
internal inline fun <reified T> checkRoundTrip(json: String, check: (T) -> Unit) {
    val decoded = decode<T>(json)
    check(decoded)
    check(decode(encode(decoded)))
}

/**
 * Compares JSON documents ignoring key order and whitespace, but not missing, extra or null keys.
 */
internal fun assertJsonEquals(expected: String, actual: String) {
    assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(actual))
}
