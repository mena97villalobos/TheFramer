package com.mena97villalobos.theframer.fit

import com.mena97villalobos.theframer.core.ArtworkCredit
import com.mena97villalobos.theframer.core.ExportedImage
import com.mena97villalobos.theframer.core.ImageSource
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The credit has a `source` of its own, the museum's name, so the picture's address goes under another name. */
private const val MADE_FROM = "madeFrom"
private const val PART = "part"
private val noteJson = Json { ignoreUnknownKeys = true }

/**
 * What the small text file beside an export says about it: the artwork's credit, the picture the export was made from,
 * and which [part] of that it shows. The first versions of the app wrote the credit alone; it is still the outer part
 * of the file, so both read.
 */
internal data class ExportNote(val credit: ArtworkCredit?, val source: ImageSource?, val part: ExportedPart? = null) {
    constructor(crop: PictureCrop) : this(crop.original.source.credit, crop.original.source, ExportedPart(crop))

    /** Whether the export shows just this [crop], so that it need not be made again. */
    fun shows(crop: PictureCrop): Boolean =
        source?.address == crop.original.source.address && part?.isSameAs(ExportedPart(crop)) == true

    /** Whether the export is what [artwork] is sent as when nobody adjusts it. */
    fun isDefaultOf(artwork: ImageSource.Remote): Boolean =
        source?.address == artwork.address && part?.defaultRule == DEFAULT_CROP_RULE && part.margin == null

    fun encode(): String {
        val credited = credit?.let { noteJson.encodeToJsonElement(ArtworkCredit.serializer(), it).jsonObject }
        val made = source?.let { MADE_FROM to noteJson.encodeToJsonElement(ImageSource.serializer(), it) }
        val shown = part?.let { PART to noteJson.encodeToJsonElement(ExportedPart.serializer(), it) }
        return JsonObject(credited.orEmpty() + listOfNotNull(made, shown)).toString()
    }

    companion object {
        /** Reads what [encode] wrote, or an older file; what cannot be read is null. */
        fun decode(text: String): ExportNote {
            val fields = catchingFailure { noteJson.parseToJsonElement(text).jsonObject }.getOrNull()
            return ExportNote(
                credit = fields.read(ArtworkCredit.serializer()),
                source = fields?.get(MADE_FROM).read(ImageSource.serializer()),
                part = fields?.get(PART).read(ExportedPart.serializer()),
            )
        }
    }
}

/** What an export shows of its picture: a [PictureCrop] without the picture's address, as the note keeps it. */
@Serializable
internal data class ExportedPart(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    /** The EXIF code of how the stored picture was turned, the user's own turns included. */
    val orientation: Int,
    val rawWidth: Int,
    val rawHeight: Int,
    val bytes: Long,
    /** The rule this is the default crop by, see [DEFAULT_CROP_RULE]; null when the user chose the crop. */
    val defaultRule: Int? = null,
    /** The margin around it. Version 0.2.0 and the ones before had none, and wrote nothing about it. */
    val margin: PaintedMargin? = null,
    /** Where the crop was in the editor, for one with a [margin]; see [PictureCrop.state]. */
    val state: CropState? = null,
) {
    constructor(crop: PictureCrop) : this(
        left = crop.rect.left,
        top = crop.rect.top,
        width = crop.rect.width,
        height = crop.rect.height,
        orientation = crop.original.orientation.code,
        rawWidth = crop.original.rawWidth,
        rawHeight = crop.original.rawHeight,
        bytes = crop.original.bytes,
        defaultRule = DEFAULT_CROP_RULE.takeIf { crop.isDefault },
        margin = crop.margin,
        state = crop.state,
    )

    /** The same pixels of the same file in the same margin, whoever chose them and however. */
    fun isSameAs(other: ExportedPart): Boolean = pixels == other.pixels

    private val pixels: ExportedPart get() = copy(defaultRule = null, state = null)

    /** All of this in one text, for [ExportedImage.adjustment]. */
    fun encode(): String = noteJson.encodeToString(serializer(), this)

    companion object {
        /** Reads what [encode] wrote; null when this version cannot. */
        fun decode(text: String): ExportedPart? =
            catchingFailure { noteJson.decodeFromString(serializer(), text) }.getOrNull()
    }
}

/** Where the picture is. A museum may word its credit differently another day, and it is still the same picture. */
private val ImageSource.address: String
    get() = when (this) {
        is ImageSource.Local -> uri
        is ImageSource.Remote -> url
    }

private fun <T> JsonElement?.read(serializer: DeserializationStrategy<T>): T? =
    this?.let { element -> catchingFailure { noteJson.decodeFromJsonElement(serializer, element) }.getOrNull() }
