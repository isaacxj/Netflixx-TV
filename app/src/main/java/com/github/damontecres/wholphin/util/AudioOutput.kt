package com.github.damontecres.wholphin.util

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.util.profile.Codec
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.TranscodingInfo
import timber.log.Timber

/**
 * What the TV, or the soundbar/receiver behind it, can take over HDMI right now.
 *
 * "Passthrough" means the compressed Dolby/DTS bitstream is sent as-is and the soundbar decodes it,
 * so 5.1 reaches the speakers untouched. Without it the audio has to be decoded to PCM first.
 */
data class AudioOutputCapabilities(
    val passthroughAc3: Boolean,
    val passthroughEac3: Boolean,
    val passthroughDts: Boolean,
    val passthroughTrueHd: Boolean,
    /** Most PCM channels the output reports; built-in TV speakers often still say 8 and mix down */
    val maxChannels: Int,
) {
    val anyDolbyPassthrough: Boolean get() = passthroughAc3 || passthroughEac3

    fun canPassThrough(codec: String?): Boolean =
        when (codec?.lowercase()) {
            Codec.Audio.AC3 -> passthroughAc3
            Codec.Audio.EAC3 -> passthroughEac3
            Codec.Audio.DCA, Codec.Audio.DTS -> passthroughDts
            Codec.Audio.TRUEHD -> passthroughTrueHd
            else -> false
        }

    companion object {
        val STEREO_ONLY =
            AudioOutputCapabilities(
                passthroughAc3 = false,
                passthroughEac3 = false,
                passthroughDts = false,
                passthroughTrueHd = false,
                maxChannels = 2,
            )

        /** Ask Android what the current audio route supports. Cheap enough to call per playback. */
        @OptIn(UnstableApi::class)
        fun read(context: Context): AudioOutputCapabilities =
            try {
                val caps =
                    AudioCapabilities.getCapabilities(context, AudioAttributes.DEFAULT, null, emptyList())
                AudioOutputCapabilities(
                    passthroughAc3 = caps.supportsEncoding(C.ENCODING_AC3),
                    passthroughEac3 =
                        caps.supportsEncoding(C.ENCODING_E_AC3) || caps.supportsEncoding(C.ENCODING_E_AC3_JOC),
                    passthroughDts = caps.supportsEncoding(C.ENCODING_DTS),
                    passthroughTrueHd = caps.supportsEncoding(C.ENCODING_DOLBY_TRUEHD),
                    maxChannels = caps.maxChannelCount,
                ).also { Timber.d("Audio output: %s", it) }
            } catch (ex: Exception) {
                Timber.w(ex, "Could not read audio capabilities, assuming stereo")
                STEREO_ONLY
            }
    }
}

enum class AudioOutputMode {
    /** Bitstream goes to the soundbar untouched */
    PASSTHROUGH,

    /** Multichannel, but decoded to PCM (on the TV or by the server's transcode) */
    DECODED,

    /** A surround track mixed down to two channels */
    STEREO_MIX,

    /** The track is stereo (or mono) to begin with */
    STEREO,
}

data class AudioOutputDescription(
    val mode: AudioOutputMode,
    /** "5.1", "7.1", "Stereo"... of the source track */
    val layout: String,
)

/** Short names for a channel count, as people say them */
fun channelLayoutName(
    channels: Int?,
    layout: String? = null,
): String? =
    when (channels) {
        null -> layout?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
        1 -> "Mono"
        2 -> "Stereo"
        3 -> "2.1"
        6 -> "5.1"
        7 -> "6.1"
        8 -> "7.1"
        else -> "${channels}ch"
    }

/**
 * Work out what is actually happening to the chosen audio track on its way to the speakers.
 */
fun describeAudioOutput(
    stream: MediaStream?,
    playMethod: PlayMethod,
    transcodeInfo: TranscodingInfo?,
    backend: PlayerBackend,
    caps: AudioOutputCapabilities,
): AudioOutputDescription? {
    if (stream == null) return null
    val channels = stream.channels ?: 2
    val layout = channelLayoutName(channels, stream.channelLayout) ?: return null
    if (channels <= 2) return AudioOutputDescription(AudioOutputMode.STEREO, layout)

    val serverConvertsAudio =
        playMethod == PlayMethod.TRANSCODE && transcodeInfo != null && !transcodeInfo.isAudioDirect
    if (serverConvertsAudio) {
        val outChannels = transcodeInfo.audioChannels ?: 2
        return if (outChannels <= 2) {
            AudioOutputDescription(AudioOutputMode.STEREO_MIX, layout)
        } else if (caps.canPassThrough(transcodeInfo.audioCodec) && backend != PlayerBackend.MPV) {
            AudioOutputDescription(AudioOutputMode.PASSTHROUGH, layout)
        } else {
            AudioOutputDescription(AudioOutputMode.DECODED, layout)
        }
    }

    // The original track reaches the app. ExoPlayer passes it through whenever the output takes it;
    // MPV here always decodes.
    return when {
        backend != PlayerBackend.MPV && caps.canPassThrough(stream.codec) -> {
            AudioOutputDescription(AudioOutputMode.PASSTHROUGH, layout)
        }

        caps.maxChannels <= 2 -> {
            AudioOutputDescription(AudioOutputMode.STEREO_MIX, layout)
        }

        else -> {
            AudioOutputDescription(AudioOutputMode.DECODED, layout)
        }
    }
}
