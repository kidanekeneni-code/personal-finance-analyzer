package com.keneni.finance.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PieChartOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PieChart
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.keneni.finance.ui.navigation.FinanceTab
import com.keneni.finance.ui.theme.LocalFinanceColors

@Composable
fun PaynoBottomBar(
    selectedTab: FinanceTab,
    onSelectTab: (FinanceTab) -> Unit,
    onAddClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val financeColors = LocalFinanceColors.current
    val isDark = financeColors.isDark
    val pillBg = if (isDark) Color(0xFF131D38) else Color(0xFFFFFFFF)
    val activeTint = if (isDark) Color(0xFF60A5FA) else Color(0xFF1B2A4A)
    val inactiveTint = if (isDark) Color(0xFF64748B) else Color(0xFF94A3B8)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            shape = RoundedCornerShape(36.dp),
            color = pillBg,
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Home
                PaynoBottomItem(
                    label = "Home",
                    icon = Icons.Outlined.Home,
                    selectedIcon = Icons.Rounded.Home,
                    selected = selectedTab == FinanceTab.HOME,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.HOME) },
                    testTag = "bottom_nav_home"
                )

                // 2. Activity
                PaynoBottomItem(
                    label = "Activity",
                    icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                    selectedIcon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    selected = selectedTab == FinanceTab.ACTIVITY,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.ACTIVITY) },
                    testTag = "bottom_nav_activity"
                )

                // 3. Centre Raised Plus Button (Add)
                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .size(52.dp)
                            .offset(y = (-14).dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAddClick)
                            .testTag("bottom_nav_center_add"),
                        shape = CircleShape,
                        color = Color(0xFF1B2A4A),
                        shadowElevation = 8.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add transaction",
                                tint = Color(0xFFFFFFFF),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // 4. Statistics
                PaynoBottomItem(
                    label = "Statistics",
                    icon = Icons.Outlined.PieChartOutline,
                    selectedIcon = Icons.Rounded.PieChart,
                    selected = selectedTab == FinanceTab.STATISTICS,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = { onSelectTab(FinanceTab.STATISTICS) },
                    testTag = "bottom_nav_statistics"
                )

                // 5. Settings
                PaynoBottomItem(
                    label = "Settings",
                    icon = Icons.Outlined.PersonOutline,
                    selectedIcon = Icons.Rounded.Person,
                    selected = false,
                    activeTint = activeTint,
                    inactiveTint = inactiveTint,
                    onClick = onOpenSettings,
                    testTag = "bottom_nav_settings"
                )
            }
        }
    }
}

@Composable
private fun PaynoBottomItem(
    label: String,
    icon: ImageVector,
    selectedIcon: ImageVector,
    selected: Boolean,
    activeTint: Color,
    inactiveTint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else icon,
            contentDescription = label,
            tint = if (selected) activeTint else inactiveTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) activeTint else inactiveTint
        )
    }
}
