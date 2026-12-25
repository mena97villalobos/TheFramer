package com.mena97villalobos.theframer.tv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mena97villalobos.designsystem.component.SectionCard
import com.mena97villalobos.designsystem.component.SectionLabel
import com.mena97villalobos.designsystem.data.Fact
import com.mena97villalobos.designsystem.data.FactList
import com.mena97villalobos.designsystem.tokens.DesignSpace

@Composable
internal fun ConnectedSection(connected: ConnectionState.Connected) {
    Column(verticalArrangement = Arrangement.spacedBy(DesignSpace.s16)) {
        SectionLabel("Connected TV")
        SectionCard {
            FactList(Modifier.padding(DesignSpace.s16)) {
                Fact("Name", connected.info.name ?: "Unknown")
                Fact("Model", listOfNotNull(connected.info.modelName, connected.info.model).joinToString(" / "))
                Fact("Address", connected.host, mono = true)
                Fact("Art mode support", if (connected.info.frameTvSupport) "Yes" else "Not reported")
                Fact("Token pairing", if (connected.info.tokenAuthSupport) "Yes" else "Not reported")
                Fact("Art API", connected.apiVersion ?: "Did not answer", mono = connected.apiVersion != null)
                Fact("Art mode", connected.artMode?.let { if (it == "on") "On" else "Off" } ?: "Did not answer")
            }
        }
    }
}
