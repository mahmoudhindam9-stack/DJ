package com.example.quran

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class MushafPolygonPoint(val x: Float, val y: Float)

internal data class VerseUnderlineSegment(
    val lineNumber: Int,
    val leftNorm: Float,
    val rightNorm: Float,
    val baselineNorm: Float,
    val topNorm: Float = (baselineNorm - 0.062f).coerceAtLeast(0f),
    val bottomNorm: Float = baselineNorm
)

internal object QuranMushafGeometry {
    private const val LINE_FIRST_CENTER_550 = 24.70f
    private const val LINE_STEP_550 = 36.04f

    // Single source of truth for cropping android.quran.com Mushaf bitmaps (1024x1656 coordinate basis).
    // Wider right margin (1014 instead of 978) shifts the Arabic calligraphy ~1.5-2mm inward from the
    // right edge of the phone screen across all 604 pages so rightmost letters and diacritics are never clipped.
    const val CROP_LEFT_1024 = 24f
    const val CROP_RIGHT_1024 = 1014f
    const val CROP_WIDTH_1024 = CROP_RIGHT_1024 - CROP_LEFT_1024

    const val CROP_TOP_1656 = 14f
    const val CROP_BOTTOM_1656 = 1624f
    const val CROP_HEIGHT_1656 = CROP_BOTTOM_1656 - CROP_TOP_1656

    fun imgX1024ToNorm(imgX1024: Float): Float =
        ((imgX1024 - CROP_LEFT_1024) / CROP_WIDTH_1024).coerceIn(0f, 1f)

    fun x343ToNorm(x343: Float): Float {
        val imgX1024 = 51f + (x343 / 343f) * 915f
        return imgX1024ToNorm(imgX1024)
    }

    fun normToX343(normX: Float): Float {
        val imgX1024 = normX * CROP_WIDTH_1024 + CROP_LEFT_1024
        return ((imgX1024 - 51f) / 915f) * 343f
    }

    fun y550ToNorm(y550: Float): Float {
        val imgY1656 = (y550 / 550f) * 1620f - 1f
        return ((imgY1656 - CROP_TOP_1656) / CROP_HEIGHT_1656).coerceIn(0f, 1f)
    }

    fun normToY550(normY: Float): Float {
        val imgY1656 = normY * CROP_HEIGHT_1656 + CROP_TOP_1656
        return ((imgY1656 + 1f) / 1620f) * 550f
    }

    /**
     * Converts a verse polygon in 343x550 Mushaf coordinate space into clean per-line
     * horizontal underline segments (in normalized 0..1 cropped canvas coordinates).
     *
     * Uses the polygon's own actual horizontal bands (rather than only a rigid 15-line grid)
     * so pages with shifted vertical layouts, Surah headers, or Pages 1–2 never trigger false
     * line grazes through the middle of an ayah. Excludes the verse-end marker medallion.
     */
    fun extractActiveVerseUnderlineSegments(
        polygon: List<MushafPolygonPoint>,
        markerX: Float?,
        markerY: Float?
    ): List<VerseUnderlineSegment> {
        if (polygon.size < 3) return emptyList()

        val bands = extractVerticalLineBands(polygon)
        val segments = mutableListOf<VerseUnderlineSegment>()

        for ((bandTop, bandBottom) in bands) {
            val bandHeight = bandBottom - bandTop
            val bandCenter = (bandTop + bandBottom) * 0.5f

            // Require the center of the band itself to intersect the polygon so grazing an edge
            // never produces a phantom underline across the middle of an adjacent verse.
            val centerCrossings = scanlineIntersectionsX(polygon, bandCenter)
            if (centerCrossings.size < 2) continue

            var minHitX = centerCrossings.minOrNull() ?: continue
            var maxHitX = centerCrossings.maxOrNull() ?: continue

            val offset = (bandHeight * 0.18f).coerceIn(2f, 7f)
            for (scanY in floatArrayOf(bandCenter - offset, bandCenter + offset)) {
                val crossings = scanlineIntersectionsX(polygon, scanY)
                if (crossings.size >= 2) {
                    val lineMin = crossings.minOrNull() ?: continue
                    val lineMax = crossings.maxOrNull() ?: continue
                    if (lineMin < minHitX) minHitX = lineMin
                    if (lineMax > maxHitX) maxHitX = lineMax
                }
            }

            if (maxHitX - minHitX < 6f) continue

            var adjustedLeft343 = minHitX.coerceIn(0f, 343f)
            val adjustedRight343 = maxHitX.coerceIn(0f, 343f)

            // If the verse ends on this line, trim the left edge before the ornate verse marker
            if (markerX != null && markerY != null && markerY in (bandTop - 4.5f)..(bandBottom + 4.5f)) {
                val markerRightEdge = markerX + 10.5f
                if (adjustedLeft343 <= markerRightEdge && adjustedRight343 - markerRightEdge >= 8f) {
                    adjustedLeft343 = markerRightEdge
                }
            }

            if (adjustedRight343 - adjustedLeft343 < 6f) continue

            val lineNumber = (((bandCenter - LINE_FIRST_CENTER_550) / LINE_STEP_550).roundToInt() + 1)
                .coerceIn(1, 15)
            val underlineY550 = (bandBottom - 1.0f)
                .coerceIn(bandCenter + bandHeight * 0.34f, 547f)

            val leftNorm = x343ToNorm(adjustedLeft343)
            val rightNorm = x343ToNorm(adjustedRight343)
            if (rightNorm > leftNorm) {
                segments.add(
                    VerseUnderlineSegment(
                        lineNumber = lineNumber,
                        leftNorm = leftNorm,
                        rightNorm = rightNorm,
                        baselineNorm = y550ToNorm(underlineY550),
                        topNorm = y550ToNorm(bandTop),
                        bottomNorm = y550ToNorm(bandBottom)
                    )
                )
            }
        }

        if (segments.isNotEmpty()) return segments

        // Rare fallback for non-rectilinear/degenerate polygons: center-only scan on 15-line grid
        return extractFallbackGridSegments(polygon, markerX, markerY)
    }

    /**
     * Refines each underline segment's baselineNorm against the actual rendered Mushaf bitmap so
     * that across all 604 pages (including pages with shifted SVG-vs-PNG line spacing, Surah banners,
     * or Pages 1–2), the red underline ALWAYS snaps into the clean parchment whitespace gap directly
     * beneath the active ayah's calligraphy and never cuts across the middle of text.
     */
    fun snapSegmentsToBitmapBaselines(
        segments: List<VerseUnderlineSegment>,
        bitmap: Bitmap?
    ): List<VerseUnderlineSegment> {
        if (segments.isEmpty() || bitmap == null || bitmap.width < 64 || bitmap.height < 64) {
            return segments
        }

        val srcLeft = ((bitmap.width * CROP_LEFT_1024) / 1024f).toInt().coerceIn(0, bitmap.width - 1)
        val srcRight = ((bitmap.width * CROP_RIGHT_1024) / 1024f).toInt().coerceIn(srcLeft + 1, bitmap.width)
        val srcTop = ((bitmap.height * CROP_TOP_1656) / 1656f).toInt().coerceIn(0, bitmap.height - 1)
        val srcBottom = ((bitmap.height * CROP_BOTTOM_1656) / 1656f).toInt().coerceIn(srcTop + 1, bitmap.height)
        val cropW = (srcRight - srcLeft).coerceAtLeast(1)
        val cropH = (srcBottom - srcTop).coerceAtLeast(1)

        var previousBaselineNorm = -1f
        return segments.map { seg ->
            val x0 = (srcLeft + (seg.leftNorm * cropW).toInt()).coerceIn(srcLeft, srcRight - 1)
            val x1 = (srcLeft + (seg.rightNorm * cropW).toInt()).coerceIn(x0 + 1, srcRight)
            val spanW = (x1 - x0).coerceAtLeast(1)

            val bandH = (seg.bottomNorm - seg.topNorm).coerceIn(0.035f, 0.11f)
            val bandCenterNorm = (seg.topNorm + seg.bottomNorm) * 0.5f

            val searchTopRel = ((bandCenterNorm - bandH * 0.70f) * cropH).toInt().coerceIn(0, cropH - 1)
            val searchBottomRel = ((bandCenterNorm + bandH * 1.05f) * cropH).toInt().coerceIn(searchTopRel + 1, cropH)
            val searchH = (searchBottomRel - searchTopRel).coerceAtLeast(1)

            val pixels = IntArray(spanW * searchH)
            runCatching {
                bitmap.getPixels(pixels, 0, spanW, x0, srcTop + searchTopRel, spanW, searchH)
            }.onFailure {
                return@map seg
            }

            val stepX = (spanW / 180).coerceAtLeast(1)
            val windowInk = FloatArray(searchH)
            for (row in 0 until searchH) {
                val rowOffset = row * spanW
                var inkCount = 0
                var sampleCount = 0
                var col = 0
                while (col < spanW) {
                    val px = pixels[rowOffset + col]
                    val alpha = Color.alpha(px)
                    if (alpha >= 48) {
                        val luma = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
                        if (luma < 185) inkCount++
                    }
                    sampleCount++
                    col += stepX
                }
                windowInk[row] = if (sampleCount > 0) inkCount.toFloat() / sampleCount.toFloat() else 0f
            }

            val snappedRelRow = snapBaselineRowInWindow(
                windowInk = windowInk,
                windowTopRow = searchTopRel,
                bandTopRow = (seg.topNorm * cropH).toInt(),
                bandBottomRow = (seg.bottomNorm * cropH).toInt(),
                totalCropHeight = cropH
            )

            var finalBaseline = if (snappedRelRow != null) {
                ((searchTopRel + snappedRelRow).toFloat() / cropH.toFloat()).coerceIn(0.01f, 0.995f)
            } else {
                seg.baselineNorm
            }

            // Guarantee strictly increasing baselines on multi-line verses
            if (previousBaselineNorm > 0f && finalBaseline <= previousBaselineNorm + 0.015f) {
                finalBaseline = seg.baselineNorm.coerceAtLeast(previousBaselineNorm + 0.025f).coerceAtMost(0.995f)
            }
            previousBaselineNorm = finalBaseline
            seg.copy(baselineNorm = finalBaseline)
        }
    }

    /**
     * Pure-Kotlin ink-valley finder operating on a vertical window of per-row ink ratios (0..1).
     * Returns the optimal row index inside [windowInk] for placing the red underline cleanly
     * beneath the calligraphy letters and diacritics of the current verse line, or null if no
     * calligraphy ink is present in the window.
     */
    internal fun snapBaselineRowInWindow(
        windowInk: FloatArray,
        windowTopRow: Int,
        bandTopRow: Int,
        bandBottomRow: Int,
        totalCropHeight: Int
    ): Int? {
        val n = windowInk.size
        if (n < 12 || totalCropHeight < 40) return null

        val lineH = (bandBottomRow - bandTopRow)
            .coerceIn((totalCropHeight * 0.035f).toInt().coerceAtLeast(10), (totalCropHeight * 0.11f).toInt().coerceAtLeast(16))
        val bandCenterLocal = ((bandTopRow + bandBottomRow) / 2 - windowTopRow).coerceIn(0, n - 1)

        // Smooth ink profile with a small box kernel so the dense main letter strokes form a clear peak
        val smoothRadius = (lineH / 14).coerceIn(2, 5)
        val smoothed = FloatArray(n)
        for (i in 0 until n) {
            var sum = 0f
            var cnt = 0
            val a = max(0, i - smoothRadius)
            val b = min(n - 1, i + smoothRadius)
            for (k in a..b) {
                sum += windowInk[k]
                cnt++
            }
            smoothed[i] = if (cnt > 0) sum / cnt else 0f
        }

        // 1. Locate the main calligraphy body peak near bandCenterLocal (tolerates ±0.45 line-height SVG drift)
        val peakSearchStart = max(0, bandCenterLocal - (lineH * 0.45f).toInt())
        val peakSearchEnd = min(n - 1, bandCenterLocal + (lineH * 0.45f).toInt())
        var peakRow = -1
        var peakInk = 0f
        for (r in peakSearchStart..peakSearchEnd) {
            if (smoothed[r] > peakInk) {
                peakInk = smoothed[r]
                peakRow = r
            }
        }
        if (peakRow < 0 || peakInk < 0.015f) return null

        // 2. Walk downward from the peak to find where the dense letter body finishes
        val bodyThreshold = max(0.035f, peakInk * 0.22f)
        val maxBodyScan = min(n - 1, peakRow + (lineH * 0.44f).toInt())
        var bodyEndRow = peakRow
        for (r in peakRow..maxBodyScan) {
            if (smoothed[r] >= bodyThreshold) {
                bodyEndRow = r
            } else if (r > peakRow + (lineH * 0.12f).toInt()) {
                break
            }
        }

        // 3. Search the whitespace valley right below the letter body (and before the next line's ink begins)
        val valleyStart = (bodyEndRow + max(2, (lineH * 0.06f).toInt())).coerceAtMost(n - 1)
        var valleyEnd = min(n - 1, max(valleyStart + 2, peakRow + (lineH * 0.62f).toInt()))

        // Stop before hitting the core ink of the line below
        val nextLineThreshold = max(0.08f, peakInk * 0.35f)
        for (r in (valleyStart + 2)..valleyEnd) {
            if (smoothed[r] >= nextLineThreshold) {
                valleyEnd = max(valleyStart, r - max(3, (lineH * 0.08f).toInt()))
                break
            }
        }

        if (valleyStart > valleyEnd) return valleyStart.coerceIn(0, n - 1)

        // Ideal snug placement just underneath descenders/diacritics without crowding the next line
        val idealRow = min(valleyEnd, bodyEndRow + max(4, (lineH * 0.16f).toInt()))
        val strokeHalfPx = max(2, (lineH * 0.045f).toInt())

        var bestRow = idealRow
        var bestCost = Float.MAX_VALUE
        for (r in valleyStart..valleyEnd) {
            val s0 = max(0, r - strokeHalfPx)
            val s1 = min(n - 1, r + strokeHalfPx)
            var strokeInkMax = 0f
            var strokeInkSum = 0f
            for (k in s0..s1) {
                val v = windowInk[k]
                if (v > strokeInkMax) strokeInkMax = v
                strokeInkSum += v
            }
            val strokeInkAvg = strokeInkSum / (s1 - s0 + 1).toFloat()
            val inkPenalty = (strokeInkAvg * 8.0f) + (strokeInkMax * 4.0f)
            val distPenalty = (abs(r - idealRow).toFloat() / lineH.toFloat()) * 0.09f
            val cost = inkPenalty + distPenalty
            if (cost < bestCost) {
                bestCost = cost
                bestRow = r
            }
        }
        return bestRow
    }

    private fun extractVerticalLineBands(polygon: List<MushafPolygonPoint>): List<Pair<Float, Float>> {
        val sortedYs = polygon.map { it.y }.sorted()
        if (sortedYs.size < 2) return emptyList()

        // Cluster nearby vertex Y coordinates (handles minor SVG rounding jitter)
        val clusteredYs = mutableListOf<Float>()
        var clusterSum = sortedYs[0]
        var clusterCount = 1
        var clusterAnchor = sortedYs[0]

        for (i in 1 until sortedYs.size) {
            val y = sortedYs[i]
            if (y - clusterAnchor <= 4.0f) {
                clusterSum += y
                clusterCount++
            } else {
                clusteredYs.add(clusterSum / clusterCount)
                clusterAnchor = y
                clusterSum = y
                clusterCount = 1
            }
        }
        clusteredYs.add(clusterSum / clusterCount)

        if (clusteredYs.size < 2) return emptyList()

        val bands = mutableListOf<Pair<Float, Float>>()
        for (i in 0 until clusteredYs.size - 1) {
            val yTop = clusteredYs[i]
            val yBottom = clusteredYs[i + 1]
            val h = yBottom - yTop
            if (h < 14f) continue

            if (h > 48f) {
                // Multi-line rectangular section without intermediate horizontal vertices
                val subCount = (h / LINE_STEP_550).roundToInt().coerceAtLeast(2)
                val step = h / subCount.toFloat()
                for (s in 0 until subCount) {
                    bands.add((yTop + s * step) to (yTop + (s + 1) * step))
                }
            } else {
                bands.add(yTop to yBottom)
            }
        }
        return bands
    }

    private fun extractFallbackGridSegments(
        polygon: List<MushafPolygonPoint>,
        markerX: Float?,
        markerY: Float?
    ): List<VerseUnderlineSegment> {
        val segments = mutableListOf<VerseUnderlineSegment>()
        for (lineNumber in 1..15) {
            val yCenter = LINE_FIRST_CENTER_550 + (lineNumber - 1) * LINE_STEP_550
            val centerCrossings = scanlineIntersectionsX(polygon, yCenter)
            if (centerCrossings.size < 2) continue

            val minHitX = centerCrossings.minOrNull() ?: continue
            val maxHitX = centerCrossings.maxOrNull() ?: continue
            if (maxHitX - minHitX < 6f) continue

            var adjustedLeft343 = minHitX.coerceIn(0f, 343f)
            val adjustedRight343 = maxHitX.coerceIn(0f, 343f)
            if (markerX != null && markerY != null && abs(markerY - yCenter) <= 18.5f) {
                val markerRightEdge = markerX + 10.5f
                if (adjustedLeft343 <= markerRightEdge && adjustedRight343 - markerRightEdge >= 8f) {
                    adjustedLeft343 = markerRightEdge
                }
            }
            if (adjustedRight343 - adjustedLeft343 < 6f) continue

            val bandTop = (yCenter - LINE_STEP_550 * 0.48f).coerceAtLeast(0f)
            val bandBottom = (yCenter + LINE_STEP_550 * 0.48f).coerceAtMost(548f)
            val leftNorm = x343ToNorm(adjustedLeft343)
            val rightNorm = x343ToNorm(adjustedRight343)
            if (rightNorm > leftNorm) {
                segments.add(
                    VerseUnderlineSegment(
                        lineNumber = lineNumber,
                        leftNorm = leftNorm,
                        rightNorm = rightNorm,
                        baselineNorm = y550ToNorm((bandBottom - 1.0f).coerceAtMost(547f)),
                        topNorm = y550ToNorm(bandTop),
                        bottomNorm = y550ToNorm(bandBottom)
                    )
                )
            }
        }
        return segments
    }

    private fun scanlineIntersectionsX(polygon: List<MushafPolygonPoint>, y: Float): List<Float> {
        val xs = mutableListOf<Float>()
        val n = polygon.size
        for (i in 0 until n) {
            val p1 = polygon[i]
            val p2 = polygon[(i + 1) % n]
            val crosses = (p1.y <= y && p2.y > y) || (p2.y <= y && p1.y > y)
            if (crosses && p2.y != p1.y) {
                val t = (y - p1.y) / (p2.y - p1.y)
                xs.add(p1.x + t * (p2.x - p1.x))
            }
        }
        return xs
    }
}
