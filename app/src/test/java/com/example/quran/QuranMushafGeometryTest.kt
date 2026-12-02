package com.example.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranMushafGeometryTest {

    @Test
    fun `single line active verse underline trims before marker medallion`() {
        // Line 1 center Y = 24.70f; verse spans x in [60, 290] with marker at (70, 24.7)
        val polygon = listOf(
            MushafPolygonPoint(60f, 10f),
            MushafPolygonPoint(290f, 10f),
            MushafPolygonPoint(290f, 40f),
            MushafPolygonPoint(60f, 40f)
        )
        val markerX = 70f
        val markerY = 24.70f

        val segments = QuranMushafGeometry.extractActiveVerseUnderlineSegments(
            polygon = polygon,
            markerX = markerX,
            markerY = markerY
        )

        assertEquals(1, segments.size)
        val seg = segments.first()
        assertEquals(1, seg.lineNumber)

        val expectedLeftNorm = QuranMushafGeometry.x343ToNorm(markerX + 10.5f)
        val rawPolyLeftNorm = QuranMushafGeometry.x343ToNorm(60f)
        assertEquals(expectedLeftNorm, seg.leftNorm, 0.0005f)
        assertTrue("Underline should start right of marker medallion", seg.leftNorm > rawPolyLeftNorm)
        assertTrue(seg.rightNorm > seg.leftNorm)
    }

    @Test
    fun `multi-line wrapped RTL verse produces per-line segments and excludes marker only on ending line`() {
        // Spans line 2 (yCenter=60.74) and line 3 (yCenter=96.78), marker on line 3 at x=120
        val polygon = listOf(
            MushafPolygonPoint(30f, 45f),
            MushafPolygonPoint(310f, 45f),
            MushafPolygonPoint(310f, 112f),
            MushafPolygonPoint(100f, 112f),
            MushafPolygonPoint(100f, 78f),
            MushafPolygonPoint(30f, 78f)
        )
        val markerX = 120f
        val markerY = 96.78f

        val segments = QuranMushafGeometry.extractActiveVerseUnderlineSegments(
            polygon = polygon,
            markerX = markerX,
            markerY = markerY
        )

        assertEquals(2, segments.size)
        val line2 = segments[0]
        val line3 = segments[1]

        assertEquals(2, line2.lineNumber)
        assertEquals(3, line3.lineNumber)

        // Line 2 has no marker, so it keeps the full left edge (30f)
        assertEquals(QuranMushafGeometry.x343ToNorm(30f), line2.leftNorm, 0.0005f)
        // Line 3 has the verse-end marker, so it trims to markerX + 10.5f
        assertEquals(QuranMushafGeometry.x343ToNorm(markerX + 10.5f), line3.leftNorm, 0.0005f)
        // Baselines strictly follow top-to-bottom order
        assertTrue(line3.baselineNorm > line2.baselineNorm)
    }

    @Test
    fun `shifted non-grid verse polygon produces single clean bottom underline without mid-verse line`() {
        // Verse vertically shifted between standard grid lines (e.g., Page 1/2 or Surah header page)
        val polygon = listOf(
            MushafPolygonPoint(50f, 172f),
            MushafPolygonPoint(295f, 172f),
            MushafPolygonPoint(295f, 210f),
            MushafPolygonPoint(50f, 210f)
        )

        val segments = QuranMushafGeometry.extractActiveVerseUnderlineSegments(
            polygon = polygon,
            markerX = null,
            markerY = null
        )

        assertEquals("Should emit exactly one underline segment for a single shifted line", 1, segments.size)
        val baselineY550 = QuranMushafGeometry.normToY550(segments.first().baselineNorm)
        assertTrue("Underline must sit near the bottom of the verse (205..210), was $baselineY550", baselineY550 in 204f..211f)
    }

    @Test
    fun `right edge of Mushaf text preserves clean right margin without clipping`() {
        val rightMostTextNorm = QuranMushafGeometry.imgX1024ToNorm(982f)
        val leftMostTextNorm = QuranMushafGeometry.imgX1024ToNorm(46f)
        assertTrue("Right margin should leave >= 2.5% breathing room, norm=$rightMostTextNorm", rightMostTextNorm <= 0.975f)
        assertTrue("Left margin should leave >= 1.5% breathing room, norm=$leftMostTextNorm", leftMostTextNorm >= 0.015f)
        assertEquals(171.5f, QuranMushafGeometry.normToX343(QuranMushafGeometry.x343ToNorm(171.5f)), 0.05f)
    }

    @Test
    fun `ink-valley baseline snapper moves drifted mid-verse baseline strictly beneath calligraphy ink`() {
        // Simulate a 1600px cropped page with 100px line height.
        // Suppose SVG polygon thought the line was at rows 460..560 (center 510),
        // while the actual bitmap ink for that verse sits slightly lower at rows 520..565,
        // followed by a clean blank parchment gap at rows 568..598, and next line ink at 605..645.
        val windowTopRow = 440
        val windowInk = FloatArray(220) { 0f }
        // Current verse calligraphy body at global rows 520..562 (local 80..122)
        for (r in 80..122) windowInk[r] = 0.35f
        // Lower diacritics/kasras at global rows 563..568 (local 123..128)
        for (r in 123..128) windowInk[r] = 0.06f
        // Clean blank gap at global rows 569..599 (local 129..159) -> 0f
        // Next verse starts at global rows 604..645 (local 164..205)
        for (r in 164..205) windowInk[r] = 0.35f

        val snappedLocal = QuranMushafGeometry.snapBaselineRowInWindow(
            windowInk = windowInk,
            windowTopRow = windowTopRow,
            bandTopRow = 460,
            bandBottomRow = 560,
            totalCropHeight = 1600
        )

        assertNotNull(snappedLocal)
        val snappedGlobal = windowTopRow + snappedLocal!!
        assertTrue(
            "Snapped underline ($snappedGlobal) must sit cleanly below verse ink & diacritics (>568) and above next verse (<602)",
            snappedGlobal in 569..600
        )
    }

    @Test
    fun `degenerate polygon returns no segments`() {
        val segments = QuranMushafGeometry.extractActiveVerseUnderlineSegments(
            polygon = listOf(MushafPolygonPoint(10f, 10f), MushafPolygonPoint(20f, 20f)),
            markerX = null,
            markerY = null
        )
        assertTrue(segments.isEmpty())
    }
}
