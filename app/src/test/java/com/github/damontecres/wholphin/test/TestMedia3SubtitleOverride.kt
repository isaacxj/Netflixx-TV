package com.github.damontecres.wholphin.test

import com.github.damontecres.wholphin.util.Media3SubtitleOverride
import org.junit.Assert
import org.junit.Test

class TestMedia3SubtitleOverride {
    @Test
    fun test() {
        // This tests whether the class and field names exist
        Media3SubtitleOverride(2f)
        Assert.assertTrue(Media3SubtitleOverride.Companion.initialized)
    }

    @Test
    fun shadowFields() {
        // The Cinematic preset's soft shadow sets these on media3's SubtitlePainter
        Media3SubtitleOverride(2f, 6f, 3f)
        Assert.assertTrue(Media3SubtitleOverride.Companion.shadowSupported)
    }
}
