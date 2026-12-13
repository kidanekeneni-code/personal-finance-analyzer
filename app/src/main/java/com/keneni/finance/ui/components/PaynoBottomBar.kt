package com.keneni.finance.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.ui.navigation.FinanceTab
import com.keneni.finance.ui.theme.LocalFinanceColors
import com.keneni.finance.ui.util.LocalStrings

@Composable
fun PaynoBottomBar(
    selectedTab: FinanceTab,
    onSelectTab: (FinanceTab) -> Unit,
    onAddClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val strings = LocalStrings.current
    val isDark = financeColors.isDark
    val pillBg = if (isDark) Color(0xFF1B1B1E) else Color(0xFFFFFFFF)
    val pillBorder = if (isDark) Color(0xFF2C2C30) else Color(0xFFE6ECF2)
    val activeTint = if (isDark) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val inactiveTint = if (isDark) Color(0xFF8E8E93) else Color(0xFF94A3B8)
    val centerCircleBg = if (isDark) Color(0xFFFFFFFF) else Color(0xFF1B2A4A)
    val centerPlusTint = if (isDark) Color(0xFF121214) else Color(0xFFFFFFFF)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp),
            shape = RoundedCornerShape(35.dp),
            color = pillBg,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(width = 1.dp, color = pillBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Slot 1: Home
                PaynoBottomItem(
                    label = strings.navHome,
                    icon = Icons.Outlined.Home,
                    selected = selectedTab == FinanceTab.HOME,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.HOME) },
                    testTag = "bottom_nav_home",
                    modifier = Modifier.weight(1f)
                )

                // Slot 2: Activity (wallet icon)
                PaynoBottomItem(
                    label = strings.navActivity,
                    icon = Icons.Outlined.AccountBalanceWallet,
                    selected = selectedTab == FinanceTab.ACTIVITY,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.ACTIVITY) },
                    testTag = "bottom_nav_activity",
                    modifier = Modifier.weight(1f)
                )

                // Slot 3: Integrated Centre Plus Button (only Add button in the app, 0dp offset)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddClick)
                            .testTag("bottom_nav_center_add"),
                        shape = CircleShape,
                        color = centerCircleBg,
                        tonalElevation = 0.dp,
                        shadowElevation = 4.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = strings.addTransactionCd,
                                tint = centerPlusTint,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Slot 4: Statistics
                PaynoBottomItem(
                    label = strings.navStatistics,
                    icon = Icons.Outlined.PieChartOutline,
                    selected = selectedTab == FinanceTab.STATISTICS,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.STATISTICS) },
                    testTag = "bottom_nav_statistics",
                    modifier = Modifier.weight(1f)
                )

                // Slot 5: Settings
                PaynoBottomItem(
                    label = strings.navSettings,
                    icon = Icons.Outlined.PersonOutline,
                    selected = false,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = onOpenSettings,
                    testTag = "bottom_nav_settings",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PaynoBottomItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    activeTint: Color,
    inactiveTint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) activeTint else inactiveTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (selected) activeTint else inactiveTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}
