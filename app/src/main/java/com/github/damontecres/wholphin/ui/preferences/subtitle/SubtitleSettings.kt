package com.github.damontecres.wholphin.ui.preferences.subtitle

import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.mpv.MPVLib
import com.github.damontecres.wholphin.preferences.AppChoicePreference
import com.github.damontecres.wholphin.preferences.AppClickablePreference
import com.github.damontecres.wholphin.preferences.AppDestinationPreference
import com.github.damontecres.wholphin.preferences.AppSliderPreference
import com.github.damontecres.wholphin.preferences.AppSwitchPreference
import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.InterfacePreferences
import com.github.damontecres.wholphin.preferences.SubtitleFont
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.preferences.ConditionalPreferences
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import com.github.damontecres.wholphin.util.mpv.setPropertyColor
import timber.log.Timber

object SubtitleSettings {
    val FontSize =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.font_size,
            defaultValue = 24,
            min = 8,
            max = 70,
            interval = 2,
            getter = {
                it.fontSize.toLong()
            },
            setter = { prefs, value ->
                prefs.update { fontSize = value.toInt() }
            },
            summarizer = { value -> value?.toString() },
        )

    private val colorList =
        listOf(
            Color.White,
            Color.Black,
            Color.LightGray,
            Color.DarkGray,
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
        )

    val FontColor =
        AppChoicePreference<SubtitlePreferences, Color>(
            title = R.string.font_color,
            defaultValue = Color.White,
            getter = { Color(it.fontColor) },
            setter = { prefs, value ->
                prefs.update { fontColor = value.toArgb().and(0x00FFFFFF) }
            },
            displayValues = R.array.font_colors,
            indexToValue = { colorList.getOrNull(it) ?: Color.White },
            valueToIndex = { value ->
                val color = value.toArgb().and(0x00FFFFFF)
                colorList.indexOfFirstOrNull { color == it.toArgb().and(0x00FFFFFF) } ?: 0
            },
        )

    val FontBold =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.bold_font,
            defaultValue = false,
            getter = { it.fontBold },
            setter = { prefs, value ->
                prefs.update { fontBold = value }
            },
        )
    val FontItalic =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.italic_font,
            defaultValue = false,
            getter = { it.fontItalic },
            setter = { prefs, value ->
                prefs.update { fontItalic = value }
            },
        )

    val FontOpacity =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.font_opacity,
            defaultValue = 100,
            min = 10,
            max = 100,
            interval = 10,
            getter = {
                it.fontOpacity
                    .toLong()
            },
            setter = { prefs, value ->
                prefs.update { fontOpacity = value.toInt() }
            },
            summarizer = { value -> value?.let { "$it%" } },
        )

    val EdgeStylePref =
        AppChoicePreference<SubtitlePreferences, EdgeStyle>(
            title =
                R.string.edge_style,
            defaultValue = EdgeStyle.EDGE_SOLID,
            getter = { it.edgeStyle },
            setter = { prefs, value ->
                prefs.update { edgeStyle = value }
            },
            displayValues = R.array.subtitle_edge,
            indexToValue = { EdgeStyle.forNumber(it) },
            valueToIndex = { it.number },
        )

    val EdgeColor =
        AppChoicePreference<SubtitlePreferences, Color>(
            title = R.string.edge_color,
            defaultValue = Color.Black,
            getter = { Color(it.edgeColor) },
            setter = { prefs, value ->
                prefs.update { edgeColor = value.toArgb().and(0x00FFFFFF) }
            },
            displayValues = R.array.font_colors,
            indexToValue = { colorList.getOrNull(it) ?: Color.White },
            valueToIndex = { value ->
                val color = value.toArgb().and(0x00FFFFFF)
                colorList.indexOfFirstOrNull { color == it.toArgb().and(0x00FFFFFF) } ?: 0
            },
        )

    val EdgeThickness =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.edge_size,
            defaultValue = 4,
            min = 1,
            max = 32,
            interval = 1,
            getter = {
                it.edgeThickness
                    .toLong()
            },
            setter = { prefs, value ->
                prefs.update { edgeThickness = value.toInt() }
            },
            summarizer = { value -> value?.let { "${it / 2.0}" } },
        )

    val BackgroundColor =
        AppChoicePreference<SubtitlePreferences, Color>(
            title = R.string.background_color,
            defaultValue = Color.Transparent,
            getter = { Color(it.backgroundColor) },
            setter = { prefs, value ->
                prefs.update { backgroundColor = value.toArgb().and(0x00FFFFFF) }
            },
            displayValues = R.array.font_colors,
            indexToValue = { colorList.getOrNull(it) ?: Color.White },
            valueToIndex = { value ->
                val color = value.toArgb().and(0x00FFFFFF)
                colorList.indexOfFirstOrNull { color == it.toArgb().and(0x00FFFFFF) } ?: 0
            },
        )

    val BackgroundOpacity =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.background_opacity,
            defaultValue = 50,
            min = 10,
            max = 100,
            interval = 10,
            getter = {
                it.backgroundOpacity
                    .toLong()
            },
            setter = { prefs, value ->
                prefs.update { backgroundOpacity = value.toInt() }
            },
            summarizer = { value -> value?.let { "$it%" } },
        )

    val BackgroundStylePref =
        AppChoicePreference<SubtitlePreferences, BackgroundStyle>(
            title =
                R.string.background_style,
            defaultValue = BackgroundStyle.BG_NONE,
            getter = { it.backgroundStyle },
            setter = { prefs, value ->
                prefs.update { backgroundStyle = value }
            },
            displayValues = R.array.background_style,
            indexToValue = { BackgroundStyle.forNumber(it) },
            valueToIndex = { it.number },
        )

    val Margin =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.subtitle_vertical_position,
            defaultValue = 8,
            min = 0,
            max = 100,
            interval = 1,
            getter = {
                it.margin
                    .toLong()
            },
            setter = { prefs, value ->
                prefs.update { margin = value.toInt() }
            },
            summarizer = { value -> value?.let { "$it%" } },
        )

    val ImageOpacity =
        AppSliderPreference<SubtitlePreferences>(
            title = R.string.image_subtitle_opacity,
            defaultValue = 100,
            min = 10,
            max = 100,
            interval = 5,
            getter = {
                it.imageSubtitleOpacity.toLong()
            },
            setter = { prefs, value ->
                prefs.update { imageSubtitleOpacity = value.toInt() }
            },
            summarizer = { value -> value?.let { "$it%" } },
        )

    // ---- Netflixx ----

    val Preset =
        AppChoicePreference<SubtitlePreferences, SubtitlePreset>(
            title = R.string.subtitle_preset,
            defaultValue = SubtitlePreset.CINEMATIC,
            getter = { SubtitlePreset.of(it) },
            setter = { prefs, value -> prefs.update { value.applyTo(this) } },
            displayValues = R.array.subtitle_presets,
            subtitles = R.array.subtitle_preset_summaries,
            indexToValue = { SubtitlePreset.choices.getOrElse(it) { SubtitlePreset.CUSTOM } },
            valueToIndex = { SubtitlePreset.choices.indexOf(it) },
        )

    val Outline =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_outline,
            defaultValue = true,
            getter = { it.edgeStyle == EdgeStyle.EDGE_SOLID },
            setter = { prefs, value ->
                prefs.update { edgeStyle = if (value) EdgeStyle.EDGE_SOLID else EdgeStyle.EDGE_NONE }
            },
        )

    val SoftShadow =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_soft_shadow,
            defaultValue = true,
            getter = { it.softShadow || it.edgeStyle == EdgeStyle.EDGE_SHADOW },
            setter = { prefs, value ->
                prefs.update {
                    softShadow = value
                    // The old shadow-only edge style becomes "no outline" plus this switch
                    if (edgeStyle == EdgeStyle.EDGE_SHADOW) edgeStyle = EdgeStyle.EDGE_NONE
                }
            },
        )

    val BackgroundBox =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_background_box,
            defaultValue = false,
            getter = { it.backgroundStyle != BackgroundStyle.BG_NONE && it.backgroundStyle != BackgroundStyle.UNRECOGNIZED },
            setter = { prefs, value ->
                prefs.update {
                    backgroundStyle =
                        when {
                            !value -> BackgroundStyle.BG_NONE
                            backgroundStyle == BackgroundStyle.BG_BOXED -> BackgroundStyle.BG_BOXED
                            else -> BackgroundStyle.BG_WRAP
                        }
                }
            },
        )

    val CinematicFont =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_cinematic_font,
            defaultValue = true,
            getter = { it.font == SubtitleFont.SUBTITLE_FONT_CINEMATIC },
            setter = { prefs, value ->
                prefs.update {
                    font = if (value) SubtitleFont.SUBTITLE_FONT_CINEMATIC else SubtitleFont.SUBTITLE_FONT_SYSTEM
                }
            },
            summaryOn = R.string.subtitle_cinematic_font_on,
            summaryOff = R.string.subtitle_cinematic_font_off,
        )

    val MaxTwoLines =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_max_two_lines,
            defaultValue = true,
            getter = { it.maxLines in 1..2 },
            setter = { prefs, value -> prefs.update { maxLines = if (value) 2 else 0 } },
            summaryOn = R.string.subtitle_max_two_lines_on,
        )

    val OverrideStyled =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.subtitle_override_styled,
            defaultValue = false,
            getter = { it.overrideStyled },
            setter = { prefs, value -> prefs.update { overrideStyled = value } },
            summaryOn = R.string.subtitle_override_styled_on,
            summaryOff = R.string.subtitle_override_styled_off,
        )

    val Reset =
        AppClickablePreference<SubtitlePreferences>(
            title = R.string.reset,
            getter = { },
            setter = { prefs, _ -> prefs },
        )

    val SeparateHdr =
        AppSwitchPreference<SubtitlePreferences>(
            title = R.string.different_for_hdr,
            defaultValue = false,
            getter = { it.useSeparateHdr },
            setter = { prefs, value ->
                prefs.update { useSeparateHdr = value }
            },
        )

    val HdrSettings =
        AppDestinationPreference<SubtitlePreferences>(
            title = R.string.hdr_subtitle_style,
            destination = Destination.SubtitleSettings(true),
        )

    val preferences =
        listOf(
            PreferenceGroup(
                title = R.string.subtitle_style,
                preferences =
                    listOf(
                        Preset,
                        FontSize,
                        FontColor,
                        Outline,
                        SoftShadow,
                        BackgroundBox,
                        BackgroundOpacity,
                        Margin,
                        OverrideStyled,
                    ),
            ),
            PreferenceGroup(
                title = R.string.more,
                preferences =
                    listOf(
                        CinematicFont,
                        FontBold,
                        FontItalic,
                        FontOpacity,
                        EdgeColor,
                        EdgeThickness,
                        BackgroundColor,
                        MaxTwoLines,
                        ImageOpacity,
                        Reset,
                    ),
            ),
        )

    val hdrPreferenceGroup =
        listOf(
            PreferenceGroup(
                title = R.string.hdr,
                preferences =
                    listOf(
                        SeparateHdr,
                    ),
                conditionalPreferences =
                    listOf(
                        ConditionalPreferences(
                            condition = { it.useSeparateHdr },
                            preferences = listOf(HdrSettings),
                        ),
                    ),
            ),
        )

    fun shouldShowHdr(display: Display): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && display.isHdr

    private fun combine(
        color: Int,
        opacity: Int,
    ) = ((opacity / 100.0 * 255).toInt().shl(24)).or(color.and(0x00FFFFFF))

    /** The font's typeface, with bold/italic applied on top of it */
    private fun SubtitlePreferences.typeface(base: Typeface?): Typeface {
        val style =
            when {
                fontBold && fontItalic -> Typeface.BOLD_ITALIC
                fontBold -> Typeface.BOLD
                fontItalic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
        return if (base != null) Typeface.create(base, style) else Typeface.defaultFromStyle(style)
    }

    /**
     * The style for the text itself. [font] is the bundled typeface when the Cinematic font is on
     * (see [SubtitleFonts]), null for the system font.
     */
    @OptIn(UnstableApi::class)
    fun SubtitlePreferences.toSubtitleStyle(font: Typeface? = null): CaptionStyleCompat {
        val bg = combine(backgroundColor, backgroundOpacity)
        return CaptionStyleCompat(
            combine(fontColor, fontOpacity),
            if (backgroundStyle == BackgroundStyle.BG_WRAP) bg else 0,
            if (backgroundStyle == BackgroundStyle.BG_BOXED) bg else 0,
            when (edgeStyle) {
                EdgeStyle.EDGE_NONE, EdgeStyle.UNRECOGNIZED -> CaptionStyleCompat.EDGE_TYPE_NONE
                EdgeStyle.EDGE_SOLID -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                EdgeStyle.EDGE_SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            },
            combine(edgeColor, fontOpacity),
            typeface(font),
        )
    }

    /**
     * The style for the soft shadow layer under the text: the same text in the edge colour with a
     * blurred drop shadow and no box. Its own glyphs are hidden under the text layer.
     */
    @OptIn(UnstableApi::class)
    fun SubtitlePreferences.toShadowStyle(font: Typeface? = null): CaptionStyleCompat {
        val shadow = combine(edgeColor, fontOpacity * SHADOW_OPACITY / 100)
        return CaptionStyleCompat(
            shadow,
            0,
            0,
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            shadow,
            typeface(font),
        )
    }

    /** How strong the soft shadow is, in percent of the text opacity */
    private const val SHADOW_OPACITY = 80

    fun SubtitlePreferences.calculateEdgeSize(density: Density): Float = with(density) { (edgeThickness / 2f).dp.toPx() }

    fun SubtitlePreferences.applyToMpv(
        configuration: Configuration,
        density: Density,
    ) {
        // The bundled font is copied to MPV's fonts dir by AppUpgradeHandler.copySubfont
        MPVLib.setPropertyString(
            "sub-font",
            if (font == SubtitleFont.SUBTITLE_FONT_CINEMATIC) SubtitleFonts.CINEMATIC_FAMILY else "sans-serif",
        )
        // "scale" keeps the look of ASS/SSA subtitles; "force" restyles them like plain text
        MPVLib.setPropertyString("sub-ass-override", if (overrideStyled) "force" else "scale")
        val fo = (fontOpacity / 100.0 * 255).toInt().shl(24)
        val fc = Color(combine(fontColor, fontOpacity))
        val bg = Color(combine(backgroundColor, backgroundOpacity))
        val edge = Color(combine(edgeColor, fontOpacity))

        // TODO weird, but seems to get the size to be very close to matching sizes between renderers
        val fontSizePx = with(density) { fontSize.sp.toPx() * .8 }.toInt()
        MPVLib.setPropertyInt("sub-font-size", fontSizePx)
        MPVLib.setPropertyColor("sub-color", fc)
        MPVLib.setPropertyColor("sub-outline-color", edge)

        val heightInPx = with(density) { configuration.screenHeightDp.dp.toPx() }
        val margin = (heightInPx * (margin.toFloat() / 100f) * .8).toInt()
        MPVLib.setPropertyInt("sub-margin-y", margin)
        Timber.d("MPV subtitles: fontSizePx=%s, margin=$margin", fontSizePx, margin)

        when (edgeStyle) {
            EdgeStyle.EDGE_NONE,
            EdgeStyle.UNRECOGNIZED,
            -> {
                MPVLib.setPropertyInt("sub-shadow-offset", 0)
                MPVLib.setPropertyDouble("sub-outline-size", 0.0)
            }

            EdgeStyle.EDGE_SOLID -> {
                MPVLib.setPropertyInt("sub-shadow-offset", 0)
                MPVLib.setPropertyDouble("sub-outline-size", 1.15)
            }

            EdgeStyle.EDGE_SHADOW -> {
                MPVLib.setPropertyInt("sub-shadow-offset", 4)
                MPVLib.setPropertyDouble("sub-outline-size", 0.0)
            }
        }
        val outlineSizePx = calculateEdgeSize(density) * .8
        MPVLib.setPropertyDouble("sub-outline-size", outlineSizePx)
        if (softShadow && edgeStyle == EdgeStyle.EDGE_SOLID) {
            // Outline plus a see-through shadow. Not blurred: libass would blur the outline too
            val shadow = Color(combine(edgeColor, fontOpacity * SHADOW_OPACITY / 200))
            MPVLib.setPropertyColor("sub-shadow-color", shadow)
            MPVLib.setPropertyDouble("sub-shadow-offset", outlineSizePx * 1.2)
        }

//        if (fontBold) {
//            MPVLib.setPropertyString("sub-font", "Roboto Bold")
//        } else {
//            MPVLib.setPropertyString("sub-font", "Roboto Regular")
//        }
        MPVLib.setPropertyBoolean("sub-bold", fontBold)
        MPVLib.setPropertyBoolean("sub-italic", fontItalic)

        MPVLib.setPropertyColor("sub-back-color", bg)
        val borderStyle =
            when (backgroundStyle) {
                BackgroundStyle.UNRECOGNIZED,
                BackgroundStyle.BG_NONE,
                -> "outline-and-shadow"

                BackgroundStyle.BG_WRAP -> "opaque-box"

                BackgroundStyle.BG_BOXED -> "background-box"
            }
        MPVLib.setPropertyString("sub-border-style", borderStyle)
    }
}

inline fun SubtitlePreferences.update(block: SubtitlePreferences.Builder.() -> Unit): SubtitlePreferences = toBuilder().apply(block).build()

fun InterfacePreferences.shouldEnableSeparateHdrToggle(): Boolean {
    // If already separate, leave it
    if (subtitlesPreferences.useSeparateHdr) return true
    val defaultStyle =
        SubtitlePreferences
            .newBuilder()
            .apply {
                resetSubtitles()
            }.build()
    // If SDR and HDR are the same, don't separate
    return if (subtitlesPreferences == hdrSubtitlesPreferences) {
        false
    } else {
        // If different, but HDR has not been changed from original settings, don't separate
        hdrSubtitlesPreferences != defaultStyle
    }
}
