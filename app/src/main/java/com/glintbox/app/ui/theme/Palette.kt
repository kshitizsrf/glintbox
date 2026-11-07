package com.glintbox.app.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.glintbox.app.R
import com.glintbox.app.data.model.AccentPalette

/**
 * One accent colour per palette. [light] is tuned for white backgrounds and [dark] for dark ones, so
 * text and icons drawn in the accent stay readable in both modes.
 *
 * The enum names are persisted, so they keep their original (pre-1.1) names.
 */
@Immutable
data class PaletteSpec(
    val light: Color,
    val dark: Color,
    @param:StringRes val nameRes: Int,
)

fun AccentPalette.spec(): PaletteSpec = when (this) {
    AccentPalette.AURORA -> PaletteSpec(light = Color(0xFF6A3FE0), dark = Color(0xFFB9A2FF), nameRes = R.string.palette_violet)
    AccentPalette.LAGOON -> PaletteSpec(light = Color(0xFF1F63D6), dark = Color(0xFF8DB6FF), nameRes = R.string.palette_blue)
    AccentPalette.JADE -> PaletteSpec(light = Color(0xFF0B7D5E), dark = Color(0xFF6FD6B0), nameRes = R.string.palette_green)
    AccentPalette.EMBER -> PaletteSpec(light = Color(0xFFC2410C), dark = Color(0xFFFFA77A), nameRes = R.string.palette_orange)
    AccentPalette.ORCHID -> PaletteSpec(light = Color(0xFFB4235A), dark = Color(0xFFFF8FB4), nameRes = R.string.palette_pink)
    AccentPalette.MIDAS -> PaletteSpec(light = Color(0xFF8A5A00), dark = Color(0xFFF2C14E), nameRes = R.string.palette_amber)
}

/** Order shown in Settings. */
val PaletteOrder = listOf(
    AccentPalette.AURORA,
    AccentPalette.LAGOON,
    AccentPalette.JADE,
    AccentPalette.EMBER,
    AccentPalette.ORCHID,
    AccentPalette.MIDAS,
)
