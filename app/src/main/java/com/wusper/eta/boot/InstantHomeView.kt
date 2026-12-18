package com.wusper.eta.boot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.max
import kotlin.math.min

sealed class PendingBootAction {
    data class SelectTab(val tabOrd: Int) : PendingBootAction()
    data object OpenSettings : PendingBootAction()
    data object ToggleWidgets : PendingBootAction()
    data object Refresh : PendingBootAction()
    data class OpenRoute(val key: String) : PendingBootAction()
}

/**
 * Pure native hardware-accelerated Android [View] that draws the pixel-accurate Frame-0 homepage
 * in ~2–5ms with ZERO Jetpack Compose / Coroutines / LiquidGlass / OkHttp / JSON class loading.
 *
 * Covers every combination of:
 * - Layout: Focus/Spatial (`uiReorg = true`) & Classic (`uiReorg = false`)
 * - Design style: Standard, Frameless, SimpleElder, Material, LiquidGlass (screen-aligned frosted bitmap + rim!)
 * - Color theme: Mono, YellowPurple, GoogleAiEra, DreamyVioletBlue (Light & Dark)
 * - Language: zh-TW, zh-CN, en
 * - Tabs: Bus, Mtr, Saved, Search, Nav, plus Onboarding Step 1
 * - Live pending-touch capture so taps during the ~100ms Compose hydration window are never dropped.
 */
class InstantHomeView(
    context: Context,
    private val meta: BootMeta,
    private val frame: HomeFrame,
    private val nightMode: Boolean,
    initialBarDark: Boolean,
) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale.coerceIn(0.85f, 1.5f)
    private val effScale = meta.effectiveScale

    private var statusTopPx: Float = resolveFallbackBarHeight(context, "status_bar_height", 28f * density)
    private var navBottomPx: Float = resolveFallbackBarHeight(context, "navigation_bar_height", 20f * density)

    @Volatile
    private var activeWall: RawWall? = FastWallCache.latestWall

    private var barDark: Boolean = initialBarDark
    private var colors: InstantColors = InstantPalette.resolve(context, meta, nightMode, barDark)

    var activeTabOrd: Int = frame.tabOrd
        private set

    @Volatile
    var pendingAction: PendingBootAction? = null
        private set

    private var onPendingActionChanged: ((PendingBootAction) -> Unit)? = null

    fun setPendingActionListener(listener: (PendingBootAction) -> Unit) {
        onPendingActionChanged = listener
    }

    fun consumePendingAction(): PendingBootAction? {
        val a = pendingAction
        pendingAction = null
        return a
    }

    private data class HitTarget(val rect: RectF, val action: PendingBootAction)
    private val hits = ArrayList<HitTarget>(24)

    // Pre-allocated drawing objects (zero per-frame heap churn)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.SANS_SERIF }
    private val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    private val semiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, 600, false)
        } else {
            Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    private val medPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(Typeface.SANS_SERIF, 500, false)
        } else {
            Typeface.SANS_SERIF
        }
    }

    private val tmpRect = RectF()
    private val tmpRect2 = RectF()
    private val tmpPath = Path()
    private val bgMatrix = Matrix()
    private val frostMatrix = Matrix()

    private val strings = InstantStrings(meta.langCode)
    private val clockText: String = formatHkClock(System.currentTimeMillis())

    private val wallListener: (RawWall) -> Unit = { wall ->
        activeWall = wall
        if (meta.isLiquidGlass && barDark != wall.isDark) {
            barDark = wall.isDark
            colors = InstantPalette.resolve(context, meta, nightMode, barDark)
        }
        postInvalidate()
    }

    init {
        isClickable = true
        isFocusable = false
        setWillNotDraw(false)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        FastWallCache.addListener(wallListener)
        FastWallCache.latestWall?.let { wall ->
            activeWall = wall
            if (meta.isLiquidGlass && barDark != wall.isDark) {
                barDark = wall.isDark
                colors = InstantPalette.resolve(context, meta, nightMode, barDark)
            }
        }
        requestApplyInsets()
    }

    override fun onDetachedFromWindow() {
        FastWallCache.removeListener(wallListener)
        super.onDetachedFromWindow()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val top = insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top.toFloat()
            val bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom.toFloat()
            if (top != statusTopPx || bottom != navBottomPx) {
                statusTopPx = top
                navBottomPx = bottom
                invalidate()
            }
        } else {
            @Suppress("DEPRECATION")
            val top = insets.systemWindowInsetTop.toFloat()
            @Suppress("DEPRECATION")
            val bottom = insets.systemWindowInsetBottom.toFloat()
            if (top != statusTopPx || bottom != navBottomPx) {
                statusTopPx = top
                navBottomPx = bottom
                invalidate()
            }
        }
        return super.onApplyWindowInsets(insets)
    }

    private var downX = 0f
    private var downY = 0f

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                val dy = event.y - downY
                val slop = dp(18f)
                if (dx * dx + dy * dy <= slop * slop) {
                    for (i in hits.indices.reversed()) {
                        val hit = hits[i]
                        if (hit.rect.contains(event.x, event.y)) {
                            pendingAction = hit.action
                            if (hit.action is PendingBootAction.SelectTab) {
                                activeTabOrd = hit.action.tabOrd
                                invalidate()
                            }
                            onPendingActionChanged?.invoke(hit.action)
                            return true
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w < 1f || h < 1f) return
        hits.clear()

        drawBackdrop(canvas, w, h)

        if (!meta.onboardingDone) {
            drawOnboardingStep1(canvas, w, h)
            return
        }

        if (meta.uiReorg) {
            drawFocusLayout(canvas, w, h)
        } else {
            drawClassicLayout(canvas, w, h)
        }
    }

    // ── Backdrop & Frosted Glass Surfaces ────────────────────────────────────────────────

    private fun drawBackdrop(canvas: Canvas, w: Float, h: Float) {
        fillPaint.shader = null
        fillPaint.color = colors.stage
        canvas.drawRect(0f, 0f, w, h, fillPaint)

        val wall = activeWall
        val bgBmp = wall?.sharp ?: wall?.frosted
        if (meta.wantsWallpaper && bgBmp != null && !bgBmp.isRecycled) {
            computeCropMatrix(bgBmp, w, h, bgMatrix)
            canvas.drawBitmap(bgBmp, bgMatrix, bmpPaint)
            val isCustom = meta.liquidBgModeOrd == BootMeta.BG_CUSTOM
            val veilAlpha = if (meta.isLiquidGlass) {
                when {
                    isCustom && colors.isDark -> 0.22f
                    isCustom -> 0.14f
                    colors.isDark -> 0.14f
                    else -> 0.08f
                }
            } else {
                when {
                    isCustom && colors.isDark -> 0.20f
                    isCustom -> 0.12f
                    colors.isDark -> 0.16f
                    else -> 0.10f
                }
            }
            fillPaint.color = InstantPalette.withAlpha(
                if (colors.isDark) 0xFF07090F.toInt() else 0xFFFFFFFF.toInt(),
                veilAlpha,
            )
            canvas.drawRect(0f, 0f, w, h, fillPaint)
            return
        }

        if (meta.isLiquidGlass) {
            // Architectural studio canvas (exact match to LiquidGlass.drawStudioBackdrop)
            val maxDim = max(w, h)
            drawRadialBloom(canvas, w * 0.14f, h * 0.12f, maxDim * 0.62f, if (colors.isDark) 0x340A84FF else 0x220A6CFF)
            drawRadialBloom(canvas, w * 0.88f, h * 0.80f, maxDim * 0.58f, if (colors.isDark) 0x2434D399 else 0x18059669)
            drawRadialBloom(canvas, w * 0.82f, h * 0.24f, maxDim * 0.44f, if (colors.isDark) 0x2060A5FA else 0x166366F1)
            strokePaint.shader = null
            strokePaint.color = colors.gridLine
            strokePaint.strokeWidth = dp(0.75f)
            val step = dp(40f)
            var x = step
            while (x < w) {
                canvas.drawLine(x, 0f, x, h, strokePaint)
                x += step
            }
            var y = step
            while (y < h) {
                canvas.drawLine(0f, y, w, y, strokePaint)
                y += step
            }
        }
    }

    private fun drawRadialBloom(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        if (r <= 1f) return
        fillPaint.shader = RadialGradient(cx, cy, r, color, 0x00000000, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
        fillPaint.shader = null
    }

    private fun drawSurfaceCard(
        canvas: Canvas,
        rect: RectF,
        radiusPx: Float,
        isChrome: Boolean = false,
        tintedColor: Int? = null,
    ) {
        val r = min(radiusPx, min(rect.width(), rect.height()) * 0.5f)
        if (colors.isGlass) {
            drawGlassSurface(canvas, rect, r, isChrome, tintedColor)
            return
        }
        // Soft elevation shadow for Focus / Chrome surfaces
        if (meta.uiReorg || isChrome) {
            fillPaint.shader = null
            fillPaint.color = if (colors.isDark) 0x36000000 else 0x14000000
            tmpRect2.set(rect.left, rect.top + dp(3f), rect.right, rect.bottom + dp(5f))
            canvas.drawRoundRect(tmpRect2, r, r, fillPaint)
        }
        val bg = tintedColor ?: if (isChrome) colors.chromeBg else colors.cardBg
        if ((bg ushr 24) != 0) {
            fillPaint.shader = null
            fillPaint.color = bg
            canvas.drawRoundRect(rect, r, r, fillPaint)
        }
        val strokeW = dp(colors.lineWidthDp)
        val borderCol = if (meta.uiReorg) colors.rimLight else colors.line
        if (strokeW > 0.1f && (borderCol ushr 24) != 0) {
            strokePaint.shader = null
            strokePaint.color = borderCol
            strokePaint.strokeWidth = strokeW
            canvas.drawRoundRect(rect, r, r, strokePaint)
        }
    }

    /**
     * Ultra-fast (~0.06ms/card) screen-aligned frosted glass surface matching [com.wusper.eta.ui.LiquidGlassCard]:
     * clips to rounded rect -> blits pre-blurred `frosted` wallpaper at exact screen coordinates ->
     * applies adaptive glass tint + specular sheen + crisp white rim stroke.
     */
    private fun drawGlassSurface(
        canvas: Canvas,
        rect: RectF,
        r: Float,
        isChrome: Boolean,
        tintedColor: Int?,
    ) {
        // Subtle lift shadow
        fillPaint.shader = null
        fillPaint.color = if (colors.isDark) 0x38000000 else 0x18000000
        tmpRect2.set(rect.left, rect.top + dp(3f), rect.right, rect.bottom + dp(5f))
        canvas.drawRoundRect(tmpRect2, r, r, fillPaint)

        tmpPath.reset()
        tmpPath.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(tmpPath)

        val wall = activeWall
        val frosted = wall?.frosted ?: wall?.sharp
        if (frosted != null && !frosted.isRecycled) {
            computeCropMatrix(frosted, width.toFloat(), height.toFloat(), frostMatrix)
            canvas.drawBitmap(frosted, frostMatrix, bmpPaint)
        }

        // Translucent crystal frost tint
        val tintAlpha = when {
            tintedColor != null -> 0.62f
            colors.isDark -> if (isChrome) 0.42f else 0.34f
            else -> if (isChrome) 0.42f else 0.32f
        }
        val tintBase = tintedColor ?: if (colors.isDark) 0xFF0D111A.toInt() else 0xFFFFFFFF.toInt()
        fillPaint.shader = null
        fillPaint.color = InstantPalette.withAlpha(tintBase, tintAlpha)
        canvas.drawRect(rect, fillPaint)

        // Vertical glass sheen + warm bottom caustic
        fillPaint.shader = LinearGradient(
            rect.left,
            rect.top,
            rect.left,
            rect.bottom,
            intArrayOf(
                InstantPalette.withAlpha(0xFFFFFFFF.toInt(), if (colors.isDark) 0.16f else 0.42f),
                InstantPalette.withAlpha(0xFFFFFFFF.toInt(), if (colors.isDark) 0.02f else 0.08f),
                0x00000000,
                InstantPalette.withAlpha(0xFFFFE4D1.toInt(), if (colors.isDark) 0.05f else 0.12f),
            ),
            floatArrayOf(0f, 0.25f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(rect, fillPaint)
        fillPaint.shader = null
        canvas.restore()

        // Diagonal specular Fresnel white glass rim
        strokePaint.shader = LinearGradient(
            rect.left,
            rect.top,
            rect.right,
            rect.bottom,
            intArrayOf(
                InstantPalette.withAlpha(0xFFFFFFFF.toInt(), if (colors.isDark) 0.36f else 0.78f),
                InstantPalette.withAlpha(0xFFFFFFFF.toInt(), if (colors.isDark) 0.12f else 0.28f),
                InstantPalette.withAlpha(0xFFFFFFFF.toInt(), if (colors.isDark) 0.24f else 0.50f),
            ),
            null,
            Shader.TileMode.CLAMP,
        )
        strokePaint.strokeWidth = dp(0.9f)
        canvas.drawRoundRect(rect, r, r, strokePaint)
        strokePaint.shader = null
    }

    // ── Focus / Spatial Layout (iOS 26 Spatial Shell + Home) ─────────────────────────────

    private fun drawFocusLayout(canvas: Canvas, w: Float, h: Float) {
        val colW = min(w, dp(640f))
        val colL = (w - colW) * 0.5f
        val padH = dp(16f)
        val innerL = colL + padH
        val innerR = colL + colW - padH
        val innerW = innerR - innerL
        val contentTop = statusTopPx + dp(66f)
        val dockReserve = navBottomPx + dp(94f)

        canvas.save()
        canvas.clipRect(0f, 0f, w, h - dockReserve + dp(24f))
        when (activeTabOrd) {
            BootMeta.TAB_MTR -> drawFocusMtrContent(canvas, innerL, innerR, innerW, contentTop, h - dockReserve)
            BootMeta.TAB_SAVED -> drawFocusSavedContent(canvas, innerL, innerR, innerW, contentTop, h - dockReserve)
            BootMeta.TAB_SEARCH -> drawFocusSearchContent(canvas, innerL, innerR, innerW, contentTop)
            BootMeta.TAB_NAV -> drawFocusNavContent(canvas, innerL, innerR, innerW, contentTop)
            else -> drawFocusBusContent(canvas, innerL, innerR, innerW, contentTop, h - dockReserve)
        }
        canvas.restore()

        drawFocusTopChrome(canvas, colL, colW)
        drawFocusDualIslandDock(canvas, w, h)
    }

    private fun drawFocusTopChrome(canvas: Canvas, colL: Float, colW: Float) {
        val padH = dp(16f)
        val y = statusTopPx + dp(8f)
        val pillH = dp(44f)
        val left = colL + padH
        val right = colL + colW - padH

        // Right circular orbs (Settings + Widget)
        val orbSz = dp(44f)
        val gap = dp(8f)
        val settingsRect = RectF(right - orbSz, y, right, y + orbSz)
        val widgetRect = RectF(settingsRect.left - gap - orbSz, y, settingsRect.left - gap, y + orbSz)

        drawSurfaceCard(canvas, settingsRect, orbSz * 0.5f, isChrome = true)
        drawIcon(canvas, IconKind.Settings, settingsRect.centerX(), settingsRect.centerY(), dp(18f), colors.ink)
        addHit(settingsRect, PendingBootAction.OpenSettings)

        drawSurfaceCard(canvas, widgetRect, orbSz * 0.5f, isChrome = true)
        drawIcon(canvas, IconKind.Widget, widgetRect.centerX(), widgetRect.centerY(), dp(18f), colors.ink)
        addHit(widgetRect, PendingBootAction.ToggleWidgets)

        // Left Dynamic Island Live Clock + Sync Status Pill
        boldPaint.textSize = sp(13.5f * effScale)
        val clockW = boldPaint.measureText(clockText)
        medPaint.textSize = sp(12.5f * effScale)
        val statusTxt = strings.liveNow
        val statusW = medPaint.measureText(statusTxt)
        val desiredW = dp(14f) + dp(14f) + dp(7f) + clockW + dp(17f) + statusW + dp(7f) + dp(14f) + dp(14f)
        val maxPillW = (widgetRect.left - dp(10f) - left).coerceAtLeast(dp(120f))
        val pillW = min(desiredW, maxPillW)

        val pillRect = RectF(left, y, left + pillW, y + pillH)
        drawSurfaceCard(canvas, pillRect, pillH * 0.5f, isChrome = true)
        addHit(pillRect, PendingBootAction.Refresh)

        val cy = pillRect.centerY()
        var cx = pillRect.left + dp(14f)
        // Live green dot
        fillPaint.shader = null
        fillPaint.color = colors.liveGreen
        canvas.drawCircle(cx + dp(5f), cy, dp(3.5f), fillPaint)
        cx += dp(14f) + dp(5f)

        boldPaint.color = colors.ink
        drawTextBaselineCentered(canvas, clockText, cx, cy, boldPaint)
        cx += clockW + dp(8f)

        // Divider
        fillPaint.color = colors.line
        canvas.drawRect(cx, cy - dp(6f), cx + dp(1f), cy + dp(6f), fillPaint)
        cx += dp(9f)

        medPaint.color = colors.inkSecondary
        val availStatusW = (pillRect.right - dp(28f) - cx).coerceAtLeast(0f)
        val ellipsizedStatus = TextUtils.ellipsize(statusTxt, medPaint, availStatusW, TextUtils.TruncateAt.END).toString()
        drawTextBaselineCentered(canvas, ellipsizedStatus, cx, cy, medPaint)

        drawIcon(canvas, IconKind.Refresh, pillRect.right - dp(18f), cy, dp(13.5f), colors.inkSecondary)
    }

    private fun drawFocusDualIslandDock(canvas: Canvas, w: Float, h: Float) {
        val dockMaxW = min(w - dp(32f), dp(540f))
        val dockL = (w - dockMaxW) * 0.5f
        val dockR = dockL + dockMaxW
        val orbSz = dp(58f)
        val gap = dp(10f)
        val capsuleH = dp(64f)
        val bottom = h - navBottomPx - dp(12f)
        val top = bottom - capsuleH

        val searchActive = activeTabOrd == BootMeta.TAB_SEARCH
        val capsuleRect = RectF(dockL, top, dockR - orbSz - gap, bottom)
        val orbRect = RectF(dockR - orbSz, bottom - orbSz - (capsuleH - orbSz) * 0.5f, dockR, bottom - (capsuleH - orbSz) * 0.5f)

        // Left 4-slot capsule (Bus, Rail, Saved, Nav)
        drawSurfaceCard(canvas, capsuleRect, capsuleH * 0.5f, isChrome = true)
        val slots = intArrayOf(BootMeta.TAB_BUS, BootMeta.TAB_MTR, BootMeta.TAB_SAVED, BootMeta.TAB_NAV)
        val pad = dp(5f)
        val trackW = capsuleRect.width() - pad * 2f
        val slotW = trackW / 4f
        val slotTop = capsuleRect.top + pad
        val slotBottom = capsuleRect.bottom - pad

        for (i in 0 until 4) {
            val tabOrd = slots[i]
            val sx = capsuleRect.left + pad + i * slotW
            val sRect = RectF(sx, slotTop, sx + slotW, slotBottom)
            addHit(sRect, PendingBootAction.SelectTab(tabOrd))
            val selected = !searchActive && activeTabOrd == tabOrd
            if (selected) {
                fillPaint.shader = null
                fillPaint.color = if (colors.isGlass) {
                    if (colors.isDark) 0xFF343D4F.toInt() else 0xFFFFFFFF.toInt()
                } else {
                    colors.accentSoft
                }
                canvas.drawRoundRect(sRect, sRect.height() * 0.5f, sRect.height() * 0.5f, fillPaint)
                if (!colors.isGlass) {
                    strokePaint.shader = null
                    strokePaint.color = InstantPalette.withAlpha(colors.accent, 0.28f)
                    strokePaint.strokeWidth = dp(0.75f)
                    canvas.drawRoundRect(sRect, sRect.height() * 0.5f, sRect.height() * 0.5f, strokePaint)
                }
            }
            val fg = if (selected) {
                if (colors.isGlass) (if (colors.isDark) 0xFFFFFFFF.toInt() else 0xFF0A0D14.toInt()) else colors.accent
            } else {
                if (colors.isGlass) (if (colors.isDark) 0xFFD0D8E6.toInt() else 0xFF394354.toInt()) else colors.inkSecondary
            }
            val iconSz = dp(if (meta.isElder) 21f else 19f)
            drawIcon(canvas, iconForTab(tabOrd), sRect.centerX(), sRect.centerY() - dp(7f), iconSz, fg)

            val labelPaint = if (selected) semiPaint else medPaint
            labelPaint.textSize = sp(10.5f * effScale)
            labelPaint.color = fg
            val label = strings.tabLabel(tabOrd)
            val tw = labelPaint.measureText(label)
            drawTextBaselineCentered(canvas, label, sRect.centerX() - tw * 0.5f, sRect.centerY() + dp(13f), labelPaint)
        }

        // Right detached circular Search orb
        drawSurfaceCard(
            canvas,
            orbRect,
            orbSz * 0.5f,
            isChrome = true,
            tintedColor = if (searchActive) colors.accent else null,
        )
        drawIcon(
            canvas,
            if (searchActive) IconKind.Close else IconKind.Search,
            orbRect.centerX(),
            orbRect.centerY(),
            dp(22f),
            if (searchActive) 0xFFFFFFFF.toInt() else colors.ink,
        )
        addHit(orbRect, PendingBootAction.SelectTab(if (searchActive) BootMeta.TAB_BUS else BootMeta.TAB_SEARCH))
    }

    private fun drawFocusBusContent(
        canvas: Canvas,
        left: Float,
        right: Float,
        width: Float,
        startY: Float,
        maxY: Float,
    ) {
        var y = startY
        val rows = frame.busRows
        val eyebrow = if (rows.isNotEmpty()) {
            val stopPart = frame.nearestStop.ifBlank { rows[0].stop }
            val cnt = max(frame.totalBusRoutes, rows.size)
            "$stopPart · ${strings.nearbyCount(cnt)}"
        } else null
        y = drawSpatialMasthead(canvas, left, right, y, strings.tabNearby, eyebrow)
        if (rows.isEmpty()) return

        // 1. Hero Next-Departure Spotlight Card
        val hero = rows[0]
        val heroH = dp(164f)
        val heroRect = RectF(left, y, right, y + heroH)
        drawSurfaceCard(canvas, heroRect, dp(30f))
        addHit(heroRect, PendingBootAction.OpenRoute(hero.key))

        val padH = dp(18f)
        val heroAccent = InstantPalette.operatorColor(hero.co, colors.accent)
        val sqR = drawRouteSquircle(canvas, hero.route, heroAccent, left + padH, y + dp(18f), large = true)

        // Next departure eyebrow beside squircle
        val eyeX = sqR + dp(10f)
        val eyeY = y + dp(28f)
        fillPaint.shader = null
        fillPaint.color = heroAccent
        canvas.drawCircle(eyeX + dp(3f), eyeY, dp(3f), fillPaint)
        semiPaint.textSize = sp(11.5f * effScale)
        semiPaint.color = heroAccent
        drawTextBaselineCentered(canvas, strings.nextDeparture, eyeX + dp(11f), eyeY, semiPaint)

        // Flip orb at top-right
        val flipSz = dp(38f)
        tmpRect2.set(right - padH - flipSz, y + dp(18f), right - padH, y + dp(18f) + flipSz)
        fillPaint.color = colors.wellBg
        canvas.drawRoundRect(tmpRect2, flipSz * 0.5f, flipSz * 0.5f, fillPaint)
        drawIcon(canvas, IconKind.Flip, tmpRect2.centerX(), tmpRect2.centerY(), dp(16f), colors.inkSecondary)

        // Main Split: Dest + Stop pill (left), calm ETA placeholder pill (right)
        val etaW = dp(74f)
        val etaH = dp(36f)
        val etaRect = RectF(right - padH - etaW, y + dp(94f), right - padH, y + dp(94f) + etaH)
        fillPaint.color = colors.wellBg
        canvas.drawRoundRect(etaRect, dp(10f), dp(10f), fillPaint)

        val textMaxW = (etaRect.left - dp(12f) - (left + padH)).coerceAtLeast(dp(80f))
        boldPaint.textSize = sp(19f * effScale)
        boldPaint.color = colors.ink
        val destStr = TextUtils.ellipsize(hero.dest.ifBlank { hero.stop }, boldPaint, textMaxW, TextUtils.TruncateAt.END).toString()
        drawTextBaselineCentered(canvas, destStr, left + padH, y + dp(88f), boldPaint)

        // Stop pill
        val stopMeta = if (hero.meters > 0) "${hero.stop} · ${formatMetersFast(hero.meters)}" else hero.stop
        medPaint.textSize = sp(12f * effScale)
        val stopClipped = TextUtils.ellipsize(stopMeta, medPaint, textMaxW - dp(28f), TextUtils.TruncateAt.END).toString()
        val pillW = min(textMaxW, medPaint.measureText(stopClipped) + dp(32f))
        tmpRect2.set(left + padH, y + dp(106f), left + padH + pillW, y + dp(130f))
        fillPaint.color = colors.wellBg
        canvas.drawRoundRect(tmpRect2, dp(12f), dp(12f), fillPaint)
        drawIcon(canvas, IconKind.StopPole, tmpRect2.left + dp(14f), tmpRect2.centerY(), dp(11f), colors.inkSecondary)
        medPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, stopClipped, tmpRect2.left + dp(24f), tmpRect2.centerY(), medPaint)

        // Bottom urgency progress rail (4dp)
        val railY = heroRect.bottom - dp(20f)
        tmpRect2.set(left + padH, railY, right - padH, railY + dp(4f))
        fillPaint.color = colors.wellBg
        canvas.drawRoundRect(tmpRect2, dp(2f), dp(2f), fillPaint)
        tmpRect2.right = tmpRect2.left + tmpRect2.width() * 0.25f
        fillPaint.color = heroAccent
        canvas.drawRoundRect(tmpRect2, dp(2f), dp(2f), fillPaint)

        y = heroRect.bottom

        // 2. Horizontal "Up Next" Bento Strip
        if (rows.size > 1 && y < maxY) {
            val upCount = min(6, rows.size - 1)
            y = drawSpatialEyebrow(canvas, left, y, IconKind.Sparkle, strings.upNext, upCount.toString())
            val tileW = dp(166f)
            val tileH = dp(132f)
            val tileGap = dp(10f)
            var tx = left
            for (i in 1..upCount) {
                if (tx > right) break
                val r = rows[i]
                val tileRect = RectF(tx, y, tx + tileW, y + tileH)
                drawSurfaceCard(canvas, tileRect, dp(24f))
                addHit(tileRect, PendingBootAction.OpenRoute(r.key))
                val rAcc = InstantPalette.operatorColor(r.co, colors.accent)
                drawRouteSquircle(canvas, r.route, rAcc, tx + dp(14f), y + dp(14f), large = false)

                // Small flip dot
                tmpRect2.set(tileRect.right - dp(42f), y + dp(14f), tileRect.right - dp(14f), y + dp(42f))
                fillPaint.color = colors.wellBg
                canvas.drawRoundRect(tmpRect2, dp(14f), dp(14f), fillPaint)
                drawIcon(canvas, IconKind.Flip, tmpRect2.centerX(), tmpRect2.centerY(), dp(13f), colors.inkSecondary)

                semiPaint.textSize = sp(14.5f * effScale)
                semiPaint.color = colors.ink
                val tDest = TextUtils.ellipsize(r.dest.ifBlank { r.stop }, semiPaint, tileW - dp(28f), TextUtils.TruncateAt.END).toString()
                drawTextBaselineCentered(canvas, tDest, tx + dp(14f), y + dp(62f), semiPaint)

                textPaint.textSize = sp(11.5f * effScale)
                textPaint.color = colors.inkSecondary
                val tStop = if (r.meters > 0) "${r.stop} · ${formatMetersFast(r.meters)}" else r.stop
                val tStopClip = TextUtils.ellipsize(tStop, textPaint, tileW - dp(28f), TextUtils.TruncateAt.END).toString()
                drawTextBaselineCentered(canvas, tStopClip, tx + dp(14f), y + dp(80f), textPaint)

                // Calm ETA pill
                tmpRect2.set(tx + dp(14f), y + dp(96f), tx + dp(62f), y + dp(120f))
                fillPaint.color = colors.wellBg
                canvas.drawRoundRect(tmpRect2, dp(8f), dp(8f), fillPaint)

                tx += tileW + tileGap
            }
            y += tileH
        }

        // 3. Stop-Grouped Inset Decks
        if (y < maxY) {
            val grouped = LinkedHashMap<String, MutableList<HomeRow>>()
            for (r in rows) grouped.getOrPut(r.stop) { ArrayList() }.add(r)
            y = drawSpatialEyebrow(canvas, left, y, IconKind.StopPole, strings.nearbyStops, strings.stopsCount(grouped.size))

            for ((stopName, group) in grouped) {
                if (y > maxY) break
                val minM = group.minOfOrNull { it.meters } ?: 0
                // Stop header row
                fillPaint.shader = null
                fillPaint.color = colors.accent
                canvas.drawCircle(left + dp(9f), y + dp(9f), dp(3f), fillPaint)
                semiPaint.textSize = sp(13.5f * effScale)
                semiPaint.color = colors.ink
                val mStr = if (minM > 0) formatMetersFast(minM) else ""
                medPaint.textSize = sp(12f * effScale)
                val mW = if (mStr.isNotEmpty()) medPaint.measureText(mStr) + dp(8f) else 0f
                val sClip = TextUtils.ellipsize(stopName, semiPaint, width - dp(28f) - mW, TextUtils.TruncateAt.END).toString()
                drawTextBaselineCentered(canvas, sClip, left + dp(19f), y + dp(9f), semiPaint)
                if (mStr.isNotEmpty()) {
                    medPaint.color = colors.inkSecondary
                    drawTextBaselineCentered(canvas, mStr, right - dp(6f) - medPaint.measureText(mStr), y + dp(9f), medPaint)
                }
                y += dp(24f)

                val rowH = dp(if (meta.isElder) 74f else 66f)
                val deckH = rowH * group.size
                val deckRect = RectF(left, y, right, y + deckH)
                drawSurfaceCard(canvas, deckRect, dp(26f))

                var ry = y
                for (idx in group.indices) {
                    val r = group[idx]
                    if (idx > 0) {
                        fillPaint.color = colors.line
                        canvas.drawRect(left + dp(78f), ry, right - dp(16f), ry + dp(0.65f), fillPaint)
                    }
                    val rowRect = RectF(left, ry, right, ry + rowH)
                    addHit(rowRect, PendingBootAction.OpenRoute(r.key))
                    val rAcc = InstantPalette.operatorColor(r.co, colors.accent)
                    drawRouteSquircleFixed(canvas, r.route, rAcc, left + dp(16f), ry + (rowH - dp(30f)) * 0.5f, dp(62f), dp(30f))

                    // Calm ETA pill on right
                    val eW = dp(50f)
                    val eH = dp(24f)
                    tmpRect2.set(right - dp(16f) - eW, ry + (rowH - eH) * 0.5f, right - dp(16f), ry + (rowH + eH) * 0.5f)
                    fillPaint.color = colors.wellBg
                    canvas.drawRoundRect(tmpRect2, dp(8f), dp(8f), fillPaint)

                    val txtX = left + dp(90f)
                    val txtMax = (tmpRect2.left - dp(10f) - txtX).coerceAtLeast(dp(60f))
                    semiPaint.textSize = sp(15.5f * effScale)
                    semiPaint.color = colors.ink
                    val dStr = TextUtils.ellipsize(r.dest.ifBlank { r.stop }, semiPaint, txtMax, TextUtils.TruncateAt.END).toString()
                    drawTextBaselineCentered(canvas, dStr, txtX, ry + rowH * 0.5f, semiPaint)

                    ry += rowH
                }
                y = deckRect.bottom + dp(14f)
            }
        }
    }

    private fun drawFocusMtrContent(
        canvas: Canvas,
        left: Float,
        right: Float,
        width: Float,
        startY: Float,
        maxY: Float,
    ) {
        var y = drawSpatialMasthead(canvas, left, right, startY, strings.railLive, if (frame.mtrRows.isNotEmpty()) strings.stopsCount(frame.mtrRows.map { it.stop }.distinct().size) else null)
        val grouped = LinkedHashMap<String, MutableList<HomeRow>>()
        for (r in frame.mtrRows) grouped.getOrPut(r.stop) { ArrayList() }.add(r)

        for ((station, group) in grouped) {
            if (y > maxY) break
            val minM = group.minOfOrNull { it.meters } ?: 0
            drawIcon(canvas, IconKind.Rail, left + dp(12f), y + dp(10f), dp(14f), colors.inkSecondary)
            boldPaint.textSize = sp(14.5f * effScale)
            boldPaint.color = colors.ink
            drawTextBaselineCentered(canvas, station, left + dp(26f), y + dp(10f), boldPaint)
            if (minM > 0) {
                val mStr = formatMetersFast(minM)
                medPaint.textSize = sp(12f * effScale)
                medPaint.color = colors.inkSecondary
                drawTextBaselineCentered(canvas, mStr, right - dp(6f) - medPaint.measureText(mStr), y + dp(10f), medPaint)
            }
            y += dp(26f)

            val rowH = dp(62f)
            val deckRect = RectF(left, y, right, y + rowH * group.size)
            drawSurfaceCard(canvas, deckRect, dp(26f))
            var ry = y
            for (idx in group.indices) {
                val r = group[idx]
                if (idx > 0) {
                    fillPaint.color = colors.line
                    canvas.drawRect(left + dp(30f), ry, right - dp(16f), ry + dp(0.65f), fillPaint)
                }
                val lineCol = InstantPalette.mtrLineColor(r.lineCode)
                tmpRect2.set(left + dp(16f), ry + dp(14f), left + dp(21f), ry + rowH - dp(14f))
                fillPaint.color = lineCol
                canvas.drawRoundRect(tmpRect2, dp(2.5f), dp(2.5f), fillPaint)

                semiPaint.textSize = sp(16f * effScale)
                semiPaint.color = colors.ink
                drawTextBaselineCentered(canvas, r.route, left + dp(32f), ry + rowH * 0.5f, semiPaint)

                tmpRect2.set(right - dp(66f), ry + (rowH - dp(24f)) * 0.5f, right - dp(16f), ry + (rowH + dp(24f)) * 0.5f)
                fillPaint.color = colors.wellBg
                canvas.drawRoundRect(tmpRect2, dp(8f), dp(8f), fillPaint)
                ry += rowH
            }
            y = deckRect.bottom + dp(14f)
        }
    }

    private fun drawFocusSavedContent(
        canvas: Canvas,
        left: Float,
        right: Float,
        width: Float,
        startY: Float,
        maxY: Float,
    ) {
        var y = drawSpatialMasthead(canvas, left, right, startY, strings.savedPinned, null)
        val saved = frame.savedRows
        if (saved.isEmpty()) {
            val emptyRect = RectF(left, y + dp(8f), right, y + dp(168f))
            drawSurfaceCard(canvas, emptyRect, dp(28f))
            drawIcon(canvas, IconKind.Saved, emptyRect.centerX(), emptyRect.top + dp(52f), dp(24f), colors.ink)
            semiPaint.textSize = sp(16f * effScale)
            semiPaint.color = colors.ink
            val tw = semiPaint.measureText(strings.emptySaved)
            drawTextBaselineCentered(canvas, strings.emptySaved, emptyRect.centerX() - tw * 0.5f, emptyRect.top + dp(98f), semiPaint)
            return
        }
        val gap = dp(10f)
        val cardW = (width - gap) * 0.5f
        val cardH = dp(124f)
        var i = 0
        while (i < saved.size && y < maxY) {
            for (c in 0..1) {
                if (i + c >= saved.size) break
                val r = saved[i + c]
                val cx = left + c * (cardW + gap)
                val rect = RectF(cx, y, cx + cardW, y + cardH)
                drawSurfaceCard(canvas, rect, dp(24f))
                val acc = if (r.lineCode.isNotBlank()) InstantPalette.mtrLineColor(r.lineCode) else InstantPalette.operatorColor(r.co, colors.accent)
                drawRouteSquircle(canvas, r.route, acc, cx + dp(14f), y + dp(14f), large = false)
                semiPaint.textSize = sp(14f * effScale)
                semiPaint.color = colors.ink
                val dest = TextUtils.ellipsize(r.dest.ifBlank { r.stop }, semiPaint, cardW - dp(28f), TextUtils.TruncateAt.END).toString()
                drawTextBaselineCentered(canvas, dest, cx + dp(14f), y + dp(62f), semiPaint)
                tmpRect2.set(cx + dp(14f), y + dp(86f), cx + dp(62f), y + dp(110f))
                fillPaint.color = colors.wellBg
                canvas.drawRoundRect(tmpRect2, dp(8f), dp(8f), fillPaint)
            }
            y += cardH + gap
            i += 2
        }
    }

    private fun drawFocusSearchContent(canvas: Canvas, left: Float, right: Float, width: Float, startY: Float) {
        val y = drawSpatialMasthead(canvas, left, right, startY, strings.searchTitle, null)
        val barRect = RectF(left, y, right, y + dp(50f))
        drawSurfaceCard(canvas, barRect, dp(25f))
        drawIcon(canvas, IconKind.Search, barRect.left + dp(22f), barRect.centerY(), dp(18f), colors.inkSecondary)
        medPaint.textSize = sp(15f * effScale)
        medPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, strings.searchHint, barRect.left + dp(42f), barRect.centerY(), medPaint)
    }

    private fun drawFocusNavContent(canvas: Canvas, left: Float, right: Float, width: Float, startY: Float) {
        val y = drawSpatialMasthead(canvas, left, right, startY, strings.navTitle, null)
        val card = RectF(left, y, right, y + dp(132f))
        drawSurfaceCard(canvas, card, dp(26f))
    }

    private fun drawSpatialMasthead(
        canvas: Canvas,
        left: Float,
        right: Float,
        startY: Float,
        title: String,
        eyebrow: String?,
    ): Float {
        var y = startY + dp(6f)
        if (!eyebrow.isNullOrBlank()) {
            semiPaint.textSize = sp(12f * effScale)
            semiPaint.color = colors.inkSecondary
            val clipped = TextUtils.ellipsize(eyebrow, semiPaint, right - left, TextUtils.TruncateAt.END).toString()
            drawTextBaselineCentered(canvas, clipped, left, y + dp(7f), semiPaint)
            y += dp(18f)
        }
        boldPaint.textSize = sp(30f * effScale)
        boldPaint.color = colors.ink
        drawTextBaselineCentered(canvas, title, left, y + dp(17f), boldPaint)
        return y + dp(48f)
    }

    private fun drawSpatialEyebrow(
        canvas: Canvas,
        left: Float,
        startY: Float,
        icon: IconKind,
        title: String,
        badge: String?,
    ): Float {
        val cy = startY + dp(25f)
        drawIcon(canvas, icon, left + dp(13f), cy, dp(14f), colors.inkSecondary)
        semiPaint.textSize = sp(13f * effScale)
        semiPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, title, left + dp(26f), cy, semiPaint)
        if (!badge.isNullOrBlank()) {
            val bx = left + dp(26f) + semiPaint.measureText(title) + dp(8f)
            medPaint.textSize = sp(11f * effScale)
            val bw = medPaint.measureText(badge) + dp(16f)
            tmpRect2.set(bx, cy - dp(10f), bx + bw, cy + dp(10f))
            fillPaint.color = colors.wellBg
            canvas.drawRoundRect(tmpRect2, dp(10f), dp(10f), fillPaint)
            medPaint.color = colors.inkSecondary
            drawTextBaselineCentered(canvas, badge, bx + dp(8f), cy, medPaint)
        }
        return startY + dp(42f)
    }

    // ── Classic Layout (Shell.kt + Home.kt) ──────────────────────────────────────────────

    private fun drawClassicLayout(canvas: Canvas, w: Float, h: Float) {
        val colW = min(w, dp(640f))
        val colL = (w - colW) * 0.5f
        val padH = dp(if (colors.isGlass) 16f else 20f)
        val innerL = colL + padH
        val innerR = colL + colW - padH

        val bottomBarH = when {
            colors.isGlass -> navBottomPx + dp(90f)
            meta.isFrameless -> navBottomPx + dp(56f)
            meta.isMaterial -> navBottomPx + dp(80f)
            meta.isElder -> navBottomPx + dp(98f)
            else -> navBottomPx + dp(90f)
        }
        val topContentY = if (colors.isGlass) {
            statusTopPx + dp(68f)
        } else {
            statusTopPx + dp(56f)
        }

        canvas.save()
        canvas.clipRect(0f, if (colors.isGlass) 0f else topContentY, w, h - bottomBarH + if (colors.isGlass) dp(20f) else 0f)
        drawClassicBody(canvas, innerL, innerR, topContentY, h - bottomBarH)
        canvas.restore()

        if (colors.isGlass) {
            drawClassicGlassTopBar(canvas, colL, colW)
            drawClassicGlassDock(canvas, w, h)
        } else {
            drawClassicFlatTopBar(canvas, w)
            drawClassicBottomBar(canvas, w, h)
        }
    }

    private fun drawClassicFlatTopBar(canvas: Canvas, w: Float) {
        val top = statusTopPx
        val barH = dp(56f)
        val cy = top + barH * 0.5f

        // Solid top bar background so wallpaper doesn't bleed through flat chrome
        fillPaint.shader = null
        fillPaint.color = colors.paper
        canvas.drawRect(0f, 0f, w, top + barH, fillPaint)

        // Simple rounded bus badge mark + Wusper ETA
        val logoSz = dp(if (meta.isElder) 30f else 26f)
        val logoRect = RectF(dp(20f), cy - logoSz * 0.5f, dp(20f) + logoSz, cy + logoSz * 0.5f)
        fillPaint.color = colors.ink
        canvas.drawRoundRect(logoRect, dp(7f), dp(7f), fillPaint)
        drawIcon(canvas, IconKind.Bus, logoRect.centerX(), logoRect.centerY(), dp(15f), colors.paper)

        semiPaint.textSize = sp((if (meta.isElder) 20.8f else 16f))
        semiPaint.color = colors.ink
        drawTextBaselineCentered(canvas, "Wusper ETA", logoRect.right + dp(9f), cy, semiPaint)

        // Right Settings & Widget pill buttons
        val btnH = dp(34f)
        val btnR = w - dp(16f)
        val setW = dp(64f)
        val setRect = RectF(btnR - setW, cy - btnH * 0.5f, btnR, cy + btnH * 0.5f)
        drawClassicToolbarButton(canvas, setRect, IconKind.Settings, strings.settings)
        addHit(setRect, PendingBootAction.OpenSettings)

        val widW = dp(74f)
        val widRect = RectF(setRect.left - dp(6f) - widW, cy - btnH * 0.5f, setRect.left - dp(6f), cy + btnH * 0.5f)
        drawClassicToolbarButton(canvas, widRect, IconKind.Widget, strings.widgetShort)
        addHit(widRect, PendingBootAction.ToggleWidgets)

        // Hairline
        if ((colors.line ushr 24) != 0) {
            fillPaint.color = colors.line
            canvas.drawRect(0f, top + barH - dp(0.75f), w, top + barH, fillPaint)
        }
    }

    private fun drawClassicToolbarButton(canvas: Canvas, rect: RectF, icon: IconKind, label: String) {
        fillPaint.shader = null
        fillPaint.color = colors.cardBg.takeIf { (it ushr 24) != 0 } ?: colors.wellBg
        canvas.drawRoundRect(rect, rect.height() * 0.5f, rect.height() * 0.5f, fillPaint)
        if (colors.lineWidthDp > 0f && (colors.line ushr 24) != 0) {
            strokePaint.shader = null
            strokePaint.color = colors.line
            strokePaint.strokeWidth = dp(colors.lineWidthDp)
            canvas.drawRoundRect(rect, rect.height() * 0.5f, rect.height() * 0.5f, strokePaint)
        }
        drawIcon(canvas, icon, rect.left + dp(16f), rect.centerY(), dp(14f), colors.ink)
        medPaint.textSize = sp(11.5f * effScale)
        medPaint.color = colors.ink
        val clipped = TextUtils.ellipsize(label, medPaint, rect.width() - dp(30f), TextUtils.TruncateAt.END).toString()
        drawTextBaselineCentered(canvas, clipped, rect.left + dp(27f), rect.centerY(), medPaint)
    }

    private fun drawClassicGlassTopBar(canvas: Canvas, colL: Float, colW: Float) {
        val y = statusTopPx + dp(8f)
        val padH = dp(14f)
        val left = colL + padH
        val right = colL + colW - padH

        val brandRect = RectF(left, y, left + dp(148f), y + dp(44f))
        drawSurfaceCard(canvas, brandRect, dp(22f), isChrome = true)
        drawIcon(canvas, IconKind.Bus, brandRect.left + dp(24f), brandRect.centerY(), dp(18f), colors.ink)
        semiPaint.textSize = sp(16f)
        semiPaint.color = colors.ink
        drawTextBaselineCentered(canvas, "Wusper ETA", brandRect.left + dp(42f), brandRect.centerY(), semiPaint)

        val orbSz = dp(40f)
        val setRect = RectF(right - orbSz, y + dp(2f), right, y + dp(2f) + orbSz)
        val widRect = RectF(setRect.left - dp(8f) - orbSz, y + dp(2f), setRect.left - dp(8f), y + dp(2f) + orbSz)
        drawSurfaceCard(canvas, setRect, orbSz * 0.5f, isChrome = true)
        drawIcon(canvas, IconKind.Settings, setRect.centerX(), setRect.centerY(), dp(18f), colors.ink)
        addHit(setRect, PendingBootAction.OpenSettings)

        drawSurfaceCard(canvas, widRect, orbSz * 0.5f, isChrome = true)
        drawIcon(canvas, IconKind.Widget, widRect.centerX(), widRect.centerY(), dp(18f), colors.ink)
        addHit(widRect, PendingBootAction.ToggleWidgets)
    }

    private fun drawClassicBody(canvas: Canvas, left: Float, right: Float, startY: Float, maxY: Float) {
        var y = startY + dp(10f)
        val rows = when (activeTabOrd) {
            BootMeta.TAB_MTR -> frame.mtrRows
            BootMeta.TAB_SAVED -> frame.savedRows
            else -> frame.busRows
        }
        val sectionTitle = when (activeTabOrd) {
            BootMeta.TAB_MTR -> strings.tabLabel(BootMeta.TAB_MTR)
            BootMeta.TAB_SAVED -> strings.tabLabel(BootMeta.TAB_SAVED)
            BootMeta.TAB_SEARCH -> strings.searchTitle
            BootMeta.TAB_NAV -> strings.navTitle
            else -> strings.tabNearby
        }

        // LiveStatusBar row
        val liveCy = y + dp(14f)
        drawIcon(canvas, if (activeTabOrd == BootMeta.TAB_MTR) IconKind.Rail else IconKind.Nearby, left + dp(8f), liveCy, dp(14f), colors.inkSecondary)
        medPaint.textSize = sp(12f * (if (meta.isElder) 1.28f else 1f))
        medPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, sectionTitle, left + dp(22f), liveCy, medPaint)

        val liveTxt = strings.liveNow
        val pillW = medPaint.measureText(liveTxt) + dp(44f)
        val pillRect = RectF(right - pillW, liveCy - dp(13f), right, liveCy + dp(13f))
        drawSurfaceCard(canvas, pillRect, dp(13f), isChrome = colors.isGlass)
        addHit(pillRect, PendingBootAction.Refresh)
        fillPaint.color = if (colors.isGlass) colors.accent else colors.ink
        canvas.drawCircle(pillRect.left + dp(13f), liveCy, dp(3f), fillPaint)
        medPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, liveTxt, pillRect.left + dp(21f), liveCy, medPaint)
        drawIcon(canvas, IconKind.Refresh, pillRect.right - dp(13f), liveCy, dp(12f), colors.ink)

        y += dp(36f)

        if (activeTabOrd == BootMeta.TAB_SEARCH || activeTabOrd == BootMeta.TAB_NAV) {
            val box = RectF(left, y, right, y + dp(52f))
            drawSurfaceCard(canvas, box, dp(16f))
            medPaint.textSize = sp(15f * effScale)
            medPaint.color = colors.inkSecondary
            drawTextBaselineCentered(canvas, if (activeTabOrd == BootMeta.TAB_SEARCH) strings.searchHint else strings.navTitle, box.left + dp(16f), box.centerY(), medPaint)
            return
        }

        val vGap = dp(if (colors.isGlass) 12f else 8f)
        val cardH = dp(if (meta.isElder) 98f else 86f)
        val cardPadH = dp(if (colors.isGlass) 16f else 14f)

        for (row in rows) {
            if (y > maxY) break
            val cardRect = RectF(left, y, right, y + cardH)
            drawSurfaceCard(canvas, cardRect, dp(colors.cardRadiusDp))
            addHit(cardRect, PendingBootAction.OpenRoute(row.key))

            // Top row: route pill + stop name + distance + ETA placeholder
            val topCy = y + dp(28f)
            val pillBg = if (colors.isGlass) InstantPalette.withAlpha(colors.accent, 0.84f) else colors.accent
            val pillFg = if (colors.isGlass) 0xFFFFFFFF.toInt() else colors.onAccent
            boldPaint.textSize = sp(16.5f * effScale)
            val rTextW = boldPaint.measureText(row.route)
            val rPillW = rTextW + dp(22f)
            val rPillH = dp(28f)
            tmpRect2.set(left + cardPadH, topCy - rPillH * 0.5f, left + cardPadH + rPillW, topCy + rPillH * 0.5f)
            fillPaint.shader = null
            fillPaint.color = pillBg
            canvas.drawRoundRect(tmpRect2, rPillH * 0.5f, rPillH * 0.5f, fillPaint)
            boldPaint.color = pillFg
            drawTextBaselineCentered(canvas, row.route, tmpRect2.left + dp(11f), topCy, boldPaint)

            // Calm ETA pill on right
            val etaW = dp(48f)
            val etaH = dp(24f)
            val etaRect = RectF(right - cardPadH - etaW, topCy - etaH * 0.5f, right - cardPadH, topCy + etaH * 0.5f)
            fillPaint.color = colors.wellBg
            canvas.drawRoundRect(etaRect, dp(8f), dp(8f), fillPaint)

            // Stop name + distance
            val stopX = tmpRect2.right + dp(8f)
            val stopMaxW = (etaRect.left - dp(8f) - stopX).coerceAtLeast(dp(50f))
            drawIcon(canvas, IconKind.StopPole, stopX + dp(6f), topCy, dp(11f), colors.inkSecondary)
            textPaint.textSize = sp(14f * effScale)
            textPaint.color = colors.inkSecondary
            val distSuffix = if (!meta.isElder && row.meters > 0) " · ${formatMetersFast(row.meters)}" else ""
            val stopClipped = TextUtils.ellipsize("${row.stop}$distSuffix", textPaint, stopMaxW - dp(16f), TextUtils.TruncateAt.END).toString()
            drawTextBaselineCentered(canvas, stopClipped, stopX + dp(15f), topCy, textPaint)

            // Bottom row: (往 dest) + flip button
            val botCy = y + cardH - dp(24f)
            val boundText = if (row.dest.isNotBlank()) strings.boundTo(row.dest) else ""
            if (boundText.isNotEmpty()) {
                medPaint.textSize = sp(16f * effScale)
                medPaint.color = colors.ink
                val boundClip = TextUtils.ellipsize(boundText, medPaint, right - left - cardPadH * 2f - dp(44f), TextUtils.TruncateAt.END).toString()
                drawTextBaselineCentered(canvas, boundClip, left + cardPadH, botCy, medPaint)
            }
            val flipSz = dp(28f)
            tmpRect2.set(right - cardPadH - flipSz, botCy - flipSz * 0.5f, right - cardPadH, botCy + flipSz * 0.5f)
            fillPaint.color = colors.wellBg
            canvas.drawRoundRect(tmpRect2, flipSz * 0.5f, flipSz * 0.5f, fillPaint)
            drawIcon(canvas, IconKind.Flip, tmpRect2.centerX(), tmpRect2.centerY(), dp(13f), colors.inkSecondary)

            y = cardRect.bottom + vGap
        }
    }

    private fun drawClassicGlassDock(canvas: Canvas, w: Float, h: Float) {
        val dockW = min(w - dp(28f), dp(520f))
        val dockL = (w - dockW) * 0.5f
        val dockH = dp(68f)
        val bottom = h - navBottomPx - dp(10f)
        val dockRect = RectF(dockL, bottom - dockH, dockL + dockW, bottom)
        drawSurfaceCard(canvas, dockRect, dockH * 0.5f, isChrome = true)

        val tabs = intArrayOf(BootMeta.TAB_SAVED, BootMeta.TAB_BUS, BootMeta.TAB_MTR, BootMeta.TAB_SEARCH, BootMeta.TAB_NAV)
        val pad = dp(6f)
        val slotW = (dockRect.width() - pad * 2f) / 5f
        for (i in 0 until 5) {
            val tabOrd = tabs[i]
            val sx = dockRect.left + pad + i * slotW
            val sRect = RectF(sx, dockRect.top + pad, sx + slotW, dockRect.bottom - pad)
            addHit(sRect, PendingBootAction.SelectTab(tabOrd))
            val selected = activeTabOrd == tabOrd
            if (selected) {
                fillPaint.color = if (colors.isDark) 0xFF333B4B.toInt() else 0xFFFFFFFF.toInt()
                canvas.drawRoundRect(sRect, sRect.height() * 0.5f, sRect.height() * 0.5f, fillPaint)
            }
            val fg = if (selected) {
                if (colors.isDark) 0xFFFFFFFF.toInt() else 0xFF0A0D14.toInt()
            } else {
                if (colors.isDark) 0xFFD5DCE8.toInt() else 0xFF2F3744.toInt()
            }
            drawIcon(canvas, iconForTab(tabOrd), sRect.centerX(), sRect.centerY() - dp(8f), dp(18f), fg)
            val lp = if (selected) semiPaint else medPaint
            lp.textSize = sp(10.5f * effScale)
            lp.color = fg
            val lbl = strings.tabLabel(tabOrd)
            drawTextBaselineCentered(canvas, lbl, sRect.centerX() - lp.measureText(lbl) * 0.5f, sRect.centerY() + dp(12f), lp)
        }
    }

    private fun drawClassicBottomBar(canvas: Canvas, w: Float, h: Float) {
        val tabs = intArrayOf(BootMeta.TAB_SAVED, BootMeta.TAB_BUS, BootMeta.TAB_MTR, BootMeta.TAB_SEARCH, BootMeta.TAB_NAV)
        if (meta.isFrameless) {
            val top = h - navBottomPx - dp(56f)
            fillPaint.shader = null
            fillPaint.color = colors.paper
            canvas.drawRect(0f, top, w, h, fillPaint)
            if ((colors.line ushr 24) != 0) {
                fillPaint.color = colors.line
                canvas.drawRect(0f, top, w, top + dp(0.75f), fillPaint)
            }
            val slotW = w / 5f
            for (i in 0 until 5) {
                val tabOrd = tabs[i]
                val sRect = RectF(i * slotW, top, (i + 1) * slotW, top + dp(56f))
                addHit(sRect, PendingBootAction.SelectTab(tabOrd))
                val selected = activeTabOrd == tabOrd
                val fg = if (selected) colors.ink else colors.inkSecondary
                drawIcon(canvas, iconForTab(tabOrd), sRect.centerX(), sRect.centerY() - dp(7f), dp(20f), fg)
                val lp = if (selected) semiPaint else textPaint
                lp.textSize = sp(12f)
                lp.color = fg
                val lbl = strings.tabLabel(tabOrd)
                drawTextBaselineCentered(canvas, lbl, sRect.centerX() - lp.measureText(lbl) * 0.5f, sRect.centerY() + dp(13f), lp)
            }
            return
        }

        if (meta.isMaterial) {
            val top = h - navBottomPx - dp(80f)
            fillPaint.shader = null
            fillPaint.color = colors.barBg
            canvas.drawRect(0f, top, w, h, fillPaint)
            val slotW = w / 5f
            for (i in 0 until 5) {
                val tabOrd = tabs[i]
                val sRect = RectF(i * slotW, top, (i + 1) * slotW, top + dp(80f))
                addHit(sRect, PendingBootAction.SelectTab(tabOrd))
                val selected = activeTabOrd == tabOrd
                val iconCy = top + dp(28f)
                if (selected) {
                    tmpRect2.set(sRect.centerX() - dp(32f), iconCy - dp(16f), sRect.centerX() + dp(32f), iconCy + dp(16f))
                    fillPaint.color = colors.accentSoft
                    canvas.drawRoundRect(tmpRect2, dp(16f), dp(16f), fillPaint)
                }
                val fg = if (selected) colors.ink else colors.inkSecondary
                drawIcon(canvas, iconForTab(tabOrd), sRect.centerX(), iconCy, dp(21f), fg)
                val lp = if (selected) semiPaint else medPaint
                lp.textSize = sp(12f)
                lp.color = fg
                val lbl = strings.tabLabel(tabOrd)
                drawTextBaselineCentered(canvas, lbl, sRect.centerX() - lp.measureText(lbl) * 0.5f, top + dp(56f), lp)
            }
            return
        }

        // Standard / SimpleElder CapsuleBar
        val barH = dp(if (meta.isElder) 76f else 68f)
        val pillH = dp(if (meta.isElder) 64f else 58f)
        val maxW = min(w - dp(32f), dp(640f))
        val barL = (w - maxW) * 0.5f
        val bottom = h - navBottomPx - dp(14f)
        val barRect = RectF(barL, bottom - barH, barL + maxW, bottom)
        drawSurfaceCard(canvas, barRect, barH * 0.5f, isChrome = true)

        val slotW = maxW / 5f
        val inset = dp(5f)
        val topOff = (barH - pillH) * 0.5f
        for (i in 0 until 5) {
            val tabOrd = tabs[i]
            val sx = barRect.left + i * slotW
            val sRect = RectF(sx + inset, barRect.top + topOff, sx + slotW - inset, barRect.top + topOff + pillH)
            addHit(sRect, PendingBootAction.SelectTab(tabOrd))
            val selected = activeTabOrd == tabOrd
            if (selected) {
                fillPaint.shader = null
                fillPaint.color = colors.accent
                canvas.drawRoundRect(sRect, pillH * 0.5f, pillH * 0.5f, fillPaint)
            }
            val fg = if (selected) colors.onAccent else colors.barInk
            drawIcon(canvas, iconForTab(tabOrd), sRect.centerX(), sRect.centerY() - dp(8f), dp(if (meta.isElder) 22f else 19f), fg)
            val lp = if (selected) semiPaint else medPaint
            lp.textSize = sp(if (meta.isElder) 13f else 11.5f)
            lp.color = fg
            val lbl = strings.tabLabel(tabOrd)
            drawTextBaselineCentered(canvas, lbl, sRect.centerX() - lp.measureText(lbl) * 0.5f, sRect.centerY() + dp(12f), lp)
        }
    }

    // ── Onboarding Step 1 (Brand-New Install Frame 0) ────────────────────────────────────

    private fun drawOnboardingStep1(canvas: Canvas, w: Float, h: Float) {
        val colW = min(w, dp(560f))
        val colL = (w - colW) * 0.5f
        val padH = dp(24f)
        val left = colL + padH
        val right = colL + colW - padH
        var y = statusTopPx + dp(18f)

        // Header: logo badge + Wusper ETA + 6 step dots
        val badge = RectF(left, y, left + dp(30f), y + dp(30f))
        fillPaint.shader = null
        fillPaint.color = colors.accent
        canvas.drawRoundRect(badge, dp(10f), dp(10f), fillPaint)
        drawIcon(canvas, IconKind.Bus, badge.centerX(), badge.centerY(), dp(16f), colors.onAccent)

        semiPaint.textSize = sp(16f)
        semiPaint.color = colors.ink
        drawTextBaselineCentered(canvas, "Wusper ETA", badge.right + dp(9f), badge.centerY(), semiPaint)

        // 6 step dots on right
        var dx = right
        for (i in 5 downTo 0) {
            val dotW = dp(if (i == 0) 22f else 6f)
            tmpRect2.set(dx - dotW, badge.centerY() - dp(3f), dx, badge.centerY() + dp(3f))
            fillPaint.color = if (i == 0) colors.accent else InstantPalette.withAlpha(colors.inkSecondary, 0.25f)
            canvas.drawRoundRect(tmpRect2, dp(3f), dp(3f), fillPaint)
            dx -= dotW + dp(6f)
        }

        y += dp(54f)

        // Step badge pill
        semiPaint.textSize = sp(12f)
        val tagW = semiPaint.measureText(strings.obStep1Tag) + dp(26f)
        tmpRect2.set(left, y, left + tagW, y + dp(26f))
        fillPaint.color = colors.accentSoft
        canvas.drawRoundRect(tmpRect2, dp(13f), dp(13f), fillPaint)
        semiPaint.color = colors.accent
        drawTextBaselineCentered(canvas, strings.obStep1Tag, left + dp(13f), tmpRect2.centerY(), semiPaint)

        y += dp(44f)
        boldPaint.textSize = sp(27f)
        boldPaint.color = colors.ink
        drawTextBaselineCentered(canvas, strings.obLangTitle, left, y + dp(14f), boldPaint)

        y += dp(38f)
        textPaint.textSize = sp(15f)
        textPaint.color = colors.inkSecondary
        drawTextBaselineCentered(canvas, strings.obLangSub, left, y + dp(8f), textPaint)

        y += dp(34f)
        val langs = arrayOf(
            Triple("繁", "繁體中文", "香港及台灣通用繁體介面"),
            Triple("简", "简体中文", "简体中文界面"),
            Triple("EN", "English", "English interface for Hong Kong transit"),
        )
        for (i in langs.indices) {
            val selected = i == meta.langCode
            val card = RectF(left, y, right, y + dp(74f))
            drawSurfaceCard(canvas, card, dp(18f))
            if (selected) {
                strokePaint.shader = null
                strokePaint.color = colors.accent
                strokePaint.strokeWidth = dp(1.75f)
                canvas.drawRoundRect(card, dp(18f), dp(18f), strokePaint)
            }
            val bRect = RectF(left + dp(14f), card.centerY() - dp(21f), left + dp(56f), card.centerY() + dp(21f))
            fillPaint.color = if (selected) colors.accent else colors.wellBg
            canvas.drawRoundRect(bRect, dp(12f), dp(12f), fillPaint)
            boldPaint.textSize = sp(16f)
            boldPaint.color = if (selected) colors.onAccent else colors.ink
            val code = langs[i].first
            drawTextBaselineCentered(canvas, code, bRect.centerX() - boldPaint.measureText(code) * 0.5f, bRect.centerY(), boldPaint)

            semiPaint.textSize = sp(16f)
            semiPaint.color = colors.ink
            drawTextBaselineCentered(canvas, langs[i].second, bRect.right + dp(14f), card.centerY() - dp(10f), semiPaint)
            textPaint.textSize = sp(13f)
            textPaint.color = colors.inkSecondary
            drawTextBaselineCentered(canvas, langs[i].third, bRect.right + dp(14f), card.centerY() + dp(12f), textPaint)
            y = card.bottom + dp(12f)
        }

        // Bottom Next button
        val btnBottom = h - navBottomPx - dp(18f)
        val btnRect = RectF(left, btnBottom - dp(52f), right, btnBottom)
        fillPaint.color = colors.accent
        canvas.drawRoundRect(btnRect, dp(26f), dp(26f), fillPaint)
        semiPaint.textSize = sp(16f)
        semiPaint.color = colors.onAccent
        val nw = semiPaint.measureText(strings.obNext)
        drawTextBaselineCentered(canvas, strings.obNext, btnRect.centerX() - nw * 0.5f, btnRect.centerY(), semiPaint)
    }

    // ── Route Squircles & Micro Vector Icons ─────────────────────────────────────────────

    private fun drawRouteSquircle(canvas: Canvas, code: String, accentColor: Int, x: Float, y: Float, large: Boolean): Float {
        boldPaint.textSize = sp((if (large) 19f else 15.5f) * effScale)
        val hPad = dp(if (large) 13f else 10f)
        val vPad = dp(if (large) 7f else 5f)
        val tw = boldPaint.measureText(code)
        val w = max(tw + hPad * 2f, dp(if (large) 56f else 44f))
        val h = dp(if (large) 38f else 28f)
        val r = dp(if (large) 16f else 12f)
        tmpRect.set(x, y, x + w, y + h)
        fillPaint.shader = null
        fillPaint.color = accentColor
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)
        strokePaint.shader = null
        strokePaint.color = 0x57FFFFFF
        strokePaint.strokeWidth = dp(0.85f)
        canvas.drawRoundRect(tmpRect, r, r, strokePaint)
        boldPaint.color = 0xFFFFFFFF.toInt()
        drawTextBaselineCentered(canvas, code, tmpRect.centerX() - tw * 0.5f, tmpRect.centerY(), boldPaint)
        return tmpRect.right
    }

    private fun drawRouteSquircleFixed(canvas: Canvas, code: String, accentColor: Int, x: Float, y: Float, w: Float, h: Float) {
        boldPaint.textSize = sp(15.5f * effScale)
        val r = dp(12f)
        tmpRect.set(x, y, x + w, y + h)
        fillPaint.shader = null
        fillPaint.color = accentColor
        canvas.drawRoundRect(tmpRect, r, r, fillPaint)
        strokePaint.shader = null
        strokePaint.color = 0x57FFFFFF
        strokePaint.strokeWidth = dp(0.85f)
        canvas.drawRoundRect(tmpRect, r, r, strokePaint)
        boldPaint.color = 0xFFFFFFFF.toInt()
        val clipped = TextUtils.ellipsize(code, boldPaint, w - dp(8f), TextUtils.TruncateAt.END).toString()
        val tw = boldPaint.measureText(clipped)
        drawTextBaselineCentered(canvas, clipped, tmpRect.centerX() - tw * 0.5f, tmpRect.centerY(), boldPaint)
    }

    private enum class IconKind { Bus, Rail, Saved, Search, Nav, Settings, Widget, Refresh, Flip, StopPole, Nearby, Sparkle, Close }

    private fun iconForTab(tabOrd: Int): IconKind = when (tabOrd) {
        BootMeta.TAB_SAVED -> IconKind.Saved
        BootMeta.TAB_MTR -> IconKind.Rail
        BootMeta.TAB_SEARCH -> IconKind.Search
        BootMeta.TAB_NAV -> IconKind.Nav
        else -> IconKind.Bus
    }

    private fun drawIcon(canvas: Canvas, kind: IconKind, cx: Float, cy: Float, sizePx: Float, color: Int) {
        val r = sizePx * 0.42f
        strokePaint.shader = null
        strokePaint.color = color
        strokePaint.strokeWidth = (sizePx * 0.095f).coerceAtLeast(dp(1.3f))
        fillPaint.shader = null
        fillPaint.color = color

        when (kind) {
            IconKind.Bus -> {
                tmpRect2.set(cx - r * 0.85f, cy - r, cx + r * 0.85f, cy + r * 0.72f)
                canvas.drawRoundRect(tmpRect2, r * 0.35f, r * 0.35f, strokePaint)
                canvas.drawLine(tmpRect2.left, cy + r * 0.05f, tmpRect2.right, cy + r * 0.05f, strokePaint)
                canvas.drawCircle(cx - r * 0.42f, cy + r * 0.38f, r * 0.13f, fillPaint)
                canvas.drawCircle(cx + r * 0.42f, cy + r * 0.38f, r * 0.13f, fillPaint)
            }
            IconKind.Rail -> {
                tmpRect2.set(cx - r * 0.78f, cy - r, cx + r * 0.78f, cy + r * 0.62f)
                canvas.drawRoundRect(tmpRect2, r * 0.38f, r * 0.38f, strokePaint)
                canvas.drawLine(tmpRect2.left, cy, tmpRect2.right, cy, strokePaint)
                canvas.drawLine(cx - r * 0.45f, cy + r * 0.65f, cx - r * 0.7f, cy + r, strokePaint)
                canvas.drawLine(cx + r * 0.45f, cy + r * 0.65f, cx + r * 0.7f, cy + r, strokePaint)
            }
            IconKind.Saved -> {
                tmpPath.reset()
                tmpPath.moveTo(cx - r * 0.65f, cy - r * 0.88f)
                tmpPath.lineTo(cx + r * 0.65f, cy - r * 0.88f)
                tmpPath.lineTo(cx + r * 0.65f, cy + r * 0.88f)
                tmpPath.lineTo(cx, cy + r * 0.36f)
                tmpPath.lineTo(cx - r * 0.65f, cy + r * 0.88f)
                tmpPath.close()
                canvas.drawPath(tmpPath, strokePaint)
            }
            IconKind.Search -> {
                val cr = r * 0.68f
                canvas.drawCircle(cx - r * 0.16f, cy - r * 0.16f, cr, strokePaint)
                canvas.drawLine(cx + r * 0.34f, cy + r * 0.34f, cx + r * 0.9f, cy + r * 0.9f, strokePaint)
            }
            IconKind.Nav -> {
                tmpPath.reset()
                tmpPath.moveTo(cx + r * 0.85f, cy - r * 0.85f)
                tmpPath.lineTo(cx + r * 0.18f, cy + r * 0.85f)
                tmpPath.lineTo(cx - r * 0.08f, cy + r * 0.08f)
                tmpPath.lineTo(cx - r * 0.85f, cy - r * 0.18f)
                tmpPath.close()
                canvas.drawPath(tmpPath, strokePaint)
            }
            IconKind.Settings -> {
                canvas.drawCircle(cx, cy, r * 0.42f, strokePaint)
                canvas.drawCircle(cx, cy, r * 0.82f, strokePaint)
            }
            IconKind.Widget -> {
                val g = r * 0.14f
                tmpRect2.set(cx - r, cy - r, cx - g, cy - g)
                canvas.drawRoundRect(tmpRect2, r * 0.25f, r * 0.25f, strokePaint)
                tmpRect2.set(cx + g, cy - r, cx + r, cy - g)
                canvas.drawRoundRect(tmpRect2, r * 0.25f, r * 0.25f, strokePaint)
                tmpRect2.set(cx - r, cy + g, cx - g, cy + r)
                canvas.drawRoundRect(tmpRect2, r * 0.25f, r * 0.25f, strokePaint)
                tmpRect2.set(cx + g, cy + g, cx + r, cy + r)
                canvas.drawRoundRect(tmpRect2, r * 0.25f, r * 0.25f, strokePaint)
            }
            IconKind.Refresh -> {
                tmpRect2.set(cx - r * 0.82f, cy - r * 0.82f, cx + r * 0.82f, cy + r * 0.82f)
                canvas.drawArc(tmpRect2, -35f, 290f, false, strokePaint)
                canvas.drawLine(cx + r * 0.72f, cy - r * 0.88f, cx + r * 0.72f, cy - r * 0.36f, strokePaint)
                canvas.drawLine(cx + r * 0.24f, cy - r * 0.36f, cx + r * 0.72f, cy - r * 0.36f, strokePaint)
            }
            IconKind.Flip -> {
                canvas.drawLine(cx - r * 0.75f, cy - r * 0.32f, cx + r * 0.75f, cy - r * 0.32f, strokePaint)
                canvas.drawLine(cx + r * 0.38f, cy - r * 0.68f, cx + r * 0.75f, cy - r * 0.32f, strokePaint)
                canvas.drawLine(cx + r * 0.75f, cy + r * 0.32f, cx - r * 0.75f, cy + r * 0.32f, strokePaint)
                canvas.drawLine(cx - r * 0.38f, cy + r * 0.68f, cx - r * 0.75f, cy + r * 0.32f, strokePaint)
            }
            IconKind.StopPole -> {
                canvas.drawCircle(cx, cy - r * 0.42f, r * 0.42f, strokePaint)
                canvas.drawLine(cx, cy, cx, cy + r * 0.92f, strokePaint)
            }
            IconKind.Nearby -> {
                canvas.drawCircle(cx, cy, r * 0.28f, fillPaint)
                tmpRect2.set(cx - r * 0.75f, cy - r * 0.75f, cx + r * 0.75f, cy + r * 0.75f)
                canvas.drawArc(tmpRect2, -45f, 90f, false, strokePaint)
                canvas.drawArc(tmpRect2, 135f, 90f, false, strokePaint)
            }
            IconKind.Sparkle -> {
                tmpPath.reset()
                tmpPath.moveTo(cx, cy - r)
                tmpPath.quadTo(cx, cy, cx + r, cy)
                tmpPath.quadTo(cx, cy, cx, cy + r)
                tmpPath.quadTo(cx, cy, cx - r, cy)
                tmpPath.quadTo(cx, cy, cx, cy - r)
                tmpPath.close()
                canvas.drawPath(tmpPath, strokePaint)
            }
            IconKind.Close -> {
                val d = r * 0.68f
                canvas.drawLine(cx - d, cy - d, cx + d, cy + d, strokePaint)
                canvas.drawLine(cx + d, cy - d, cx - d, cy + d, strokePaint)
            }
        }
    }

    // ── Utilities ────────────────────────────────────────────────────────────────────────

    private fun addHit(rect: RectF, action: PendingBootAction) {
        hits.add(HitTarget(RectF(rect), action))
    }

    private fun computeCropMatrix(bmp: Bitmap, vw: Float, vh: Float, out: Matrix) {
        val bw = bmp.width.toFloat().coerceAtLeast(1f)
        val bh = bmp.height.toFloat().coerceAtLeast(1f)
        val scale = max(vw / bw, vh / bh)
        val dx = (vw - bw * scale) * 0.5f
        val dy = (vh - bh * scale) * 0.5f
        out.reset()
        out.setScale(scale, scale)
        out.postTranslate(dx, dy)
    }

    private fun drawTextBaselineCentered(canvas: Canvas, text: String, x: Float, cy: Float, paint: Paint) {
        val fm = paint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, x, baseline, paint)
    }

    private fun dp(v: Float): Float = v * density
    private fun sp(v: Float): Float = v * density * fontScale

    companion object {
        /** Zero-TZDB Hong Kong (UTC+8) HH:mm clock formatter (~0.0005ms). */
        fun formatHkClock(nowMs: Long): String {
            val totalMin = (((nowMs + 28_800_000L) / 60_000L) % 1440L + 1440L) % 1440L
            val hh = (totalMin / 60L).toInt()
            val mm = (totalMin % 60L).toInt()
            return buildString(5) {
                if (hh < 10) append('0')
                append(hh)
                append(':')
                if (mm < 10) append('0')
                append(mm)
            }
        }

        fun formatMetersFast(meters: Int): String {
            if (meters < 1000) return "${meters}m"
            return "${meters / 1000}.${(meters / 100) % 10}km"
        }

        private fun resolveFallbackBarHeight(context: Context, name: String, fallback: Float): Float {
            return try {
                val res = context.resources
                val id = res.getIdentifier(name, "dimen", "android")
                if (id > 0) res.getDimensionPixelSize(id).toFloat() else fallback
            } catch (_: Throwable) {
                fallback
            }
        }
    }
}

private class InstantStrings(private val lang: Int) {
    private fun pick(tc: String, sc: String, en: String): String = when (lang) {
        BootMeta.LANG_HANS -> sc
        BootMeta.LANG_EN -> en
        else -> tc
    }

    val liveNow = pick("剛剛更新", "刚刚更新", "Just now")
    val tabNearby = pick("附近", "附近", "Nearby")
    val nextDeparture = pick("即將進站", "即将进站", "Next departure")
    val upNext = pick("焦點班次", "焦点班次", "Up next")
    val nearbyStops = pick("附近站點", "附近站点", "Nearby stops")
    val railLive = pick("鐵路實時", "铁路实时", "Rail Live")
    val savedPinned = pick("已釘選班次", "已置顶班次", "Pinned")
    val emptySaved = pick("尚未收藏路線", "尚未收藏路线", "No saved routes")
    val searchTitle = pick("快速搜尋", "快速搜索", "Quick Search")
    val searchHint = pick("站或路線", "站或路线", "Stop or route")
    val navTitle = pick("行程規劃", "行程规划", "Trip Planner")
    val settings = pick("設定", "设置", "Settings")
    val widgetShort = pick("組件", "组件", "Widget")
    val obStep1Tag = pick("第 1 步 · 語言", "第 1 步 · 语言", "Step 1 · Language")
    val obLangTitle = pick("選擇你的語言", "选择你的语言", "Choose your language")
    val obLangSub = pick("隨時可在設定頁自由切換", "随时可在设置页自由切换", "You can change this anytime in Settings")
    val obNext = pick("下一步", "下一步", "Next")

    fun tabLabel(tabOrd: Int): String = when (tabOrd) {
        BootMeta.TAB_SAVED -> pick("收藏", "收藏", "Saved")
        BootMeta.TAB_MTR -> pick("鐵路", "铁路", "Rail")
        BootMeta.TAB_SEARCH -> pick("搜索", "搜索", "Search")
        BootMeta.TAB_NAV -> pick("導航", "导航", "Nav")
        else -> pick("巴士", "巴士", "Bus")
    }

    fun nearbyCount(n: Int): String = when (lang) {
        BootMeta.LANG_HANS -> "$n 条路线"
        BootMeta.LANG_EN -> "$n routes"
        else -> "$n 條路線"
    }

    fun stopsCount(n: Int): String = when (lang) {
        BootMeta.LANG_HANS -> "$n 站"
        BootMeta.LANG_EN -> "$n stops"
        else -> "$n 站"
    }

    fun boundTo(dest: String): String = when (lang) {
        BootMeta.LANG_EN -> "To $dest"
        else -> "（往 $dest）"
    }
}
