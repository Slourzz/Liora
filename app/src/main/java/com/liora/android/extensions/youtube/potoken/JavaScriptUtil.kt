package com.liora.android.extensions.youtube.potoken

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * Parsea el challenge que devuelve el endpoint Create y lo convierte en un
 * objeto que se puede incrustar en un fragmento de JavaScript.
 */
fun parseChallengeData(rawChallengeData: String): String {
    val scrambled = Json.parseToJsonElement(rawChallengeData).jsonArray

    val challengeData = if (scrambled.size > 1 && scrambled[1].jsonPrimitive.isString) {
        val descrambled = descramble(scrambled[1].jsonPrimitive.content)
        Json.parseToJsonElement(descrambled).jsonArray
    } else {
        scrambled[0].jsonArray
    }

    val messageId = challengeData[0].jsonPrimitive.content
    val interpreterHash = challengeData[3].jsonPrimitive.content
    val program = challengeData[4].jsonPrimitive.content
    val globalName = challengeData[5].jsonPrimitive.content
    val clientExperimentsStateBlob = challengeData[7].jsonPrimitive.content

    val privateDoNotAccessOrElseSafeScriptWrappedValue = challengeData[1]
        .takeIf { it !is JsonNull }
        ?.jsonArray
        ?.find { it.jsonPrimitive.isString }
    val privateDoNotAccessOrElseTrustedResourceUrlWrappedValue = challengeData[2]
        .takeIf { it !is JsonNull }
        ?.jsonArray
        ?.find { it.jsonPrimitive.isString }

    return Json.encodeToString(
        JsonObject.serializer(),
        JsonObject(
            mapOf(
                "messageId" to JsonPrimitive(messageId),
                "interpreterJavascript" to JsonObject(
                    mapOf(
                        "privateDoNotAccessOrElseSafeScriptWrappedValue" to (
                            privateDoNotAccessOrElseSafeScriptWrappedValue ?: JsonNull
                            ),
                        "privateDoNotAccessOrElseTrustedResourceUrlWrappedValue" to (
                            privateDoNotAccessOrElseTrustedResourceUrlWrappedValue ?: JsonNull
                            ),
                    ),
                ),
                "interpreterHash" to JsonPrimitive(interpreterHash),
                "program" to JsonPrimitive(program),
                "globalName" to JsonPrimitive(globalName),
                "clientExperimentsStateBlob" to JsonPrimitive(clientExperimentsStateBlob),
            ),
        ),
    )
}

/**
 * Parsea el token de integridad que devuelve GenerateIT a un `Uint8Array` de
 * JavaScript incrustable, y la duración del token en segundos.
 */
fun parseIntegrityTokenData(rawIntegrityTokenData: String): Pair<String, Long> {
    val integrityTokenData = Json.parseToJsonElement(rawIntegrityTokenData).jsonArray
    return base64ToU8(integrityTokenData[0].jsonPrimitive.content) to integrityTokenData[1].jsonPrimitive.long
}

/**
 * Convierte una cadena (normalmente el identificador de `obtainPoToken`) a un
 * `Uint8Array` de JavaScript incrustable.
 */
fun stringToU8(identifier: String): String {
    return newUint8Array(identifier.toByteArray())
}

/**
 * Toma un poToken como bytes separados por comas (la salida de
 * `Uint8Array::toString()` en JavaScript) y lo convierte a la representación
 * base64 que espera YouTube.
 */
fun u8ToBase64(poToken: String): String {
    val bytes = poToken.split(",")
        .map { it.toUByte().toByte() }
        .toByteArray()
    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
    return encoded.replace("+", "-").replace("/", "_")
}

/** Decodifica el challenge y le suma 97 a cada byte. */
private fun descramble(scrambledChallenge: String): String {
    return base64ToByteString(scrambledChallenge)
        .map { (it + 97).toByte() }
        .toByteArray()
        .decodeToString()
}

/** Decodifica un base64 de YouTube a un `Uint8Array` de JavaScript. */
private fun base64ToU8(base64: String): String {
    return newUint8Array(base64ToByteString(base64))
}

private fun newUint8Array(contents: ByteArray): String {
    return "new Uint8Array([" + contents.joinToString(separator = ",") { it.toUByte().toString() } + "])"
}

/** Decodifica un base64 con el alfabeto que usa YouTube. */
private fun base64ToByteString(base64: String): ByteArray {
    val normalized = base64
        .replace('-', '+')
        .replace('_', '/')
        .replace('.', '=')
    val padded = when (normalized.length % 4) {
        2 -> "$normalized=="
        3 -> "$normalized="
        else -> normalized
    }
    return try {
        Base64.decode(padded, Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        throw PoTokenException("Cannot base64 decode")
    }
}
