package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.keneni.finance.R
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.theme.LocalRichPathTokens
import com.keneni.finance.ui.theme.RichPathCardElevated
import com.keneni.finance.ui.theme.RichPathCardPrimary
import com.keneni.finance.ui.theme.RichPathOrangePrimary
import com.keneni.finance.ui.theme.RichPathOrangeSecondary
import com.keneni.finance.ui.theme.RichPathSurface
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalHideAmounts
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator
import java.time.YearMonth

/**
 * RichPath Glassmorphic Card:
 * Deep black #141414/#171717 surface with a subtle thin neon-orange perimeter glow in dark mode,
 * or clean alabaster surface in light mode.
 */
@Composable
fun FinanceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    glowAccent: Boolean = false,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val shape = RoundedCornerShape(tokens.radii.card)

    val borderBrush = if (financeColors.isDark) {
        val topLeftColor = if (glowAccent) {
            RichPathOrangePrimary.copy(alpha = 0.52f)
        } else {
            RichPathOrangePrimary.copy(alpha = 0.24f)
        }
        Brush.linearGradient(
            colors = listOf(
                topLeftColor,
                financeColors.cardBorder,
                RichPathOrangeSecondary.copy(alpha = if (glowAccent) 0.25f else 0.10f)
            )
        )
    } else {
        Brush.linearGradient(listOf(financeColors.cardBorder, financeColors.cardBorder))
    }

    val cardBgBrush = if (financeColors.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                RichPathCardElevated,
                RichPathCardPrimary
            )
        )
    } else {
        Brush.verticalGradient(listOf(containerColor, containerColor))
    }

    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(tokens.sizing.cardBorderWidth, borderBrush),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBgBrush)
                    .padding(contentPadding),
                content = content
            )
        }
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = BorderStroke(tokens.sizing.cardBorderWidth, borderBrush),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBgBrush)
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

/**
 * Glassmorphic Micro-Card for compact HUD metrics (Income, Expense, Net Savings, Daily Avg).
 */
@Composable
fun GlassMicroCard(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val shape = RoundedCornerShape(tokens.radii.microCard)

    val borderBrush = if (financeColors.isDark) {
        Brush.linearGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.35f),
                financeColors.cardBorder
            )
        )
    } else {
        Brush.linearGradient(listOf(financeColors.cardBorder, financeColors.cardBorder))
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = if (financeColors.isDark) RichPathCardElevated.copy(alpha = 0.92f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Small glowing HUD status indicator dot. Never placed behind text.
 */
@Composable
fun GlowingIndicatorDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp
) {
    Box(
        modifier = modifier.size(size * 2f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size * 1.9f)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.24f))
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(color)
        )
    }
}

/**
 * RichPath Glowing Hero Balance Card (Dashboard only):
 * Deep black glassmorphic card with thin neon-orange glow border and subtle upper-right
 * orange orbit/particle accent that never overlaps or blurs the ETB numbers.
 */
@Composable
fun GlowingHeroBalanceCard(
    totalBalance: Double,
    monthlyIncome: Double,
    monthlyExpense: Double,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current
    val shape = RoundedCornerShape(tokens.radii.hero)

    val heroBgBrush = if (financeColors.isDark) {
        Brush.linearGradient(
            colors = listOf(
                RichPathCardElevated,
                RichPathCardPrimary,
                RichPathSurface
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF1B1B1E),
                Color(0xFF202024)
            )
        )
    }

    val heroBorderBrush = Brush.linearGradient(
        colors = listOf(
            RichPathOrangePrimary.copy(alpha = 0.65f),
            RichPathOrangeSecondary.copy(alpha = 0.28f),
            financeColors.cardBorder
        )
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.2.dp, heroBorderBrush),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBgBrush)
        ) {
            // Home hero background image with dark overlay/scrim for RichPath cyber aesthetic and sharp text contrast
            Image(
                painter = painterResource(R.drawable.home_hero),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomEnd,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(if (financeColors.isDark) 0.35f else 0.20f)
            )

            // Dark overlay scrim ensuring greeting/balance/income/expenses text remains 100% crisp and readable
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xF5080808),
                                Color(0xE60D0D0D),
                                Color(0xD0141414)
                            )
                        )
                    )
            )

            // Subtle orange orbit + particle accent strictly in the top-right corner
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.88f, size.height * 0.20f)
                val maxR = size.minDimension * 0.62f

                // Soft ambient orange glow in upper right corner (never behind numbers on the left)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            RichPathOrangePrimary.copy(alpha = 0.18f),
                            RichPathOrangeSecondary.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxR * 1.2f
                    ),
                    radius = maxR * 1.2f,
                    center = center
                )

                // Hairline concentric orbit arcs
                val orbitRadii = listOf(maxR * 0.42f, maxR * 0.72f, maxR * 1.02f)
                orbitRadii.forEachIndexed { idx, radius ->
                    drawCircle(
                        color = RichPathOrangePrimary.copy(alpha = 0.22f - idx * 0.05f),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Subtle glowing particles along the orbits
                val particles = listOf(
                    Offset(center.x - maxR * 0.40f, center.y + maxR * 0.14f) to 2.5.dp.toPx(),
                    Offset(center.x - maxR * 0.62f, center.y - maxR * 0.36f) to 2.dp.toPx(),
                    Offset(center.x - maxR * 0.18f, center.y + maxR * 0.70f) to 3.dp.toPx(),
                    Offset(center.x - maxR * 0.88f, center.y + maxR * 0.50f) to 1.8.dp.toPx()
                )
                particles.forEach { (pos, r) ->
                    drawCircle(
                        color = RichPathOrangePrimary.copy(alpha = 0.30f),
                        radius = r * 2.2f,
                        center = pos
                    )
                    drawCircle(
                        color = RichPathOrangeSecondary.copy(alpha = 0.85f),
                        radius = r,
                        center = pos
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(tokens.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlowingIndicatorDot(color = RichPathOrangePrimary, size = 7.dp)
                        Text(
                            text = stringResource(R.string.label_total_balance),
                            style = MaterialTheme.typography.labelLarge,
                            color = financeColors.heroTextSecondary
                        )
                    }
                    val hideAmounts = LocalHideAmounts.current
                    Text(
                        text = FinanceFormatters.formatMoney(totalBalance, currencyCode, hideAmounts = hideAmounts),
                        style = MaterialTheme.typography.displaySmall,
                        color = financeColors.heroTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val hideAmounts = LocalHideAmounts.current
                    HeroMetricMicroCard(
                        label = stringResource(R.string.label_income_this_month),
                        amount = FinanceFormatters.formatMoney(monthlyIncome, currencyCode, hideAmounts = hideAmounts),
                        accentColor = financeColors.income,
                        icon = Icons.Rounded.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricMicroCard(
                        label = stringResource(R.string.label_expenses_this_month),
                        amount = FinanceFormatters.formatMoney(monthlyExpense, currencyCode, hideAmounts = hideAmounts),
                        accentColor = financeColors.expense,
                        icon = Icons.Rounded.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricMicroCard(
    label: String,
    amount: String,
    accentColor: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color(0xCC141414),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9E9EA4)
                )
                Text(
                    text = amount,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Pending SMS Notice banner — hidden completely when pendingCount == 0.
 */
@Composable
fun PendingSmsNoticeBanner(
    pendingCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pendingCount <= 0) return
    val financeColors = LocalFinanceColors.current
    val strings = com.keneni.finance.ui.util.LocalStrings.current
    FinanceCard(
        modifier = modifier.testTag("dashboard_pending_sms_banner"),
        onClick = onClick,
        glowAccent = true,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MarkEmailUnread,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlowingIndicatorDot(color = MaterialTheme.colorScheme.primary, size = 6.dp)
                    Text(
                        text = strings.pendingSmsCountText(pendingCount),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = strings.pendingSmsTapReview,
                    style = MaterialTheme.typography.bodySmall,
                    color = financeColors.heroTextSecondary
                )
            }
        }
    }
}

/**
 * Dark glassmorphic Category Chip with optional icon and glowing active border.
 */
@Composable
fun RichPathCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null
) {
    val financeColors = LocalFinanceColors.current
    val tokens = LocalRichPathTokens.current

    val containerColor = when {
        selected && financeColors.isDark -> accentColor.copy(alpha = 0.16f)
        selected -> accentColor.copy(alpha = 0.14f)
        financeColors.isDark -> RichPathCardPrimary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val borderColor = if (selected) accentColor else financeColors.cardBorder

    Surface(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        shape = RoundedCornerShape(tokens.radii.chip),
        color = containerColor,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


@Composable
fun MonthSelectorBar(
    selectedMonth: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (financeColors.isDark) RichPathCardPrimary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, financeColors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onPreviousMonth,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("month_prev_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_month),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = FinanceFormatters.formatYearMonth(selectedMonth),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("month_next_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_month),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun CategoryIconBadge(
    iconKey: String?,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp
) {
    val color = Color(colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = CategoryIcons.iconFor(iconKey),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun TransactionRowItem(
    item: TransactionWithCategory,
    currencyCode: String,
    onClick: (() -> Unit)? = null,
    showSourceLabel: Boolean = false,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val strings = com.keneni.finance.ui.util.LocalStrings.current
    val tx = item.transaction
    val resolvedCategory = ReasonCategoryClassifier.resolveForTransaction(item)
    val isIncome = tx.type == TransactionType.INCOME
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val signedAmount = if (isIncome) tx.amount else -tx.amount
    val smsSender = if (tx.source == TransactionSource.SMS) {
        StatisticsAnalyticsCalculator.inferSender(tx.paymentMethod, tx.source)
    } else {
        null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (smsSender != null) {
            ProviderIcon(
                sender = smsSender,
                size = 44.dp,
                showInitialBadge = true
            )
        } else {
            CategoryIconBadge(
                iconKey = resolvedCategory.iconKey,
                colorHex = resolvedCategory.colorHex
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = resolvedCategory.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val isSms = tx.source == TransactionSource.SMS
            val trimmedNote = tx.note.trim()
            val subtitleText = when {
                trimmedNote.isNotBlank() && !trimmedNote.equals(resolvedCategory.name, ignoreCase = true) -> trimmedNote
                isSms && trimmedNote.isBlank() -> if (tx.paymentMethod.isNotBlank()) "${tx.paymentMethod} • ${strings.reasonNotFound}" else strings.reasonNotFound
                isSms && tx.paymentMethod.isNotBlank() -> tx.paymentMethod
                else -> if (isIncome) strings.income else strings.expense
            }
            val isMissingSmsReason = isSms && trimmedNote.isBlank()
            val subtitleColor = if (isMissingSmsReason) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            if (showSourceLabel) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (isSms) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = tx.source.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSms) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (financeColors.isDark) {
                    Icon(
                        imageVector = if (isIncome) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                        contentDescription = if (isIncome) strings.moneyIn else strings.moneyOut,
                        tint = amountColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = FinanceFormatters.formatMoney(
                        amount = signedAmount,
                        currencyCode = currencyCode,
                        showSign = true,
                        hideAmounts = LocalHideAmounts.current
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = amountColor,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = FinanceFormatters.formatDate(tx.dateEpochMillis),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    FinanceCard(modifier = modifier, glowAccent = true, contentPadding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(text = primaryActionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onSecondaryAction,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(
                        text = secondaryActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
