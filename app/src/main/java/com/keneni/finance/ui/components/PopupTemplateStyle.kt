package com.keneni.finance.ui.components

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keneni.finance.security.PopupTemplate

enum class PopupFieldVariant {
    OUTLINED,
    RECESSED_BORDERLESS,
    BOTTOM_UNDERLINE_ONLY
}

enum class PopupLaterVariant {
    GHOST_OUTLINED,
    BORDERLESS_TEXT,
    FILLED_NEUTRAL
}

/**
 * Single immutable visual token bundle driving all 5 popup templates through one shared composable.
 * Zero business logic lives here.
 */
data class PopupTemplateStyle(
    val template: PopupTemplate,
    val scrimColor: Color,
    val cardShape: Shape,
    val surfaceBrush: Brush,
    val borderBrush: Brush,
    val borderWidth: Dp,
    val shadowElevation: Dp,
    val ambientShadowColor: Color,
    val spotShadowColor: Color,
    val enableWindowBlurBehind: Boolean,

    // Decorative accents
    val showGlassOrbsAndGoldRings: Boolean = false,
    val showGlassInnerBloom: Boolean = false,
    val leftAccentBarColor: Color? = null,
    val diagonalWashAccent: Color? = null,
    val topInnerSheenAlpha: Float = 0f,
    val showCyberInnerHairline: Boolean = false,
    val cyberHairlineColor: Color = Color.Transparent,
    val cyberOuterBloomColor: Color? = null,
    val cyberCornerCutDp: Dp = 0.dp,

    // Typography & hierarchy
    val accent: Color,
    val accentSecondary: Color,
    val accentText: Color,
    val confirmFill: Color,
    val confirmGradient: Brush? = null,
    val confirmTextColor: Color,
    val confirmShape: Shape,
    val confirmBoldMono: Boolean = false,

    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val labelTextColor: Color,
    val amountTextColor: Color,
    val balanceTextColor: Color,
    val labelUppercase: Boolean = false,
    val labelLetterSpacingSp: Float = 0.2f,
    val labelFontFamily: FontFamily = FontFamily.Default,
    val amountFontFamily: FontFamily = FontFamily.Default,
    val amountFontWeight: FontWeight = FontWeight.Light,
    val amountLetterSpacingSp: Float = -0.5f,
    val useTabularNumerals: Boolean = false,

    // Pills & banners
    val pillFill: Color,
    val pillBorder: Color,
    val pillShape: Shape,
    val badgeFill: Color,
    val badgeBorder: Color,
    val testAccent: Color,
    val testFill: Color,
    val testBorder: Color,
    val warningFill: Color,
    val warningBorder: Color,
    val warningText: Color,

    // Input field
    val fieldVariant: PopupFieldVariant = PopupFieldVariant.OUTLINED,
    val fieldFill: Color,
    val fieldUnfocusedBorder: Color,
    val fieldFocusedBorder: Color,
    val fieldShape: Shape,

    // Quick chips & rule toggles
    val chipShape: Shape,
    val chipFill: Color,
    val chipBorder: Color,
    val chipTextColor: Color,
    val chipSelectedFill: Color,
    val chipSelectedBorder: Color,
    val chipSelectedTextColor: Color,

    // Later button
    val laterVariant: PopupLaterVariant = PopupLaterVariant.GHOST_OUTLINED,
    val laterFill: Color,
    val laterBorder: Color,
    val laterTextColor: Color,
    val laterShape: Shape
)

fun resolvePopupTemplateStyle(
    template: PopupTemplate,
    isDarkTheme: Boolean,
    isIncoming: Boolean
): PopupTemplateStyle = when (template) {
    PopupTemplate.GLASS_MORPHISM -> buildGlassMorphismStyle(isIncoming)
    PopupTemplate.HOLO_GRID -> buildHoloGridStyle(isDarkTheme, isIncoming)
    PopupTemplate.AURORA_RIBBON -> buildAuroraRibbonStyle(isDarkTheme, isIncoming)
    PopupTemplate.DAYLIGHT_FROST -> buildDaylightFrostStyle(isDarkTheme, isIncoming)
    PopupTemplate.CYBER_WIRE -> buildCyberWireStyle(isDarkTheme, isIncoming)
}

/**
 * Template 1 (Default): Glass Morphism — always dark frosted translucent glass matching the
 * reference image in both light and dark app themes.
 */
private fun buildGlassMorphismStyle(isIncoming: Boolean): PopupTemplateStyle {
    val accent = if (isIncoming) GlassPopupPalette.Lime else GlassPopupPalette.ExpenseAccent
    val accentSoftFill = if (isIncoming) GlassPopupPalette.LimeSoftFill else GlassPopupPalette.ExpenseSoftFill
    val accentSoftBorder = if (isIncoming) GlassPopupPalette.LimeSoftBorder else GlassPopupPalette.ExpenseSoftBorder
    val pill = RoundedCornerShape(999.dp)

    return PopupTemplateStyle(
        template = PopupTemplate.GLASS_MORPHISM,
        scrimColor = GlassPopupPalette.Scrim,
        cardShape = GlassPopupPalette.CardShape,
        surfaceBrush = Brush.verticalGradient(
            listOf(GlassPopupPalette.GlassSurfaceTop, GlassPopupPalette.GlassSurfaceBottom)
        ),
        borderBrush = Brush.linearGradient(
            listOf(
                GlassPopupPalette.GlassBorderStart,
                GlassPopupPalette.GlassBorderMid,
                GlassPopupPalette.GlassBorderEnd
            )
        ),
        borderWidth = 1.dp,
        shadowElevation = 24.dp,
        ambientShadowColor = GlassPopupPalette.ShadowAmbient,
        spotShadowColor = GlassPopupPalette.ShadowSpot,
        enableWindowBlurBehind = true,
        showGlassOrbsAndGoldRings = true,
        showGlassInnerBloom = true,
        accent = accent,
        accentSecondary = accent,
        accentText = accent,
        confirmFill = GlassPopupPalette.Lime,
        confirmTextColor = GlassPopupPalette.LimeTextOnSolid,
        confirmShape = pill,
        textPrimary = GlassPopupPalette.TextPrimary,
        textSecondary = GlassPopupPalette.TextSecondary,
        textMuted = GlassPopupPalette.TextMuted,
        labelTextColor = GlassPopupPalette.TextSecondary,
        amountTextColor = GlassPopupPalette.TextPrimary,
        balanceTextColor = GlassPopupPalette.TextSecondary,
        amountFontWeight = FontWeight.Light,
        amountLetterSpacingSp = -0.5f,
        pillFill = GlassPopupPalette.PillFill,
        pillBorder = GlassPopupPalette.PillBorder,
        pillShape = pill,
        badgeFill = accentSoftFill,
        badgeBorder = accentSoftBorder,
        testAccent = GlassPopupPalette.TestAccent,
        testFill = GlassPopupPalette.TestFill,
        testBorder = GlassPopupPalette.TestBorder,
        warningFill = GlassPopupPalette.ExpenseSoftFill,
        warningBorder = GlassPopupPalette.ExpenseSoftBorder,
        warningText = GlassPopupPalette.WarningText,
        fieldVariant = PopupFieldVariant.OUTLINED,
        fieldFill = GlassPopupPalette.InputFill,
        fieldUnfocusedBorder = GlassPopupPalette.InputBorder,
        fieldFocusedBorder = GlassPopupPalette.Lime,
        fieldShape = RoundedCornerShape(16.dp),
        chipShape = pill,
        chipFill = GlassPopupPalette.PillFill,
        chipBorder = GlassPopupPalette.PillBorder,
        chipTextColor = GlassPopupPalette.TextSecondary,
        chipSelectedFill = GlassPopupPalette.LimeSoftFill,
        chipSelectedBorder = GlassPopupPalette.LimeSoftBorder,
        chipSelectedTextColor = GlassPopupPalette.Lime,
        laterVariant = PopupLaterVariant.GHOST_OUTLINED,
        laterFill = Color.Transparent,
        laterBorder = GlassPopupPalette.PillBorder,
        laterTextColor = GlassPopupPalette.TextPrimary,
        laterShape = pill
    )
}

/**
 * Template 2: Holo-Grid — crisp neo-HUD telemetry card with 3dp left accent bar, 12dp corners,
 * 8% diagonal accent wash, monospace tabular numerals, and uppercase letterspaced labels.
 */
private fun buildHoloGridStyle(isDark: Boolean, isIncoming: Boolean): PopupTemplateStyle {
    val accent = when {
        isIncoming && isDark -> Color(0xFF00E676)
        isIncoming -> Color(0xFF059669)
        isDark -> Color(0xFFFF4D4D)
        else -> Color(0xFFDC2626)
    }
    val surface = if (isDark) Color(0xF00A0F14) else Color(0xF5F8FAFC)
    val border = if (isDark) Color(0xFF24303C) else Color(0xFFCBD5E1)
    val label = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    val amount = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val balance = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
    val warning = Color(0xFFF59E0B)
    val warningText = if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
    val fieldBg = if (isDark) Color(0xFF121A23) else Color(0xFFFFFFFF)
    val confirmText = if (isDark && isIncoming) Color(0xFF04140B) else Color.White
    val pill = RoundedCornerShape(999.dp)

    return PopupTemplateStyle(
        template = PopupTemplate.HOLO_GRID,
        scrimColor = if (isDark) Color(0x59000000) else Color(0x330F172A),
        cardShape = RoundedCornerShape(12.dp),
        surfaceBrush = Brush.verticalGradient(listOf(surface, surface)),
        borderBrush = Brush.linearGradient(listOf(border, border)),
        borderWidth = 1.dp,
        shadowElevation = 14.dp,
        ambientShadowColor = Color(0x66000000),
        spotShadowColor = accent.copy(alpha = 0.22f),
        enableWindowBlurBehind = false,
        leftAccentBarColor = accent,
        diagonalWashAccent = accent.copy(alpha = 0.08f),
        accent = accent,
        accentSecondary = accent,
        accentText = accent,
        confirmFill = accent,
        confirmTextColor = confirmText,
        confirmShape = pill,
        textPrimary = amount,
        textSecondary = balance,
        textMuted = label,
        labelTextColor = label,
        amountTextColor = amount,
        balanceTextColor = balance,
        labelUppercase = true,
        labelLetterSpacingSp = 0.9f,
        labelFontFamily = FontFamily.Monospace,
        amountFontFamily = FontFamily.Monospace,
        amountFontWeight = FontWeight.SemiBold,
        amountLetterSpacingSp = -0.3f,
        useTabularNumerals = true,
        pillFill = if (isDark) Color(0x14FFFFFF) else Color(0x0D0F172A),
        pillBorder = border,
        pillShape = RoundedCornerShape(6.dp),
        badgeFill = accent.copy(alpha = 0.14f),
        badgeBorder = accent.copy(alpha = 0.55f),
        testAccent = warningText,
        testFill = warning.copy(alpha = 0.16f),
        testBorder = warning.copy(alpha = 0.55f),
        warningFill = warning.copy(alpha = 0.12f),
        warningBorder = warning.copy(alpha = 0.55f),
        warningText = warningText,
        fieldVariant = PopupFieldVariant.OUTLINED,
        fieldFill = fieldBg,
        fieldUnfocusedBorder = border,
        fieldFocusedBorder = accent,
        fieldShape = RoundedCornerShape(8.dp),
        chipShape = RoundedCornerShape(6.dp),
        chipFill = Color.Transparent,
        chipBorder = border,
        chipTextColor = balance,
        chipSelectedFill = accent.copy(alpha = 0.18f),
        chipSelectedBorder = accent,
        chipSelectedTextColor = accent,
        laterVariant = PopupLaterVariant.GHOST_OUTLINED,
        laterFill = Color.Transparent,
        laterBorder = border,
        laterTextColor = balance,
        laterShape = pill
    )
}

/**
 * Template 3: Aurora Ribbon — luminous gradient border (emerald->teal income, vermilion->rose expense),
 * matte 98% surface, 28dp squircle corners, recessed borderless input, and gradient Confirm pill.
 */
private fun buildAuroraRibbonStyle(isDark: Boolean, isIncoming: Boolean): PopupTemplateStyle {
    val accent = if (isIncoming) Color(0xFF10B981) else Color(0xFFF97316)
    val accentSecondary = if (isIncoming) Color(0xFF14B8A6) else Color(0xFFF43F5E)
    val surface = if (isDark) Color(0xFA16161E) else Color(0xFAFFFFFF)
    val amount = if (isDark) Color(0xFFFFFFFF) else Color(0xFF09090B)
    val muted = if (isDark) Color(0xFFA1A1AA) else Color(0xFF52525B)
    val tonal = if (isDark) Color(0xFF272736) else Color(0xFFF4F4F5)
    val fieldBg = if (isDark) Color(0xFF22222E) else Color(0xFFF4F4F5)
    val warningBase = Color(0xFFEF4444)
    val warningText = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
    val pill = RoundedCornerShape(999.dp)

    return PopupTemplateStyle(
        template = PopupTemplate.AURORA_RIBBON,
        scrimColor = if (isDark) Color(0x47000000) else Color(0x1F1E1B4B),
        cardShape = RoundedCornerShape(28.dp),
        surfaceBrush = Brush.verticalGradient(listOf(surface, surface)),
        borderBrush = Brush.sweepGradient(
            listOf(accent, accentSecondary, accent.copy(alpha = 0.72f), accentSecondary, accent)
        ),
        borderWidth = 1.5.dp,
        shadowElevation = 20.dp,
        ambientShadowColor = accent.copy(alpha = 0.40f),
        spotShadowColor = accentSecondary.copy(alpha = 0.40f),
        enableWindowBlurBehind = false,
        accent = accent,
        accentSecondary = accentSecondary,
        accentText = accent,
        confirmFill = accent,
        confirmGradient = Brush.horizontalGradient(listOf(accent, accentSecondary)),
        confirmTextColor = Color.White,
        confirmShape = pill,
        textPrimary = amount,
        textSecondary = muted,
        textMuted = muted.copy(alpha = 0.78f),
        labelTextColor = muted,
        amountTextColor = amount,
        balanceTextColor = muted,
        amountFontWeight = FontWeight.Medium,
        amountLetterSpacingSp = -0.8f,
        pillFill = tonal,
        pillBorder = Color.Transparent,
        pillShape = pill,
        badgeFill = accent.copy(alpha = 0.14f),
        badgeBorder = accentSecondary.copy(alpha = 0.45f),
        testAccent = warningText,
        testFill = Color(0x1AF59E0B),
        testBorder = Color(0x55F59E0B),
        warningFill = warningBase.copy(alpha = 0.10f),
        warningBorder = warningBase.copy(alpha = 0.25f),
        warningText = warningText,
        fieldVariant = PopupFieldVariant.RECESSED_BORDERLESS,
        fieldFill = fieldBg,
        fieldUnfocusedBorder = Color.Transparent,
        fieldFocusedBorder = accent,
        fieldShape = RoundedCornerShape(16.dp),
        chipShape = pill,
        chipFill = tonal,
        chipBorder = Color.Transparent,
        chipTextColor = if (isDark) Color(0xFFE4E4E7) else Color(0xFF27272A),
        chipSelectedFill = accent,
        chipSelectedBorder = accent,
        chipSelectedTextColor = Color.White,
        laterVariant = PopupLaterVariant.BORDERLESS_TEXT,
        laterFill = Color.Transparent,
        laterBorder = Color.Transparent,
        laterTextColor = muted,
        laterShape = pill
    )
}

/**
 * Template 4: Daylight Frost — minimal white/ceramic frosted glass for daytime with vertical
 * gradient border, top inner sheen, soft neutral shadow, and calm mint-jade / terracotta accents.
 */
private fun buildDaylightFrostStyle(isDark: Boolean, isIncoming: Boolean): PopupTemplateStyle {
    val accent = when {
        isIncoming && isDark -> Color(0xFF34D399)
        isIncoming -> Color(0xFF059669)
        isDark -> Color(0xFFFB923C)
        else -> Color(0xFFEA580C)
    }
    // Keep Confirm pill text crisp white by using the rich jade/terracotta tone for the solid fill
    val confirmFill = if (isIncoming) Color(0xFF059669) else Color(0xFFEA580C)
    val surface = if (isDark) Color(0xE61E242B) else Color(0xE0FFFFFF)
    val borderBrush = if (isDark) {
        Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x33000000)))
    } else {
        Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0x80CBD5E1)))
    }
    val amount = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val muted = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val warningColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
    val fieldBg = if (isDark) Color(0x990F172A) else Color(0xCCF1F5F9)
    val subtleBorder = if (isDark) Color(0xFF334155) else Color(0xFFCBD5E1)
    val chipBg = if (isDark) Color(0xFF27303A) else Color(0xFFFFFFFF)
    val laterBg = if (isDark) Color(0xFF334155) else Color(0xFFF1F5F9)
    val pill = RoundedCornerShape(999.dp)

    return PopupTemplateStyle(
        template = PopupTemplate.DAYLIGHT_FROST,
        scrimColor = if (isDark) Color(0x4D000000) else Color(0x4DE2E8F0),
        cardShape = RoundedCornerShape(20.dp),
        surfaceBrush = Brush.verticalGradient(listOf(surface, surface)),
        borderBrush = borderBrush,
        borderWidth = 1.dp,
        shadowElevation = 8.dp,
        ambientShadowColor = Color(0x280F172A),
        spotShadowColor = Color(0x280F172A),
        enableWindowBlurBehind = true,
        topInnerSheenAlpha = if (isDark) 0.14f else 0.35f,
        accent = accent,
        accentSecondary = accent,
        accentText = accent,
        confirmFill = confirmFill,
        confirmTextColor = Color.White,
        confirmShape = pill,
        textPrimary = amount,
        textSecondary = muted,
        textMuted = muted.copy(alpha = 0.85f),
        labelTextColor = muted,
        amountTextColor = amount,
        balanceTextColor = muted,
        amountFontWeight = FontWeight.SemiBold,
        amountLetterSpacingSp = -0.4f,
        pillFill = chipBg,
        pillBorder = subtleBorder.copy(alpha = 0.7f),
        pillShape = pill,
        badgeFill = accent.copy(alpha = 0.14f),
        badgeBorder = accent.copy(alpha = 0.35f),
        testAccent = warningColor,
        testFill = warningColor.copy(alpha = 0.12f),
        testBorder = warningColor.copy(alpha = 0.35f),
        warningFill = warningColor.copy(alpha = 0.12f),
        warningBorder = warningColor.copy(alpha = 0.40f),
        warningText = warningColor,
        fieldVariant = PopupFieldVariant.OUTLINED,
        fieldFill = fieldBg,
        fieldUnfocusedBorder = subtleBorder,
        fieldFocusedBorder = accent,
        fieldShape = RoundedCornerShape(12.dp),
        chipShape = pill,
        chipFill = chipBg,
        chipBorder = subtleBorder.copy(alpha = 0.8f),
        chipTextColor = if (isDark) Color(0xFFE2E8F0) else Color(0xFF334155),
        chipSelectedFill = accent.copy(alpha = 0.14f),
        chipSelectedBorder = accent.copy(alpha = 0.55f),
        chipSelectedTextColor = accent,
        laterVariant = PopupLaterVariant.FILLED_NEUTRAL,
        laterFill = laterBg,
        laterBorder = Color.Transparent,
        laterTextColor = if (isDark) Color(0xFFF1F5F9) else Color(0xFF334155),
        laterShape = pill
    )
}

/**
 * Template 5: Cyber Wire — neon-outline terminal with 2dp solid neon CutCornerShape(10dp) border,
 * inner 0.5dp hairline inset 3dp at 30%, outer neon bloom, underline-only input, and chamfered CTAs.
 */
private fun buildCyberWireStyle(isDark: Boolean, isIncoming: Boolean): PopupTemplateStyle {
    val neon = when {
        isIncoming && isDark -> Color(0xFF39FF14)
        isIncoming -> Color(0xFF16A34A)
        isDark -> Color(0xFFFF0055)
        else -> Color(0xFFE11D48)
    }
    // Slightly toned-down text variant on light background for crisp readability
    val readableAccentText = when {
        isIncoming && !isDark -> Color(0xFF15803D)
        !isIncoming && !isDark -> Color(0xFFBE123C)
        else -> neon
    }
    val surface = if (isDark) Color(0xF2050508) else Color(0xF7F4F4F8)
    val amount = if (isDark) Color(0xFFFFFFFF) else Color(0xFF050508)
    val balance = if (isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563)
    val warning = if (isDark) Color(0xFFFACC15) else Color(0xFFA16207)
    val neutralBorder = if (isDark) Color(0xFF4B5563) else Color(0xFF9CA3AF)
    val confirmText = if (isIncoming && isDark) Color(0xFF050508) else Color.White
    val chipSelectedText = confirmText

    return PopupTemplateStyle(
        template = PopupTemplate.CYBER_WIRE,
        scrimColor = if (isDark) Color(0x8C000000) else Color(0x400A0A12),
        cardShape = CutCornerShape(10.dp),
        surfaceBrush = Brush.verticalGradient(listOf(surface, surface)),
        borderBrush = Brush.linearGradient(listOf(neon, neon)),
        borderWidth = 2.dp,
        shadowElevation = 18.dp,
        ambientShadowColor = neon.copy(alpha = 0.35f),
        spotShadowColor = neon.copy(alpha = 0.35f),
        enableWindowBlurBehind = false,
        showCyberInnerHairline = true,
        cyberHairlineColor = neon.copy(alpha = 0.30f),
        cyberOuterBloomColor = neon.copy(alpha = 0.35f),
        cyberCornerCutDp = 10.dp,
        accent = neon,
        accentSecondary = neon,
        accentText = readableAccentText,
        confirmFill = neon,
        confirmTextColor = confirmText,
        confirmShape = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
        confirmBoldMono = true,
        textPrimary = amount,
        textSecondary = balance,
        textMuted = balance.copy(alpha = 0.8f),
        labelTextColor = readableAccentText.copy(alpha = 0.90f),
        amountTextColor = amount,
        balanceTextColor = balance,
        labelUppercase = true,
        labelLetterSpacingSp = 1.0f,
        labelFontFamily = FontFamily.Monospace,
        amountFontFamily = FontFamily.Monospace,
        amountFontWeight = FontWeight.Bold,
        amountLetterSpacingSp = -0.2f,
        useTabularNumerals = true,
        pillFill = Color.Transparent,
        pillBorder = neon.copy(alpha = 0.45f),
        pillShape = CutCornerShape(6.dp),
        badgeFill = neon.copy(alpha = 0.16f),
        badgeBorder = neon.copy(alpha = 0.70f),
        testAccent = warning,
        testFill = warning.copy(alpha = 0.12f),
        testBorder = warning.copy(alpha = 0.60f),
        warningFill = warning.copy(alpha = 0.12f),
        warningBorder = warning.copy(alpha = 0.65f),
        warningText = warning,
        fieldVariant = PopupFieldVariant.BOTTOM_UNDERLINE_ONLY,
        fieldFill = Color.Transparent,
        fieldUnfocusedBorder = neutralBorder,
        fieldFocusedBorder = neon,
        fieldShape = RoundedCornerShape(0.dp),
        chipShape = CutCornerShape(6.dp),
        chipFill = Color.Transparent,
        chipBorder = neon.copy(alpha = 0.40f),
        chipTextColor = readableAccentText,
        chipSelectedFill = neon,
        chipSelectedBorder = neon,
        chipSelectedTextColor = chipSelectedText,
        laterVariant = PopupLaterVariant.GHOST_OUTLINED,
        laterFill = Color.Transparent,
        laterBorder = neutralBorder,
        laterTextColor = balance,
        laterShape = CutCornerShape(6.dp)
    )
}
