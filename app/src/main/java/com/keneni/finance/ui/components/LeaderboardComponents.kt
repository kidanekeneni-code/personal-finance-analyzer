package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.CategoryIcons
import com.keneni.finance.ui.util.DailyRankBadge
import com.keneni.finance.ui.util.DailyTransactionsRanker
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalHideAmounts
import com.keneni.finance.ui.util.LocalStrings
import com.keneni.finance.ui.util.RankedTrendingReasonItem

private val GoldRingColor = Color(0xFFE5A414)
private val GoldCrownFill = Color(0xFFF4B62A)
private val GoldTextColor = Color(0xFF3E2200)

private val SilverRingColor = Color(0xFFA3B0C0)
private val SilverTextColor = Color(0xFF1F2933)

private val BronzeRingColor = Color(0xFFC77236)
private val BronzeTextColor = Color(0xFF381703)

/**
 * Complete Leaderboard section for Reason Categories:
 * - Top 3 arranged as a PODIUM: #2 LEFT (Silver), #1 CENTRE (bigger Gold + crown), #3 RIGHT (Bronze).
 *   Gracefully adapts when fewer than 3 categories exist (no empty fake slots).
 * - #4, #5 (and #6+ on View all) rendered below as wide pill/oval rows.
 * - Every podium slot and pill row is tappable with clear Material ripple feedback to open Reason Category Detail.
 */
@Composable
fun ReasonCategoryLeaderboard(
    rankedItems: List<RankedTrendingReasonItem>,
    currencyCode: String,
    isDarkTheme: Boolean,
    showSharePercent: Boolean = false,
    onItemClick: (RankedTrendingReasonItem) -> Unit,
    testTagPrefix: String = "leaderboard",
    modifier: Modifier = Modifier
) {
    val layout = remember(rankedItems) {
        DailyTransactionsRanker.arrangeLeaderboardPodium(rankedItems)
    }
    if (layout.isEmpty) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // PODIUM (Top 1..3)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 2.dp)
                .testTag("${testTagPrefix}_podium"),
            horizontalArrangement = if (layout.leftSecond == null && layout.rightThird == null) {
                Arrangement.Center
            } else {
                Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            },
            verticalAlignment = Alignment.Bottom
        ) {
            if (layout.leftSecond != null) {
                LeaderboardPodiumSlot(
                    item = layout.leftSecond,
                    currencyCode = currencyCode,
                    isDarkTheme = isDarkTheme,
                    showSharePercent = showSharePercent,
                    onClick = { onItemClick(layout.leftSecond) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_podium_rank_2")
                )
            }

            if (layout.centerFirst != null) {
                val centerModifier = if (layout.leftSecond == null && layout.rightThird == null) {
                    Modifier.width(148.dp)
                } else {
                    Modifier.weight(1.16f)
                }
                LeaderboardPodiumSlot(
                    item = layout.centerFirst,
                    currencyCode = currencyCode,
                    isDarkTheme = isDarkTheme,
                    showSharePercent = showSharePercent,
                    onClick = { onItemClick(layout.centerFirst) },
                    modifier = centerModifier.testTag("${testTagPrefix}_podium_rank_1")
                )
            }

            if (layout.rightThird != null) {
                LeaderboardPodiumSlot(
                    item = layout.rightThird,
                    currencyCode = currencyCode,
                    isDarkTheme = isDarkTheme,
                    showSharePercent = showSharePercent,
                    onClick = { onItemClick(layout.rightThird) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${testTagPrefix}_podium_rank_3")
                )
            }
        }

        // WIDE PILL / OVAL ROWS (#4, #5, and #6+ on View all)
        if (layout.belowPodium.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                layout.belowPodium.forEach { item ->
                    LeaderboardPillRow(
                        item = item,
                        currencyCode = currencyCode,
                        isDarkTheme = isDarkTheme,
                        showSharePercent = showSharePercent,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.testTag("${testTagPrefix}_pill_rank_${item.rank}")
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardPodiumSlot(
    item: RankedTrendingReasonItem,
    currencyCode: String,
    isDarkTheme: Boolean,
    showSharePercent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val isFirst = item.badge == DailyRankBadge.GOLD
    val isIncome = item.isIncome
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val signedAmount = if (isIncome) item.totalAmount else -item.totalAmount
    val categoryColor = Color(item.colorHex)

    val circleSize: Dp = if (isFirst) 62.dp else 50.dp
    val iconSize: Dp = if (isFirst) 27.dp else 22.dp
    val ringWidth: Dp = if (isFirst) 2.5.dp else 2.dp
    val medalSize: Dp = if (isFirst) 22.dp else 20.dp

    val ringColor = when (item.badge) {
        DailyRankBadge.GOLD -> GoldRingColor
        DailyRankBadge.SILVER -> SilverRingColor
        DailyRankBadge.BRONZE -> BronzeRingColor
        DailyRankBadge.NUMBER -> if (isDarkTheme) Color(0xFF52525B) else Color(0xFF94A3B8)
    }
    val medalTextColor = when (item.badge) {
        DailyRankBadge.GOLD -> GoldTextColor
        DailyRankBadge.SILVER -> SilverTextColor
        DailyRankBadge.BRONZE -> BronzeTextColor
        DailyRankBadge.NUMBER -> if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    }
    val circleFill = if (isDarkTheme) Color(0xFF222226) else Color(0xFFF8FAFC)
    val slotTint = if (isDarkTheme) Color(0xFF202024).copy(alpha = 0.65f) else Color(0xFFF4F7FA).copy(alpha = 0.72f)
    val slotBorder = if (isFirst) {
        ringColor.copy(alpha = if (isDarkTheme) 0.36f else 0.42f)
    } else {
        if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFE2E8F0)
    }

    val medalLabel = when (item.badge) {
        DailyRankBadge.GOLD -> "Gold rank 1"
        DailyRankBadge.SILVER -> "Silver rank 2"
        DailyRankBadge.BRONZE -> "Bronze rank 3"
        DailyRankBadge.NUMBER -> "Rank ${item.rank}"
    }

    val hideAmounts = LocalHideAmounts.current
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "$medalLabel, ${item.reasonCategoryName}, ${item.transactionCount} times, ${FinanceFormatters.formatMoney(signedAmount, currencyCode, showSign = true, hideAmounts = hideAmounts)}"
            },
        shape = RoundedCornerShape(18.dp),
        color = slotTint,
        border = BorderStroke(1.dp, slotBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = 6.dp,
                    vertical = if (isFirst) 10.dp else 9.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isFirst) {
                GoldCrownIcon(
                    modifier = Modifier
                        .width(24.dp)
                        .height(15.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Reason category icon circle with medal badge pinned at bottom-center
            Box(
                modifier = Modifier.padding(bottom = 8.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .size(circleSize)
                        .clip(CircleShape)
                        .background(circleFill)
                        .background(categoryColor.copy(alpha = if (isDarkTheme) 0.18f else 0.12f))
                        .border(ringWidth, ringColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CategoryIcons.iconFor(item.iconKey),
                        contentDescription = null,
                        tint = categoryColor,
                        modifier = Modifier.size(iconSize)
                    )
                }

                // Rank medal circle overlapping bottom rim
                Box(
                    modifier = Modifier
                        .offset(y = 8.dp)
                        .size(medalSize)
                        .clip(CircleShape)
                        .background(ringColor)
                        .border(1.5.dp, if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.rank.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        ),
                        color = medalTextColor
                    )
                }
            }

            Text(
                text = item.reasonCategoryName,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isFirst) 13.sp else 12.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            val metaText = if (showSharePercent) {
                "×${item.transactionCount} • ${item.sharePercent}%"
            } else {
                "×${item.transactionCount}"
            }
            Text(
                text = metaText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Text(
                text = FinanceFormatters.formatMoney(signedAmount, currencyCode, showSign = true, hideAmounts = hideAmounts),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isFirst) 12.sp else 11.sp
                ),
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Wide pill / oval row for leaderboard ranks #4, #5 (and #6+ on View all):
 * rank number left, category icon circle, reason name + ×N count, signed ETB amount right.
 */
@Composable
fun LeaderboardPillRow(
    item: RankedTrendingReasonItem,
    currencyCode: String,
    isDarkTheme: Boolean,
    showSharePercent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val isIncome = item.isIncome
    val amountColor = if (isIncome) financeColors.income else financeColors.expense
    val signedAmount = if (isIncome) item.totalAmount else -item.totalAmount
    val categoryColor = Color(item.colorHex)

    val pillShape = RoundedCornerShape(50)
    val pillBg = if (isDarkTheme) Color(0xFF222226) else Color(0xFFF4F7FA)
    val pillBorder = if (isDarkTheme) Color(0xFF323238) else Color(0xFFE2E8F0)
    val countBg = if (isDarkTheme) Color(0xFF2C2C32) else Color(0xFFE8EEF5)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(pillShape)
            .clickable(onClick = onClick),
        shape = pillShape,
        color = pillBg,
        border = BorderStroke(1.dp, pillBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Rank number left
            Text(
                text = item.rank.toString(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp)
            )

            // Reason category icon circle
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(categoryColor.copy(alpha = if (isDarkTheme) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = CategoryIcons.iconFor(item.iconKey),
                    contentDescription = null,
                    tint = categoryColor,
                    modifier = Modifier.size(17.dp)
                )
            }

            // Reason name + ×N count (and share % if enabled)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.reasonCategoryName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = countBg
                    ) {
                        Text(
                            text = "×${item.transactionCount}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                if (showSharePercent) {
                    val shareText = if (isIncome) {
                        strings.incomeShareText(item.sharePercent.toString())
                    } else {
                        strings.spendingShareText(item.sharePercent.toString())
                    }
                    Text(
                        text = shareText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Signed amount right + subtle chevron
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = FinanceFormatters.formatMoney(signedAmount, currencyCode, showSign = true, hideAmounts = LocalHideAmounts.current),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = amountColor,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Clean matte gold 3-point crown drawn above the #1 centre podium avatar.
 */
@Composable
private fun GoldCrownIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.88f)
            lineTo(w * 0.04f, h * 0.28f)
            lineTo(w * 0.30f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.70f, h * 0.56f)
            lineTo(w * 0.96f, h * 0.28f)
            lineTo(w * 0.90f, h * 0.88f)
            close()
        }
        drawPath(path = path, color = GoldCrownFill, style = Fill)
        drawPath(
            path = path,
            color = GoldRingColor,
            style = Stroke(width = 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
