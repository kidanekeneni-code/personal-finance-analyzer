package com.keneni.finance.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.sms.SmsBankSender
import java.util.Locale

data class ProviderVisualSpec(
    val label: String,
    val initial: String,
    val icon: ImageVector,
    val containerColorLight: Color,
    val containerColorDark: Color,
    val iconTintLight: Color,
    val iconTintDark: Color
)

object CustomAccountIconCatalog {
    val iconKeys: List<String> = listOf("bank", "wallet", "card", "savings", "store")
    val colorHexes: List<Long> = listOf(
        0xFF0EA5E9L, // Sky blue
        0xFF0F9D68L, // Emerald green
        0xFF7E3AF2L, // Indigo violet
        0xFFF97316L, // Cyber orange
        0xFF0E8A98L, // Teal
        0xFFD97706L  // Amber gold
    )

    fun iconFor(iconKey: String?): ImageVector = when (iconKey?.lowercase(Locale.US)) {
        "wallet" -> Icons.Outlined.Wallet
        "card" -> Icons.Outlined.CreditCard
        "savings" -> Icons.Outlined.Savings
        "store" -> Icons.Outlined.Store
        else -> Icons.Outlined.AccountBalance
    }
}

fun getProviderVisualSpec(sender: SmsBankSender?): ProviderVisualSpec {
    return when (sender) {
        SmsBankSender.TELEBIRR -> ProviderVisualSpec(
            label = "Telebirr",
            initial = "T",
            icon = Icons.Outlined.PhoneAndroid,
            containerColorLight = Color(0xFFDCFCE7), // soft green
            containerColorDark = Color(0xFF143322),
            iconTintLight = Color(0xFF16A34A),
            iconTintDark = Color(0xFF4ADE80)
        )
        SmsBankSender.CBE -> ProviderVisualSpec(
            label = "CBE",
            initial = "C",
            icon = Icons.Outlined.AccountBalance,
            containerColorLight = Color(0xFFE0E7FF), // indigo/purple
            containerColorDark = Color(0xFF282040),
            iconTintLight = Color(0xFF3730A3),
            iconTintDark = Color(0xFFA78BFA)
        )
        SmsBankSender.AWASH -> ProviderVisualSpec(
            label = "Awash",
            initial = "A",
            icon = Icons.Outlined.AccountBalance,
            containerColorLight = Color(0xFFCCFBF1), // teal
            containerColorDark = Color(0xFF12302E),
            iconTintLight = Color(0xFF0D9488),
            iconTintDark = Color(0xFF2DD4BF)
        )
        SmsBankSender.BOA -> ProviderVisualSpec(
            label = "Abyssinia / BOA",
            initial = "B",
            icon = Icons.Outlined.AccountBalance,
            containerColorLight = Color(0xFFFEF3C7), // amber
            containerColorDark = Color(0xFF3A2810),
            iconTintLight = Color(0xFFD97706),
            iconTintDark = Color(0xFFFBBF24)
        )
        null -> ProviderVisualSpec(
            label = "Manual / Cash",
            initial = "M",
            icon = Icons.Outlined.Wallet,
            containerColorLight = Color(0xFFEEF3F8),
            containerColorDark = Color(0xFF26262A),
            iconTintLight = Color(0xFF475569),
            iconTintDark = Color(0xFFA3A3A3)
        )
    }
}

@Composable
fun ProviderIcon(
    sender: SmsBankSender?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    showInitialBadge: Boolean = false
) {
    val spec = getProviderVisualSpec(sender)
    val isDark = com.keneni.finance.ui.theme.LocalFinanceColors.current.isDark
    val bg = if (isDark) spec.containerColorDark else spec.containerColorLight
    val tint = if (isDark) spec.iconTintDark else spec.iconTintLight

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.label,
                    tint = tint,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
        if (showInitialBadge) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = spec.initial,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
fun CustomProviderIcon(
    displayName: String,
    iconKey: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    showInitialBadge: Boolean = false
) {
    val accent = Color(colorHex)
    val isDark = com.keneni.finance.ui.theme.LocalFinanceColors.current.isDark
    val bg = accent.copy(alpha = if (isDark) 0.22f else 0.14f)
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "A"

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Surface(
            shape = CircleShape,
            color = bg,
            modifier = Modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = CustomAccountIconCatalog.iconFor(iconKey),
                    contentDescription = displayName,
                    tint = accent,
                    modifier = Modifier.size(size * 0.5f)
                )
            }
        }
        if (showInitialBadge) {
            Surface(
                shape = CircleShape,
                color = accent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}
