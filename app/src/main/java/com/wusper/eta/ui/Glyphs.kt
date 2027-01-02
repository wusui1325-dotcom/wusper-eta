package com.wusper.eta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Rounded, modern Apple SF Symbols–inspired icon set on a 24x24 optical grid.
 * Uses plump 1.95dp rounded strokes (`StrokeCap.Round` / `StrokeJoin.Round`),
 * subtle hierarchical soft fills (`fillAlpha = 0.16f`), and crisp circular dot accents.
 * All paths use `Color.Black` so `ColorFilter.tint(...)` preserves exact per-layer alpha.
 */
object Glyphs {
    fun prewarm() {
        bus
        saved
        mtr
        search
        nav
        widget
        settings
        nearby
        refresh
        stopPole
        bothWays
        kmb
        ctb
        gmb
        lightRail
        info
    }

    // ── Theme, Appearance & Experimental Labs ────────────────────────────────────────────
    val palette: ImageVector by lazy {
        glyph(
            stroke = "M12,3.5 C7.3,3.5 3.5,7.3 3.5,12 C3.5,16.7 7.3,20.5 12,20.5 C13.5,20.5 14.5,19.4 14.5,18.2 C14.5,17.5 14.2,17 13.8,16.5 C13.4,16 13.3,15.4 13.6,14.9 C13.9,14.4 14.6,14.2 15.4,14.2 H16.8 C19,14.2 20.5,12.6 20.5,10.6 C20.5,6.6 16.7,3.5 12,3.5 Z",
            softFill = "M12,3.5 C7.3,3.5 3.5,7.3 3.5,12 C3.5,16.7 7.3,20.5 12,20.5 C13.5,20.5 14.5,19.4 14.5,18.2 C14.5,17.5 14.2,17 13.8,16.5 C13.4,16 13.3,15.4 13.6,14.9 C13.9,14.4 14.6,14.2 15.4,14.2 H16.8 C19,14.2 20.5,12.6 20.5,10.6 C20.5,6.6 16.7,3.5 12,3.5 Z",
            fill = dot(8.2f, 10.6f, 1.15f) + dot(11.3f, 7.8f, 1.15f) + dot(15.3f, 8.6f, 1.15f) + dot(8.7f, 14.6f, 1.15f),
        )
    }
    val sparkle: ImageVector by lazy {
        // Organic curved 4-point Apple Intelligence sparkle + soft companion star
        val big = "M10.8,3.2 C11.3,7.6 13.4,9.7 17.8,10.2 C13.4,10.7 11.3,12.8 10.8,17.2 C10.3,12.8 8.2,10.7 3.8,10.2 C8.2,9.7 10.3,7.6 10.8,3.2 Z"
        val mini = "M17.8,14.2 C18.1,16.1 19.1,17.1 21,17.4 C19.1,17.7 18.1,18.7 17.8,20.6 C17.5,18.7 16.5,17.7 14.6,17.4 C16.5,17.1 17.5,16.1 17.8,14.2 Z"
        glyph(stroke = big, softFill = big, fill = mini)
    }
    val design: ImageVector by lazy {
        val outer = squircle(3.8f, 4.5f, 16.4f, 15f, 3.2f)
        glyph(
            stroke = "$outer M3.8,10 H20.2 M10.2,10 V19.5",
            softFill = squircle(3.8f, 4.5f, 16.4f, 5.5f, 2.5f),
        )
    }
    val frameless: ImageVector by lazy {
        glyph(
            stroke = "M4.5,9 V7.2 C4.5,5.7 5.7,4.5 7.2,4.5 H9 M15,4.5 H16.8 C18.3,4.5 19.5,5.7 19.5,7.2 V9 M4.5,15 V16.8 C4.5,18.3 5.7,19.5 7.2,19.5 H9 M15,19.5 H16.8 C18.3,19.5 19.5,18.3 19.5,16.8 V15",
            softFill = squircle(8f, 8f, 8f, 8f, 2.6f),
            fill = dot(12f, 12f, 1.35f),
        )
    }
    val elder: ImageVector by lazy {
        glyph(
            stroke = "M4.5,18.2 L8.7,6.4 C9.1,5.3 10.5,5.3 10.9,6.4 L15.1,18.2 M6.3,14 H13.3 M18,8.5 V14.5 M15,11.5 H21",
        )
    }
    val material: ImageVector by lazy {
        val ring = "M12,3.6 A8.4,8.4 0 1,0 12,20.4 A8.4,8.4 0 1,0 12,3.6 Z"
        glyph(
            stroke = "$ring M7.8,15.8 V9.2 C7.8,8.5 8.6,8.2 9.1,8.7 L12,12.2 L14.9,8.7 C15.4,8.2 16.2,8.5 16.2,9.2 V15.8",
            softFill = ring,
        )
    }
    val photo: ImageVector by lazy {
        val frame = squircle(3.8f, 4.5f, 16.4f, 15f, 3.4f)
        glyph(
            stroke = "$frame M4.5,16.8 L8.8,12.6 C9.6,11.8 10.9,11.8 11.7,12.6 L13.4,14.3 C14,14.9 15,14.9 15.6,14.3 L16.7,13.2 C17.4,12.5 18.5,12.6 19.1,13.3 L20,14.4",
            softFill = frame,
            fill = dot(8.7f, 9f, 1.45f),
        )
    }
    val liquidGlass: ImageVector by lazy {
        val drop = "M12,3.1 C12,3.1 5.8,9.6 5.8,14.2 A6.2,6.2 0 1,0 18.2,14.2 C18.2,9.6 12,3.1 12,3.1 Z"
        glyph(
            stroke = "$drop M9.4,14.6 C9.5,16.2 10.8,17.4 12.4,17.4",
            softFill = drop,
            fill = dot(14.8f, 12.4f, 1.05f),
        )
    }
    val labs: ImageVector by lazy {
        val flask = "M9.5,4 H14.5 M10.2,4 V9.2 L5.4,17.2 C4.6,18.5 5.5,20 7,20 H17 C18.5,20 19.4,18.5 18.6,17.2 L13.8,9.2 V4"
        glyph(
            stroke = flask,
            softFill = "M7.4,14.5 H16.6 L18.6,17.6 C19.2,18.7 18.4,20 17,20 H7 C5.6,20 4.8,18.7 5.4,17.6 Z",
            fill = dot(10.5f, 16.8f, 1.05f) + dot(13.8f, 15.8f, 0.9f),
        )
    }
    val spatialLayout: ImageVector by lazy {
        val top = squircle(3.8f, 3.8f, 16.4f, 6.8f, 2.8f)
        val bl = squircle(3.8f, 13.2f, 7f, 7f, 2.6f)
        val br = squircle(13.2f, 13.2f, 7f, 7f, 2.6f)
        glyph(
            stroke = "$top $bl $br",
            softFill = "$top $br",
        )
    }
    val replay: ImageVector by lazy {
        glyph(
            stroke = "M19.2,12 A7.2,7.2 0 1,1 12,4.8 C14.5,4.8 16.7,6 18,7.9 M18.6,4.2 V8.3 H14.5",
        )
    }

    // ── Primary Navigation & Discovery ───────────────────────────────────────────────────
    val nearby: ImageVector by lazy {
        glyph(
            stroke = "M7.2,16.8 A6.8,6.8 0 0,1 7.2,7.2 M16.8,7.2 A6.8,6.8 0 0,1 16.8,16.8 M4.4,19.4 A10.5,10.5 0 0,1 4.4,4.6 M19.6,4.6 A10.5,10.5 0 0,1 19.6,19.4",
            fill = dot(12f, 12f, 2.15f),
        )
    }
    val bus: ImageVector by lazy {
        val body = squircle(4.6f, 3.8f, 14.8f, 14.6f, 3.6f)
        glyph(
            stroke = "$body M4.8,11.6 H19.2 M7.5,18.4 V20.2 M16.5,18.4 V20.2 M9.6,6.8 H14.4",
            softFill = "M5.2,6.8 C5.2,5.3 6.4,4.2 8,4.2 H16 C17.6,4.2 18.8,5.3 18.8,6.8 V11.6 H5.2 Z",
            fill = dot(8.4f, 14.9f, 1.2f) + dot(15.6f, 14.9f, 1.2f),
        )
    }
    val nav: ImageVector by lazy {
        // Modern iOS rounded compass / navigation dart
        val dart = "M19.8,4.9 C20.3,4.7 20.7,5.2 20.5,5.7 L14.4,19.7 C14.1,20.4 13.1,20.3 12.9,19.6 L11.3,13.6 L5.3,12 C4.6,11.8 4.5,10.8 5.2,10.5 L19.8,4.9 Z"
        glyph(stroke = dart, softFill = dart)
    }
    val search: ImageVector by lazy {
        val lens = "M10.8,4.5 A6.3,6.3 0 1,0 10.8,17.1 A6.3,6.3 0 1,0 10.8,4.5 Z"
        glyph(
            stroke = "$lens M15.6,15.6 L19.8,19.8",
            softFill = lens,
        )
    }
    val map: ImageVector by lazy {
        val folded = "M3.8,7.1 C3.8,6.4 4.2,5.8 4.9,5.6 L9.3,4.1 C9.6,4 10,4 10.3,4.1 L13.7,5.4 C14,5.5 14.4,5.5 14.7,5.4 L18.9,4.1 C19.6,3.9 20.2,4.4 20.2,5.1 V16.9 C20.2,17.6 19.8,18.2 19.1,18.4 L14.7,19.9 C14.4,20 14,20 13.7,19.9 L10.3,18.6 C10,18.5 9.6,18.5 9.3,18.6 L5.1,19.9 C4.4,20.1 3.8,19.6 3.8,18.9 Z"
        glyph(
            stroke = "$folded M9.8,4.2 V18.5 M14.2,5.5 V19.8",
            softFill = "M9.8,4.2 L14.2,5.5 V19.8 L9.8,18.5 Z",
        )
    }
    val vectorMap: ImageVector by lazy {
        val n1 = dot(6f, 17.5f, 2.3f)
        val n2 = dot(12f, 12f, 2.3f)
        val n3 = dot(18f, 6.5f, 2.3f)
        val n4 = dot(18f, 17.5f, 2f)
        glyph(
            stroke = "M7.7,15.8 L10.3,13.7 M13.7,10.3 L16.3,8.2 M13.8,13.6 L16.5,16.1 $n1 $n2 $n3 $n4",
            softFill = "$n1 $n2 $n3",
        )
    }
    val plan: ImageVector by lazy {
        glyph(
            stroke = "M7.5,17.2 C11.5,17.2 9.5,6.8 14,6.8 H16.2",
            softFill = dot(5.6f, 17.2f, 2.3f) + dot(18.2f, 6.8f, 2.3f),
            fill = dot(5.6f, 17.2f, 2.0f) + dot(18.2f, 6.8f, 2.0f),
        )
    }
    val saved: ImageVector by lazy {
        val ribbon = "M6.4,5.8 C6.4,4.4 7.5,3.4 8.9,3.4 H15.1 C16.5,3.4 17.6,4.4 17.6,5.8 V19.3 C17.6,20.3 16.5,20.9 15.7,20.3 L12.7,18 C12.3,17.7 11.7,17.7 11.3,18 L8.3,20.3 C7.5,20.9 6.4,20.3 6.4,19.3 Z"
        glyph(stroke = ribbon, softFill = ribbon)
    }
    val favOn: ImageVector by lazy {
        fill("M6.2,5.8 C6.2,4.3 7.4,3.2 8.9,3.2 H15.1 C16.6,3.2 17.8,4.3 17.8,5.8 V19.3 C17.8,20.4 16.6,21 15.7,20.4 L12.7,18.1 C12.3,17.8 11.7,17.8 11.3,18.1 L8.3,20.4 C7.4,21 6.2,20.4 6.2,19.3 Z")
    }
    val locate: ImageVector by lazy {
        val ring = "M12,6.6 A5.4,5.4 0 1,0 12,17.4 A5.4,5.4 0 1,0 12,6.6 Z"
        glyph(
            stroke = "$ring M12,3.2 V5.6 M12,18.4 V20.8 M3.2,12 H5.6 M18.4,12 H20.8",
            softFill = ring,
            fill = dot(12f, 12f, 2.1f),
        )
    }
    val radiusIn: ImageVector by lazy {
        glyph(
            stroke = "M4.5,9 H7.2 C8.2,9 9,8.2 9,7.2 V4.5 M19.5,9 H16.8 C15.8,9 15,8.2 15,7.2 V4.5 M4.5,15 H7.2 C8.2,15 9,15.8 9,16.8 V19.5 M19.5,15 H16.8 C15.8,15 15,15.8 15,16.8 V19.5",
        )
    }
    val radiusOut: ImageVector by lazy {
        glyph(
            stroke = "M4.5,8.8 V6.6 C4.5,5.4 5.4,4.5 6.6,4.5 H8.8 M19.5,8.8 V6.6 C19.5,5.4 18.6,4.5 17.4,4.5 H15.2 M4.5,15.2 V17.4 C4.5,18.6 5.4,19.5 6.6,19.5 H8.8 M19.5,15.2 V17.4 C19.5,18.6 18.6,19.5 17.4,19.5 H15.2",
        )
    }
    val refresh: ImageVector by lazy {
        glyph(
            stroke = "M19.3,12.2 A7.3,7.3 0 1,1 16.9,6.5 M17.5,3.8 V7.6 H13.7",
        )
    }
    val close: ImageVector by lazy {
        glyph(stroke = "M6.8,6.8 L17.2,17.2 M17.2,6.8 L6.8,17.2")
    }
    val back: ImageVector by lazy {
        glyph(stroke = "M14.8,5.8 L9.1,11.5 C8.8,11.8 8.8,12.2 9.1,12.5 L14.8,18.2")
    }
    val chevron: ImageVector by lazy {
        glyph(stroke = "M6.5,9.4 L11.5,14.4 C11.8,14.7 12.2,14.7 12.5,14.4 L17.5,9.4")
    }
    val chevronRight: ImageVector by lazy {
        glyph(stroke = "M9.4,6.5 L14.4,11.5 C14.7,11.8 14.7,12.2 14.4,12.5 L9.4,17.5")
    }
    val arrowRight: ImageVector by lazy {
        glyph(stroke = "M5.2,12 H18.5 M13.4,6.9 L18.5,12 L13.4,17.1")
    }
    val arrowUpRight: ImageVector by lazy {
        glyph(stroke = "M7,17 L17,7 M9.5,7 H17 V14.5")
    }
    val toTop: ImageVector by lazy {
        glyph(stroke = "M6,5.5 H18 M7.8,14.2 L12,10 L16.2,14.2 M12,10 V19")
    }
    val toBottom: ImageVector by lazy {
        glyph(stroke = "M6,18.5 H18 M7.8,9.8 L12,14 L16.2,9.8 M12,5 V14")
    }
    val codes: ImageVector by lazy {
        val pill = squircle(3.8f, 5.2f, 16.4f, 13.6f, 3.4f)
        glyph(
            stroke = "$pill M7.8,9.8 H16.2 M7.8,14.2 H13.2",
            softFill = pill,
        )
    }
    val mapPin: ImageVector by lazy {
        val pin = "M12,20.8 C12,20.8 5.6,14.6 5.6,9.6 A6.4,6.4 0 1,1 18.4,9.6 C18.4,14.6 12,20.8 12,20.8 Z"
        glyph(
            stroke = pin,
            softFill = pin,
            fill = dot(12f, 9.6f, 2.25f),
        )
    }
    val clear: ImageVector by lazy {
        // Rounded iOS circle-X clear glyph
        val circle = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$circle M9.3,9.3 L14.7,14.7 M14.7,9.3 L9.3,14.7",
            softFill = circle,
        )
    }
    val swap: ImageVector by lazy {
        glyph(stroke = "M7.5,5.5 V18.5 M4.5,8.5 L7.5,5.5 L10.5,8.5 M16.5,18.5 V5.5 M13.5,15.5 L16.5,18.5 L19.5,15.5")
    }
    val bothWays: ImageVector by lazy {
        glyph(stroke = "M5.2,8.6 H18.5 M15.2,5.4 L18.5,8.6 L15.2,11.8 M18.8,15.4 H5.5 M8.8,12.2 L5.5,15.4 L8.8,18.6")
    }
    val go: ImageVector by lazy {
        val circle = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$circle M8.6,12 H15.4 M12.2,8.8 L15.4,12 L12.2,15.2",
            softFill = circle,
        )
    }
    val hereOrigin: ImageVector by lazy {
        val ring = "M12,5.5 A6.5,6.5 0 1,0 12,18.5 A6.5,6.5 0 1,0 12,5.5 Z"
        glyph(
            stroke = ring,
            softFill = ring,
            fill = dot(12f, 12f, 2.7f),
        )
    }
    val hereDest: ImageVector by lazy {
        val pin = "M12,20.6 C12,20.6 6,14.5 6,9.7 A6,6 0 1,1 18,9.7 C18,14.5 12,20.6 12,20.6 Z"
        glyph(
            stroke = pin,
            softFill = pin,
            fill = dot(12f, 9.7f, 2.2f),
        )
    }
    val retry: ImageVector by lazy {
        glyph(stroke = "M5.2,8.4 A7.5,7.5 0 1,1 6.5,17.2 M4.6,4.5 V8.7 H8.8")
    }
    val zoomIn: ImageVector by lazy {
        glyph(stroke = "M5.8,12 H18.2 M12,5.8 V18.2")
    }
    val zoomOut: ImageVector by lazy {
        glyph(stroke = "M5.8,12 H18.2")
    }
    val center: ImageVector by lazy {
        val ring = "M12,7.8 A4.2,4.2 0 1,0 12,16.2 A4.2,4.2 0 1,0 12,7.8 Z"
        glyph(
            stroke = "$ring M12,3.5 V6.2 M12,17.8 V20.5 M3.5,12 H6.2 M17.8,12 H20.5",
            fill = dot(12f, 12f, 1.6f),
        )
    }
    val more: ImageVector by lazy {
        glyph(
            stroke = "",
            fill = dot(6.2f, 12f, 1.75f) + dot(12f, 12f, 1.75f) + dot(17.8f, 12f, 1.75f),
        )
    }
    val all: ImageVector by lazy {
        val tl = squircle(4f, 4f, 6.8f, 6.8f, 2.3f)
        val tr = squircle(13.2f, 4f, 6.8f, 6.8f, 2.3f)
        val bl = squircle(4f, 13.2f, 6.8f, 6.8f, 2.3f)
        val br = squircle(13.2f, 13.2f, 6.8f, 6.8f, 2.3f)
        glyph(stroke = "$tl $tr $bl $br", softFill = "$tl $br")
    }
    val widget: ImageVector by lazy {
        val tl = squircle(3.8f, 3.8f, 7f, 7f, 2.5f)
        val tr = squircle(13.2f, 3.8f, 7f, 7f, 2.5f)
        val bot = squircle(3.8f, 13.2f, 16.4f, 7f, 2.7f)
        glyph(stroke = "$tl $tr $bot", softFill = "$tr $bot")
    }

    // ── Transit Vehicles (Rounded Apple Maps–Style Silhouettes) ──────────────────────────
    val kmb: ImageVector by lazy {
        // Double-decker rounded bus silhouette
        val body = squircle(5f, 3.2f, 14f, 16f, 3.4f)
        glyph(
            stroke = "$body M5.2,9.8 H18.8 M5.2,14.2 H18.8 M7.8,19.2 V20.8 M16.2,19.2 V20.8",
            softFill = "M5.5,6.4 C5.5,4.7 6.8,3.6 8.4,3.6 H15.6 C17.2,3.6 18.5,4.7 18.5,6.4 V14.2 H5.5 Z",
            fill = dot(8.4f, 16.7f, 1.15f) + dot(15.6f, 16.7f, 1.15f),
        )
    }
    val ctb: ImageVector by lazy {
        val body = squircle(4.2f, 4.8f, 15.6f, 13.6f, 3.6f)
        glyph(
            stroke = "$body M4.4,12.2 H19.6 M7.4,18.4 V20.2 M16.6,18.4 V20.2",
            softFill = "M4.8,8.2 C4.8,6.4 6.2,5.2 8,5.2 H16 C17.8,5.2 19.2,6.4 19.2,8.2 V12.2 H4.8 Z",
            fill = dot(8.2f, 15.3f, 1.2f) + dot(15.8f, 15.3f, 1.2f),
        )
    }
    val gmb: ImageVector by lazy {
        // Rounded aerodynamic Hong Kong minibus profile
        val van = "M3.8,14.2 L5.9,8.8 C6.4,7.4 7.7,6.5 9.2,6.5 H15.2 C16.6,6.5 17.9,7.3 18.6,8.5 L20.2,12.2 C20.4,12.7 20.5,13.2 20.5,13.7 V16.2 C20.5,17.4 19.5,18.4 18.3,18.4 H5.7 C4.5,18.4 3.5,17.4 3.5,16.2 V15.2 C3.5,14.8 3.6,14.5 3.8,14.2 Z"
        glyph(
            stroke = "$van M5,12.8 H19.6 M7.2,18.4 V20 M16.8,18.4 V20",
            softFill = "M5.2,12.8 L6.8,8.8 C7.2,7.8 8.2,7.1 9.3,7.1 H15.1 C16.2,7.1 17.2,7.7 17.7,8.7 L19.4,12.8 Z",
            fill = dot(7.8f, 15.6f, 1.15f) + dot(16.2f, 15.6f, 1.15f),
        )
    }
    val mtr: ImageVector by lazy {
        // Sleek rounded bullet-train front
        val cab = squircle(5.4f, 3.6f, 13.2f, 14.4f, 4.2f)
        glyph(
            stroke = "$cab M5.8,11.6 H18.2 M8.6,18 L6.6,20.6 M15.4,18 L17.4,20.6 M9.5,6.6 H14.5",
            softFill = "M6,7.4 C6,5.3 7.6,4 9.6,4 H14.4 C16.4,4 18,5.3 18,7.4 V11.6 H6 Z",
            fill = dot(8.8f, 14.8f, 1.2f) + dot(15.2f, 14.8f, 1.2f),
        )
    }
    val lightRail: ImageVector by lazy {
        // Rounded LRT tram with curved pantograph
        val body = squircle(5.2f, 6.4f, 13.6f, 11.8f, 3.5f)
        glyph(
            stroke = "$body M5.5,12.4 H18.5 M8.8,6.4 L11.3,3.8 C11.7,3.4 12.3,3.4 12.7,3.8 L15.2,6.4 M8.4,18.2 V20.4 M15.6,18.2 V20.4",
            softFill = "M5.8,9.6 C5.8,7.8 7.1,6.8 8.8,6.8 H15.2 C16.9,6.8 18.2,7.8 18.2,9.6 V12.4 H5.8 Z",
            fill = dot(8.8f, 15.2f, 1.15f) + dot(15.2f, 15.2f, 1.15f),
        )
    }

    // ── Transit Details, Time & Utility ──────────────────────────────────────────────────
    val routeCol: ImageVector by lazy {
        val card = squircle(5f, 3.4f, 14f, 17.2f, 3.2f)
        glyph(
            stroke = "$card M8.8,8.5 H15.2 M8.8,12.2 H15.2 M8.8,15.9 H12.6",
            softFill = card,
        )
    }
    val destCol: ImageVector by lazy {
        glyph(stroke = "M5,12 H18.4 M13.4,7 L18.4,12 L13.4,17")
    }
    val minuteCol: ImageVector by lazy {
        glyph(stroke = "M7,19 V10.5 M12,19 V5.5 M17,19 V13")
    }
    val clock: ImageVector by lazy {
        val dial = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$dial M12,7.6 V12 L15.1,13.9",
            softFill = dial,
            fill = dot(12f, 12f, 1.1f),
        )
    }
    val fare: ImageVector by lazy {
        val coin = "M12,3.6 A8.4,8.4 0 1,0 12,20.4 A8.4,8.4 0 1,0 12,3.6 Z"
        glyph(
            stroke = "$coin M12,7.2 V16.8 M14.4,9.4 C14.4,8.4 13.3,7.8 12,7.8 C10.7,7.8 9.6,8.4 9.6,9.4 C9.6,10.6 10.7,11.1 12,11.5 C13.3,11.9 14.4,12.5 14.4,13.8 C14.4,14.9 13.3,15.6 12,15.6 C10.7,15.6 9.6,14.9 9.6,13.8",
            softFill = coin,
        )
    }
    val exit: ImageVector by lazy {
        glyph(
            stroke = "M10.5,4.2 H7.2 C5.6,4.2 4.4,5.4 4.4,7 V17 C4.4,18.6 5.6,19.8 7.2,19.8 H10.5 M14.8,8.2 L18.8,12 L14.8,15.8 M18.5,12 H9.8",
        )
    }
    val transfer: ImageVector by lazy {
        glyph(stroke = "M5.8,8.2 H18.2 M14.8,4.8 L18.2,8.2 L14.8,11.6 M18.2,15.8 H5.8 M9.2,12.4 L5.8,15.8 L9.2,19.2")
    }
    val check: ImageVector by lazy {
        glyph(stroke = "M5.5,12.4 L9.8,16.7 C10.1,17 10.6,17 10.9,16.7 L18.6,7.6")
    }
    val globe: ImageVector by lazy {
        val sphere = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$sphere M4.2,12 H19.8 M12,3.8 C14.9,6.6 14.9,17.4 12,20.2 M12,3.8 C9.1,6.6 9.1,17.4 12,20.2",
            softFill = sphere,
        )
    }
    val city: ImageVector by lazy {
        val leftTower = "M4.5,19.8 V8.8 C4.5,7.8 5.2,7 6.1,6.7 L9.3,5.5 C10.1,5.2 11,5.8 11,6.7 V19.8"
        val midTower = "M11,19.8 V10.8 C11,9.9 11.7,9.2 12.6,9.2 H14.8 C15.7,9.2 16.4,9.9 16.4,10.8 V19.8"
        val rightTower = "M16.4,19.8 V13.6 C16.4,12.8 17,12.2 17.8,12.2 H18.5 C19.2,12.2 19.8,12.8 19.8,13.6 V19.8"
        glyph(
            stroke = "$leftTower $midTower $rightTower M3.2,19.8 H20.8",
            softFill = "M4.5,19.8 V8.8 C4.5,7.8 5.2,7 6.1,6.7 L9.3,5.5 C10.1,5.2 11,5.8 11,6.7 V19.8 Z",
            fill = dot(7.7f, 10.5f, 0.9f) + dot(7.7f, 14f, 0.9f) + dot(13.7f, 13.5f, 0.9f),
        )
    }
    val info: ImageVector by lazy {
        val circle = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$circle M12,11.2 V15.8",
            softFill = circle,
            fill = dot(12f, 8.2f, 1.15f),
        )
    }
    val distance: ImageVector by lazy {
        glyph(stroke = "M4.4,15.5 H19.6 M4.4,15.5 V11.2 M19.6,15.5 V11.2 M12,15.5 V12.5")
    }
    val stopPole: ImageVector by lazy {
        val sign = squircle(7.8f, 4.8f, 10.4f, 8.2f, 2.6f)
        glyph(
            stroke = "M7.8,3.6 V20.4 $sign M11,8.9 H15",
            softFill = sign,
        )
    }
    val recent: ImageVector by lazy {
        glyph(
            stroke = "M12,7.8 V12 L15,13.9 M4.8,8.8 A7.6,7.6 0 1,1 5.6,16.2 M4.4,5.2 V9 H8.2",
        )
    }
    val along: ImageVector by lazy {
        glyph(
            stroke = "M7.8,7.8 L10.2,10.2 M13.8,13.8 L16.2,16.2",
            softFill = dot(6.2f, 6.2f, 2.2f) + dot(12f, 12f, 2.2f) + dot(17.8f, 17.8f, 2.2f),
            fill = dot(6.2f, 6.2f, 1.9f) + dot(12f, 12f, 1.9f) + dot(17.8f, 17.8f, 1.9f),
        )
    }
    val result: ImageVector by lazy {
        val card = squircle(5f, 3.6f, 14f, 16.8f, 3.2f)
        glyph(
            stroke = "$card M8.8,8.8 H15.2 M8.8,12.4 H15.2 M8.8,16 H12.4",
            softFill = card,
        )
    }
    val stepWalk: ImageVector by lazy {
        glyph(
            stroke = "M9.4,20 L11.2,14 L14.1,16 L15,20 M8.2,12.2 L10.8,9.6 C11.4,9 12.4,9 13,9.6 L15.4,11.6 M11.5,9.5 L11.2,14",
            fill = dot(12.2f, 5.1f, 1.85f),
        )
    }
    val stepRide: ImageVector by lazy {
        val body = squircle(4.4f, 5.4f, 15.2f, 12.6f, 3.6f)
        glyph(
            stroke = "$body M4.6,12.2 H19.4 M7.6,18 V20 M16.4,18 V20",
            softFill = "M5,8.4 C5,6.8 6.2,5.8 7.8,5.8 H16.2 C17.8,5.8 19,6.8 19,8.4 V12.2 H5 Z",
            fill = dot(8.2f, 15.1f, 1.15f) + dot(15.8f, 15.1f, 1.15f),
        )
    }
    val settings: ImageVector by lazy {
        // Modern iOS rounded sliders with real circular pill thumbs
        glyph(
            stroke = "M4.5,7 H7.2 M11.6,7 H19.5 M4.5,12 H12.4 M16.8,12 H19.5 M4.5,17 H8.8 M13.2,17 H19.5" +
                " M9.4,4.8 A2.2,2.2 0 1,0 9.4,9.2 A2.2,2.2 0 1,0 9.4,4.8 Z" +
                " M14.6,9.8 A2.2,2.2 0 1,0 14.6,14.2 A2.2,2.2 0 1,0 14.6,9.8 Z" +
                " M11,14.8 A2.2,2.2 0 1,0 11,19.2 A2.2,2.2 0 1,0 11,14.8 Z",
            softFill = dot(9.4f, 7f, 2.2f) + dot(14.6f, 12f, 2.2f) + dot(11f, 17f, 2.2f),
        )
    }
    val language: ImageVector by lazy {
        // Modern iOS rounded translate glyph (文 + A)
        glyph(
            stroke = "M4.5,6.8 H13.5 M9,4.5 V6.8 M11.8,6.8 C11.1,10.4 8.6,13.5 5.2,15.2 M6.8,9.6 C8.1,11.6 10.1,13.4 12.6,14.6 M13.2,19.2 L16.2,11.6 C16.4,11 17.2,11 17.4,11.6 L20.2,19.2 M14.3,16.5 H19.1",
        )
    }
    val a11y: ImageVector by lazy {
        val ring = "M12,3.6 A8.4,8.4 0 1,0 12,20.4 A8.4,8.4 0 1,0 12,3.6 Z"
        glyph(
            stroke = "$ring M7.6,10.4 C9.8,11 14.2,11 16.4,10.4 M12,11 V14.2 M12,14.2 L9.6,17.4 M12,14.2 L14.4,17.4",
            softFill = ring,
            fill = dot(12f, 7.6f, 1.3f),
        )
    }
    val largeType: ImageVector by lazy {
        glyph(
            stroke = "M4.5,18 L8.5,6.6 C8.9,5.5 10.3,5.5 10.7,6.6 L14.7,18 M6.2,14 H13 M17.8,9 V14.6 M15,11.8 H20.6",
        )
    }
    val contrast: ImageVector by lazy {
        val ring = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = ring,
            fill = "M12,3.8 A8.2,8.2 0 0,1 12,20.2 Z",
        )
    }
    val still: ImageVector by lazy {
        val ring = "M12,3.8 A8.2,8.2 0 1,0 12,20.2 A8.2,8.2 0 1,0 12,3.8 Z"
        glyph(
            stroke = "$ring M9.8,9.2 V14.8 M14.2,9.2 V14.8",
            softFill = ring,
        )
    }
    val editorialPaper: ImageVector by lazy {
        val sheet = squircle(4.2f, 3.6f, 15.6f, 16.8f, 2.2f)
        glyph(
            stroke = "$sheet M7.6,8.2 H16.4 M7.6,12 H16.4 M7.6,15.8 H12.6",
            softFill = sheet,
            fill = dot(15.6f, 15.8f, 1.15f),
        )
    }
    val voice: ImageVector by lazy {
        val body = "M4.8,9.8 H8.2 L12.8,6.2 V17.8 L8.2,14.2 H4.8 C4.2,14.2 3.8,13.8 3.8,13.2 V10.8 C3.8,10.2 4.2,9.8 4.8,9.8 Z"
        glyph(
            stroke = "$body M15.8,9.2 C17.1,10.6 17.1,13.4 15.8,14.8 M18.3,6.8 C20.8,9.6 20.8,14.4 18.3,17.2",
            softFill = body,
        )
    }
    val haptic: ImageVector by lazy {
        val phone = squircle(8.2f, 4.4f, 7.6f, 15.2f, 2.2f)
        glyph(
            stroke = "$phone M5.4,7.8 C4.2,9.6 4.2,14.4 5.4,16.2 M18.6,7.8 C19.8,9.6 19.8,14.4 18.6,16.2",
            softFill = phone,
        )
    }
    val boldType: ImageVector by lazy {
        glyph(
            stroke = "M7,5.4 H13.4 C15.2,5.4 16.5,6.6 16.5,8.3 C16.5,9.9 15.3,11.1 13.7,11.4 C15.7,11.7 17.1,13 17.1,14.9 C17.1,17 15.5,18.6 13.3,18.6 H7 Z M7,11.5 H13.4",
            strokeWidth = 2.35f,
        )
    }
    val touchTarget: ImageVector by lazy {
        val outer = "M12,3.6 A8.4,8.4 0 1,0 12,20.4 A8.4,8.4 0 1,0 12,3.6 Z"
        val inner = "M12,7.8 A4.2,4.2 0 1,0 12,16.2 A4.2,4.2 0 1,0 12,7.8 Z"
        glyph(
            stroke = "$outer $inner",
            softFill = outer,
            fill = dot(12f, 12f, 1.5f),
        )
    }
    val colorVision: ImageVector by lazy {
        val eye = "M3.2,12 C5.4,7.8 8.4,6 12,6 C15.6,6 18.6,7.8 20.8,12 C18.6,16.2 15.6,18 12,18 C8.4,18 5.4,16.2 3.2,12 Z"
        glyph(
            stroke = "$eye M12,9 A3,3 0 1,0 12,15 A3,3 0 1,0 12,9 Z",
            softFill = eye,
            fill = dot(12f, 12f, 1.35f),
        )
    }
}

private fun dot(cx: Float, cy: Float, r: Float): String =
    "M${cx - r},$cy A$r,$r 0 1,0 ${cx + r},$cy A$r,$r 0 1,0 ${cx - r},$cy Z "

private fun squircle(x: Float, y: Float, w: Float, h: Float, r: Float): String {
    val rr = minOf(r, w / 2f, h / 2f)
    val x2 = x + w
    val y2 = y + h
    return "M${x + rr},$y H${x2 - rr} C${x2 - rr * 0.45f},$y $x2,${y + rr * 0.45f} $x2,${y + rr}" +
        " V${y2 - rr} C$x2,${y2 - rr * 0.45f} ${x2 - rr * 0.45f},$y2 ${x2 - rr},$y2" +
        " H${x + rr} C${x + rr * 0.45f},$y2 $x,${y2 - rr * 0.45f} $x,${y2 - rr}" +
        " V${y + rr} C$x,${y + rr * 0.45f} ${x + rr * 0.45f},$y ${x + rr},$y Z"
}

private fun glyph(
    stroke: String = "",
    fill: String = "",
    softFill: String = "",
    strokeWidth: Float = 1.95f,
): ImageVector = ImageVector.Builder(
    name = "g",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    if (softFill.isNotBlank()) {
        addPath(
            pathData = PathParser().parsePathString(softFill).toNodes(),
            fill = SolidColor(Color.Black),
            fillAlpha = 0.16f,
        )
    }
    if (stroke.isNotBlank()) {
        addPath(
            pathData = PathParser().parsePathString(stroke).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    if (fill.isNotBlank()) {
        addPath(
            pathData = PathParser().parsePathString(fill).toNodes(),
            fill = SolidColor(Color.Black),
        )
    }
}.build()

private fun fill(d: String): ImageVector = ImageVector.Builder(
    name = "f",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    addPath(pathData = PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
}.build()
