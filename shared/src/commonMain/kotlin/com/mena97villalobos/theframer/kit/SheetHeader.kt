package com.mena97villalobos.theframer.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.mena97villalobos.designsystem.button.CircleIconButton
import com.mena97villalobos.designsystem.icons.DesignIcons
import com.mena97villalobos.designsystem.theme.LocalDesignColors
import com.mena97villalobos.designsystem.theme.displayStyle
import com.mena97villalobos.designsystem.tokens.DesignTypeScale

/** A sheet's title and close button. BottomSheet draws the drag handle; SheetScaffold would draw a second one. */
@Composable
internal fun SheetHeader(title: String, onClose: () -> Unit) {
    val colors = LocalDesignColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            style = displayStyle(DesignTypeScale.title, FontWeight.Bold, colors.Ink),
        )
        CircleIconButton(
            icon = DesignIcons.Close,
            contentDescription = "Close",
            onClick = onClose,
            background = colors.ChipNeutral,
        )
    }
}
