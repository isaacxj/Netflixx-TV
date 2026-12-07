package com.github.damontecres.wholphin.ui.preferences.subtitle

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.widget.FrameLayout
import androidx.annotation.Dimension
import androidx.annotation.OptIn
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import com.github.damontecres.wholphin.preferences.SubtitleFont
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.toShadowStyle
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.toSubtitleStyle
import com.github.damontecres.wholphin.util.Media3SubtitleOverride
import timber.log.Timber

/**
 * The bundled Cinematic subtitle typeface (Barlow Semi Condensed SemiBold, SIL OFL 1.1, licence in
 * assets/fonts next to it).
 */
object SubtitleFonts {
    const val CINEMATIC_ASSET = "fonts/BarlowSemiCondensed-SemiBold.ttf"

    /** The family name inside the font file, which is how MPV/libass looks it up */
    const val CINEMATIC_FAMILY = "Barlow Semi Condensed SemiBold"

    @Volatile
    private var cinematic: Typeface? = null

    fun cinematic(context: Context): Typeface? =
        cinematic ?: try {
            Typeface.createFromAsset(context.applicationContext.assets, CINEMATIC_ASSET).also { cinematic = it }
        } catch (ex: Exception) {
            Timber.w(ex, "Could not load %s", CINEMATIC_ASSET)
            null
        }

    fun forPrefs(
        context: Context,
        prefs: SubtitlePreferences,
    ): Typeface? = if (prefs.font == SubtitleFont.SUBTITLE_FONT_CINEMATIC) cinematic(context) else null
}

/**
 * Text subtitles for ExoPlayer, drawn in two stacked media3 [SubtitleView]s: the bottom one draws
 * only a soft blurred drop shadow, the top one the text with its crisp outline. media3 can do an
 * outline or a shadow but not both, hence two layers.
 *
 * Image subtitles (PGS, VobSub) can't be restyled: they pass through the top layer untouched and
 * the shadow layer never gets them.
 */
@SuppressLint("ViewConstructor")
@OptIn(UnstableApi::class)
class StyledSubtitleView(
    context: Context,
) : FrameLayout(context) {
    private val shadowLayer = SubtitleView(context)

    /** The layer with the text; libass's overlay for ASS subtitles is added to this one */
    val textLayer = SubtitleView(context)

    private var prefs: SubtitlePreferences? = null
    private var lastCues: List<Cue>? = null

    /** media3 makes a painter per cue; the outline/shadow sizes are set on each new one */
    private var paintersStyled = 0

    init {
        addView(shadowLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(textLayer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun applyStyle(prefs: SubtitlePreferences) {
        this.prefs = prefs
        val typeface = SubtitleFonts.forPrefs(context, prefs)
        textLayer.setStyle(prefs.toSubtitleStyle(typeface))
        shadowLayer.setStyle(prefs.toShadowStyle(typeface))
        listOf(textLayer, shadowLayer).forEach {
            it.setFixedTextSize(Dimension.SP, prefs.fontSize.toFloat())
            it.setBottomPaddingFraction(prefs.margin / 100f)
            // Styled subtitles (ASS/SSA colours, sizes, WebVTT styling) keep their own look unless
            // the user asked to override them
            it.setApplyEmbeddedStyles(!prefs.overrideStyled)
            it.setApplyEmbeddedFontSizes(!prefs.overrideStyled)
        }
        shadowLayer.visibility = if (prefs.softShadow) VISIBLE else GONE
        paintersStyled = 0
        setCues(lastCues)
    }

    fun setCues(cues: List<Cue>?) {
        lastCues = cues
        val prefs = prefs
        val shown =
            if (prefs != null && prefs.maxLines > 0) {
                cues?.map { it.limitLines(prefs.maxLines) }
            } else {
                cues
            }
        textLayer.setCues(shown)
        shadowLayer.setCues(if (prefs?.softShadow == true) shown?.filter { it.bitmap == null } else null)

        val count = shown?.size ?: 0
        if (prefs != null && count > paintersStyled) {
            val density = resources.displayMetrics.density
            Media3SubtitleOverride(prefs.edgeThickness / 2f * density).apply(textLayer)
            Media3SubtitleOverride(
                outlineThicknessPx = 0f,
                shadowRadiusPx = SHADOW_RADIUS_DP * density,
                shadowOffsetPx = SHADOW_OFFSET_DP * density,
            ).apply(shadowLayer)
            paintersStyled = count
        }
    }

    companion object {
        const val SHADOW_RADIUS_DP = 4f
        const val SHADOW_OFFSET_DP = 1.5f
    }
}

/**
 * Cues longer than [maxLines] are reflowed into one paragraph, so they wrap to the width instead
 * of stacking up the screen (usually two lines). Styling spans are kept. Image cues are untouched.
 */
@OptIn(UnstableApi::class)
fun Cue.limitLines(maxLines: Int): Cue {
    val text = text ?: return this
    if (bitmap != null || text.count { it == '\n' } < maxLines) return this
    val reflowed = SpannableStringBuilder(text)
    for (i in reflowed.indices) {
        if (reflowed[i] == '\n') reflowed.replace(i, i + 1, " ")
    }
    return buildUpon().setText(reflowed).build()
}
