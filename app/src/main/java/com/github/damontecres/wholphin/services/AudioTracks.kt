package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.channelLayoutName
import com.github.damontecres.wholphin.util.profile.Codec
import org.jellyfin.sdk.model.api.MediaStream

/**
 * Jellyfin has no commentary flag on audio streams, so go by the track title
 */
val MediaStream.isCommentary: Boolean
    get() =
        title?.contains("commentary", ignoreCase = true) == true ||
            displayTitle?.contains("commentary", ignoreCase = true) == true

/**
 * The audio track to start with when nothing was chosen before for this item or series:
 * the original language if the file marks one, else the preferred language, else the default
 * track's. Within that language: not a commentary, surround (5.1 or more) over stereo, then the
 * file's default track.
 */
fun pickDefaultAudioStream(
    candidates: List<MediaStream>,
    preferredLanguage: String?,
): MediaStream? {
    if (candidates.isEmpty()) return null
    val main = candidates.filterNot { it.isCommentary }.ifEmpty { candidates }

    val language =
        main.firstOrNull { it.isOriginal }?.language
            ?: preferredLanguage?.takeIf { pref -> main.any { it.language.equals(pref, true) } }
            ?: main.firstOrNull { it.isDefault }?.language
            ?: main.first().language

    val sameLanguage = main.filter { it.language.equals(language, true) }.ifEmpty { main }
    return sameLanguage
        .sortedWith(
            compareByDescending<MediaStream> { (it.channels ?: 2) >= 6 }
                .thenByDescending { it.isOriginal }
                .thenByDescending { it.isDefault }
                .thenByDescending { it.channels ?: 2 },
        ).first()
}

/** AAC, AC3, EAC3, DTS, TrueHD... the way they're printed on the box */
fun audioCodecShortName(
    codec: String?,
    profile: String?,
): String? {
    val atmos = profile?.contains("Atmos", true) == true
    val name =
        when (codec?.lowercase()) {
            null -> {
                null
            }

            Codec.Audio.AAC, Codec.Audio.AAC_LATM -> {
                "AAC"
            }

            Codec.Audio.AC3 -> {
                "AC3"
            }

            Codec.Audio.EAC3 -> {
                "EAC3"
            }

            Codec.Audio.TRUEHD, Codec.Audio.MLP -> {
                "TrueHD"
            }

            Codec.Audio.DCA, Codec.Audio.DTS -> {
                when {
                    profile == null -> "DTS"
                    profile.contains("DTS:X", true) || profile.contains("DTS-X", true) -> "DTS:X"
                    profile.contains("MA", true) -> "DTS-HD MA"
                    profile.contains("HD", true) -> "DTS-HD"
                    else -> "DTS"
                }
            }

            Codec.Audio.OPUS -> {
                "Opus"
            }

            Codec.Audio.VORBIS -> {
                "Vorbis"
            }

            Codec.Audio.FLAC -> {
                "FLAC"
            }

            else -> {
                codec.uppercase()
            }
        }
    return if (atmos && name != null) "$name Atmos" else name
}

/** "English · 5.1 · EAC3" */
fun audioTrackHeadline(
    stream: MediaStream,
    languageName: (String?) -> String?,
): String =
    listOfNotNull(
        languageName(stream.language),
        channelLayoutName(stream.channels, stream.channelLayout),
        audioCodecShortName(stream.codec, stream.profile),
    ).joinToString(" · ")

/** "Default · Commentary · Director's commentary", or null when there's nothing to add */
fun audioTrackDetails(
    stream: MediaStream,
    defaultLabel: String,
    commentaryLabel: String,
    originalLabel: String,
): String? =
    buildList {
        if (stream.isDefault) add(defaultLabel)
        if (stream.isOriginal) add(originalLabel)
        if (stream.isCommentary) add(commentaryLabel)
        stream.title
            ?.takeIf { it.isNotBlank() && !it.equals(commentaryLabel, true) }
            ?.let(::add)
    }.joinToString(" · ").ifEmpty { null }
