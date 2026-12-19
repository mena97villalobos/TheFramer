package com.mena97villalobos.theframer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.ListRow
import com.mena97villalobos.designsystem.component.ScreenHeader
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.tokens.DesignSpace
import com.mena97villalobos.theframer.core.ImageSource
import com.mena97villalobos.theframer.fit.rememberPhotoPicker

@Composable
fun HomeScreen(
    onPick: (ImageSource) -> Unit,
    onOpenGallery: () -> Unit,
    onOpenTv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pickPhoto = rememberPhotoPicker(onPick)
    ScreenScaffold(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(DesignSpace.s16),
            verticalArrangement = Arrangement.spacedBy(DesignSpace.s16),
        ) {
            ScreenHeader(eyebrow = "Samsung The Frame", title = "TheFramer")
            SectionCard {
                Column {
                    ListRow(
                        title = "Fit a photo",
                        support = "Pick a photo and fill the 3840 x 2160 screen with no margins",
                        onClick = pickPhoto,
                    )
                    ListRow(
                        title = "Famous paintings",
                        support = "Public-domain artworks from The Met",
                        onClick = onOpenGallery,
                    )
                    ListRow(
                        title = "TV connection",
                        support = "Find and pair your Frame",
                        onClick = onOpenTv,
                    )
                }
            }
        }
    }
}
