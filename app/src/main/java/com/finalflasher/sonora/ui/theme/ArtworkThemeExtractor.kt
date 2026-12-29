package com.finalflasher.sonora.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import com.finalflasher.sonora.model.MonotoneTheme

/**
 * Exact 1:1 port of ArtworkColorExtractor.extractMonotoneTheme (pure Kotlin RGB->HSV, 24-bin hue histogram, cached).
 */
object ArtworkThemeExtractor {
    private val cache = LruCache<String, MonotoneTheme>(100)

    fun extract(bitmap: Bitmap, cacheKey: String? = null): MonotoneTheme {
        if (cacheKey != null) {
            cache.get(cacheKey)?.let { return it }
        }
        val size = 24
        val scaled = try {
            Bitmap.createScaledBitmap(bitmap, size, size, true)
        } catch (_: Exception) {
            return MonotoneTheme.Default
        }
        val pixels = IntArray(size * size)
        scaled.getPixels(pixels, 0, size, 0, 0, size, size)

        val binCount = 24
        val binWeight = DoubleArray(binCount)
        val binHueSum = DoubleArray(binCount)
        val binSatSum = DoubleArray(binCount)
        var totalSat = 0.0
        var samples = 0.0

        for (y in 2 until size - 2) {
            for (x in 2 until size - 2) {
                val px = pixels[y * size + x]
                val r = ((px shr 16) and 0xFF) / 255.0
                val g = ((px shr 8) and 0xFF) / 255.0
                val b = (px and 0xFF) / 255.0

                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val delta = maxC - minC
                val v = maxC
                val s = if (maxC > 0.0001) delta / maxC else 0.0
                var h = 0.0
                if (delta > 0.0001) {
                    h = when (maxC) {
                        r -> ((g - b) / delta).mod(6.0)
                        g -> ((b - r) / delta) + 2.0
                        else -> ((r - g) / delta) + 4.0
                    } / 6.0
                }

                totalSat += s
                samples += 1.0
                if (v <= 0.18 || v >= 0.96 || s <= 0.16) continue

                val brightFactor = 1.0 - abs(v - 0.62) * 0.85
                val weight = s.pow(1.15) * max(0.28, brightFactor)
                val bin = (h * binCount).toInt().coerceIn(0, binCount - 1)
                binWeight[bin] += weight
                binHueSum[bin] += h * weight
                binSatSum[bin] += s * weight
            }
        }

        val avgSat = if (samples > 0) totalSat / samples else 0.0
        var bestBin = -1
        var maxWeight = 0.0
        for (i in 0 until binCount) {
            if (binWeight[i] > maxWeight) {
                maxWeight = binWeight[i]
                bestBin = i
            }
        }

        val theme = if (bestBin < 0 || (maxWeight < 0.35 && avgSat < 0.12)) {
            MonotoneTheme(
                accent = Color(0xFFF0F0F0),
                secondaryAccent = Color(0xFFB8B8B8),
                midGlow = Color(0xFF333333),
                deepTint = Color(0xFF121212)
            )
        } else {
            val domHue = binHueSum[bestBin] / maxWeight
            val domSat = binSatSum[bestBin] / maxWeight
            val accentSat = (domSat * 1.15).coerceIn(0.64, 0.90)
            val accent = Color.hsv((domHue * 360.0).toFloat(), accentSat.toFloat(), 0.95f)

            var secondBin = -1
            var secondMax = 0.0
            for (i in 0 until binCount) {
                if (binWeight[i] <= 0) continue
                val candH = binHueSum[i] / binWeight[i]
                val rawDist = abs(candH - domHue)
                val circ = min(rawDist, 1.0 - rawDist)
                if (circ >= 0.125 && binWeight[i] > secondMax) {
                    secondMax = binWeight[i]
                    secondBin = i
                }
            }
            val secondary = if (secondBin >= 0 && secondMax >= maxWeight * 0.14) {
                val h2 = binHueSum[secondBin] / secondMax
                val s2 = (binSatSum[secondBin] / secondMax * 1.12).coerceIn(0.58, 0.88)
                Color.hsv((h2 * 360.0).toFloat(), s2.toFloat(), 0.95f)
            } else {
                val shifted = ((domHue + 0.12) % 1.0)
                Color.hsv((shifted * 360.0).toFloat(), (accentSat * 0.72).coerceIn(0.42, 0.68).toFloat(), 0.97f)
            }
            val mid = Color.hsv((domHue * 360.0).toFloat(), (domSat * 0.92).coerceIn(0.42, 0.76).toFloat(), 0.34f)
            val deep = Color.hsv((domHue * 360.0).toFloat(), (domSat * 0.70).coerceIn(0.26, 0.56).toFloat(), 0.11f)
            MonotoneTheme(accent = accent, secondaryAccent = secondary, midGlow = mid, deepTint = deep)
        }

        if (scaled !== bitmap) scaled.recycle()
        if (cacheKey != null) cache.put(cacheKey, theme)
        return theme
    }
}
