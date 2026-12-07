package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.preferences.BackgroundStyle
import com.github.damontecres.wholphin.preferences.EdgeStyle
import com.github.damontecres.wholphin.preferences.SubtitleFont
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.resetSubtitles
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitlePreset
import com.github.damontecres.wholphin.ui.preferences.subtitle.update
import org.junit.Assert
import org.junit.Test

class TestSubtitlePresets {
    private val defaults: SubtitlePreferences =
        SubtitlePreferences.newBuilder().apply { resetSubtitles() }.build()

    private fun SubtitlePreferences.with(preset: SubtitlePreset) = update { preset.applyTo(this) }

    @Test
    fun `Cinematic is the default`() {
        Assert.assertEquals(SubtitlePreset.CINEMATIC, SubtitlePreset.of(defaults))
        Assert.assertEquals(SubtitleFont.SUBTITLE_FONT_CINEMATIC, defaults.font)
        Assert.assertEquals(EdgeStyle.EDGE_SOLID, defaults.edgeStyle)
        Assert.assertEquals(BackgroundStyle.BG_NONE, defaults.backgroundStyle)
        Assert.assertTrue(defaults.softShadow)
        Assert.assertEquals(2, defaults.maxLines)
        Assert.assertEquals(0xFFFFFF, defaults.fontColor and 0xFFFFFF)
        Assert.assertFalse(defaults.overrideStyled)
    }

    @Test
    fun `Each preset is recognised`() {
        listOf(SubtitlePreset.CINEMATIC, SubtitlePreset.CLASSIC, SubtitlePreset.LARGE).forEach {
            Assert.assertEquals(it, SubtitlePreset.of(defaults.with(it)))
        }
    }

    @Test
    fun `Classic has a box and no outline`() {
        val classic = defaults.with(SubtitlePreset.CLASSIC)
        Assert.assertEquals(BackgroundStyle.BG_WRAP, classic.backgroundStyle)
        Assert.assertEquals(EdgeStyle.EDGE_NONE, classic.edgeStyle)
        Assert.assertEquals(SubtitleFont.SUBTITLE_FONT_SYSTEM, classic.font)
    }

    @Test
    fun `Changing the look makes it custom`() {
        Assert.assertEquals(SubtitlePreset.CUSTOM, SubtitlePreset.of(defaults.update { fontSize = 31 }))
        Assert.assertEquals(SubtitlePreset.CUSTOM, SubtitlePreset.of(defaults.update { softShadow = false }))
    }

    @Test
    fun `Settings outside the look are kept`() {
        val prefs =
            defaults.update {
                imageSubtitleOpacity = 40
                overrideStyled = true
            }
        val classic = prefs.with(SubtitlePreset.CLASSIC)
        Assert.assertEquals(40, classic.imageSubtitleOpacity)
        Assert.assertTrue(classic.overrideStyled)
        Assert.assertEquals(SubtitlePreset.CLASSIC, SubtitlePreset.of(classic))
    }

    @Test
    fun `Custom changes nothing`() {
        val prefs = defaults.update { fontSize = 31 }
        Assert.assertEquals(prefs, prefs.with(SubtitlePreset.CUSTOM))
    }
}
