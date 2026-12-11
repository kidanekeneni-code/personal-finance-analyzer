package com.keneni.finance.ui.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

object CategoryIcons {
    val allOptions: List<CategoryIconOption> = listOf(
        // Income defaults
        CategoryIconOption("salary", "Salary", Icons.Rounded.Payments),
        CategoryIconOption("allowance", "Allowance", Icons.Rounded.AccountBalanceWallet),
        CategoryIconOption("freelance", "Freelance", Icons.Rounded.LaptopMac),
        CategoryIconOption("business", "Business", Icons.Rounded.Storefront),
        CategoryIconOption("gifts", "Gifts", Icons.Rounded.CardGiftcard),
        CategoryIconOption("other_income", "Other Income", Icons.Rounded.Savings),
        // Expense defaults
        CategoryIconOption("food", "Food", Icons.Rounded.Restaurant),
        CategoryIconOption("transport", "Transport", Icons.Rounded.DirectionsBus),
        CategoryIconOption("education", "Education", Icons.Rounded.School),
        CategoryIconOption("accommodation", "Housing", Icons.Rounded.Apartment),
        CategoryIconOption("shopping", "Shopping", Icons.Rounded.ShoppingBag),
        CategoryIconOption("bills", "Bills", Icons.Rounded.ReceiptLong),
        CategoryIconOption("entertainment", "Entertainment", Icons.Rounded.Movie),
        CategoryIconOption("health", "Health", Icons.Rounded.LocalHospital),
        CategoryIconOption("utilities", "Utilities", Icons.Rounded.Bolt),
        CategoryIconOption("other_expense", "Other", Icons.Rounded.Category),
        // Extra icons for custom categories
        CategoryIconOption("coffee", "Coffee", Icons.Rounded.LocalCafe),
        CategoryIconOption("books", "Books", Icons.Rounded.MenuBook),
        CategoryIconOption("phone", "Airtime", Icons.Rounded.PhoneAndroid),
        CategoryIconOption("fitness", "Fitness", Icons.Rounded.FitnessCenter),
        CategoryIconOption("clothes", "Apparel", Icons.Rounded.Checkroom),
        CategoryIconOption("music", "Music", Icons.Rounded.MusicNote),
        CategoryIconOption("travel", "Travel", Icons.Rounded.Flight),
        CategoryIconOption("work", "Work", Icons.Rounded.Work),
        CategoryIconOption("bank", "Bank", Icons.Rounded.AccountBalance),
        CategoryIconOption("pets", "Pets", Icons.Rounded.Pets)
    )

    private val iconMap: Map<String, ImageVector> = allOptions.associate { it.key to it.icon }

    fun iconFor(key: String?): ImageVector = iconMap[key] ?: Icons.Rounded.Category

    val paletteHexColors: List<Long> = listOf(
        0xFF22C55E, // Emerald
        0xFF10B981, // Mint
        0xFF14B8A6, // Teal
        0xFF06B6D4, // Cyan
        0xFF3B82F6, // Royal Blue
        0xFF6366F1, // Indigo
        0xFF8B5CF6, // Violet
        0xFFA855F7, // Purple
        0xFFEC4899, // Pink
        0xFFF43F5E, // Rose
        0xFFEF4444, // Red
        0xFFF97316, // Orange
        0xFFEAB308, // Amber
        0xFF84CC16, // Lime
        0xFF64748B  // Slate
    )

    val paymentMethods: List<String> = listOf(
        "Cash",
        "Telebirr",
        "CBE Birr",
        "Bank Transfer",
        "Card"
    )
}
