package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The credit has a `source` of its own, the museum's name, so the picture's address goes under another name. */
private const val MADE_FROM = "madeFrom"
private val noteJson = Json { ignoreUnknownKeys = true }

/**
 * What the small text file beside an export says about it: the artwork's credit, and the picture the export was made
 * from. The first versions of the app wrote the credit alone; it is still the outer part of the file, so both read.
 */
internal data class ExportNote(val credit: ArtworkCredit?, val source: ImageSource?) {
    fun encode(): String {
        val credited = credit?.let { noteJson.encodeToJsonElement(ArtworkCredit.serializer(), it).jsonObject }
        val made = source?.let { MADE_FROM to noteJson.encodeToJsonElement(ImageSource.serializer(), it) }
        return JsonObject(credited.orEmpty() + listOfNotNull(made)).toString()
    }

    companion object {
        /** Reads what [encode] wrote, or an older file; what cannot be read is null. */
        fun decode(text: String): ExportNote {
            val fields = catchingFailure { noteJson.parseToJsonElement(text).jsonObject }.getOrNull()
            return ExportNote(
                credit = fields.read(ArtworkCredit.serializer()),
                source = fields?.get(MADE_FROM).read(ImageSource.serializer()),
            )
        }
    }
}

private fun <T> JsonElement?.read(serializer: DeserializationStrategy<T>): T? =
    this?.let { element -> catchingFailure { noteJson.decodeFromJsonElement(serializer, element) }.getOrNull() }
