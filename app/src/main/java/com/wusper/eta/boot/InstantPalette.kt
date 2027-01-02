package com.wusper.eta.boot

import android.content.Context
import android.os.Build

/**
 * Pure primitive ARGB color resolver matching [com.wusper.eta.ui.Ink],
 * [com.wusper.eta.ui.LiquidGlassPalettes], and [com.wusper.eta.ui.SpatialTheme]
 * with ZERO Jetpack Compose class loading.
 */
data class InstantColors(
    val isDark: Boolean,
    val isGlass: Boolean,
    val stage: Int,
    val paper: Int,
    val ink: Int,
    val inkSecondary: Int,
    val accent: Int,
    val onAccent: Int,
    val accentSoft: Int,
    val cardBg: Int,
    val chromeBg: Int,
    val wellBg: Int,
    val line: Int,
    val rimLight: Int,
    val barBg: Int,
    val barInk: Int,
    val liveGreen: Int,
    val gridLine: Int,
    val lineWidthDp: Float,
    val cardRadiusDp: Float,
)

object InstantPalette {
    fun stageColor(context: Context, meta: BootMeta, nightMode: Boolean, barDark: Boolean): Int {
        if (meta.isLiquidGlass) {
            return if (barDark) 0xFF0E1016.toInt() else 0xFFECECEE.toInt()
        }
        if (meta.isEditorialPaper && meta.colorThemeOrd == BootMeta.THEME_MONO) {
            return if (nightMode) 0xFF151412.toInt() else 0xFFF7F3EB.toInt()
        }
        if (meta.uiReorg && !meta.isStandard) {
            return if (barDark) 0xFF0A0C12.toInt() else 0xFFF2F4F8.toInt()
        }
        return resolve(context, meta, nightMode, barDark).paper
    }

    fun resolve(context: Context, meta: BootMeta, nightMode: Boolean, barDark: Boolean): InstantColors {
        val isGlass = meta.isLiquidGlass
        val dark = if (isGlass) barDark else nightMode

        if (isGlass) {
            return if (dark) {
                InstantColors(
                    isDark = true,
                    isGlass = true,
                    stage = 0xFF0E1016.toInt(),
                    paper = 0xFF0E1016.toInt(),
                    ink = 0xFFF8FAFC.toInt(),
                    inkSecondary = 0xFFC6CEDB.toInt(),
                    accent = 0xFF0A84FF.toInt(),
                    onAccent = 0xFFFFFFFF.toInt(),
                    accentSoft = 0x3860A5FA,
                    cardBg = 0x78141822,
                    chromeBg = 0x80141822.toInt(),
                    wellBg = 0x2BFFFFFF,
                    line = 0x3DFFFFFF,
                    rimLight = 0x4DFFFFFF,
                    barBg = 0x78141822,
                    barInk = 0xFFF8FAFC.toInt(),
                    liveGreen = 0xFF34D399.toInt(),
                    gridLine = 0x16FFFFFF,
                    lineWidthDp = 0.85f,
                    cardRadiusDp = 26f,
                )
            } else {
                InstantColors(
                    isDark = false,
                    isGlass = true,
                    stage = 0xFFECECEE.toInt(),
                    paper = 0xFFECECEE.toInt(),
                    ink = 0xFF0A0D14.toInt(),
                    inkSecondary = 0xFF2F3744.toInt(),
                    accent = 0xFF0A6CFF.toInt(),
                    onAccent = 0xFFFFFFFF.toInt(),
                    accentSoft = 0x240066FF,
                    cardBg = 0x99FFFFFF.toInt(),
                    chromeBg = 0xA8FFFFFF.toInt(),
                    wellBg = 0x52FFFFFF,
                    line = 0x66FFFFFF,
                    rimLight = 0x80FFFFFF.toInt(),
                    barBg = 0x99FFFFFF.toInt(),
                    barInk = 0xFF0A0D14.toInt(),
                    liveGreen = 0xFF059669.toInt(),
                    gridLine = 0x14000000,
                    lineWidthDp = 0.85f,
                    cardRadiusDp = 26f,
                )
            }
        }

        if (meta.isEditorialPaper && meta.colorThemeOrd == BootMeta.THEME_MONO) {
            return if (dark) {
                InstantColors(
                    isDark = true,
                    isGlass = false,
                    stage = 0xFF151412.toInt(),
                    paper = 0xFF151412.toInt(),
                    ink = 0xFFEFEAE0.toInt(),
                    inkSecondary = if (meta.highContrast) 0xFFEFEAE0.toInt() else 0xFFA8A092.toInt(),
                    accent = 0xFFD87A6A.toInt(),
                    onAccent = 0xFF151412.toInt(),
                    accentSoft = 0xFF2B2420.toInt(),
                    cardBg = 0xFF201E1B.toInt(),
                    chromeBg = 0xFF1C1A17.toInt(),
                    wellBg = 0xFF2A2723.toInt(),
                    line = if (meta.highContrast) 0xFFEFEAE0.toInt() else 0xFF3A352E.toInt(),
                    rimLight = 0xFF3A352E.toInt(),
                    barBg = 0xFF1A1815.toInt(),
                    barInk = 0xFFEFEAE0.toInt(),
                    liveGreen = 0xFF5FA681.toInt(),
                    gridLine = 0x00000000,
                    lineWidthDp = if (meta.highContrast) 1.75f else 1f,
                    cardRadiusDp = 8f,
                )
            } else {
                InstantColors(
                    isDark = false,
                    isGlass = false,
                    stage = 0xFFF7F3EB.toInt(),
                    paper = 0xFFF7F3EB.toInt(),
                    ink = 0xFF191714.toInt(),
                    inkSecondary = if (meta.highContrast) 0xFF191714.toInt() else 0xFF635B4E.toInt(),
                    accent = 0xFFB83B2A.toInt(),
                    onAccent = 0xFFFDFBF6.toInt(),
                    accentSoft = 0xFFECE2D4.toInt(),
                    cardBg = 0xFFFDFBF6.toInt(),
                    chromeBg = 0xFFF3ECE0.toInt(),
                    wellBg = 0xFFEAE2D3.toInt(),
                    line = if (meta.highContrast) 0xFF191714.toInt() else 0xFFD4C9B6.toInt(),
                    rimLight = 0xFFD4C9B6.toInt(),
                    barBg = 0xFFF3ECE0.toInt(),
                    barInk = 0xFF191714.toInt(),
                    liveGreen = 0xFF1F6F50.toInt(),
                    gridLine = 0x00000000,
                    lineWidthDp = if (meta.highContrast) 1.75f else 1f,
                    cardRadiusDp = 8f,
                )
            }
        }

        if (meta.uiReorg) {
            return if (dark) {
                InstantColors(
                    isDark = true,
                    isGlass = false,
                    stage = 0xFF0A0C12.toInt(),
                    paper = 0xFF0A0C12.toInt(),
                    ink = 0xFFF8FAFC.toInt(),
                    inkSecondary = 0xFFA7B3C7.toInt(),
                    accent = 0xFF0A84FF.toInt(),
                    onAccent = 0xFFFFFFFF.toInt(),
                    accentSoft = 0x2E0A84FF,
                    cardBg = 0xD9161B26.toInt(),
                    chromeBg = 0xEB1A202E.toInt(),
                    wellBg = 0x24FFFFFF,
                    line = 0x1EFFFFFF,
                    rimLight = 0x2EFFFFFF,
                    barBg = 0xEB1A202E.toInt(),
                    barInk = 0xFFF8FAFC.toInt(),
                    liveGreen = 0xFF34D399.toInt(),
                    gridLine = 0x14FFFFFF,
                    lineWidthDp = 0.85f,
                    cardRadiusDp = 28f,
                )
            } else {
                InstantColors(
                    isDark = false,
                    isGlass = false,
                    stage = 0xFFF2F4F8.toInt(),
                    paper = 0xFFF2F4F8.toInt(),
                    ink = 0xFF0A0D14.toInt(),
                    inkSecondary = 0xFF596579.toInt(),
                    accent = 0xFF007AFF.toInt(),
                    onAccent = 0xFFFFFFFF.toInt(),
                    accentSoft = 0x1C007AFF,
                    cardBg = 0xF2FFFFFF.toInt(),
                    chromeBg = 0xF5FFFFFF.toInt(),
                    wellBg = 0x120A0D14,
                    line = 0x160A0D14,
                    rimLight = 0xCCFFFFFF.toInt(),
                    barBg = 0xF5FFFFFF.toInt(),
                    barInk = 0xFF0A0D14.toInt(),
                    liveGreen = 0xFF059669.toInt(),
                    gridLine = 0x14000000,
                    lineWidthDp = 0.85f,
                    cardRadiusDp = 28f,
                )
            }
        }

        // Material 3 dynamic palette approximation on Android 12+ when Material + Mono
        if (meta.isMaterial && meta.colorThemeOrd == BootMeta.THEME_MONO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val paper = context.getColor(
                if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10,
            )
            val ink = context.getColor(
                if (dark) android.R.color.system_neutral1_100 else android.R.color.system_neutral1_900,
            )
            val mute = context.getColor(
                if (dark) android.R.color.system_neutral2_300 else android.R.color.system_neutral2_700,
            )
            val accent = context.getColor(
                if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600,
            )
            val onAccent = context.getColor(
                if (dark) android.R.color.system_accent1_800 else android.R.color.system_neutral1_0,
            )
            val card = context.getColor(
                if (dark) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_50,
            )
            val accentSoft = context.getColor(
                if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_100,
            )
            return InstantColors(
                isDark = dark,
                isGlass = false,
                stage = paper,
                paper = paper,
                ink = ink,
                inkSecondary = mute,
                accent = accent,
                onAccent = onAccent,
                accentSoft = accentSoft,
                cardBg = card,
                chromeBg = card,
                wellBg = accentSoft,
                line = 0x00000000,
                rimLight = 0x00000000,
                barBg = card,
                barInk = mute,
                liveGreen = if (dark) 0xFF34D399.toInt() else 0xFF059669.toInt(),
                gridLine = 0x00000000,
                lineWidthDp = 0f,
                cardRadiusDp = 20f,
            )
        }

        val paper: Int
        val ink: Int
        val accent: Int
        val onAccent: Int
        val accentSoft: Int
        val muteBase: Int
        val lineBase: Int
        val wash: Int
        val bar: Int
        val barInk: Int

        when (meta.colorThemeOrd) {
            BootMeta.THEME_YELLOW_PURPLE -> {
                paper = if (dark) 0xFF150E24.toInt() else 0xFFFFFDF5.toInt()
                ink = if (dark) 0xFFFFD54F.toInt() else 0xFF32185E.toInt()
                accent = if (dark) 0xFFFFD54F.toInt() else 0xFF5623A8.toInt()
                onAccent = if (dark) 0xFF1A0F2E.toInt() else 0xFFFFF5CC.toInt()
                accentSoft = if (dark) 0xFF382661.toInt() else 0xFFFFF0B8.toInt()
                muteBase = if (dark) 0xFFBBA8DC.toInt() else 0xFF745B98.toInt()
                lineBase = if (dark) 0xFF352659.toInt() else 0xFFECDFB8.toInt()
                wash = if (dark) 0xFF211738.toInt() else 0xFFFFF5D1.toInt()
                bar = if (dark) 0xFF1C1330.toInt() else 0xFFFFF8DF.toInt()
                barInk = if (dark) 0xFFFFD54F.toInt() else 0xFF4A1F8A.toInt()
            }
            BootMeta.THEME_GOOGLE_AI -> {
                paper = if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                ink = if (dark) 0xFFF2F3F5.toInt() else 0xFF1F1F1F.toInt()
                accent = if (dark) 0xFFB8D2FF.toInt() else 0xFF0A4B78.toInt()
                onAccent = if (dark) 0xFF07152E.toInt() else 0xFFFFFFFF.toInt()
                accentSoft = if (dark) 0xFF192967.toInt() else 0xFFDBF1FF.toInt()
                muteBase = if (dark) 0xFF9CA3AF.toInt() else 0xFF5F6368.toInt()
                lineBase = if (dark) 0x12FFFFFF else 0x0D1F1F1F
                wash = if (dark) 0xFF0E0F12.toInt() else 0xFFF7F8FA.toInt()
                bar = if (dark) 0xEB111318.toInt() else 0xF5FFFFFF.toInt()
                barInk = if (dark) 0xFFB8D2FF.toInt() else 0xFF0A4B78.toInt()
            }
            BootMeta.THEME_DREAMY_VIOLET -> {
                paper = if (dark) 0xFF111326.toInt() else 0xFFF7F6FF.toInt()
                ink = if (dark) 0xFFE6E8FF.toInt() else 0xFF272A57.toInt()
                accent = if (dark) 0xFF969FFF.toInt() else 0xFF5B66E0.toInt()
                onAccent = if (dark) 0xFF10132A.toInt() else 0xFFFFFFFF.toInt()
                accentSoft = if (dark) 0xFF2A2F5C.toInt() else 0xFFE2E5FF.toInt()
                muteBase = if (dark) 0xFF9CA3D4.toInt() else 0xFF686EA3.toInt()
                lineBase = if (dark) 0xFF292D52.toInt() else 0xFFDCDCF7.toInt()
                wash = if (dark) 0xFF1A1D38.toInt() else 0xFFEEF0FF.toInt()
                bar = if (dark) 0xFF161933.toInt() else 0xFFF0F2FF.toInt()
                barInk = if (dark) 0xFFB5BCFF.toInt() else 0xFF474FA8.toInt()
            }
            else -> {
                paper = if (dark) 0xFF0A0A0B.toInt() else 0xFFFFFFFF.toInt()
                ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF0A0A0B.toInt()
                accent = ink
                onAccent = paper
                accentSoft = if (dark) 0xFF222228.toInt() else 0xFFECECF1.toInt()
                muteBase = if (dark) 0xFF9A9AA1.toInt() else 0xFF6B6B72.toInt()
                lineBase = if (dark) 0xFF26262A.toInt() else 0xFFE5E5EA.toInt()
                wash = if (dark) 0xFF16161A.toInt() else if (meta.isFrameless || meta.isMaterial) 0xFFF3F3F7.toInt() else 0xFFF6F6F8.toInt()
                bar = if (dark) 0xFF131316.toInt() else if (meta.isMaterial) 0xFFF3F3F7.toInt() else 0xFFFFFFFF.toInt()
                barInk = ink
            }
        }

        val mute = if (meta.highContrast || meta.isElder) withAlpha(ink, 0.82f) else muteBase
        val line = when {
            meta.highContrast -> ink
            meta.isFrameless || meta.isMaterial -> 0x00000000
            else -> lineBase
        }
        val lineWidth = when {
            meta.highContrast -> 1.75f
            meta.isFrameless || meta.isMaterial -> 0f
            meta.isElder -> 1.5f
            else -> 1f
        }
        val cardRadius = when {
            meta.colorThemeOrd == BootMeta.THEME_GOOGLE_AI && !meta.isElder -> 24f
            meta.isFrameless || meta.isMaterial -> 20f
            meta.isElder -> 16f
            else -> 18f
        }
        val cardBg = if (meta.isFrameless) 0x00000000 else wash
        val wellBg = if (dark) 0xFF212127.toInt() else 0xFFECECF1.toInt()

        return InstantColors(
            isDark = dark,
            isGlass = false,
            stage = paper,
            paper = paper,
            ink = ink,
            inkSecondary = mute,
            accent = accent,
            onAccent = onAccent,
            accentSoft = accentSoft,
            cardBg = cardBg,
            chromeBg = bar,
            wellBg = wellBg,
            line = line,
            rimLight = line,
            barBg = bar,
            barInk = barInk,
            liveGreen = if (dark) 0xFF34D399.toInt() else 0xFF059669.toInt(),
            gridLine = 0x00000000,
            lineWidthDp = lineWidth,
            cardRadiusDp = cardRadius,
        )
    }

    fun operatorColor(co: String, fallback: Int): Int = when (co.uppercase()) {
        "KMB" -> 0xFFD92B2B.toInt()
        "CTB", "NWFB" -> 0xFFD88C00.toInt()
        "GMB" -> 0xFF0E9F6E.toInt()
        "LRT" -> 0xFFC59300.toInt()
        "MTR" -> 0xFFAF272F.toInt()
        else -> fallback
    }

    fun mtrLineColor(code: String): Int {
        com.wusper.eta.data.mainlandMetroLineColorInt(code)?.let { return it }
        return when (code.uppercase()) {
            "TWL" -> 0xFFE2231A.toInt()
            "ISL" -> 0xFF0071CE.toInt()
            "KTL" -> 0xFF00AB4E.toInt()
            "TML" -> 0xFF9A3B26.toInt()
            "EAL" -> 0xFF53B7E8.toInt()
            "TCL" -> 0xFFF7943E.toInt()
            "AEL" -> 0xFF00888A.toInt()
            "SIL" -> 0xFFB5BE00.toInt()
            "TKL" -> 0xFF7D499D.toInt()
            "DRL" -> 0xFFF173AC.toInt()
            "HSR" -> 0xFFD97706.toInt()
            "LRT" -> 0xFFC59300.toInt()
            else -> when {
                code.startsWith("SZM:", ignoreCase = true) -> 0xFF007D53.toInt()
                code.startsWith("GZM:", ignoreCase = true) -> 0xFFB91C2E.toInt()
                else -> 0xFF007AFF.toInt()
            }
        }
    }

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (a shl 24) or (color and 0x00FFFFFF)
    }
}
