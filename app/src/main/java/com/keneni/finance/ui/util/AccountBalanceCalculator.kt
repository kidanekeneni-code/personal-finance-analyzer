package com.keneni.finance.ui.util

import com.keneni.finance.data.local.entity.TransactionSource
import com.keneni.finance.data.local.entity.TransactionType
import com.keneni.finance.data.local.entity.TransactionWithCategory
import com.keneni.finance.sms.AccountMovement
import com.keneni.finance.sms.DetectedAccountBalance
import com.keneni.finance.sms.SmsBankSender
import com.keneni.finance.sms.accountDisplayName
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ResolvedBalanceSummary(
    val latestPerAccount: List<DetectedAccountBalance> = emptyList(),
    val accountsWithoutTrueBalance: List<SmsBankSender> = emptyList(),
    val totalAvailableBalance: Double = 0.0,
    val isFromTrueSmsBalances: Boolean = false,
    val breakdownText: String = ""
)

/**
 * Single source of truth for Available Balance across Home, My accounts, Total Detail, and Account Detail.
 *
 * Rules:
 * 1. When any SMS account has a true explicit balance, Available Balance = sum of the LATEST TRUE balance
 *    per unique provider (Telebirr / CBE / Awash / BOA) ONLY.
 * 2. Newest message timestamp always wins per provider; older balance messages and balance history points
 *    are never summed or allowed to overwrite newer balances; no account is ever double-counted.
 * 3. Accounts with SMS movements but NO true balance message are excluded from the sum and reported
 *    honestly in [accountsWithoutTrueBalance] (never derived from Total In / Total Out).
 * 4. Manual-only fallback (net of MANUAL transactions) is used ONLY when there are no SMS balances and
 *    no SMS-only unbacked accounts.
 */
object AccountBalanceCalculator {

    private val providerOrder = listOf(
        SmsBankSender.TELEBIRR,
        SmsBankSender.CBE,
        SmsBankSender.AWASH,
        SmsBankSender.BOA
    )

    fun resolve(
        detectedBalances: List<DetectedAccountBalance>,
        historyLatestBalances: List<DetectedAccountBalance> = emptyList(),
        approvedTransactions: List<TransactionWithCategory> = emptyList(),
        smsMovements: List<AccountMovement> = emptyList()
    ): ResolvedBalanceSummary {
        // Merge both sources and keep strictly ONE entry per canonical account key: newest dateEpochMillis wins.
        val canonicalMap = linkedMapOf<String, DetectedAccountBalance>()
        val candidates = (detectedBalances + historyLatestBalances)
            .filter { it.balance.isFinite() && it.balance >= 0.0 }

        for (candidate in candidates) {
            val key = candidate.canonicalAccountKey
            val existing = canonicalMap[key]
            if (existing == null || candidate.dateEpochMillis > existing.dateEpochMillis) {
                canonicalMap[key] = candidate
            } else if (candidate.dateEpochMillis == existing.dateEpochMillis &&
                existing.reason.isBlank() && candidate.reason.isNotBlank()
            ) {
                // Keep richer reason when same message timestamp
                canonicalMap[key] = candidate
            }
        }

        val orderedBuiltIn = providerOrder.mapNotNull { canonicalMap[it.name] }
        val orderedCustom = canonicalMap.values
            .filter { it.isCustomAccount }
            .sortedWith(
                compareByDescending<DetectedAccountBalance> { it.dateEpochMillis }
                    .thenBy { it.accountDisplayName.lowercase(Locale.US) }
            )
        val orderedLatest = orderedBuiltIn + orderedCustom

        // Detect any built-in SMS providers that have movements/transactions but NO true balance in SMS
        val seenSmsProviders = linkedSetOf<SmsBankSender>()
        smsMovements.filter { !it.canonicalAccountKey.startsWith("CUSTOM_") }.forEach { seenSmsProviders.add(it.sender) }
        approvedTransactions
            .filter { it.transaction.source == TransactionSource.SMS }
            .forEach { tx ->
                inferSender(tx.transaction.paymentMethod)?.let { seenSmsProviders.add(it) }
            }

        val unbackedAccounts = providerOrder.filter { sender ->
            sender in seenSmsProviders && !canonicalMap.containsKey(sender.name)
        }

        val hasTrueSmsBalances = orderedLatest.isNotEmpty()
        val hasAnySmsData = hasTrueSmsBalances || unbackedAccounts.isNotEmpty()

        val manualTxs = approvedTransactions.filter { it.transaction.source == TransactionSource.MANUAL }
        val allApprovedNet = approvedTransactions
            .filter { it.transaction.type == TransactionType.INCOME }
            .sumOf { it.transaction.amount } -
            approvedTransactions
                .filter { it.transaction.type == TransactionType.EXPENSE }
                .sumOf { it.transaction.amount }

        val totalAvailable = when {
            // Primary rule: sum of latest true SMS balances ONLY (never derived from Total In/Out)
            hasTrueSmsBalances -> orderedLatest.sumOf { it.balance }
            // SMS inbox movements exist or only unbacked SMS accounts exist (no true balance in SMS) -> never invent!
            smsMovements.isNotEmpty() || (hasAnySmsData && manualTxs.isEmpty()) -> 0.0
            // Manual-only ledger mode (no SMS balances and no SMS inbox scan)
            else -> allApprovedNet
        }

        val breakdown = formatBreakdownText(
            latestBalances = orderedLatest,
            unbackedAccounts = unbackedAccounts,
            hasManualEntries = manualTxs.isNotEmpty(),
            currencyCode = "ETB",
            hideAmounts = false
        )

        return ResolvedBalanceSummary(
            latestPerAccount = orderedLatest,
            accountsWithoutTrueBalance = unbackedAccounts,
            totalAvailableBalance = totalAvailable,
            isFromTrueSmsBalances = hasTrueSmsBalances,
            breakdownText = breakdown
        )
    }

    fun formatCompactNumber(amount: Double): String {
        val safe = if (amount.isFinite()) amount else 0.0
        val symbols = DecimalFormatSymbols(Locale.US)
        val hasFraction = kotlin.math.abs(safe - kotlin.math.round(safe)) > 0.004
        val pattern = if (hasFraction) "#,##0.00" else "#,##0"
        return DecimalFormat(pattern, symbols).format(safe)
    }

    fun formatBreakdownText(
        latestBalances: List<DetectedAccountBalance>,
        unbackedAccounts: List<SmsBankSender>,
        hasManualEntries: Boolean,
        currencyCode: String = "ETB",
        hideAmounts: Boolean = false
    ): String {
        if (latestBalances.isNotEmpty()) {
            val parts = latestBalances.joinToString(" + ") { acc ->
                val valueStr = if (hideAmounts) {
                    FinanceFormatters.maskedMoney(currencyCode)
                } else {
                    formatCompactNumber(acc.balance)
                }
                "${acc.accountDisplayName} $valueStr"
            }
            return if (unbackedAccounts.isNotEmpty()) {
                val missingNames = unbackedAccounts.joinToString(", ") { it.accountDisplayName() }
                "$parts · $missingNames balance not in SMS"
            } else {
                parts
            }
        }
        if (unbackedAccounts.isNotEmpty()) {
            val missingNames = unbackedAccounts.joinToString(", ") { it.accountDisplayName() }
            return "No true balance found in SMS ($missingNames)"
        }
        return if (hasManualEntries) "From manual entries" else "Updated from messages"
    }

    private val balanceDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.US)

    fun formatBalanceSourceDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (epochMillis <= 0L) return ""
        return runCatching {
            balanceDateFormatter.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
        }.getOrDefault("")
    }

    fun formatBalanceSourceLine(
        account: DetectedAccountBalance,
        v114: V114Strings,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val anchorDate = account.balanceMessageDateMillis.takeIf { it > 0L } ?: account.dateEpochMillis
        val dateStr = formatBalanceSourceDate(anchorDate, zoneId)
        if (dateStr.isBlank()) return ""
        return v114.balanceFromBankMessageDate(account.accountDisplayName, dateStr)
    }

    fun formatPostAnchorAdjustmentLine(
        account: DetectedAccountBalance,
        currencyCode: String,
        v114: V114Strings
    ): String? {
        if (account.postAnchorAdjustmentCount <= 0) return null
        val sign = if (account.postAnchorDelta >= 0.0) "+" else "-"
        val formattedDelta = "$sign${FinanceFormatters.formatMoney(kotlin.math.abs(account.postAnchorDelta), currencyCode)}"
        return v114.balanceAdjustedByLaterMessages(account.postAnchorAdjustmentCount, formattedDelta)
    }

    private fun inferSender(paymentMethod: String): SmsBankSender? {
        return com.keneni.finance.sms.ProviderRegistry.inferByPaymentMethod(paymentMethod)?.builtInSender
    }
}
