package com.mena97villalobos.theframer.ui

import androidx.compose.runtime.Composable
import com.mena97villalobos.designsystem.component.EmptyState
import com.mena97villalobos.designsystem.component.ScreenScaffold
import com.mena97villalobos.designsystem.component.TopBar
import com.mena97villalobos.designsystem.component.TopBarNavigation
import com.mena97villalobos.designsystem.icons.DesignIcons

/** A screen shell with a back button, for features that are not built yet. */
@Composable
fun PlaceholderScreen(title: String, body: String, onBack: () -> Unit) {
    ScreenScaffold(
        topBar = { TopBar(title = title, navigation = TopBarNavigation(DesignIcons.Back, "Back", onBack)) },
    ) {
        EmptyState(title = title, body = body)
    }
}
