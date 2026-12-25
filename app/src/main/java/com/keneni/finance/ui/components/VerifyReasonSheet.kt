package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.VerifyReasonQueueEntity
import com.keneni.finance.security.PopupTemplate
import com.keneni.finance.sms.ReasonPatternLearner
import com.keneni.finance.ui.util.AccountBalanceCalculator
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalV114Strings
import com.keneni.finance.ui.util.LocalV117Strings
import com.keneni.finance.ui.util.V117Localization

/**
 * Shared dark glass-morphism palette for Template 1 (Glass Morphism, Default).
 * Intentionally always dark glass in both light and dark app themes.
 */
object GlassPopupPalette {
    val Scrim = Color(0x660A0B14)
    val CardShape = RoundedCornerShape(28.dp)
    val GlassSurfaceTop = Color(0xD9121526)
    val GlassSurfaceBottom = Color(0xCC0A0C18)
    val GlassBorderStart = Color(0x54FFFFFF)
    val GlassBorderMid = Color(0x1EFFFFFF)
    val GlassBorderEnd = Color(0x3DFFFFFF)
    val PillFill = Color(0x1AFFFFFF)
    val PillBorder = Color(0x33FFFFFF)
    val InputFill = Color(0x14FFFFFF)
    val InputBorder = Color(0x36FFFFFF)
    val TextPrimary = Color(0xFFF6F7FB)
    val TextSecondary = Color(0xB8E7EAF7)
    val TextMuted = Color(0x88C8CEDF)
    val Lime = Color(0xFFC8F528)
    val LimeTextOnSolid = Color(0xFF0B0D18)
    val LimeSoftFill = Color(0x28C8F528)
    val LimeSoftBorder = Color(0xB3C8F528)
    val ExpenseAccent = Color(0xFFFF6B3D)
    val ExpenseSoftFill = Color(0x28FF6B3D)
    val ExpenseSoftBorder = Color(0x99FF6B3D)
    val WarningText = Color(0xFFFFD8CC)
    val TestAccent = Color(0xFFF7D57E)
    val TestFill = Color(0x24F7D57E)
    val TestBorder = Color(0x70F7D57E)
    val OrbOrange = Color(0xFFFF5714)
    val OrbOrangeHighlight = Color(0xFFFF9654)
    val OrbOrangeGlow = Color(0x66FF5714)
    val OrbBlue = Color(0xFF262BFF)
    val OrbBlueHighlight = Color(0xFF6B5EFF)
    val OrbBlueGlow = Color(0x662B35FF)
    val GoldLight = Color(0xFFFFF3C4)
    val GoldMid = Color(0xFFF2C963)
    val GoldDark = Color(0xFF9C6916)
    val ShadowAmbient = Color(0xCC04050B)
    val ShadowSpot = Color(0x991C2258)
}

/**
 * Modal dialog wrapper used inside Home (`DashboardScreen`) to verify queued transaction reasons.
 * Renders the exact same top-anchored card & selected template as `VerifyReasonPopupActivity`.
 */
@Composable
fun VerifyReasonDialog(
    queue: List<VerifyReasonQueueEntity>,
    currencyCode: String,
    isDarkTheme: Boolean,
    onConfirmReason: (transactionId: Long, reason: String, applyAlways: Boolean) -> Unit,
    onLater: (queueId: Long) -> Unit,
    onDismissAll: () -> Unit = {},
    template: PopupTemplate = PopupTemplate.DEFAULT
) {
    val head = queue.firstOrNull() ?: return
    val style = remember(template, isDarkTheme, head.isIncoming) {
        resolvePopupTemplateStyle(template, isDarkTheme, head.isIncoming)
    }

    Dialog(
        onDismissRequest = onDismissAll,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            runCatching {
                val window = (view.parent as? DialogWindowProvider)?.window
                window?.setDimAmount(0.24f)
            }
        }
        val scrimInteraction = remember { MutableInteractionSource() }
        val cardInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(style.scrimColor)
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismissAll
                )
                .statusBarsPadding()
                .imePadding()
                .padding(top = 12.dp, bottom = 12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            VerifyReasonCardContent(
                item = head,
                queueIndex = 1,
                queueTotal = queue.size,
                currencyCode = currencyCode,
                isDarkTheme = isDarkTheme,
                isLockedRedacted = false,
                onConfirmReason = { reason, applyAlways ->
                    onConfirmReason(head.transactionId, reason, applyAlways)
                },
                onLater = { onLater(head.id) },
                onUnlockToVerify = {},
                template = template,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .widthIn(max = 380.dp)
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
            )
        }
    }
}

/**
 * Shared frame rendering template-specific surface, border, shadows, and decorative accents
 * (Glass Morphism orbs/rings, Holo-Grid left bar + wash, Aurora gradient border, Daylight sheen,
 * Cyber Wire outer bloom + inset hairline).
 */
@Composable
private fun TemplatePopupFrame(
    style: PopupTemplateStyle,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .drawBehind {
                if (style.showGlassOrbsAndGoldRings) {
                    drawGlassAmbientOrbsBack()
                }
                style.cyberOuterBloomColor?.let { bloomColor ->
                    drawCyberOuterBloom(bloomColor, style.cyberCornerCutDp.toPx())
                }
            }
            .shadow(
                elevation = style.shadowElevation,
                shape = style.cardShape,
                ambientColor = style.ambientShadowColor,
                spotColor = style.spotShadowColor
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(style.cardShape)
                .background(style.surfaceBrush)
                .drawBehind {
                    if (style.showGlassInnerBloom) {
                        drawGlassInnerBloom()
                    }
                    style.diagonalWashAccent?.let { washColor ->
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(washColor, Color.Transparent),
                                start = Offset.Zero,
                                end = Offset(size.width * 0.85f, size.height * 0.85f)
                            )
                        )
                    }
                    if (style.topInnerSheenAlpha > 0f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = style.topInnerSheenAlpha),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = 24.dp.toPx()
                            )
                        )
                    }
                    style.leftAccentBarColor?.let { barColor ->
                        drawRect(
                            color = barColor,
                            topLeft = Offset.Zero,
                            size = Size(width = 3.dp.toPx(), height = size.height)
                        )
                    }
                    if (style.showCyberInnerHairline) {
                        drawCyberInsetHairline(
                            color = style.cyberHairlineColor,
                            insetPx = 3.dp.toPx(),
                            cutPx = style.cyberCornerCutDp.toPx()
                        )
                    }
                }
                .border(
                    width = style.borderWidth,
                    brush = style.borderBrush,
                    shape = style.cardShape
                )
                .testTag(testTag)
        ) {
            content()
        }

        if (style.showGlassOrbsAndGoldRings) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawFloatingGoldRing(
                    center = Offset(x = -2.dp.toPx(), y = size.height * 0.30f),
                    radius = 12.dp.toPx(),
                    strokeWidth = 3.2.dp.toPx(),
                    tiltDegrees = -24f
                )
                drawFloatingGoldRing(
                    center = Offset(x = size.width + 2.dp.toPx(), y = size.height * 0.62f),
                    radius = 13.dp.toPx(),
                    strokeWidth = 3.4.dp.toPx(),
                    tiltDegrees = 22f
                )
            }
        }
    }
}

private fun buildChamferPath(left: Float, top: Float, right: Float, bottom: Float, cut: Float): Path {
    val c = cut.coerceAtLeast(0f).coerceAtMost(((right - left).coerceAtMost(bottom - top)) / 2f)
    return Path().apply {
        moveTo(left + c, top)
        lineTo(right - c, top)
        lineTo(right, top + c)
        lineTo(right, bottom - c)
        lineTo(right - c, bottom)
        lineTo(left + c, bottom)
        lineTo(left, bottom - c)
        lineTo(left, top + c)
        close()
    }
}

private fun DrawScope.drawCyberOuterBloom(color: Color, cutPx: Float) {
    val path = buildChamferPath(-1.dp.toPx(), -1.dp.toPx(), size.width + 1.dp.toPx(), size.height + 1.dp.toPx(), cutPx)
    drawPath(path = path, color = color.copy(alpha = 0.14f), style = Stroke(width = 10.dp.toPx()))
    drawPath(path = path, color = color.copy(alpha = 0.28f), style = Stroke(width = 4.dp.toPx()))
}

private fun DrawScope.drawCyberInsetHairline(color: Color, insetPx: Float, cutPx: Float) {
    val insetCut = (cutPx - insetPx * 0.5f).coerceAtLeast(2.dp.toPx())
    val path = buildChamferPath(insetPx, insetPx, size.width - insetPx, size.height - insetPx, insetCut)
    drawPath(path = path, color = color, style = Stroke(width = 0.5.dp.toPx()))
}

private fun DrawScope.drawGlassAmbientOrbsBack() {
    val orangeCenter = Offset(x = 8.dp.toPx(), y = 16.dp.toPx())
    val orangeGlowRadius = 64.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbOrangeGlow,
                GlassPopupPalette.OrbOrange.copy(alpha = 0.22f),
                Color.Transparent
            ),
            center = orangeCenter,
            radius = orangeGlowRadius
        ),
        radius = orangeGlowRadius,
        center = orangeCenter
    )
    val orangeRadius = 26.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbOrangeHighlight,
                GlassPopupPalette.OrbOrange,
                Color(0xFFB52A00)
            ),
            center = orangeCenter + Offset(x = 6.dp.toPx(), y = -6.dp.toPx()),
            radius = orangeRadius * 1.45f
        ),
        radius = orangeRadius,
        center = orangeCenter
    )

    val topBlueDotCenter = Offset(x = 46.dp.toPx(), y = -6.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFF7D85FF),
                GlassPopupPalette.OrbBlue,
                Color(0xFF10138F)
            ),
            center = topBlueDotCenter + Offset(x = -2.dp.toPx(), y = -2.dp.toPx()),
            radius = 8.dp.toPx()
        ),
        radius = 6.dp.toPx(),
        center = topBlueDotCenter
    )

    val blueCenter = Offset(x = size.width - 6.dp.toPx(), y = size.height - 14.dp.toPx())
    val blueGlowRadius = 72.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbBlueGlow,
                GlassPopupPalette.OrbBlue.copy(alpha = 0.24f),
                Color.Transparent
            ),
            center = blueCenter,
            radius = blueGlowRadius
        ),
        radius = blueGlowRadius,
        center = blueCenter
    )
    val blueRadius = 30.dp.toPx()
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbBlueHighlight,
                GlassPopupPalette.OrbBlue,
                Color(0xFF0E1199)
            ),
            center = blueCenter + Offset(x = -7.dp.toPx(), y = -7.dp.toPx()),
            radius = blueRadius * 1.45f
        ),
        radius = blueRadius,
        center = blueCenter
    )

    val bottomOrangeDotCenter = Offset(x = size.width - 52.dp.toPx(), y = size.height + 6.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbOrangeHighlight,
                GlassPopupPalette.OrbOrange,
                Color(0xFF9F2400)
            ),
            center = bottomOrangeDotCenter + Offset(x = -2.dp.toPx(), y = -2.dp.toPx()),
            radius = 7.dp.toPx()
        ),
        radius = 5.5.dp.toPx(),
        center = bottomOrangeDotCenter
    )
}

private fun DrawScope.drawGlassInnerBloom() {
    val topLeftBloom = Offset(x = 12.dp.toPx(), y = 18.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbOrange.copy(alpha = 0.30f),
                GlassPopupPalette.OrbOrange.copy(alpha = 0.10f),
                Color.Transparent
            ),
            center = topLeftBloom,
            radius = 96.dp.toPx()
        ),
        radius = 96.dp.toPx(),
        center = topLeftBloom
    )
    val bottomRightBloom = Offset(x = size.width - 10.dp.toPx(), y = size.height - 18.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                GlassPopupPalette.OrbBlue.copy(alpha = 0.34f),
                GlassPopupPalette.OrbBlueHighlight.copy(alpha = 0.10f),
                Color.Transparent
            ),
            center = bottomRightBloom,
            radius = 104.dp.toPx()
        ),
        radius = 104.dp.toPx(),
        center = bottomRightBloom
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f),
                Color.Transparent
            ),
            startY = 0f,
            endY = 38.dp.toPx()
        )
    )
}

private fun DrawScope.drawFloatingGoldRing(
    center: Offset,
    radius: Float,
    strokeWidth: Float,
    tiltDegrees: Float
) {
    rotate(degrees = tiltDegrees, pivot = center) {
        drawCircle(
            color = Color.Black.copy(alpha = 0.35f),
            radius = radius,
            center = center + Offset(x = 1.dp.toPx(), y = 2.dp.toPx()),
            style = Stroke(width = strokeWidth + 0.6.dp.toPx())
        )
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    GlassPopupPalette.GoldDark,
                    GlassPopupPalette.GoldLight,
                    GlassPopupPalette.GoldMid,
                    GlassPopupPalette.GoldDark,
                    GlassPopupPalette.GoldLight,
                    GlassPopupPalette.GoldDark
                ),
                center = center
            ),
            radius = radius,
            center = center,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.45f),
            radius = radius - strokeWidth * 0.25f,
            center = center,
            style = Stroke(width = 0.7.dp.toPx())
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerifyReasonCardContent(
    item: VerifyReasonQueueEntity,
    queueIndex: Int,
    queueTotal: Int,
    currencyCode: String,
    isDarkTheme: Boolean,
    isLockedRedacted: Boolean,
    onConfirmReason: (reason: String, applyAlways: Boolean) -> Unit,
    onLater: () -> Unit,
    onUnlockToVerify: () -> Unit,
    modifier: Modifier = Modifier,
    accountBalance: Double? = null,
    isTestPreview: Boolean = false,
    preservationWarning: String? = null,
    template: PopupTemplate = PopupTemplate.DEFAULT,
    isInlinePreview: Boolean = false
) {
    val v117 = LocalV117Strings.current
    val v114 = LocalV114Strings.current
    val style = remember(template, isDarkTheme, item.isIncoming) {
        resolvePopupTemplateStyle(template, isDarkTheme, item.isIncoming)
    }
    val scrollMod = if (isInlinePreview) Modifier else Modifier.verticalScroll(rememberScrollState())
    val horizontalInsetStart = if (style.leftAccentBarColor != null) 21.dp else 18.dp

    if (isLockedRedacted) {
        TemplatePopupFrame(
            style = style,
            modifier = modifier,
            testTag = "verify_reason_locked_card"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(scrollMod)
                    .padding(start = horizontalInsetStart, end = 18.dp, top = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = style.pillShape,
                    color = style.pillFill,
                    border = if (style.pillBorder != Color.Transparent) BorderStroke(1.dp, style.pillBorder) else null
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = style.accentText,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (style.labelUppercase) v117.verifyPopupLockedTitle.uppercase() else v117.verifyPopupLockedTitle,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                fontFamily = style.labelFontFamily,
                                letterSpacing = style.labelLetterSpacingSp.sp,
                                fontSize = if (style.template == PopupTemplate.CYBER_WIRE) 11.sp else 12.sp
                            ),
                            color = style.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = v117.verifyPopupLockedBody,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Light,
                        lineHeight = 19.sp
                    ),
                    color = style.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TemplateLaterButton(
                        style = style,
                        label = v117.verifyPopupLaterButton,
                        onClick = onLater,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("verify_reason_locked_later_button")
                    )
                    TemplateConfirmButton(
                        style = style,
                        label = v117.verifyPopupUnlockButton,
                        enabled = true,
                        onClick = onUnlockToVerify,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("verify_reason_unlock_button")
                    )
                }
            }
        }
        return
    }

    var reasonInput by remember(item.id) { mutableStateOf(item.detectedReason) }
    var applyAlways by remember(item.id) { mutableStateOf(false) }

    val draft = remember(item.id) {
        ReasonPatternLearner.buildPatternDraft(
            providerKey = item.senderKey,
            rawSender = item.bankDisplayName,
            direction = if (item.isIncoming) TransactionType.INCOME else TransactionType.EXPENSE,
            bodyPreviewOrNote = item.bodyPreview.ifBlank { item.detectedReason },
            amount = item.amount,
            counterpartyMasked = item.counterpartyMasked
        )
    }

    val formatLabel: (String) -> String = { raw ->
        if (style.labelUppercase) raw.uppercase() else raw
    }

    TemplatePopupFrame(
        style = style,
        modifier = modifier,
        testTag = "verify_reason_card"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(scrollMod)
                .padding(start = horizontalInsetStart, end = 18.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Top pill row: bank/source + test badge / queue counter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Surface(
                        shape = style.pillShape,
                        color = style.pillFill,
                        border = if (style.pillBorder != Color.Transparent) BorderStroke(1.dp, style.pillBorder) else null
                    ) {
                        Text(
                            text = formatLabel(item.bankDisplayName),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFamily = style.labelFontFamily,
                                letterSpacing = style.labelLetterSpacingSp.sp,
                                fontSize = 11.sp
                            ),
                            color = style.accentText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (isTestPreview) {
                        Surface(
                            shape = style.pillShape,
                            color = style.testFill,
                            border = BorderStroke(1.dp, style.testBorder),
                            modifier = Modifier.testTag("verify_reason_test_badge")
                        ) {
                            Text(
                                text = formatLabel(v117.popupTestPreviewBanner),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = style.labelFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = style.testAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                if (queueTotal > 1) {
                    Surface(
                        shape = style.pillShape,
                        color = style.chipSelectedFill,
                        border = BorderStroke(1.dp, style.chipSelectedBorder)
                    ) {
                        Text(
                            text = v117.verifyPopupQueueCounter(queueIndex, queueTotal),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontFamily = style.labelFontFamily
                            ),
                            color = style.chipSelectedTextColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Prompt title + inline SIM badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatLabel(v117.verifyPopupTitle),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (style.template == PopupTemplate.GLASS_MORPHISM) FontWeight.Light else FontWeight.Medium,
                        fontFamily = style.labelFontFamily,
                        letterSpacing = if (style.labelUppercase) style.labelLetterSpacingSp.sp else 0.1.sp,
                        fontSize = if (style.template == PopupTemplate.CYBER_WIRE) 11.sp else 15.sp
                    ),
                    color = if (style.template == PopupTemplate.CYBER_WIRE) style.labelTextColor else style.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = style.pillShape,
                    color = if (item.isFriendOrSecondarySim) style.warningFill else style.pillFill,
                    border = if (item.isFriendOrSecondarySim || style.pillBorder != Color.Transparent) {
                        BorderStroke(
                            1.dp,
                            if (item.isFriendOrSecondarySim) style.warningBorder else style.pillBorder
                        )
                    } else null,
                    modifier = Modifier.testTag("verify_reason_sim_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = if (item.isFriendOrSecondarySim) style.warningText else style.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (item.isFriendOrSecondarySim) {
                                v117.verifyPopupFriendSimWarning(item.simName)
                            } else {
                                item.simName
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Normal,
                                fontFamily = style.labelFontFamily,
                                fontSize = 10.sp
                            ),
                            color = if (item.isFriendOrSecondarySim) style.warningText else style.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Amount + direction accent pill + balance/date
            val sign = if (item.isIncoming) "+" else "-"
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "$sign${FinanceFormatters.formatMoney(item.amount, currencyCode)}",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 29.sp,
                            fontWeight = style.amountFontWeight,
                            fontFamily = style.amountFontFamily,
                            letterSpacing = style.amountLetterSpacingSp.sp,
                            fontFeatureSettings = if (style.useTabularNumerals) "tnum" else null
                        ),
                        color = style.amountTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("verify_reason_amount_text")
                    )
                    Surface(
                        shape = style.pillShape,
                        color = style.badgeFill,
                        border = BorderStroke(1.dp, style.badgeBorder)
                    ) {
                        Text(
                            text = if (item.isIncoming) "IN" else "OUT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = style.labelFontFamily,
                                letterSpacing = 0.8.sp,
                                fontSize = 10.sp
                            ),
                            color = style.accentText,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (accountBalance != null && accountBalance.isFinite()) {
                        Text(
                            text = v117.popupBalanceLabel(FinanceFormatters.formatMoney(accountBalance, currencyCode)),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Normal,
                                fontFamily = if (style.useTabularNumerals) FontFamily.Monospace else FontFamily.Default,
                                fontFeatureSettings = if (style.useTabularNumerals) "tnum" else null
                            ),
                            color = style.balanceTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("verify_reason_balance_text")
                        )
                    }
                    Text(
                        text = AccountBalanceCalculator.formatBalanceSourceDate(item.dateEpochMillis),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Light,
                            fontFamily = style.labelFontFamily
                        ),
                        color = style.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!preservationWarning.isNullOrBlank()) {
                Surface(
                    shape = if (style.template == PopupTemplate.AURORA_RIBBON) RoundedCornerShape(999.dp) else style.fieldShape,
                    color = style.warningFill,
                    border = BorderStroke(1.dp, style.warningBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verify_reason_preservation_warning")
                ) {
                    Text(
                        text = preservationWarning,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontFamily = style.labelFontFamily,
                            lineHeight = 17.sp
                        ),
                        color = style.warningText,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }

            TemplateReasonField(
                style = style,
                value = reasonInput,
                onValueChange = { reasonInput = it },
                label = formatLabel(v117.verifyPopupReasonLabel),
                placeholder = v114.customReasonPlaceholder,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("verify_reason_input")
            )

            // Quick-reason chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                V117Localization.quickVerifyChips.forEach { chipLabel ->
                    val selected = reasonInput.trim().equals(chipLabel, ignoreCase = true)
                    Surface(
                        shape = style.chipShape,
                        color = if (selected) style.chipSelectedFill else style.chipFill,
                        border = if (selected || style.chipBorder != Color.Transparent) {
                            BorderStroke(
                                1.dp,
                                if (selected) style.chipSelectedBorder else style.chipBorder
                            )
                        } else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(style.chipShape)
                            .clickable { reasonInput = chipLabel }
                            .testTag("verify_chip_${chipLabel.lowercase()}")
                    ) {
                        Text(
                            text = if (style.template == PopupTemplate.CYBER_WIRE) chipLabel.uppercase() else chipLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = style.labelFontFamily,
                                letterSpacing = if (style.template == PopupTemplate.CYBER_WIRE) 0.5.sp else 0.sp
                            ),
                            color = if (selected) style.chipSelectedTextColor else style.chipTextColor,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Rule choice: Only this one vs Always for similar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = style.chipShape,
                    color = if (!applyAlways) style.chipSelectedFill else style.chipFill,
                    border = if (!applyAlways || style.chipBorder != Color.Transparent) {
                        BorderStroke(
                            1.dp,
                            if (!applyAlways) style.chipSelectedBorder else style.chipBorder
                        )
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(style.chipShape)
                        .clickable { applyAlways = false }
                        .testTag("verify_rule_this_only")
                ) {
                    Text(
                        text = if (style.template == PopupTemplate.CYBER_WIRE) v114.applyOnlyThisOne.uppercase() else v114.applyOnlyThisOne,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (!applyAlways) FontWeight.SemiBold else FontWeight.Normal,
                            fontFamily = style.labelFontFamily
                        ),
                        color = if (!applyAlways) style.chipSelectedTextColor else style.chipTextColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }

                if (draft.canSaveAsAlwaysRule) {
                    Surface(
                        shape = style.chipShape,
                        color = if (applyAlways) style.chipSelectedFill else style.chipFill,
                        border = if (applyAlways || style.chipBorder != Color.Transparent) {
                            BorderStroke(
                                1.dp,
                                if (applyAlways) style.chipSelectedBorder else style.chipBorder
                            )
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(style.chipShape)
                            .clickable { applyAlways = true }
                            .testTag("verify_rule_always")
                    ) {
                        Text(
                            text = if (style.template == PopupTemplate.CYBER_WIRE) v114.applyAlwaysRule.uppercase() else v114.applyAlwaysRule,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (applyAlways) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = style.labelFontFamily
                            ),
                            color = if (applyAlways) style.chipSelectedTextColor else style.chipTextColor,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(1.dp))

            // Actions: Later + Confirm (>= 48.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TemplateLaterButton(
                    style = style,
                    label = v117.verifyPopupLaterButton,
                    onClick = onLater,
                    modifier = Modifier
                        .weight(0.88f)
                        .height(48.dp)
                        .testTag("verify_reason_later_button")
                )
                TemplateConfirmButton(
                    style = style,
                    label = v117.verifyPopupConfirmButton,
                    enabled = reasonInput.trim().isNotEmpty(),
                    onClick = {
                        val chosen = reasonInput.trim()
                        if (chosen.isNotEmpty()) {
                            onConfirmReason(chosen, applyAlways)
                        }
                    },
                    modifier = Modifier
                        .weight(1.38f)
                        .height(48.dp)
                        .testTag("verify_reason_confirm_button")
                )
            }
        }
    }
}

@Composable
private fun TemplateReasonField(
    style: PopupTemplateStyle,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val textStyle = TextStyle(
        color = style.textPrimary,
        fontSize = 14.sp,
        fontFamily = if (style.template == PopupTemplate.CYBER_WIRE) style.labelFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
        fontWeight = FontWeight.Normal
    )

    when (style.fieldVariant) {
        PopupFieldVariant.BOTTOM_UNDERLINE_ONLY -> {
            TextField(
                value = value,
                onValueChange = onValueChange,
                label = {
                    Text(
                        text = label,
                        fontFamily = style.labelFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = style.labelLetterSpacingSp.sp
                    )
                },
                placeholder = {
                    Text(
                        text = placeholder,
                        color = style.textMuted,
                        fontFamily = style.labelFontFamily
                    )
                },
                singleLine = true,
                textStyle = textStyle,
                shape = style.fieldShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = style.fieldFocusedBorder,
                    unfocusedIndicatorColor = style.fieldUnfocusedBorder,
                    focusedTextColor = style.textPrimary,
                    unfocusedTextColor = style.textPrimary,
                    cursorColor = style.fieldFocusedBorder,
                    focusedLabelColor = style.labelTextColor,
                    unfocusedLabelColor = style.labelTextColor
                ),
                modifier = modifier
            )
        }

        PopupFieldVariant.OUTLINED,
        PopupFieldVariant.RECESSED_BORDERLESS -> {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = {
                    Text(
                        text = label,
                        color = style.labelTextColor,
                        fontFamily = style.labelFontFamily,
                        fontSize = if (style.labelUppercase) 11.sp else 12.sp,
                        letterSpacing = if (style.labelUppercase) style.labelLetterSpacingSp.sp else 0.sp
                    )
                },
                placeholder = {
                    Text(
                        text = placeholder,
                        color = style.textMuted
                    )
                },
                singleLine = true,
                textStyle = textStyle,
                shape = style.fieldShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = style.fieldFill,
                    unfocusedContainerColor = style.fieldFill,
                    focusedBorderColor = style.fieldFocusedBorder,
                    unfocusedBorderColor = style.fieldUnfocusedBorder,
                    focusedTextColor = style.textPrimary,
                    unfocusedTextColor = style.textPrimary,
                    cursorColor = style.fieldFocusedBorder,
                    focusedLabelColor = style.labelTextColor,
                    unfocusedLabelColor = style.labelTextColor,
                    focusedPlaceholderColor = style.textMuted,
                    unfocusedPlaceholderColor = style.textMuted
                ),
                modifier = modifier
            )
        }
    }
}

@Composable
private fun TemplateLaterButton(
    style: PopupTemplateStyle,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val text = if (style.template == PopupTemplate.CYBER_WIRE) label.uppercase() else label
    when (style.laterVariant) {
        PopupLaterVariant.BORDERLESS_TEXT -> {
            TextButton(
                onClick = onClick,
                shape = style.laterShape,
                colors = ButtonDefaults.textButtonColors(contentColor = style.laterTextColor),
                modifier = modifier
            ) {
                Text(text = text, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }

        PopupLaterVariant.FILLED_NEUTRAL -> {
            Button(
                onClick = onClick,
                shape = style.laterShape,
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = style.laterFill,
                    contentColor = style.laterTextColor
                ),
                modifier = modifier
            ) {
                Text(text = text, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }

        PopupLaterVariant.GHOST_OUTLINED -> {
            OutlinedButton(
                onClick = onClick,
                shape = style.laterShape,
                border = BorderStroke(1.dp, style.laterBorder),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = style.laterFill,
                    contentColor = style.laterTextColor
                ),
                modifier = modifier
            ) {
                Text(
                    text = text,
                    fontWeight = if (style.confirmBoldMono) FontWeight.Medium else FontWeight.Light,
                    fontFamily = if (style.confirmBoldMono) style.labelFontFamily else MaterialTheme.typography.labelLarge.fontFamily,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TemplateConfirmButton(
    style: PopupTemplateStyle,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayText = if (style.confirmBoldMono) label.uppercase() else label
    val gradient = style.confirmGradient
    if (gradient != null && enabled) {
        Button(
            onClick = onClick,
            enabled = true,
            shape = style.confirmShape,
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = style.confirmTextColor
            ),
            modifier = modifier
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(gradient, style.confirmShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displayText,
                    fontWeight = FontWeight.SemiBold,
                    color = style.confirmTextColor,
                    maxLines = 1
                )
            }
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = style.confirmShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = style.confirmFill,
                contentColor = style.confirmTextColor,
                disabledContainerColor = style.confirmFill.copy(alpha = 0.28f),
                disabledContentColor = style.textPrimary.copy(alpha = 0.45f)
            ),
            modifier = modifier
        ) {
            Text(
                text = displayText,
                fontWeight = if (style.confirmBoldMono) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = if (style.confirmBoldMono) style.labelFontFamily else MaterialTheme.typography.labelLarge.fontFamily,
                maxLines = 1
            )
        }
    }
}
