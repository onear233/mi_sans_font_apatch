package io.github.onear233.misans.util

import android.util.LruCache
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import java.io.File

/**
 * Caches variable-font [FontFamily] instances keyed by integer wght coordinate so
 * interactive Material 3 slider dragging stays smooth at 120Hz.
 */
class VariableFontPreviewCache(private val fontFile: File?) {
    private val cache = LruCache<Int, FontFamily>(48)

    val isAvailable: Boolean
        get() = fontFile != null && fontFile.isFile && fontFile.canRead()

    @OptIn(ExperimentalTextApi::class)
    fun fontFamilyForWeight(wght: Int): FontFamily {
        val file = fontFile ?: return FontFamily.SansSerif
        if (!file.isFile || !file.canRead()) return FontFamily.SansSerif
        val clamped = wght.coerceIn(150, 700)
        cache.get(clamped)?.let { return it }
        val family = FontFamily(
            Font(
                file = file,
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(clamped),
                ),
            ),
        )
        cache.put(clamped, family)
        return family
    }
}
