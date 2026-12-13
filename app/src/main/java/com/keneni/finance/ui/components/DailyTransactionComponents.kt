package com.keneni.finance.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.data.local.ReasonCategoryClassifier
import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.DailyRankBadge
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalHideAmounts
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.RankedDailyTransactionItem
import com.keneni.finance.ui.util.StatisticsAnalyticsCalculator

/**
 * Payno-styled oval / pill-shaped segmented toggle with an animated sliding thumb.
 *
 * - Light mode: Payno navy selected pill (#1B2A4A) with white text on a soft light track (#EDF2F7).
 * - Coal dark mode: Pure white selected pill (#FFFFFF) with dark coal text (#121214) on a charcoal track (#141416).
 */
@Composable
fun PaynoOvalPillToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    optionTagPrefix: String = "oval_toggle_option"
) {
    if (options.isEmpty()) return
    val clampedIndex = selectedIndex.coerceIn(0, options.lastIndex)

    val trackColor = if (isDarkTheme) Color(0xFF141416) else Color(0xFFEDF2F7)
    val trackBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFDCE4EE)
    val thumbColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val selectedTextColor = if (isDarkTheme) Color(0xFF121214) else Color(0xFFFFFFFF)
    val unselectedTextColor = if (isDarkTheme) Color(0xFFA1A1AA) else Color(0xFF5A6B82)
    val pillShape = RoundedCornerShape(50)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = pillShape,
        color = trackColor,
        border = BorderStroke(1.dp, trackBorder)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
        ) {
            val segmentWidth = maxWidth / options.size
            val thumbOffset by animateDpAsState(
                targetValue = segmentWidth * clampedIndex,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "oval_pill_thumb_offset"
            )

            // Animated sliding thumb pill
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .shadow(elevation = 2.dp, shape = pillShape, clip = false)
                    .clip(pillShape)
                    .background(thumbColor)
            )

            // Interactive segment labels
            Row(modifier = Modifier.fillMaxSize()) {
                options.forEachIndexed { index, label ->
                    val isSelected = index == clampedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) selectedTextColor else unselectedTextColor,
                        animationSpec = tween(durationMillis = 160),
                        label = "oval_pill_text_color_$index"
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) }
                            )
                            .testTag("${optionTagPrefix}_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            ),
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Circular rank badge:
 * - Rank 1: Gold medal (metallic warm gold gradient + double rim)
 * - Rank 2: Silver medal (metallic cool silver gradient + double rim)
 * - Rank 3: Bronze medal (metallic warm bronze gradient + double rim)
 * - Ranks 4+: Clear neutral numbered badge (4, 5, 6, ...)
 */
@Composable
fun DailyRankMedalBadge(
    rank: Int,
    badge: DailyRankBadge,
    isDarkTheme: Boolean,
    size: Dp = 30.dp,
    modifier: Modifier = Modifier
) {
    val accessibilityLabel = when (badge) {
        DailyRankBadge.GOLD -> "Gold medal, rank 1"
        DailyRankBadge.SILVER -> "Silver medal, rank 2"
        DailyRankBadge.BRONZE -> "Bronze medal, rank 3"
        DailyRankBadge.NUMBER -> "Rank $rank"
    }

    when (badge) {
        DailyRankBadge.GOLD -> {
            val brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFE066), Color(0xFFE5A414))
            )
            Box(
                modifier = modifier
                    .size(size)
                    .semantics { contentDescription = accessibilityLabel }
                    .clip(CircleShape)
                    .background(brush)
                    .border(1.5.dp, Color(0xFFB37400), CircleShape)
                    .padding(2.dp)
                    .border(0.75.dp, Color(0xFFFFF4C2).copy(alpha = 0.75f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    ),
                    color = Color(0xFF3E2200)
                )
            }
        }

        DailyRankBadge.SILVER -> {
            val brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFF3F6FA), Color(0xFFAAB4C2))
            )
            Box(
                modifier = modifier
                    .size(size)
                    .semantics { contentDescription = accessibilityLabel }
                    .clip(CircleShape)
                    .background(brush)
                    .border(1.5.dp, Color(0xFF7B8794), CircleShape)
                    .padding(2.dp)
                    .border(0.75.dp, Color(0xFFFFFFFF).copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "2",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    ),
                    color = Color(0xFF1F2933)
                )
            }
        }

        DailyRankBadge.BRONZE -> {
            val brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFF2AE7B), Color(0xFFC46D32))
            )
            Box(
                modifier = modifier
                    .size(size)
                    .semantics { contentDescription = accessibilityLabel }
                    .clip(CircleShape)
                    .background(brush)
                    .border(1.5.dp, Color(0xFF8C4618), CircleShape)
                    .padding(2.dp)
                    .border(0.75.dp, Color(0xFFFFDEC4).copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "3",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    ),
                    color = Color(0xFF381703)
                )
            }
        }

        DailyRankBadge.NUMBER -> {
            val bg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFEDF2F7)
            val border = if (isDarkTheme) Color(0xFF3A3A40) else Color(0xFFD5DFEB)
            val fg = if (isDarkTheme) Color(0xFFE4E4E7) else Color(0xFF334155)
            Box(
                modifier = modifier
                    .size(size)
                    .semantics { contentDescription = accessibilityLabel }
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rank.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = if (rank >= 100) 10.sp else 12.sp
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact individual transaction row used in both the Home Daily Transactions Top-5 card
 * and the Full Daily Transactions screen.
 */
@Composable
fun DailyRankedTransactionRow(
    rankedItem: RankedDailyTransactionItem,
    currencyCode: String,
    isDarkTheme: Boolean,
    showRankBadge: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val tx = rankedItem.item.transaction
    val isIncome = rankedItem.isIncome
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val signedAmount = if (isIncome) tx.amount else -tx.amount
    val badgeBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showRankBadge) {
            DailyRankMedalBadge(
                rank = rankedItem.rank,
                badge = rankedItem.badge,
                isDarkTheme = isDarkTheme,
                size = 30.dp
            )
        } else {
            val smsSender = if (tx.source == TransactionSource.SMS) {
                StatisticsAnalyticsCalculator.inferSender(tx.paymentMethod, tx.source)
            } else {
                null
            }
            if (smsSender != null) {
                ProviderIcon(
                    sender = smsSender,
                    size = 30.dp,
                    showInitialBadge = false
                )
            } else {
                val resolved = remember(rankedItem.item) {
                    ReasonCategoryClassifier.resolveForTransaction(rankedItem.item)
                }
                val accent = Color(resolved.colorHex)
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    color = accent.copy(alpha = if (isDarkTheme) 0.22f else 0.14f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = CategoryIcons.iconFor(resolved.iconKey),
                            contentDescription = rankedItem.reasonCategoryName,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = rankedItem.reasonCategoryName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (rankedItem.repeatCountForDayAndType > 1) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = "×${rankedItem.repeatCountForDayAndType}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            val subtitle = if (rankedItem.specificReason.isNotBlank()) {
                "${rankedItem.specificReason} • ${rankedItem.formattedTime}"
            } else {
                rankedItem.formattedTime
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = FinanceFormatters.formatMoney(signedAmount, currencyCode, showSign = true, hideAmounts = LocalHideAmounts.current),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = amountColor,
            maxLines = 1
        )
    }
}

/**
 * Compact grouped Reason Category row for Ranked Trending mode (both Home Top-5 and Full Trending).
 * Displays Gold/Silver/Bronze medal or numbered rank badge, Reason Category name, ×N count,
 * share percentage of total spending/income in the active period, and signed coloured total.
 */
@Composable
fun TrendingRankedReasonRow(
    rankedItem: com.keneni.finance.ui.util.RankedTrendingReasonItem,
    currencyCode: String,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val isIncome = rankedItem.isIncome
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val signedTotal = if (isIncome) rankedItem.totalAmount else -rankedItem.totalAmount
    val badgeBg = if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9)
    val shareText = if (isIncome) {
        strings.incomeShareText(rankedItem.sharePercent.toString())
    } else {
        strings.spendingShareText(rankedItem.sharePercent.toString())
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DailyRankMedalBadge(
            rank = rankedItem.rank,
            badge = rankedItem.badge,
            isDarkTheme = isDarkTheme,
            size = 30.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = rankedItem.reasonCategoryName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = "×${rankedItem.transactionCount}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Text(
                text = shareText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = FinanceFormatters.formatMoney(signedTotal, currencyCode, showSign = true, hideAmounts = LocalHideAmounts.current),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = amountColor,
            maxLines = 1
        )
    }
}

