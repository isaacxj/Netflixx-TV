package com.github.damontecres.wholphin.ui.preferences.subtitle

import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.SubtitleFont
import com.github.damontecres.wholphin.preferences.SubtitlePreferences

private const val WHITE = 0xFFFFFF
private const val BLACK = 0x000000

/**
 * Netflixx subtitle looks. Each one sets the look (font, size, colours, outline, shadow, box,
 * position, line limit) and leaves the rest of the settings alone.
 */
enum class SubtitlePreset {
    /**
     * Modern open-world game style: white, slightly condensed semibold sans, a crisp thin black
     * outline plus a soft drop shadow, no box, bottom-centred with room to breathe, two lines max.
     */
    CINEMATIC,

    /** Wholphin's look: system font on a dark box */
    CLASSIC,

    /** Cinematic, bigger, for across the room */
    LARGE,

    /** Anything that doesn't match one of the above */
    CUSTOM,
    ;

    fun applyTo(builder: SubtitlePreferences.Builder) {
        when (this) {
            CINEMATIC -> {
                builder.look(
                    font = SubtitleFont.SUBTITLE_FONT_CINEMATIC,
                    size = 28,
                    edge = EdgeStyle.EDGE_SOLID,
                    edgeThickness = 3,
                    shadow = true,
                    background = BackgroundStyle.BG_NONE,
                    backgroundOpacity = 50,
                    margin = 9,
                )
            }

            CLASSIC -> {
                builder.look(
                    font = SubtitleFont.SUBTITLE_FONT_SYSTEM,
                    size = 24,
                    edge = EdgeStyle.EDGE_NONE,
                    edgeThickness = 4,
                    shadow = false,
                    background = BackgroundStyle.BG_WRAP,
                    backgroundOpacity = 75,
                    margin = 8,
                )
            }

            LARGE -> {
                builder.look(
                    font = SubtitleFont.SUBTITLE_FONT_CINEMATIC,
                    size = 38,
                    edge = EdgeStyle.EDGE_SOLID,
                    edgeThickness = 4,
                    shadow = true,
                    background = BackgroundStyle.BG_NONE,
                    backgroundOpacity = 50,
                    margin = 9,
                )
            }

            CUSTOM -> {}
        }
    }

    companion object {
        val choices = listOf(CINEMATIC, CLASSIC, LARGE, CUSTOM)

        /** Which preset these settings are, or [CUSTOM] once any part of the look was changed */
        fun of(prefs: SubtitlePreferences): SubtitlePreset =
            listOf(CINEMATIC, CLASSIC, LARGE).firstOrNull { preset ->
                val expected = prefs.toBuilder().apply { preset.applyTo(this) }.build()
                expected.sameLookAs(prefs)
            } ?: CUSTOM
    }
}

private fun SubtitlePreferences.Builder.look(
    font: SubtitleFont,
    size: Int,
    edge: EdgeStyle,
    edgeThickness: Int,
    shadow: Boolean,
    background: BackgroundStyle,
    backgroundOpacity: Int,
    margin: Int,
) {
    this.font = font
    fontSize = size
    fontColor = WHITE
    fontOpacity = 100
    fontBold = false
    fontItalic = false
    edgeStyle = edge
    edgeColor = BLACK
    this.edgeThickness = edgeThickness
    softShadow = shadow
    backgroundStyle = background
    backgroundColor = BLACK
    this.backgroundOpacity = backgroundOpacity
    this.margin = margin
    maxLines = 2
}

private fun SubtitlePreferences.sameLookAs(other: SubtitlePreferences): Boolean =
    font == other.font &&
        fontSize == other.fontSize &&
        (fontColor and 0xFFFFFF) == (other.fontColor and 0xFFFFFF) &&
        fontOpacity == other.fontOpacity &&
        fontBold == other.fontBold &&
        fontItalic == other.fontItalic &&
        edgeStyle == other.edgeStyle &&
        (edgeColor and 0xFFFFFF) == (other.edgeColor and 0xFFFFFF) &&
        edgeThickness == other.edgeThickness &&
        softShadow == other.softShadow &&
        backgroundStyle == other.backgroundStyle &&
        (backgroundStyle == BackgroundStyle.BG_NONE || backgroundOpacity == other.backgroundOpacity) &&
        margin == other.margin &&
        maxLines == other.maxLines
