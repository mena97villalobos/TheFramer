package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.mena97villalobos.designsystem.core.shimmer
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.LocalDesignMetrics
import com.mena97villalobos.theframer.kit.Glyph
import com.mena97villalobos.theframer.kit.Picture

/** Something small that is on its way. */
@Composable
internal fun PulsingWell(modifier: Modifier = Modifier) {
    val corner = RoundedCornerShape(LocalDesignMetrics.current.radiusTile)
    Box(modifier.shimmer().clip(corner).background(LocalDesignColors.current.NeutralFill))
}

/** A picture on the TV, small: pulsing until its [bytes] arrive, and a plain glyph when [done] and there are none. */
@Composable
internal fun TvThumbnail(
    picture: TvPicture,
    bytes: ByteArray?,
    done: Boolean,
    modifier: Modifier = Modifier,
    spoken: String = picture.displayTitle,
) = BytesPicture("tv:${picture.contentId}", bytes, done, spoken, modifier)

/** A small picture from the TV, called [name] in the app: pulsing and a glyph as in [TvThumbnail]. */
@Composable
internal fun BytesPicture(
    name: String,
    bytes: ByteArray?,
    done: Boolean,
    spoken: String,
    modifier: Modifier = Modifier,
) {
    if (bytes != null) {
        val context = LocalPlatformContext.current
        // Named for the memory cache, which has no key for bytes, so scrolling back does not decode it again. By its
        // content and not by its name alone, which the TV may give to another picture one day.
        val request = remember(name, bytes) {
            val key = "$name:${bytes.contentHashCode()}"
            ImageRequest.Builder(context).data(bytes).memoryCacheKey(key).build()
        }
        Picture(request, spoken, modifier)
    } else {
        Box(modifier.semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            if (done) {
                Glyph(DesignIcons.Image, contentDescription = null, tint = LocalDesignColors.current.TextSubtler)
            } else {
                PulsingWell(Modifier.fillMaxSize())
            }
        }
    }
}
