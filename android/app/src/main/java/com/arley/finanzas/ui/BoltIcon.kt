package com.arley.finanzas.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Rayo (⚡) para la pestaña Frecuentes; el set de íconos incluido no trae uno. */
val BoltIcon: ImageVector by lazy {
    ImageVector.Builder("Bolt", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(13f, 2f)
            lineTo(5f, 13.5f)
            lineTo(11f, 13.5f)
            lineTo(10f, 22f)
            lineTo(19f, 9.5f)
            lineTo(13f, 9.5f)
            close()
        }
    }.build()
}
