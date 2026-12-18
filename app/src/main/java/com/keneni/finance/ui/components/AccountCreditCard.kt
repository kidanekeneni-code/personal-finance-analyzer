package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import com.keneni.finance.ui.util.FinanceFormatters
import com.keneni.finance.ui.util.LocalStrings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure formatting helpers for matte Payno/coal credit-card style My Accounts tiles.
 * Never invents account numbers or dates when SMS data does not provide them.
 */
object AccountCardFormatter {
    private val expiryLikeDateFormatter = DateTimeFormatter.ofPattern("MM/yy", Locale.US)

    // Matches only explicit masked or labelled account numbers ending in 4 digits
    // (e.g. "1*****1234", "XXXX1234", "A/C 100012345678", "account ending 4321").
    private val maskedAccountRegex = Regex(
        pattern = """(?i)(?:(?:a/c|acct|account|acc\.?\s*no\.?|ending(?:\s+in)?)\s*[:#]?\s*[\d\*xX\-]*|[\*xX]{3,}\s*)(\d{4})\b"""
    )

    fun formatMaskedAccountNumber(snippet: String): String {
        val match = maskedAccountRegex.find(snippet) ?: return "••••"
        val lastFour = match.groupValues.getOrNull(1).orEmpty()
        return if (lastFour.length == 4 && lastFour.all { it.isDigit() }) {
            "•••• $lastFour"
        } else {
            "••••"
        }
    }

    fun formatCardDateMmYy(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (epochMillis <= 0L) return ""
        return runCatching {
            Instant.ofEpochMilli(epochMillis)
                .atZone(zoneId)
                .toLocalDate()
                .format(expiryLikeDateFormatter)
        }.getOrDefault("")
    }
}

private fun providerSmallAccentColor(sender: SmsBankSender): Color = when (sender) {
    SmsBankSender.TELEBIRR -> Color(0xFF0F9D68)
    SmsBankSender.CBE -> Color(0xFF7E3AF2)
    SmsBankSender.AWASH -> Color(0xFF0E8A98)
    SmsBankSender.BOA -> Color(0xFFD97706)
}

/**
 * Matte Payno/coal credit-card proportioned (~1.6:1) account card for Home "My accounts".
 *
 * Palette strictly follows the app's Payno light / coal dark palette (NO glossy gradients):
 * - Light mode: matte white (#FFFFFF) card, #E2E8F0 border, Payno navy (#1B2A4A) primary text,
 *   muted slate secondary text, provider colour as small accent chip/dot only.
 * - Dark mode: matte coal charcoal (#1B1B1E) card, #2C2C30 border, crisp white primary text,
 *   muted zinc secondary text, provider colour as small accent chip/dot only.
 */
@Composable
fun AccountCreditCard(
    account: DetectedAccountBalance,
    currencyCode: String,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isBalanceHidden: Boolean = false,
    onToggleBalanceHidden: () -> Unit = {}
) {
    val strings = LocalStrings.current
    val isCustom = account.isCustomAccount
    val providerAccent = remember(account.sender, account.customColorHex, isCustom) {
        if (isCustom) Color(account.customColorHex ?: 0xFF0EA5E9L) else providerSmallAccentColor(account.sender)
    }
    val displayTitle = account.accountDisplayName
    val cardKeyTag = remember(account.canonicalAccountKey, account.sender, isCustom) {
        if (isCustom) account.canonicalAccountKey.lowercase(Locale.US) else account.sender.name.lowercase(Locale.US)
    }
    val maskedNumber = remember(account.snippet, account.simFingerprintMasked) {
        account.simFingerprintMasked?.takeIf { it.isNotBlank() }
            ?: AccountCardFormatter.formatMaskedAccountNumber(account.snippet)
    }
    val cardDate = remember(account.dateEpochMillis) {
        AccountCardFormatter.formatCardDateMmYy(account.dateEpochMillis)
    }
    val reasonText = remember(account.reason, strings.reasonNotFound) {
        if (account.reason.isNotBlank()) account.reason else strings.reasonNotFound
    }

    val primaryText = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val secondaryText = if (isDarkTheme) Color(0xFFA1A1AA) else Color(0xFF64748B)
    val mutedNumberText = if (isDarkTheme) Color(0xFFD4D4D8) else Color(0xFF475569)

    MatteAccountCardShell(
        isDarkTheme = isDarkTheme,
        onClick = onClick,
        modifier = modifier.testTag("account_card_$cardKeyTag")
    ) {
        // Top row: Provider icon chip + name + small accent dot (left) & contactless icon (right)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = providerAccent.copy(alpha = if (isDarkTheme) 0.18f else 0.12f),
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = if (isDarkTheme) 0.35f else 0.25f))
                ) {
                    Box(modifier = Modifier.padding(2.dp)) {
                        if (isCustom) {
                            CustomProviderIcon(
                                displayName = displayTitle,
                                iconKey = account.customIconKey ?: "bank",
                                colorHex = account.customColorHex ?: 0xFF0EA5E9L,
                                size = 26.dp,
                                showInitialBadge = false
                            )
                        } else {
                            ProviderIcon(
                                sender = account.sender,
                                size = 26.dp,
                                showInitialBadge = false
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp
                        ),
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(providerAccent)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onToggleBalanceHidden,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isDarkTheme) Color(0xFF26262A) else Color(0xFFF1F5F9))
                        .testTag("account_card_eye_$cardKeyTag")
                ) {
                    Icon(
                        imageVector = if (isBalanceHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (isBalanceHidden) strings.showAmountsCd else strings.hideAmountsCd,
                        tint = secondaryText,
                        modifier = Modifier.size(17.dp)
                    )
                }
                ContactlessWavesIcon(
                    color = secondaryText.copy(alpha = 0.72f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Middle: "Total Balance" small + big ETB balance + small reason line
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = strings.totalBalance,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = secondaryText,
                maxLines = 1
            )
            Text(
                text = FinanceFormatters.formatMoney(account.balance, currencyCode, hideAmounts = isBalanceHidden),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp
                ),
                color = primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("account_card_balance_$cardKeyTag")
            )
            Text(
                text = reasonText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bottom row: Masked account (•••• or •••• 1234) left, real latest SMS date MM/yy right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = maskedNumber,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.5.sp
                ),
                color = mutedNumberText,
                maxLines = 1
            )
            if (cardDate.isNotBlank()) {
                Text(
                    text = cardDate,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp
                    ),
                    color = mutedNumberText,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Honest matte credit-card tile for an account with SMS activity whose latest balance could not be parsed.
 * Never invents a numeric balance.
 */
@Composable
fun AccountMissingBalanceCreditCard(
    sender: SmsBankSender,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val providerAccent = remember(sender) { providerSmallAccentColor(sender) }
    val primaryText = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val secondaryText = if (isDarkTheme) Color(0xFFA1A1AA) else Color(0xFF64748B)
    val mutedNumberText = if (isDarkTheme) Color(0xFFD4D4D8) else Color(0xFF475569)

    MatteAccountCardShell(
        isDarkTheme = isDarkTheme,
        onClick = onClick,
        modifier = modifier.testTag("account_missing_balance_card_${sender.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = providerAccent.copy(alpha = if (isDarkTheme) 0.16f else 0.10f),
                    border = BorderStroke(1.dp, providerAccent.copy(alpha = if (isDarkTheme) 0.30f else 0.22f))
                ) {
                    Box(modifier = Modifier.padding(2.dp)) {
                        ProviderIcon(
                            sender = sender,
                            size = 26.dp,
                            showInitialBadge = false
                        )
                    }
                }
                Text(
                    text = sender.accountDisplayName(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = primaryText,
                    maxLines = 1
                )
            }
            ContactlessWavesIcon(
                color = secondaryText.copy(alpha = 0.60f),
                modifier = Modifier.size(19.dp)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = strings.totalBalance,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = secondaryText
            )
            Text(
                text = strings.balanceNotFoundInSms,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = primaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = strings.excludedFromTotal,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = secondaryText
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "••••",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.5.sp
                ),
                color = mutedNumberText
            )
            Spacer(modifier = Modifier.width(1.dp))
        }
    }
}

@Composable
private fun MatteAccountCardShell(
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    val cardBg = if (isDarkTheme) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val cardBorder = if (isDarkTheme) Color(0xFF2C2C30) else Color(0xFFDCE4EE)

    Surface(
        modifier = modifier
            .width(268.dp)
            .height(168.dp) // ~1.6:1 credit-card aspect ratio
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = cardBg,
        shadowElevation = if (isDarkTheme) 2.dp else 4.dp,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            content()
        }
    }
}

/**
 * Decorative contactless payment wave icon (top-right of credit-card tiles).
 */
@Composable
private fun ContactlessWavesIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.10f
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val originX = size.width * 0.18f
        val originY = size.height * 0.5f

        val radii = listOf(
            size.minDimension * 0.22f,
            size.minDimension * 0.42f,
            size.minDimension * 0.62f
        )
        radii.forEach { radius ->
            drawArc(
                color = color,
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(originX - radius, originY - radius),
                size = Size(radius * 2f, radius * 2f),
                style = stroke
            )
        }
    }
}
