package com.wusper.eta.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Redesigned unified geometric icon set for Wusper ETA.
 * 24x24 optical grid, crisp 1.9dp stroke weight, rounded caps & joins.
 */
object Glyphs {
    /** Pre-parses Frame-1 icons on the boot worker thread to eliminate cold-start PathParser jank. */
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

    // Navigation & primary tabs
    val nearby: ImageVector by lazy {
        icon(
            "nearby",
            "M12 12m-2.4 0a2.4 2.4 0 1 0 4.8 0a2.4 2.4 0 1 0 -4.8 0",
            "M16.2 7.8a6 6 0 0 1 0 8.4",
            "M7.8 16.2a6 6 0 0 1 0 -8.4",
            "M19.1 4.9a10 10 0 0 1 0 14.2",
            "M4.9 19.1a10 10 0 0 1 0 -14.2",
        )
    }

    val bus: ImageVector by lazy {
        icon(
            "bus",
            "M6 4.5h12a2.5 2.5 0 0 1 2.5 2.5v9.5a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2V7a2.5 2.5 0 0 1 2.5 -2.5Z",
            "M4 11.5h16",
            "M8 15h1.2",
            "M14.8 15h1.2",
            "M7 18.5v2",
            "M17 18.5v2",
            "M8.5 7.5h7",
        )
    }

    val nav: ImageVector by lazy {
        icon(
            "nav",
            "M12 3.2L19.6 20.2L12 16.4L4.4 20.2Z",
        )
    }

    val search: ImageVector by lazy {
        icon(
            "search",
            "M10.8 10.8m-6.3 0a6.3 6.3 0 1 0 12.6 0a6.3 6.3 0 1 0 -12.6 0",
            "M15.6 15.6L20.5 20.5",
        )
    }

    val map: ImageVector by lazy {
        icon(
            "map",
            "M3.5 6.2L9 4L15 6.5L20.5 4.2V17.8L15 20L9 17.5L3.5 19.8Z",
            "M9 4V17.5",
            "M15 6.5V20",
        )
    }

    val plan: ImageVector by lazy {
        icon(
            "plan",
            "M5.5 18.5m-2.2 0a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0",
            "M18.5 5.5m-2.2 0a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0",
            "M7.7 18.5h5.3a3 3 0 0 0 0 -6h-2a3 3 0 0 1 0 -6h5.3",
        )
    }

    val saved: ImageVector by lazy {
        icon(
            "saved",
            "M6.5 4.5a2 2 0 0 1 2 -2h7a2 2 0 0 1 2 2V20.5L12 16.8L6.5 20.5Z",
        )
    }

    val favOn: ImageVector by lazy {
        filledIcon(
            "favOn",
            "M6.5 4.5a2 2 0 0 1 2 -2h7a2 2 0 0 1 2 2V20.5L12 16.8L6.5 20.5Z",
        )
    }

    // Location & map controls
    val locate: ImageVector by lazy {
        icon(
            "locate",
            "M12 12m-5.5 0a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0 -11 0",
            "M12 12m-1.6 0a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
            "M12 2.5V5.5",
            "M12 18.5V21.5",
            "M2.5 12H5.5",
            "M18.5 12H21.5",
        )
    }

    val radiusIn: ImageVector by lazy {
        icon(
            "radiusIn",
            "M12 12m-8.2 0a8.2 8.2 0 1 0 16.4 0a8.2 8.2 0 1 0 -16.4 0",
            "M8.5 12h7",
        )
    }

    val radiusOut: ImageVector by lazy {
        icon(
            "radiusOut",
            "M12 12m-8.2 0a8.2 8.2 0 1 0 16.4 0a8.2 8.2 0 1 0 -16.4 0",
            "M8.5 12h7",
            "M12 8.5v7",
        )
    }

    val refresh: ImageVector by lazy {
        icon(
            "refresh",
            "M20 11a8 8 0 0 0 -14.2 -4.8L3.8 8.2",
            "M3.8 3.8v4.4h4.4",
            "M4 13a8 8 0 0 0 14.2 4.8L20.2 15.8",
            "M20.2 20.2v-4.4h-4.4",
        )
    }

    val close: ImageVector by lazy {
        icon("close", "M6 6L18 18", "M18 6L6 18")
    }

    val back: ImageVector by lazy {
        icon("back", "M15.5 5.5L9 12L15.5 18.5")
    }

    val chevron: ImageVector by lazy {
        icon("chevron", "M6.5 9.5L12 15L17.5 9.5")
    }

    val chevronRight: ImageVector by lazy {
        icon("chevronRight", "M9.5 6.5L15 12L9.5 17.5")
    }

    val arrowRight: ImageVector by lazy {
        icon("arrowRight", "M4.5 12h15", "M14 6.5L19.5 12L14 17.5")
    }

    val toTop: ImageVector by lazy {
        icon("toTop", "M5.5 5.5h13", "M12 19V9", "M7.5 13.5L12 9L16.5 13.5")
    }

    val toBottom: ImageVector by lazy {
        icon("toBottom", "M5.5 18.5h13", "M12 5v10", "M7.5 10.5L12 15L16.5 10.5")
    }

    val codes: ImageVector by lazy {
        icon("codes", "M9.5 4.5L7.5 19.5", "M16.5 4.5L14.5 19.5", "M4.5 9.5h15", "M3.8 14.5h15")
    }

    val mapPin: ImageVector by lazy {
        icon(
            "mapPin",
            "M12 20.5s6.5 -5.8 6.5 -10.5a6.5 6.5 0 1 0 -13 0c0 4.7 6.5 10.5 6.5 10.5Z",
            "M12 10m-2.2 0a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0",
        )
    }

    val clear: ImageVector by lazy {
        icon(
            "clear",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M9.2 9.2L14.8 14.8",
            "M14.8 9.2L9.2 14.8",
        )
    }

    val swap: ImageVector by lazy {
        icon(
            "swap",
            "M8 5v14",
            "M4.8 8.2L8 5L11.2 8.2",
            "M16 19V5",
            "M12.8 15.8L16 19L19.2 15.8",
        )
    }

    val bothWays: ImageVector by lazy {
        icon(
            "bothWays",
            "M4.5 8.5h15",
            "M16 5.2L19.5 8.5L16 11.8",
            "M19.5 15.5h-15",
            "M8 12.2L4.5 15.5L8 18.8",
        )
    }

    val go: ImageVector by lazy {
        icon(
            "go",
            "M4.5 12h14.5",
            "M13.5 6.5L19 12L13.5 17.5",
        )
    }

    val hereOrigin: ImageVector by lazy {
        icon(
            "hereOrigin",
            "M12 12m-7 0a7 7 0 1 0 14 0a7 7 0 1 0 -14 0",
            "M12 12m-2.5 0a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
        )
    }

    val hereDest: ImageVector by lazy {
        icon(
            "hereDest",
            "M6 4v16.5",
            "M6 5h10.5a1 1 0 0 1 .8 1.6L15 10l2.3 3.4a1 1 0 0 1 -.8 1.6H6",
        )
    }

    val retry: ImageVector by lazy {
        icon(
            "retry",
            "M19.5 12a7.5 7.5 0 1 1 -2.2 -5.3L19.5 9",
            "M19.5 4.2V9H14.7",
        )
    }

    val zoomIn: ImageVector by lazy {
        icon("zoomIn", "M12 5.5v13", "M5.5 12h13")
    }

    val zoomOut: ImageVector by lazy {
        icon("zoomOut", "M5.5 12h13")
    }

    val center: ImageVector by lazy {
        icon(
            "center",
            "M4.5 9V5.5a1 1 0 0 1 1 -1H9",
            "M15 4.5h3.5a1 1 0 0 1 1 1V9",
            "M19.5 15v3.5a1 1 0 0 1 -1 1H15",
            "M9 19.5H5.5a1 1 0 0 1 -1 -1V15",
            "M12 12m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        )
    }

    val more: ImageVector by lazy {
        icon(
            "more",
            "M5.5 12m-1.3 0a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0",
            "M12 12m-1.3 0a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0",
            "M18.5 12m-1.3 0a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0",
        )
    }

    val all: ImageVector by lazy {
        icon(
            "all",
            "M4.5 4.5h6v6h-6Z",
            "M13.5 4.5h6v6h-6Z",
            "M4.5 13.5h6v6h-6Z",
            "M13.5 13.5h6v6h-6Z",
        )
    }

    val widget: ImageVector by lazy {
        icon(
            "widget",
            "M4.5 5.5a1.5 1.5 0 0 1 1.5 -1.5h4.5a1.5 1.5 0 0 1 1.5 1.5v4.5a1.5 1.5 0 0 1 -1.5 1.5H6a1.5 1.5 0 0 1 -1.5 -1.5Z",
            "M14.5 5.5a1.5 1.5 0 0 1 1.5 -1.5h2.5a1.5 1.5 0 0 1 1.5 1.5v4.5a1.5 1.5 0 0 1 -1.5 1.5H16a1.5 1.5 0 0 1 -1.5 -1.5Z",
            "M4.5 15a1.5 1.5 0 0 1 1.5 -1.5h12.5a1.5 1.5 0 0 1 1.5 1.5v3.5a1.5 1.5 0 0 1 -1.5 1.5H6a1.5 1.5 0 0 1 -1.5 -1.5Z",
        )
    }

    // Operators (distinct modern transit silhouettes)
    val kmb: ImageVector by lazy {
        icon(
            "kmb",
            "M5 4h14a2 2 0 0 1 2 2v11a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2Z",
            "M3 9h18",
            "M3 13.5h18",
            "M7 16.5h1.2",
            "M15.8 16.5h1.2",
            "M6.5 19v2",
            "M17.5 19v2",
        )
    }

    val ctb: ImageVector by lazy {
        icon(
            "ctb",
            "M5.5 4h13a2 2 0 0 1 2 2v10.5a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2Z",
            "M3.5 10.5h17",
            "M7 7.2h10",
            "M7 15h2.2",
            "M14.8 15h2.2",
            "M7 18.5v2",
            "M17 18.5v2",
        )
    }

    val gmb: ImageVector by lazy {
        icon(
            "gmb",
            "M4 8.5a2.5 2.5 0 0 1 2.5 -2.5h9.5l3.8 4.2a2 2 0 0 1 .7 1.5V16a1.5 1.5 0 0 1 -1.5 1.5h-1.5",
            "M4 8.5V16a1.5 1.5 0 0 0 1.5 1.5h1",
            "M10.5 17.5h3",
            "M8.5 17.5m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M15.5 17.5m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M4.5 11.5h15.5",
        )
    }

    val mtr: ImageVector by lazy {
        icon(
            "mtr",
            "M6.5 4h11a2.5 2.5 0 0 1 2.5 2.5v8.5a3 3 0 0 1 -3 3h-10a3 3 0 0 1 -3 -3V6.5A2.5 2.5 0 0 1 6.5 4Z",
            "M4 11.5h16",
            "M8.5 15h.5",
            "M15 15h.5",
            "M8.5 18L6 21",
            "M15.5 18L18 21",
            "M10 7.5h4",
        )
    }

    val lightRail: ImageVector by lazy {
        icon(
            "lightRail",
            "M9 3.5h6",
            "M12 3.5V6",
            "M6.5 6h11a2 2 0 0 1 2 2v8a2.5 2.5 0 0 1 -2.5 2.5h-10a2.5 2.5 0 0 1 -2.5 -2.5V8a2 2 0 0 1 2 -2Z",
            "M4.5 12h15",
            "M8 15.5h.6",
            "M15.4 15.5h.6",
            "M8 18.5L6.5 21",
            "M16 18.5L17.5 21",
        )
    }

    // Metadata & details
    val routeCol: ImageVector by lazy {
        icon(
            "routeCol",
            "M4.5 7.5h15",
            "M4.5 12h15",
            "M4.5 16.5h9",
        )
    }

    val destCol: ImageVector by lazy {
        icon(
            "destCol",
            "M4.5 12h13",
            "M12.5 7l5 5l-5 5",
        )
    }

    val minuteCol: ImageVector by lazy {
        icon(
            "minuteCol",
            "M12 12m-8.2 0a8.2 8.2 0 1 0 16.4 0a8.2 8.2 0 1 0 -16.4 0",
            "M12 7.5v4.8l3.2 2",
        )
    }

    val clock: ImageVector by lazy {
        icon(
            "clock",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 7.2v5l3.4 2.1",
        )
    }

    val fare: ImageVector by lazy {
        icon(
            "fare",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 7.2v9.6",
            "M14.6 9.5a2.3 2 0 0 0 -2.6 -1.5c-1.4 0 -2.4 .7 -2.4 1.8c0 1.2 1 1.7 2.4 2c1.5 .3 2.6 .8 2.6 2c0 1.2 -1.1 2 -2.6 2a2.5 2 0 0 1 -2.7 -1.5",
        )
    }

    val exit: ImageVector by lazy {
        icon(
            "exit",
            "M10 4.5H6a1.5 1.5 0 0 0 -1.5 1.5v12a1.5 1.5 0 0 0 1.5 1.5h4",
            "M14.5 8L19.5 12L14.5 16",
            "M9.5 12h10",
        )
    }

    val transfer: ImageVector by lazy {
        icon(
            "transfer",
            "M6 7h10.5a2.5 2.5 0 0 1 2.5 2.5v1",
            "M15 4.5L18.2 7L15 9.5",
            "M18 17H7.5a2.5 2.5 0 0 1 -2.5 -2.5v-1",
            "M9 14.5L5.8 17L9 19.5",
        )
    }

    val check: ImageVector by lazy {
        icon("check", "M5 12.5L9.8 17.2L19 7.2")
    }

    val globe: ImageVector by lazy {
        icon(
            "globe",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M3.8 12h16.4",
            "M12 3.5a12.5 12.5 0 0 1 0 17",
            "M12 3.5a12.5 12.5 0 0 0 0 17",
        )
    }

    val city: ImageVector by lazy {
        icon(
            "city",
            "M4 20h16",
            "M6 20V7a1 1 0 0 1 1 -1h5a1 1 0 0 1 1 1v13",
            "M13 20v-9a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v9",
            "M9 10h1",
            "M9 13.5h1",
            "M16 13.5h1",
        )
    }

    val info: ImageVector by lazy {
        icon(
            "info",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 11v5",
            "M12 8.2h.01",
        )
    }

    val distance: ImageVector by lazy {
        icon(
            "distance",
            "M4.5 15.5L15.5 4.5L19.5 8.5L8.5 19.5Z",
            "M12.5 7.5l2 2",
            "M9.5 10.5l2 2",
            "M6.5 13.5l2 2",
        )
    }

    val stopPole: ImageVector by lazy {
        icon(
            "stopPole",
            "M12 11.5V20.5",
            "M8.5 20.5h7",
            "M12 7.5m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
        )
    }

    val recent: ImageVector by lazy {
        icon(
            "recent",
            "M4.2 12a7.8 7.8 0 1 0 2.3 -5.5L4.2 8.8",
            "M4.2 4.5v4.3h4.3",
            "M12 8.5v3.8l2.6 1.6",
        )
    }

    val along: ImageVector by lazy {
        icon(
            "along",
            "M12 5m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M12 12m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M12 19m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "M12 7v3",
            "M12 14v3",
        )
    }

    val result: ImageVector by lazy {
        icon(
            "result",
            "M5 7h14",
            "M5 12h10",
            "M5 17h12",
        )
    }

    val stepWalk: ImageVector by lazy {
        icon(
            "stepWalk",
            "M13 5m-1.8 0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0",
            "M10 20l2 -5.5l2.5 2.5v3",
            "M9.5 12.5l2.5 -3l3 2.5l2.5 0",
            "M12 9.5l-1.5 4l-2.5 4.5",
        )
    }

    val stepRide: ImageVector by lazy {
        icon(
            "stepRide",
            "M6 5h12a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2H6a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2Z",
            "M4 12h16",
            "M8 15h.5",
            "M15.5 15h.5",
            "M7.5 18v2",
            "M16.5 18v2",
        )
    }

    // Settings & accessibility
    val settings: ImageVector by lazy {
        icon(
            "settings",
            "M12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M12 3.2v2.1",
            "M12 18.7v2.1",
            "M3.2 12h2.1",
            "M18.7 12h2.1",
            "M5.8 5.8l1.5 1.5",
            "M16.7 16.7l1.5 1.5",
            "M18.2 5.8l-1.5 1.5",
            "M7.3 16.7l-1.5 1.5",
        )
    }

    val language: ImageVector by lazy {
        icon(
            "language",
            "M4 6.5h9.5",
            "M8.8 4.2v2.3",
            "M11.8 6.5c-.7 3.2 -2.8 6.1 -6.3 8",
            "M6.5 9.2c1.2 2 3 3.7 5.3 4.8",
            "M13.5 19.5l3.2 -8.5l3.3 8.5",
            "M14.7 16.8h4.1",
        )
    }

    val a11y: ImageVector by lazy {
        icon(
            "a11y",
            "M12 5.2m-1.8 0a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0",
            "M5.5 9.8h13",
            "M12 9.8v4.5",
            "M9.2 19.5l2.8 -5.2l2.8 5.2",
        )
    }

    val largeType: ImageVector by lazy {
        icon(
            "largeType",
            "M4.2 18L8.5 6.5L12.8 18",
            "M5.7 14.5h5.6",
            "M15 18l2.5 -6.2L20 18",
            "M16 15.8h3",
        )
    }

    val contrast: ImageVector by lazy {
        icon(
            "contrast",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M12 3.5v17",
            "M12 8.5l4.2 -2.5",
            "M12 12.5l6.5 -3.8",
            "M12 16.5l5.5 -3.2",
        )
    }

    val still: ImageVector by lazy {
        icon(
            "still",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M9.5 8.8v6.4",
            "M14.5 8.8v6.4",
        )
    }

    // New icons for Color Themes, Design Styles & Onboarding Wizard
    val palette: ImageVector by lazy {
        icon(
            "palette",
            "M12 3.5a8.5 8.5 0 1 0 0 17h1.4a2.2 2.2 0 0 0 1.6 -3.7a1.8 1.8 0 0 1 1.3 -3h1.6a2.6 2.6 0 0 0 2.6 -2.6A7.7 7.7 0 0 0 12 3.5Z",
            "M8.5 10.2h.01",
            "M11.5 7.8h.01",
            "M15.2 9.4h.01",
            "M7.8 14h.01",
        )
    }

    val design: ImageVector by lazy {
        icon(
            "design",
            "M4.5 5.5a2 2 0 0 1 2 -2h11a2 2 0 0 1 2 2v13a2 2 0 0 1 -2 2h-11a2 2 0 0 1 -2 -2Z",
            "M4.5 9.5h15",
            "M10.5 9.5v11",
        )
    }

    val sparkle: ImageVector by lazy {
        icon(
            "sparkle",
            "M12 3.2L14.1 9.9L20.8 12L14.1 14.1L12 20.8L9.9 14.1L3.2 12L9.9 9.9Z",
            "M18.5 4.2v3",
            "M17 5.7h3",
        )
    }

    val frameless: ImageVector by lazy {
        icon(
            "frameless",
            "M4.5 8.5V6a1.5 1.5 0 0 1 1.5 -1.5h2.5",
            "M15.5 4.5H18A1.5 1.5 0 0 1 19.5 6v2.5",
            "M19.5 15.5V18a1.5 1.5 0 0 1 -1.5 1.5h-2.5",
            "M8.5 19.5H6A1.5 1.5 0 0 1 4.5 18v-2.5",
            "M9 12h6",
        )
    }

    val elder: ImageVector by lazy {
        icon(
            "elder",
            "M5 6.5h14",
            "M12 6.5v12",
            "M8.5 18.5h7",
        )
    }

    val material: ImageVector by lazy {
        icon(
            "material",
            "M12 12m-8.5 0a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0",
            "M7.5 16V8.5L12 13.2L16.5 8.5V16",
        )
    }

    val replay: ImageVector by lazy {
        icon(
            "replay",
            "M12 5a7 7 0 1 1 -6.6 9.3",
            "M5.5 5v4.5H10",
        )
    }

    private fun icon(name: String, vararg paths: String): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        for (d in paths) {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                addPathNodes(d)
            }
        }
    }.build()

    private fun filledIcon(name: String, vararg paths: String): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        for (d in paths) {
            path(fill = SolidColor(Color.Black)) {
                addPathNodes(d)
            }
        }
    }.build()
}
