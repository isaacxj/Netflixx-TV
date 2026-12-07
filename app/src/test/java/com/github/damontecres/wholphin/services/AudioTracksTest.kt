package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.util.AudioOutputCapabilities
import com.github.damontecres.wholphin.util.AudioOutputMode
import com.github.damontecres.wholphin.util.describeAudioOutput
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PlayMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun track(
    index: Int,
    lang: String?,
    channels: Int = 2,
    codec: String = "aac",
    default: Boolean = false,
    original: Boolean = false,
    title: String? = null,
    profile: String? = null,
): MediaStream =
    MediaStream(
        type = MediaStreamType.AUDIO,
        language = lang,
        channels = channels,
        codec = codec,
        profile = profile,
        isDefault = default,
        isForced = false,
        isHearingImpaired = false,
        isInterlaced = false,
        index = index,
        isExternal = false,
        isTextSubtitleStream = false,
        supportsExternalStream = false,
        title = title,
        isOriginal = original,
    )

private val soundbar =
    AudioOutputCapabilities(
        passthroughAc3 = true,
        passthroughEac3 = true,
        passthroughDts = false,
        passthroughTrueHd = false,
        maxChannels = 8,
    )

class AudioTracksTest {
    @Test
    fun `Original language surround wins over a preferred-language stereo dub`() {
        val tracks =
            listOf(
                track(0, "eng", channels = 2, default = true),
                track(1, "jpn", channels = 2, original = true),
                track(2, "jpn", channels = 6, codec = "ac3", original = true),
            )
        assertEquals(2, pickDefaultAudioStream(tracks, "eng")?.index)
    }

    @Test
    fun `Without an original flag the preferred language is used, in 5_1`() {
        val tracks =
            listOf(
                track(0, "fre", channels = 6, default = true),
                track(1, "eng", channels = 2),
                track(2, "eng", channels = 6, codec = "eac3"),
            )
        assertEquals(2, pickDefaultAudioStream(tracks, "eng")?.index)
    }

    @Test
    fun `Commentary is never picked by default even when it is surround`() {
        val tracks =
            listOf(
                track(0, "eng", channels = 6, title = "Director's Commentary"),
                track(1, "eng", channels = 2, default = true),
            )
        assertEquals(1, pickDefaultAudioStream(tracks, null)?.index)
    }

    @Test
    fun `Falls back to the default track's language`() {
        val tracks =
            listOf(
                track(0, "ger", channels = 2),
                track(1, "spa", channels = 2, default = true),
                track(2, "spa", channels = 8, codec = "truehd"),
            )
        assertEquals(2, pickDefaultAudioStream(tracks, "ita")?.index)
    }

    @Test
    fun `Empty list gives nothing`() {
        assertNull(pickDefaultAudioStream(emptyList(), "eng"))
    }

    @Test
    fun `Headline reads language, layout, codec`() {
        val headline = audioTrackHeadline(track(0, "eng", channels = 6, codec = "eac3", profile = "Dolby Atmos")) { "English" }
        assertEquals("English · 5.1 · EAC3 Atmos", headline)
        assertEquals("English · Stereo · AAC", audioTrackHeadline(track(0, "eng")) { "English" })
        assertEquals("English · 7.1 · TrueHD", audioTrackHeadline(track(0, "eng", 8, "truehd")) { "English" })
        assertEquals("English · 5.1 · DTS-HD MA", audioTrackHeadline(track(0, "eng", 6, "dts", profile = "DTS-HD MA")) { "English" })
    }

    @Test
    fun `Details list the flags`() {
        val details =
            audioTrackDetails(
                track(0, "eng", default = true, title = "Commentary with the director"),
                "Default",
                "Commentary",
                "Original",
            )
        assertEquals("Default · Commentary · Commentary with the director", details)
        assertNull(audioTrackDetails(track(0, "eng"), "Default", "Commentary", "Original"))
    }

    @Test
    fun `AC3 5_1 direct play to a soundbar is passthrough`() {
        val out =
            describeAudioOutput(track(0, "eng", 6, "ac3"), PlayMethod.DIRECT_PLAY, null, PlayerBackend.EXO_PLAYER, soundbar)
        assertEquals(AudioOutputMode.PASSTHROUGH, out?.mode)
        assertEquals("5.1", out?.layout)
    }

    @Test
    fun `Surround on stereo-only output is a stereo mix`() {
        val out =
            describeAudioOutput(
                track(0, "eng", 6, "aac"),
                PlayMethod.DIRECT_PLAY,
                null,
                PlayerBackend.EXO_PLAYER,
                AudioOutputCapabilities.STEREO_ONLY,
            )
        assertEquals(AudioOutputMode.STEREO_MIX, out?.mode)
    }

    @Test
    fun `MPV decodes rather than passing through`() {
        val out = describeAudioOutput(track(0, "eng", 6, "ac3"), PlayMethod.DIRECT_PLAY, null, PlayerBackend.MPV, soundbar)
        assertEquals(AudioOutputMode.DECODED, out?.mode)
    }

    @Test
    fun `Stereo source says stereo`() {
        val out = describeAudioOutput(track(0, "eng"), PlayMethod.DIRECT_PLAY, null, PlayerBackend.EXO_PLAYER, soundbar)
        assertEquals(AudioOutputMode.STEREO, out?.mode)
    }
}
