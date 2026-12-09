package com.github.damontecres.wholphin.util

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import timber.log.Timber
import java.lang.reflect.Field

/**
 * Utility class to override private fields in media3's [SubtitleView]
 */
@OptIn(UnstableApi::class)
class Media3SubtitleOverride(
    val outlineThicknessPx: Float,
    /** Blur radius of the drop shadow; null keeps media3's (2dp) */
    val shadowRadiusPx: Float? = null,
    /** How far down-right the drop shadow falls; null keeps media3's (2dp) */
    val shadowOffsetPx: Float? = null,
) {
    companion object {
        private lateinit var outputField: Field
        private lateinit var classCanvasSubtitleOutput: Class<*>
        private lateinit var paintersField: Field
        private lateinit var classSubtitlePainter: Class<*>
        private lateinit var outlineWidthField: Field
        private var shadowRadiusField: Field? = null
        private var shadowOffsetField: Field? = null

        var initialized: Boolean
            private set

        val shadowSupported: Boolean get() = shadowRadiusField != null && shadowOffsetField != null

        init {
            try {
                // This is bad times
                outputField = SubtitleView::class.java.getDeclaredField("output")
                classCanvasSubtitleOutput = Class.forName("androidx.media3.ui.CanvasSubtitleOutput")
                paintersField = classCanvasSubtitleOutput.getDeclaredField("painters")
                classSubtitlePainter = Class.forName("androidx.media3.ui.SubtitlePainter")
                outlineWidthField = classSubtitlePainter.getDeclaredField("outlineWidth")
                outputField.isAccessible = true
                outlineWidthField.isAccessible = true
                paintersField.isAccessible = true
                initialized = true
            } catch (ex: Exception) {
                Timber.w(ex, "Error initializing")
                initialized = false
            }
            try {
                // Used for the soft shadow layer; the outline still works if these ever move
                shadowRadiusField =
                    classSubtitlePainter.getDeclaredField("shadowRadius").apply { isAccessible = true }
                shadowOffsetField =
                    classSubtitlePainter.getDeclaredField("shadowOffset").apply { isAccessible = true }
            } catch (ex: Exception) {
                Timber.w(ex, "Subtitle shadow fields not found")
                shadowRadiusField = null
                shadowOffsetField = null
            }
        }
    }

    fun apply(subtitleView: SubtitleView) {
        try {
            if (initialized) {
                // Basically hijack the field that controls the subtitle outline size
                val canvasSubtitleOutput = outputField.get(subtitleView)
                val painters = paintersField.get(canvasSubtitleOutput) as List<*>
                painters.forEach { painter ->
                    outlineWidthField.set(painter, outlineThicknessPx)
                    shadowRadiusPx?.let { shadowRadiusField?.set(painter, it) }
                    shadowOffsetPx?.let { shadowOffsetField?.set(painter, it) }
                }
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Failed to apply")
        }
    }
}
