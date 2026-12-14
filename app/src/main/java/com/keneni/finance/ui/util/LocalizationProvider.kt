package com.keneni.finance.ui.util

import androidx.compose.runtime.staticCompositionLocalOf
import com.keneni.finance.ui.viewmodel.StatisticsPeriod

val LocalStrings = staticCompositionLocalOf { LocalizationProvider.get("en") }

/**
 * Centralized localization strings for English (en), Amharic (am),
 * and Afaan Oromoo — Wellega / Wallagga dialect (om).
 * Polite, respectful phrasing throughout; never modifies/translates user-entered data.
 */
object LocalizationProvider {

    data class CategoryManagerStrings(
        val homeTabDaily: String,
        val homeTabTrending: String,
        val settingsCategories: String,
        val settingsCategoriesDesc: String,
        val categoriesTitle: String,
        val categoriesSubtitle: String,
        val newCategoryTitle: String,
        val editCategoryTitle: String,
        val categoryNameLabel: String,
        val categoryNamePlaceholder: String,
        val categoryCustomBadge: String,
        val colorLabel: String,
        val iconLabel: String,
        val addCategoryButton: String,
        val saveChangesButton: String,
        val deleteCategoryTitle: String,
        val moveTransactionsToLabel: String,
        val mergeCategoryLabel: String,
        val mergeIntoTitle: String,
        val mergeButton: String,
        val errCategoryNameEmpty: String,
        val errCategoryDuplicate: String,
        val errCategoryProtected: String,
        val editCategoryCd: String,
        val addCategoryCd: String,
        val deleteCategoryCd: String,
        val notFoundCategoryProtectedHint: String
    )

    data class SimStrings(
        val mainSimDefaultName: String,
        val unknownSimDefaultName: String,
        val activeSimLabel: String,
        val simProfileLabel: String,
        val settingsSimProfilesTitle: String,
        val settingsSimProfilesDesc: String,
        val manageSimTitle: String,
        val manageSimSubtitle: String,
        val editSimTitle: String,
        val simNameLabel: String,
        val simNamePlaceholder: String,
        val setAsMainSim: String,
        val mainBadge: String,
        val hiddenBadge: String,
        val hideFromHomeSwitch: String,
        val hideFromHomeDesc: String,
        val newSimDetectedTitle: String,
        val newSimDetectedBody: String,
        val nameThisSimLabel: String,
        val keepSeparateButton: String,
        val moveTransactionToSim: String,
        val moveAccountToSim: String,
        val chooseTargetSim: String,
        val movedToSimSuccess: String,
        val unknownSimNotice: String,
        val simPermissionHonestyNote: String,
        val noAccountsForThisSim: String,
        val noTransactionsForThisSim: String
    )

    data class AccountDetectionStrings(
        val appName: String,
        val appTagline: String,
        val aboutAppTitle: String,
        val newAccountDetectedTitle: String,
        val newAccountDetectedQuestion: String,
        val addAsMyAccountButton: String,
        val notMineButton: String,
        val laterButton: String,
        val setupNewAccountTitle: String,
        val accountNameLabel: String,
        val accountNamePlaceholder: String,
        val senderLabel: String,
        val detectedBalanceLabel: String,
        val detectedAmountLabel: String,
        val historyImportHint: String,
        val saveAndImportButton: String,
        val ignoredSendersTitle: String,
        val ignoredSendersDesc: String,
        val noIgnoredSenders: String,
        val allowAgainButton: String,
        val customAccountsTitle: String
    )

    data class Strings(
        // Navigation & Common
        val navHome: String,
        val navActivity: String,
        val navStatistics: String,
        val navSettings: String,
        val addTransactionCd: String,
        val backCd: String,
        val cancelLabel: String,
        val saveLabel: String,
        val deleteLabel: String,
        val editLabel: String,
        val selectLabel: String,
        val clearLabel: String,
        val allLabel: String,
        val continueLabel: String,
        val skipLabel: String,
        val nextLabel: String,
        val finishLabel: String,

        // Onboarding & Welcome Language / Name / Guide
        val onboardingBadge: String,
        val onboardingTitle: String,
        val onboardingBody: String,
        val welcomeLangTitle: String,
        val welcomeLangSubtitle: String,
        val settingsChooseLanguage: String,
        val langEnglishNative: String,
        val langAmharicNative: String,
        val langOromoNative: String,
        val welcomeNameTitle: String,
        val welcomeNameSubtitle: String,
        val namePlaceholder: String,
        val clearNameCd: String,
        val profileAvatarCd: String,
        val guideTitle: String,
        val guideSubtitle: String,
        val guideStep1Title: String,
        val guideStep1Body: String,
        val guideStep2Title: String,
        val guideStep2Body: String,
        val guideStep3Title: String,
        val guideStep3Body: String,
        val guideStep4Title: String,
        val guideStep4Body: String,
        val guideStep5Title: String,
        val guideStep5Body: String,

        // Home / Dashboard
        val welcomeBack: String,
        val notificationsCd: String,
        val toggleThemeCd: String,
        val availableBalance: String,
        val fromSms: String,
        val manualLabel: String,
        val readyLabel: String,
        val latestBankBalances: String,
        val income: String,
        val incomes: String,
        val expense: String,
        val expenses: String,
        val myAccounts: String,
        val viewAll: String,
        val seeAll: String,
        val totalBalance: String,
        val balanceNotFoundInSms: String,
        val excludedFromTotal: String,
        val reasonNotFound: String,
        val allowSmsCardsPrompt: String,
        val allowLabel: String,
        val notNowLabel: String,
        val noBankBalanceInSmsYet: String,
        val smsDialogTitle: String,
        val smsDialogIntro: String,
        val smsDialogBullets: String,
        val dailyTransactions: String,
        val trendingTransactions: String,
        val latestTransactions: String,
        val noTransactionsYetHome: String,
        val openFullViewCd: String,
        val yesterdayNotice: String,
        val emptyToday: String,
        val emptyWeek: String,
        val emptyMonth: String,
        val emptyExpensesYesterday: String,
        val emptyIncomesYesterday: String,
        val emptyExpensesToday: String,
        val emptyIncomesToday: String,
        val emptyExpensesPeriodPrefix: String,
        val emptyIncomesPeriodPrefix: String,
        val pendingSmsTapReview: String,

        // Period / Filter / Sort Labels
        val periodDaily: String,
        val periodWeekly: String,
        val periodMonthly: String,
        val periodMonth: String,
        val periodThreeMonths: String,
        val periodYear: String,
        val todayLabel: String,
        val yesterdayLabel: String,
        val thisWeekLabel: String,
        val thisMonthLabel: String,
        val moneyIn: String,
        val moneyOut: String,
        val netLabel: String,
        val rankedLabel: String,
        val newestLabel: String,
        val oldestLabel: String,
        val highestAmountLabel: String,
        val lowestAmountLabel: String,
        val filterInLabel: String,
        val filterOutLabel: String,

        // Activity
        val activityEmptySubtitle: String,
        val pendingReview: String,
        val approvedHistory: String,
        val searchPlaceholder: String,
        val searchCd: String,
        val clearSearchCd: String,
        val filterLabel: String,
        val clearFilters: String,
        val typeLabel: String,
        val amountLabel: String,
        val customGreaterThan: String,
        val activityEmptyCard: String,
        val noTransactionsMatch: String,
        val tryAnotherFilter: String,
        val approveLabel: String,
        val rejectLabel: String,
        val pendingBadge: String,
        val reasonLabel: String,
        val typeReasonPlaceholder: String,

        // Statistics
        val statsSubtitle: String,
        val statsOlderDataHint: String,
        val incomeVsExpenses: String,
        val statsNoCashflow: String,
        val tapToClear: String,
        val tapBarForFigures: String,
        val spendingByCategory: String,
        val tapCategoryDetails: String,
        val whereMoneyComingFrom: String,
        val tapSourceDetails: String,
        val topSpendingReasons: String,
        val tapForDetails: String,
        val spendingHighlights: String,
        val noExpensesRecordedPeriod: String,
        val biggestSingleExpense: String,
        val biggestReasonTotal: String,
        val smallestExpense: String,
        val dailyReview: String,
        val weeklyReview: String,
        val spentLabel: String,
        val receivedLabel: String,
        val vsYesterday: String,
        val vsPrevDay: String,
        val vsLastWeek: String,
        val noExpensesToday: String,
        val noExpensesThisWeek: String,
        val noExpensesThisMonth: String,
        val noIncomeToday: String,
        val noIncomeThisWeek: String,
        val noIncomeThisMonth: String,

        // Settings
        val settingsProfileName: String,
        val settingsProfileNameEditTitle: String,
        val settingsProfileNameEditDesc: String,
        val settingsProfileNotSet: String,
        val editProfileNameCd: String,
        val settingsDarkTheme: String,
        val settingsDarkEnabled: String,
        val settingsLightEnabled: String,
        val settingsLanguage: String,
        val settingsLanguageDesc: String,
        val settingsHowToUse: String,
        val settingsHowToUseDesc: String,
        val settingsSmsDetection: String,
        val settingsSmsActiveDesc: String,
        val settingsSmsOffDesc: String,
        val settingsSmsDeniedNotice: String,
        val settingsSmsRevokedNotice: String,
        val settingsExportBackup: String,
        val settingsExportBackupDesc: String,
        val settingsExportCsv: String,
        val settingsBackupJson: String,
        val settingsRestoreJson: String,
        val settingsRestoreDialogTitle: String,
        val settingsRestoreConfirm: String,
        val settingsAboutSmsTitle: String,
        val settingsAboutSmsBody: String,
        val settingsPrivacyTitle: String,
        val settingsPrivacyBody: String,
        val settingsVersionPrefix: String,
        val settingsBalanceVisibility: String,
        val settingsBalanceVisibilityDesc: String,
        val settingsShowAllBalances: String,
        val settingsAllBalancesShown: String,
        val hideAmountsCd: String,
        val showAmountsCd: String,
        val settingsExportCsvSuccess: String,
        val settingsJsonBackupSuccess: String,
        val statsExpenseVsIncome: String,
        val statsAccountScope: String,
        val allAccounts: String,
        val statsNoCashflowToday: String,
        val statsNoCashflowThisWeek: String,

        // Notifications
        val notificationsTitle: String,
        val markAllRead: String,
        val noNotificationsYet: String,
        val noNotificationsDesc: String,

        // Modals & Detail
        val addTransactionTitle: String,
        val editTransactionTitle: String,
        val categoryLabel: String,
        val dateLabel: String,
        val reasonNoteOptional: String,
        val autoCategoryDefaultHint: String,
        val deleteTransactionTitle: String,
        val deleteTransactionConfirm: String,
        val dateAndTimeLabel: String,
        val reasonTapEditLabel: String,
        val reasonNoteLabel: String,
        val accountAndSourceLabel: String,
        val accountLabel: String,
        val balanceAfterLabel: String,
        val referenceLabel: String,
        val contextAndInsightsLabel: String,
        val shareOfMonthIncome: String,
        val shareOfMonthSpending: String,
        val totalSpentLabel: String,
        val countLabel: String,
        val averageLabel: String,
        val mostExpensiveLabel: String,
        val leastExpensiveLabel: String,

        // Home short tabs & Category Manager (v1.1.1) grouped to stay under JVM parameter limits
        private val categoryManager: CategoryManagerStrings,
        // Dual SIM Separation (v1.1.2)
        val sim: SimStrings,
        // PocketNest branding & unknown-sender detection (v1.1.3)
        val detection: AccountDetectionStrings
    ) {
        val appName: String get() = detection.appName
        val appTagline: String get() = detection.appTagline
        val homeTabDaily: String get() = categoryManager.homeTabDaily
        val homeTabTrending: String get() = categoryManager.homeTabTrending
        val settingsCategories: String get() = categoryManager.settingsCategories
        val settingsCategoriesDesc: String get() = categoryManager.settingsCategoriesDesc
        val categoriesTitle: String get() = categoryManager.categoriesTitle
        val categoriesSubtitle: String get() = categoryManager.categoriesSubtitle
        val newCategoryTitle: String get() = categoryManager.newCategoryTitle
        val editCategoryTitle: String get() = categoryManager.editCategoryTitle
        val categoryNameLabel: String get() = categoryManager.categoryNameLabel
        val categoryNamePlaceholder: String get() = categoryManager.categoryNamePlaceholder
        val categoryCustomBadge: String get() = categoryManager.categoryCustomBadge
        val colorLabel: String get() = categoryManager.colorLabel
        val iconLabel: String get() = categoryManager.iconLabel
        val addCategoryButton: String get() = categoryManager.addCategoryButton
        val saveChangesButton: String get() = categoryManager.saveChangesButton
        val deleteCategoryTitle: String get() = categoryManager.deleteCategoryTitle
        val moveTransactionsToLabel: String get() = categoryManager.moveTransactionsToLabel
        val mergeCategoryLabel: String get() = categoryManager.mergeCategoryLabel
        val mergeIntoTitle: String get() = categoryManager.mergeIntoTitle
        val mergeButton: String get() = categoryManager.mergeButton
        val errCategoryNameEmpty: String get() = categoryManager.errCategoryNameEmpty
        val errCategoryDuplicate: String get() = categoryManager.errCategoryDuplicate
        val errCategoryProtected: String get() = categoryManager.errCategoryProtected
        val editCategoryCd: String get() = categoryManager.editCategoryCd
        val addCategoryCd: String get() = categoryManager.addCategoryCd
        val deleteCategoryCd: String get() = categoryManager.deleteCategoryCd
        val notFoundCategoryProtectedHint: String get() = categoryManager.notFoundCategoryProtectedHint

        fun pendingSmsCountText(count: Int): String = when {
            this === am -> "$count በመጠባበቅ ላይ ያሉ የSMS ግብይቶች"
            this === om -> "Ergaa SMS $count eegamaa jiru"
            else -> "$count pending SMS transactions"
        }

        fun approvedCountText(count: Int): String = when {
            this === am -> "$count የጸደቁ"
            this === om -> "$count mirkanaa'an"
            else -> "$count approved"
        }

        fun pendingCountBadgeText(count: Int): String = when {
            this === am -> "$count በመጠባበቅ ላይ"
            this === om -> "$count eegamaa jira"
            else -> "$count pending"
        }

        fun resultCountText(count: Int): String = when {
            this === am -> "$count ውጤት"
            this === om -> "Bu'aa $count"
            else -> "$count ${if (count == 1) "result" else "results"}"
        }

        fun viewAllWithCount(count: Int, topLimit: Int): String =
            if (count > topLimit) "$viewAll ($count)" else viewAll

        fun periodTotalLabel(period: StatisticsPeriod): String = when {
            this === am -> "የ${statsPeriodLabel(period)} ድምር"
            this === om -> "Ida'ama ${statsPeriodLabel(period)}"
            else -> "${statsPeriodLabel(period)} total"
        }

        fun showingFallbackMonthText(monthText: String): String = when {
            this === am -> "$monthText በማሳየት ላይ (መረጃ ያለበት የቅርብ ወር)"
            this === om -> "$monthText agarsiisaa jira (ji'a dhihoo odeeffannoo qabu)"
            else -> "Showing $monthText (latest month with data)"
        }

        fun statsScopeShowingText(scopeLabel: String): String = when {
            this === am -> "የተመረጠ: $scopeLabel"
            this === om -> "Kan filatame: $scopeLabel"
            else -> "Showing: $scopeLabel"
        }

        fun statsNoCashflowForScopeText(scopeLabel: String, periodLabel: String): String = when {
            this === am -> "በ$periodLabel ውስጥ ለ$scopeLabel የጸደቀ ገቢ ወይም ወጪ የለም።"
            this === om -> "$periodLabel keessatti $scopeLabel tiif galii ykn baasiin mirkanaa'e hin jiru."
            else -> "No approved income or expenses for $scopeLabel ($periodLabel)."
        }

        fun periodLabel(period: StatisticsPeriod): String = statsPeriodLabel(period)

        fun statsPeriodLabel(period: StatisticsPeriod): String = when (period) {
            StatisticsPeriod.MONTH -> periodMonth
            StatisticsPeriod.THREE_MONTHS -> periodThreeMonths
            StatisticsPeriod.YEAR -> periodYear
        }

        fun navLabel(tabRoute: String): String = when (tabRoute) {
            "home" -> navHome
            "activity" -> navActivity
            "statistics" -> navStatistics
            else -> navHome
        }

        fun homeModeLabel(mode: HomeTransactionsMode): String = when (mode) {
            HomeTransactionsMode.DAILY -> dailyTransactions
            HomeTransactionsMode.TRENDING -> trendingTransactions
        }

        fun homePeriodLabel(period: HomeTransactionsPeriod): String = when (period) {
            HomeTransactionsPeriod.DAILY -> periodDaily
            HomeTransactionsPeriod.WEEKLY -> periodWeekly
            HomeTransactionsPeriod.MONTHLY -> periodMonthly
        }

        fun dailyFilterLabel(filter: DailyFilterType): String = when (filter) {
            DailyFilterType.ALL -> allLabel
            DailyFilterType.EXPENSES -> expenses
            DailyFilterType.INCOMES -> incomes
        }

        fun dailySortLabel(sort: DailySortMode): String = when (sort) {
            DailySortMode.RANKED -> rankedLabel
            DailySortMode.NEWEST -> newestLabel
        }

        fun activitySortLabel(sort: ActivitySortOption): String = when (sort) {
            ActivitySortOption.NEWEST -> newestLabel
            ActivitySortOption.OLDEST -> oldestLabel
            ActivitySortOption.HIGHEST_AMOUNT -> highestAmountLabel
            ActivitySortOption.LOWEST_AMOUNT -> lowestAmountLabel
        }

        fun activityDirectionLabel(dir: ActivityDirectionFilter): String = when (dir) {
            ActivityDirectionFilter.ALL -> allLabel
            ActivityDirectionFilter.IN -> filterInLabel
            ActivityDirectionFilter.OUT -> filterOutLabel
        }

        fun localizePeriodTitle(rawTitle: String): String = when (rawTitle.lowercase()) {
            "today" -> todayLabel
            "yesterday" -> yesterdayLabel
            "this week" -> thisWeekLabel
            "this month" -> thisMonthLabel
            else -> rawTitle
        }

        fun emptyReasonText(isIncome: Boolean, period: HomeTransactionsPeriod, isYesterdayFallback: Boolean, isPeriodCompletelyEmpty: Boolean, periodTitle: String): String {
            return when {
                isPeriodCompletelyEmpty && period == HomeTransactionsPeriod.DAILY -> emptyToday
                isPeriodCompletelyEmpty && period == HomeTransactionsPeriod.WEEKLY -> emptyWeek
                isPeriodCompletelyEmpty -> emptyMonth
                !isIncome && period == HomeTransactionsPeriod.DAILY && isYesterdayFallback -> emptyExpensesYesterday
                isIncome && period == HomeTransactionsPeriod.DAILY && isYesterdayFallback -> emptyIncomesYesterday
                !isIncome && period == HomeTransactionsPeriod.DAILY -> emptyExpensesToday
                isIncome && period == HomeTransactionsPeriod.DAILY -> emptyIncomesToday
                !isIncome -> "$emptyExpensesPeriodPrefix ${localizePeriodTitle(periodTitle).lowercase()}"
                else -> "$emptyIncomesPeriodPrefix ${localizePeriodTitle(periodTitle).lowercase()}"
            }
        }

        fun nativeLanguageName(code: String): String = when (code.lowercase()) {
            "am" -> langAmharicNative
            "om" -> langOromoNative
            else -> langEnglishNative
        }

        fun spendingShareText(percentText: String): String = when {
            this === am -> "ከወጪ $percentText%"
            this === om -> "Baasii keessaa $percentText%"
            else -> "$percentText% of spending"
        }

        fun incomeShareText(percentText: String): String = when {
            this === am -> "ከገቢ $percentText%"
            this === om -> "Galii keessaa $percentText%"
            else -> "$percentText% of income"
        }

        fun totalLabelWithMoney(moneyText: String): String = when {
            this === am -> "ድምር $moneyText"
            this === om -> "Ida'ama $moneyText"
            else -> "Total $moneyText"
        }

        fun filterCountLabel(count: Int): String = if (count > 0) "$filterLabel ($count)" else filterLabel

        fun refLabelText(ref: String): String = when {
            this === am -> "ማጣቀሻ: $ref"
            this === om -> "Wabii: $ref"
            else -> "Ref: $ref"
        }

        fun reasonWithValueText(reason: String): String =
            if (reason.isNotBlank()) "$reasonLabel: ${reason.trim()}" else reasonNotFound

        fun categoryOnSaveText(catName: String): String = when {
            this === am -> "ሲቀመጥ የሚሆነው ምድብ፦ $catName"
            this === om -> "Yommuu olkaa'amu gosa: $catName"
            else -> "Category on save: $catName"
        }

        fun deleteAmountConfirmText(formattedAmount: String): String = when {
            this === am -> "ይህን $formattedAmount ግብይት ከመዝገብዎ ያጥፉት?"
            this === om -> "Galmee $formattedAmount kana galmee keessan irraa haquu?"
            else -> "Remove this $formattedAmount entry from your records?"
        }

        fun receivedFromText(personName: String): String = when {
            this === am -> "ከ$personName የተቀበሉት"
            this === om -> "$personName irraa argame"
            else -> "Received from $personName"
        }

        fun transferredToText(personName: String): String = when {
            this === am -> "ለ$personName የተላከ"
            this === om -> "Gara $personName ergame"
            else -> "Transferred to $personName"
        }

        fun shareOfCategoryMonthText(categoryName: String): String = when {
            this === am -> "የ$categoryName ድርሻ (ወር)"
            this === om -> "Qooda $categoryName (ji'a)"
            else -> "Share of $categoryName (month)"
        }

        fun repeatedCountText(label: String): String = when {
            this === am -> "\"$label\" የተደጋገመ"
            this === om -> "\"$label\" irra deddeebiin"
            else -> "\"$label\" repeated"
        }

        fun txCountText(count: Int): String = when {
            this === am -> "$count ግብይት"
            this === om -> "Galmee $count"
            else -> "$count ${if (count == 1) "tx" else "txs"}"
        }

        fun topPrefixText(reason: String): String = when {
            this === am -> "ዋና፦ $reason"
            this === om -> "Olaanaa: $reason"
            else -> "Top: $reason"
        }

        fun entriesCountText(count: Int): String = when {
            this === am -> "$count ግብይቶች"
            this === om -> "Galmee $count"
            else -> "$count ${if (count == 1) "entry" else "entries"}"
        }

        fun rankedCategorySummaryText(catCount: Int, entryCount: Int): String = when {
            this === am -> "$catCount ምድቦች • $entryCount ግብይቶች"
            this === om -> "Gosa $catCount • galmee $entryCount"
            else -> "$catCount ${if (catCount == 1) "category" else "categories"} • $entryCount ${if (entryCount == 1) "entry" else "entries"}"
        }

        fun transactionsCountHeaderText(count: Int): String = when {
            this === am -> "ግብይቶች ($count)"
            this === om -> "Galmeewwan ($count)"
            else -> "Transactions ($count)"
        }

        fun spendingOverTimeLabel(): String = when {
            this === am -> "በጊዜ ሂደት የወጣ ወጪ"
            this === om -> "Baasii yeroo keessatti"
            else -> "Spending over time"
        }

        fun noTransactionsRecordedPeriodText(): String = when {
            this === am -> "በዚህ ጊዜ ውስጥ የተመዘገበ ግብይት የለም።"
            this === om -> "Yeroo kana keessa galmeen galmaa'e hin jiru."
            else -> "No transactions recorded in this period."
        }

        fun reasonsCountText(count: Int): String = when {
            this === am -> "$count ምክንያቶች"
            this === om -> "Sababa $count"
            else -> "$count ${if (count == 1) "reason" else "reasons"}"
        }

        fun totalForPeriodLabel(isIncome: Boolean, periodTitle: String): String = when {
            this === am -> if (isIncome) "ጠቅላላ ገቢ (${localizePeriodTitle(periodTitle)})" else "ጠቅላላ ወጪ (${localizePeriodTitle(periodTitle)})"
            this === om -> if (isIncome) "Galii waliigalaa (${localizePeriodTitle(periodTitle)})" else "Baasii waliigalaa (${localizePeriodTitle(periodTitle)})"
            else -> if (isIncome) "Total income (${periodTitle.lowercase()})" else "Total spent (${periodTitle.lowercase()})"
        }

        fun totalInLabel(): String = when {
            this === am -> "ጠቅላላ ገቢ"
            this === om -> "Galii Waliigalaa"
            else -> "Total In"
        }

        fun totalOutLabel(): String = when {
            this === am -> "ጠቅላላ ወጪ"
            this === om -> "Baasii Waliigalaa"
            else -> "Total Out"
        }

        fun allMovementsCountText(count: Int): String = when {
            this === am -> "ሁሉም እንቅስቃሴዎች ($count)"
            this === om -> "Sochii hunda ($count)"
            else -> "All movements ($count)"
        }

        fun currentBalanceLabel(): String = when {
            this === am -> "ያለው ቀሪ ሂሳብ"
            this === om -> "Qarshii Jiru"
            else -> "Current Balance"
        }

        fun balanceHistoryLabel(): String = when {
            this === am -> "የቀሪ ሂሳብ ታሪክ"
            this === om -> "Seenaa Qarshii"
            else -> "Balance History"
        }

        fun recentMovementsLabel(): String = when {
            this === am -> "የቅርብ ጊዜ እንቅስቃሴዎች"
            this === om -> "Sochii dhihoo"
            else -> "Recent Movements"
        }

        fun totalWealthBreakdownLabel(): String = when {
            this === am -> "ጠቅላላ የሀብት ዝርዝር"
            this === om -> "Ibsa Qabeenya Waliigalaa"
            else -> "Total Wealth Breakdown"
        }

        fun netAvailableBalanceLabel(): String = when {
            this === am -> "የተጣራ ያለ ቀሪ ሂሳብ"
            this === om -> "Qarshii Qulqulluu Jiru"
            else -> "Net Available Balance"
        }

        fun connectedBankAccountsText(count: Int): String = when {
            this === am -> "የተገናኙ የባንክ አካውንቶች ($count)"
            this === om -> "Herrega Baankii ($count)"
            else -> "Connected Bank Accounts ($count)"
        }

        fun tapToInspectDetailsLabel(): String = when {
            this === am -> "ዝርዝርና ታሪክ ለማየት ይንኩ"
            this === om -> "Bal'ina fi seenaa ilaaluuf tuqaa"
            else -> "Tap to inspect details & history"
        }

        fun settingsBackupRestoredText(count: Int): String = when {
            this === am -> "ምትኬ ተመልሷል ($count ግብይቶች)።"
            this === om -> "Kuufamni deebi'eera (galmee $count)."
            else -> "Backup restored ($count transactions)."
        }

        fun settingsRestoreBodyText(txCount: Int, catCount: Int): String = when {
            this === am -> "ይህ አሁን ያሉትን ግብይቶች፣ ምድቦች እና ቅንብሮች በዚህ ምትኬ ውስጥ ባሉ $txCount ግብይቶች እና $catCount ምድቦች ይተካል። ይህን መመለስ አይቻልም።"
            this === om -> "Kun galmeewwan, gosootaa fi qindaa'ina amma jiran galmee $txCount fi gosa $catCount kuufama kanaatiin bakka buusa. Deebisuun hin danda'amu."
            else -> "This replaces all current transactions, categories, and settings with $txCount transactions and $catCount categories from this backup. This cannot be undone."
        }

        fun weeklyReviewSummaryText(
            thisWeekSpent: Double,
            thisWeekReceived: Double,
            currencyCode: String,
            biggestReason: String?,
            percentChange: Int?,
            hideAmounts: Boolean = false
        ): String {
            if (thisWeekSpent <= 0.0 && thisWeekReceived <= 0.0) {
                return when {
                    this === am -> "በዚህ ሳምንት እስካሁን ምንም ወጪ አልተመዘገበም።"
                    this === om -> "Torban kana ammaaf baasiin hin galmoofne."
                    else -> "No spending recorded this week yet."
                }
            }
            if (thisWeekSpent <= 0.0) {
                val recStr = FinanceFormatters.formatMoney(thisWeekReceived, currencyCode, hideAmounts = hideAmounts)
                return when {
                    this === am -> "በዚህ ሳምንት እስካሁን ወጪ የለም። $recStr ገቢ ተቀብለዋል።"
                    this === om -> "Torban kana ammaaf baasiin hin jiru. Galii $recStr argattaniittu."
                    else -> "No spending this week yet. You received $recStr."
                }
            }
            val spentStr = FinanceFormatters.formatMoney(thisWeekSpent, currencyCode, hideAmounts = hideAmounts)
            val base = when {
                this === am -> if (!biggestReason.isNullOrBlank()) "በዚህ ሳምንት $spentStr አውጥተዋል፤ አብዛኛው ለ$biggestReason ነው።" else "በዚህ ሳምንት $spentStr አውጥተዋል።"
                this === om -> if (!biggestReason.isNullOrBlank()) "Torban kana $spentStr baastaniittu; irra caalaan $biggestReason irratti." else "Torban kana $spentStr baastaniittu."
                else -> if (!biggestReason.isNullOrBlank()) "You spent $spentStr this week, mostly on $biggestReason." else "You spent $spentStr this week."
            }
            return when {
                percentChange == null -> base
                percentChange > 0 -> when {
                    this === am -> "$base ይህ ካለፈው ሳምንት በ${percentChange}% ይበልጣል።"
                    this === om -> "$base Kun torban darbe irraa %${percentChange} caala."
                    else -> "$base That is ${percentChange}% more than last week."
                }
                percentChange < 0 -> when {
                    this === am -> "$base ይህ ካለፈው ሳምንት በ${kotlin.math.abs(percentChange)}% ያንሳል።"
                    this === om -> "$base Kun torban darbe irraa %${kotlin.math.abs(percentChange)} xiqqaata."
                    else -> "$base That is ${kotlin.math.abs(percentChange)}% less than last week."
                }
                else -> when {
                    this === am -> "$base ይህ ካለፈው ሳምንት ጋር እኩል ነው።"
                    this === om -> "$base Kun kan torban darbee waliin wal qixa."
                    else -> "$base That is the same as last week."
                }
            }
        }

        fun dailyReviewSummaryText(
            selectedDate: java.time.LocalDate,
            isToday: Boolean,
            daySpent: Double,
            dayReceived: Double,
            currencyCode: String,
            biggestReason: String?,
            percentChange: Int?,
            hideAmounts: Boolean = false
        ): String {
            val dateShort = selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.US))
            if (daySpent <= 0.0 && dayReceived <= 0.0) {
                return when {
                    this === am -> if (isToday) "ዛሬ እስካሁን ምንም ግብይት አልተመዘገበም።" else "በ$dateShort ምንም ግብይት አልተመዘገበም።"
                    this === om -> if (isToday) "Har'a ammaaf galmeen hin galmoofne." else "Guyyaa $dateShort galmeen hin galmoofne."
                    else -> if (isToday) "No transactions recorded today yet." else "No transactions recorded on $dateShort."
                }
            }
            if (daySpent <= 0.0) {
                val recStr = FinanceFormatters.formatMoney(dayReceived, currencyCode, hideAmounts = hideAmounts)
                return when {
                    this === am -> if (isToday) "ዛሬ ምንም ወጪ የለም። $recStr ተቀብለዋል።" else "በ$dateShort ወጪ የለም። $recStr ተቀብለዋል።"
                    this === om -> if (isToday) "Har'a baasiin hin jiru. $recStr argattaniittu." else "Guyyaa $dateShort baasiin hin jiru. $recStr argattaniittu."
                    else -> if (isToday) "No spending today. You received $recStr." else "No spending on $dateShort. You received $recStr."
                }
            }
            val spentStr = FinanceFormatters.formatMoney(daySpent, currencyCode, hideAmounts = hideAmounts)
            val base = when {
                this === am -> when {
                    isToday && !biggestReason.isNullOrBlank() -> "ዛሬ $spentStr አውጥተዋል፤ አብዛኛው ለ$biggestReason ነው።"
                    isToday -> "ዛሬ $spentStr አውጥተዋል።"
                    !biggestReason.isNullOrBlank() -> "በ$dateShort $spentStr አውጥተዋል፤ አብዛኛው ለ$biggestReason ነው።"
                    else -> "በ$dateShort $spentStr አውጥተዋል።"
                }
                this === om -> when {
                    isToday && !biggestReason.isNullOrBlank() -> "Har'a $spentStr baastaniittu; irra caalaan $biggestReason irratti."
                    isToday -> "Har'a $spentStr baastaniittu."
                    !biggestReason.isNullOrBlank() -> "Guyyaa $dateShort $spentStr baastaniittu; irra caalaan $biggestReason irratti."
                    else -> "Guyyaa $dateShort $spentStr baastaniittu."
                }
                else -> {
                    val dayPhrase = if (isToday) "today" else "on $dateShort"
                    if (!biggestReason.isNullOrBlank()) "You spent $spentStr $dayPhrase, mostly on $biggestReason."
                    else "You spent $spentStr $dayPhrase."
                }
            }
            return when {
                percentChange == null -> base
                percentChange > 0 -> when {
                    this === am -> "$base ይህ ${if (isToday) "ከትላንት" else "ከቀዳሚው ቀን"} በ${percentChange}% ይበልጣል።"
                    this === om -> "$base Kun ${if (isToday) "kaleessa" else "guyyaa duraa"} irraa %${percentChange} caala."
                    else -> "$base That is ${percentChange}% more than ${if (isToday) "yesterday" else "the day before"}."
                }
                percentChange < 0 -> when {
                    this === am -> "$base ይህ ${if (isToday) "ከትላንት" else "ከቀዳሚው ቀን"} በ${kotlin.math.abs(percentChange)}% ያንሳል።"
                    this === om -> "$base Kun ${if (isToday) "kaleessa" else "guyyaa duraa"} irraa %${kotlin.math.abs(percentChange)} xiqqaata."
                    else -> "$base That is ${kotlin.math.abs(percentChange)}% less than ${if (isToday) "yesterday" else "the day before"}."
                }
                else -> when {
                    this === am -> "$base ይህ ${if (isToday) "ከትላንት" else "ከቀዳሚው ቀን"} ጋር እኩል ነው።"
                    this === om -> "$base Kun ${if (isToday) "kan kaleessaa" else "guyyaa duraa"} waliin wal qixa."
                    else -> "$base That is the same as ${if (isToday) "yesterday" else "the day before"}."
                }
            }
        }

        fun categoryTypeSubtitle(isIncome: Boolean): String = when {
            this === am -> if (isIncome) "የገቢ ምድብ" else "የወጪ ምድብ"
            this === om -> if (isIncome) "Gosa galii" else "Gosa baasii"
            else -> if (isIncome) "Income category" else "Expense category"
        }

        fun expenseTabCount(count: Int): String = "$expenses ($count)"

        fun incomeTabCount(count: Int): String = "$incomes ($count)"

        fun categoryTxCountText(count: Int): String = when {
            this === am -> "$count ግብይት"
            this === om -> "Galmee $count"
            else -> "$count ${if (count == 1) "transaction" else "transactions"}"
        }

        fun deleteCategoryMoveBody(categoryName: String, txCount: Int, formattedTotal: String): String = when {
            this === am -> if (txCount > 0) {
                "\"$categoryName\" ($txCount ግብይቶች፣ $formattedTotal) ይጥፋ? የግብይቶቹ መጠን፣ ቀን እና አካውንት ሳይነካ ወደ ሚመርጡት ምድብ ይዘዋወራሉ።"
            } else {
                "\"$categoryName\" ይጥፋ? ምንም ግብይት የለውም።"
            }
            this === om -> if (txCount > 0) {
                "\"$categoryName\" (galmee $txCount, $formattedTotal) haquu? Hangi qarshii, guyyaan fi herregni osoo hin jijjiiramin gosa filattanitti ni dabarfama."
            } else {
                "\"$categoryName\" haquu? Galmeen keessa jiru hin jiru."
            }
            else -> if (txCount > 0) {
                "Delete \"$categoryName\" ($txCount ${if (txCount == 1) "entry" else "entries"}, $formattedTotal)? Amounts, dates, and accounts stay untouched — only their category moves."
            } else {
                "Delete \"$categoryName\"? This category has no transactions."
            }
        }

        fun mergeCategoryBody(sourceName: String, targetName: String, txCount: Int): String = when {
            this === am -> "ሁሉንም ($txCount) የ\"$sourceName\" ግብይቶች ወደ \"$targetName\" ያዋህዱ? የግብይቶቹ መጠንና ቀን አይቀየርም።"
            this === om -> "Galmeewwan \"$sourceName\" ($txCount) hunda gara \"$targetName\"tti makuu? Hangi qarshii fi guyyaan hin jijjiiramu."
            else -> "Move all $txCount ${if (txCount == 1) "entry" else "entries"} from \"$sourceName\" into \"$targetName\" and remove \"$sourceName\"?"
        }

        fun categoryValidationErrorText(error: CategoryValidationError): String = when (error) {
            CategoryValidationError.EMPTY_NAME -> errCategoryNameEmpty
            CategoryValidationError.DUPLICATE_NAME -> errCategoryDuplicate
            CategoryValidationError.PROTECTED_CATEGORY_NAME -> errCategoryProtected
        }
    }

    private val en = Strings(
        navHome = "Home",
        navActivity = "Activity",
        navStatistics = "Statistics",
        navSettings = "Settings",
        addTransactionCd = "Add transaction",
        backCd = "Back",
        cancelLabel = "Cancel",
        saveLabel = "Save",
        deleteLabel = "Delete",
        editLabel = "Edit",
        selectLabel = "Select",
        clearLabel = "Clear",
        allLabel = "All",
        continueLabel = "Continue",
        skipLabel = "Skip for now",
        nextLabel = "Next",
        finishLabel = "Get Started",

        onboardingBadge = "Offline First • ETB • Private",
        onboardingTitle = "Take Control of Your Money",
        onboardingBody = "Track cashflow in Ethiopian Birr with absolute privacy. Stored 100% on this device, no cloud sync, and no account required.",
        welcomeLangTitle = "Choose your language",
        welcomeLangSubtitle = "Select your preferred language for the app.",
        settingsChooseLanguage = "Choose language",
        langEnglishNative = "English",
        langAmharicNative = "አማርኛ",
        langOromoNative = "Afaan Oromoo",
        welcomeNameTitle = "Welcome! What is your name?",
        welcomeNameSubtitle = "Personalize your finance dashboard with your name. You can update or change this anytime in Settings.",
        namePlaceholder = "Your name (e.g. Amerti)",
        clearNameCd = "Clear name input",
        profileAvatarCd = "Profile avatar",
        guideTitle = "How to use PocketNest",
        guideSubtitle = "Simple guide to manage your money in PocketNest with confidence.",
        guideStep1Title = "1. SMS Bank Alerts",
        guideStep1Body = "Please allow SMS permission so PocketNest can see your Telebirr and bank balances automatically.",
        guideStep2Title = "2. Home Balance & Accounts",
        guideStep2Body = "View your available balance and scroll through your matte account credit cards at a glance.",
        guideStep3Title = "3. Daily & Trending Ranking",
        guideStep3Body = "Tap Daily or Trending ranking to see where your money goes with gold, silver, and bronze badges.",
        guideStep4Title = "4. Activity & Statistics",
        guideStep4Body = "Use Activity to find transactions quickly and Statistics to view charts and spending highlights.",
        guideStep5Title = "5. Private & Offline",
        guideStep5Body = "Tap the centre + to add transactions manually. Your PocketNest data stays 100% on your phone and is completely private.",

        welcomeBack = "Welcome back",
        notificationsCd = "Notifications",
        toggleThemeCd = "Toggle theme",
        availableBalance = "Available Balance",
        fromSms = "From SMS",
        manualLabel = "Manual",
        readyLabel = "Ready",
        latestBankBalances = "Latest bank balances",
        income = "Income",
        incomes = "Incomes",
        expense = "Expense",
        expenses = "Expenses",
        myAccounts = "My accounts",
        viewAll = "View all",
        seeAll = "See all",
        totalBalance = "Total Balance",
        balanceNotFoundInSms = "Balance not found in SMS",
        excludedFromTotal = "Excluded from total",
        reasonNotFound = "Reason: Not found",
        allowSmsCardsPrompt = "Allow message reading to see CBE, Awash, BOA & Telebirr cards",
        allowLabel = "Allow",
        notNowLabel = "Not now",
        noBankBalanceInSmsYet = "No bank balance found in messages yet",
        smsDialogTitle = "Read Bank Messages?",
        smsDialogIntro = "PocketNest can detect your bank and Telebirr balances automatically from your phone's SMS messages.",
        smsDialogBullets = "• Reads CBE, Awash, Bank of Abyssinia, and Telebirr alerts locally\n• 100% offline — zero data uploaded, ever\n• Optional — manual transaction entry always works",
        dailyTransactions = "Daily transactions",
        trendingTransactions = "Trending transactions",
        latestTransactions = "Latest Transactions",
        noTransactionsYetHome = "No transactions yet. Tap + to add your first entry.",
        openFullViewCd = "Open full view",
        yesterdayNotice = "No transactions today yet • Showing Yesterday",
        emptyToday = "No transactions today yet",
        emptyWeek = "No transactions this week yet",
        emptyMonth = "No transactions this month yet",
        emptyExpensesYesterday = "No expenses yesterday",
        emptyIncomesYesterday = "No incomes yesterday",
        emptyExpensesToday = "No expenses today yet",
        emptyIncomesToday = "No incomes today yet",
        emptyExpensesPeriodPrefix = "No expenses in",
        emptyIncomesPeriodPrefix = "No incomes in",
        pendingSmsTapReview = "Tap to review and categorize",

        periodDaily = "Daily",
        periodWeekly = "Weekly",
        periodMonthly = "Monthly",
        periodMonth = "Month",
        periodThreeMonths = "3 months",
        periodYear = "Year",
        todayLabel = "Today",
        yesterdayLabel = "Yesterday",
        thisWeekLabel = "This week",
        thisMonthLabel = "This month",
        moneyIn = "Money in",
        moneyOut = "Money out",
        netLabel = "Net",
        rankedLabel = "Ranked",
        newestLabel = "Newest",
        oldestLabel = "Oldest",
        highestAmountLabel = "Highest amount",
        lowestAmountLabel = "Lowest amount",
        filterInLabel = "In",
        filterOutLabel = "Out",

        activityEmptySubtitle = "Chronological history of approved transactions",
        pendingReview = "Pending Review",
        approvedHistory = "Approved History",
        searchPlaceholder = "Search reason, category, or bank...",
        searchCd = "Search",
        clearSearchCd = "Clear search",
        filterLabel = "Filter",
        clearFilters = "Clear filters",
        typeLabel = "Type",
        amountLabel = "Amount",
        customGreaterThan = "Custom greater than",
        activityEmptyCard = "No approved activity yet. Add transactions from Home.",
        noTransactionsMatch = "No transactions match",
        tryAnotherFilter = "Try another category, search word, or amount filter.",
        approveLabel = "Approve",
        rejectLabel = "Reject",
        pendingBadge = "Pending",
        reasonLabel = "Reason",
        typeReasonPlaceholder = "Type the reason (optional)",

        statsSubtitle = "Approved income and expenses",
        statsOlderDataHint = "No entries in this period. Try a wider period like Year to see earlier messages.",
        incomeVsExpenses = "Income vs Expenses",
        statsNoCashflow = "No approved income or expenses in this period.",
        tapToClear = "Tap to clear",
        tapBarForFigures = "Tap a bar for figures",
        spendingByCategory = "Spending by Category",
        tapCategoryDetails = "Tap a category to see details & transactions",
        whereMoneyComingFrom = "Where money is coming from",
        tapSourceDetails = "Tap a source to inspect incoming transactions",
        topSpendingReasons = "Top spending reasons",
        tapForDetails = "Tap for details",
        spendingHighlights = "Spending highlights",
        noExpensesRecordedPeriod = "No expenses recorded in this period yet.",
        biggestSingleExpense = "Biggest single expense",
        biggestReasonTotal = "Biggest reason total",
        smallestExpense = "Smallest expense",
        dailyReview = "Daily review",
        weeklyReview = "Weekly review",
        spentLabel = "Spent",
        receivedLabel = "Received",
        vsYesterday = "vs yesterday",
        vsPrevDay = "vs prev day",
        vsLastWeek = "vs last week",
        noExpensesToday = "No expenses today.",
        noExpensesThisWeek = "No expenses this week.",
        noExpensesThisMonth = "No approved expenses in this month.",
        noIncomeToday = "No income today.",
        noIncomeThisWeek = "No income this week.",
        noIncomeThisMonth = "No approved income in this month.",

        settingsProfileName = "Profile name",
        settingsProfileNameEditTitle = "Profile Name",
        settingsProfileNameEditDesc = "Enter your name to personalize your finance dashboard and greetings.",
        settingsProfileNotSet = "Not set",
        editProfileNameCd = "Edit profile name",
        settingsDarkTheme = "Dark theme",
        settingsDarkEnabled = "Dark mode enabled",
        settingsLightEnabled = "Light mode enabled (Payno clean light)",
        settingsLanguage = "Language",
        settingsLanguageDesc = "English • አማርኛ • Afaan Oromoo",
        settingsHowToUse = "How to use",
        settingsHowToUseDesc = "View the quick guide anytime",
        settingsSmsDetection = "SMS detection",
        settingsSmsActiveDesc = "Active on this device (Telebirr, CBE, Awash, BOA incoming alerts saved as pending).",
        settingsSmsOffDesc = "Off by default. Turning off stops detection immediately and keeps saved data.",
        settingsSmsDeniedNotice = "SMS permission denied or unavailable. Manual entry always works.",
        settingsSmsRevokedNotice = "SMS permission revoked or unavailable. Manual entry always works.",
        settingsExportBackup = "Export & backup",
        settingsExportBackupDesc = "Offline file export and local restore via your device file picker.",
        settingsExportCsv = "Export CSV",
        settingsBackupJson = "Backup (JSON)",
        settingsRestoreJson = "Restore (JSON)",
        settingsRestoreDialogTitle = "Restore from backup?",
        settingsRestoreConfirm = "Replace & Restore",
        settingsAboutSmsTitle = "About SMS permission",
        settingsAboutSmsBody = "SMS permissions are optional and used only locally on your phone to show detected balances and transaction reasons from your bank and Telebirr alerts and to queue incoming alerts safely. PocketNest works offline without SMS permission via manual entry.",
        settingsPrivacyTitle = "Privacy & offline storage",
        settingsPrivacyBody = "All transactions, categories, balances, reasons, and alerts in PocketNest stay strictly on your device in local storage. PocketNest has no internet permission and works 100% offline with no cloud upload, no analytics, and no bank login.",
        settingsVersionPrefix = "Version",
        settingsBalanceVisibility = "Balance visibility",
        settingsBalanceVisibilityDesc = "Each balance card (Total & My accounts) has its own eye icon.",
        settingsShowAllBalances = "Show all balances",
        settingsAllBalancesShown = "All visible",
        hideAmountsCd = "Hide amounts",
        showAmountsCd = "Show amounts",
        settingsExportCsvSuccess = "Transactions exported to CSV.",
        settingsJsonBackupSuccess = "Local backup saved as JSON.",
        statsExpenseVsIncome = "Money In vs Money Out",
        statsAccountScope = "Account scope",
        allAccounts = "All accounts",
        statsNoCashflowToday = "No approved income or expenses recorded today.",
        statsNoCashflowThisWeek = "No approved income or expenses recorded this week.",

        notificationsTitle = "Notifications",
        markAllRead = "Mark all read",
        noNotificationsYet = "No notifications yet",
        noNotificationsDesc = "Bank SMS alerts and monthly insights will appear here.",

        addTransactionTitle = "Add Transaction",
        editTransactionTitle = "Edit Transaction",
        categoryLabel = "Category",
        dateLabel = "Date",
        reasonNoteOptional = "Reason / Note (optional)",
        autoCategoryDefaultHint = "Typing a reason assigns or creates its category automatically",
        deleteTransactionTitle = "Delete Transaction?",
        deleteTransactionConfirm = "Remove this transaction from your device? This cannot be undone.",
        dateAndTimeLabel = "Date & time",
        reasonTapEditLabel = "Reason (tap Edit)",
        reasonNoteLabel = "Reason / Note",
        accountAndSourceLabel = "Account & Source",
        accountLabel = "Account",
        balanceAfterLabel = "Balance after",
        referenceLabel = "Reference",
        contextAndInsightsLabel = "Context & insights",
        shareOfMonthIncome = "Share of month income",
        shareOfMonthSpending = "Share of month spending",
        totalSpentLabel = "Total spent",
        countLabel = "Count",
        averageLabel = "Average",
        mostExpensiveLabel = "Most expensive",
        leastExpensiveLabel = "Least expensive",

        categoryManager = CategoryManagerStrings(
            homeTabDaily = "Daily",
            homeTabTrending = "Trending",
            settingsCategories = "Categories",
            settingsCategoriesDesc = "Rename, customize icons & colors, or add categories",
            categoriesTitle = "Categories",
            categoriesSubtitle = "Customize names, icons, and colors for your reasons",
            newCategoryTitle = "New Category",
            editCategoryTitle = "Edit Category",
            categoryNameLabel = "Category Name",
            categoryNamePlaceholder = "e.g. Buna, Books, Transport",
            categoryCustomBadge = "Custom",
            colorLabel = "Color",
            iconLabel = "Icon",
            addCategoryButton = "Add Category",
            saveChangesButton = "Save Changes",
            deleteCategoryTitle = "Delete Category?",
            moveTransactionsToLabel = "Move its transactions to",
            mergeCategoryLabel = "Merge with another category",
            mergeIntoTitle = "Merge into...",
            mergeButton = "Merge",
            errCategoryNameEmpty = "Please enter a category name.",
            errCategoryDuplicate = "A category with this name already exists.",
            errCategoryProtected = "\"Not found\" is a system fallback and cannot be renamed or duplicated.",
            editCategoryCd = "Edit category",
            addCategoryCd = "Add category",
            deleteCategoryCd = "Delete category",
            notFoundCategoryProtectedHint = "System fallback category for uncategorized entries."
        ),
        sim = SimStrings(
            mainSimDefaultName = "Main SIM",
            unknownSimDefaultName = "Unknown SIM",
            activeSimLabel = "Active SIM",
            simProfileLabel = "SIM profile",
            settingsSimProfilesTitle = "SIM profiles",
            settingsSimProfilesDesc = "Separate balances, stats & alerts by SIM",
            manageSimTitle = "Manage SIM Profiles",
            manageSimSubtitle = "Keep each SIM's balances, activity, and totals separate",
            editSimTitle = "Edit SIM Profile",
            simNameLabel = "Profile name",
            simNamePlaceholder = "e.g. Main SIM, Friend, Work",
            setAsMainSim = "Set as Main SIM",
            mainBadge = "Main",
            hiddenBadge = "Hidden",
            hideFromHomeSwitch = "Hide from Home switcher",
            hideFromHomeDesc = "Data stays saved and remains editable here",
            newSimDetectedTitle = "New SIM detected",
            newSimDetectedBody = "We detected a new SIM card. Its SMS balances, alerts, and stats will stay completely separate from your Main SIM so your balances never mix.",
            nameThisSimLabel = "Name this SIM (optional)",
            keepSeparateButton = "Save & Keep Separate",
            moveTransactionToSim = "Move transaction to SIM",
            moveAccountToSim = "Move account to SIM",
            chooseTargetSim = "Choose destination SIM",
            movedToSimSuccess = "Moved cleanly to selected SIM",
            unknownSimNotice = "Some messages could not identify which SIM received them, so they were kept here safely.",
            simPermissionHonestyNote = "Dual-SIM limits: Android or phone makers may omit SIM IDs on older inbox SMS. When uncertain, messages stay in Unknown SIM instead of mixing into Main SIM, and full phone numbers are never stored or shown.",
            noAccountsForThisSim = "No bank accounts detected on this SIM yet.",
            noTransactionsForThisSim = "No transactions recorded on this SIM yet."
        ),
        detection = AccountDetectionStrings(
            appName = "PocketNest",
            appTagline = "Your money nest in your pocket",
            aboutAppTitle = "About PocketNest",
            newAccountDetectedTitle = "New account detected",
            newAccountDetectedQuestion = "A new bank-style SMS arrived from an unregistered sender. Would you like to add it as your account?",
            addAsMyAccountButton = "Add as my account",
            notMineButton = "Not mine",
            laterButton = "Later",
            setupNewAccountTitle = "Set Up Account",
            accountNameLabel = "Account name",
            accountNamePlaceholder = "e.g. Dashen Bank, Nib Bank",
            senderLabel = "Sender",
            detectedBalanceLabel = "Detected balance",
            detectedAmountLabel = "Detected amount",
            historyImportHint = "Matching past messages from this sender will be imported automatically into this SIM.",
            saveAndImportButton = "Save & Import",
            ignoredSendersTitle = "Ignored senders",
            ignoredSendersDesc = "Senders marked as Not mine stay silent until you allow them again",
            noIgnoredSenders = "No ignored senders yet.",
            allowAgainButton = "Allow again",
            customAccountsTitle = "Added accounts"
        )
    )

    private val am = Strings(
        navHome = "መነሻ",
        navActivity = "እንቅስቃሴ",
        navStatistics = "ስታቲስቲክስ",
        navSettings = "ቅንብሮች",
        addTransactionCd = "ግብይት ይጨምሩ",
        backCd = "ተመለስ",
        cancelLabel = "ይቅር",
        saveLabel = "አስቀምጥ",
        deleteLabel = "አጥፋ",
        editLabel = "አርትዕ",
        selectLabel = "ይምረጡ",
        clearLabel = "አጽዳ",
        allLabel = "ሁሉም",
        continueLabel = "ይቀጥሉ",
        skipLabel = "ለጊዜው ይለፉ",
        nextLabel = "ቀጣይ",
        finishLabel = "ይጀምሩ",

        onboardingBadge = "ከመስመር ውጭ • ብር • የግል",
        onboardingTitle = "ገንዘብዎን በብልሃት ይቆጣጠሩ",
        onboardingBody = "የኢትዮጵያ ብር ገቢና ወጪዎን በሙሉ ምስጢራዊነት ይከታተሉ። መረጃዎ በስልክዎ ላይ ብቻ ይቀመጣል፤ ያለ በይነመረብና ያለ መለያ ይሰራል።",
        welcomeLangTitle = "ቋንቋ ይምረጡ",
        welcomeLangSubtitle = "እባክዎ ለመተግበሪያው የሚጠቀሙበትን ቋንቋ ይምረጡ።",
        settingsChooseLanguage = "ቋንቋ ይምረጡ",
        langEnglishNative = "English",
        langAmharicNative = "አማርኛ",
        langOromoNative = "Afaan Oromoo",
        welcomeNameTitle = "እንኳን ደህና መጡ! ስምዎ ማን ይባላል?",
        welcomeNameSubtitle = "መተግበሪያውን በስምዎ ያዘጋጁ። በማንኛውም ጊዜ በቅንብሮች ውስጥ መቀየር ይችላሉ።",
        namePlaceholder = "ስምዎ (ለምሳሌ፦ አምርቲ)",
        clearNameCd = "ስም አጽዳ",
        profileAvatarCd = "የመገለጫ ምስል",
        guideTitle = "PocketNestን እንዴት እንደሚጠቀሙ",
        guideSubtitle = "በPocketNest ገንዘብዎን በሰላም ለመምራት ቀላል እና አክብሮታዊ መመሪያ።",
        guideStep1Title = "1. የባንክ አጭር መልዕክት (SMS)",
        guideStep1Body = "PocketNest የቴሌብር እና የባንክ ቀሪ ሂሳብዎን በራስ-ሰር እንዲያሳይ እባክዎ የSMS ፈቃድ ይስጡ።",
        guideStep2Title = "2. ቀሪ ሂሳብ እና አካውንቶች",
        guideStep2Body = "ጠቅላላ ቀሪ ሂሳብዎን እና የባንክ ካርዶችዎን በመነሻ ገጽ ላይ በአንድ እይታ ይመልከቱ።",
        guideStep3Title = "3. የቀን እና ዋና ደረጃዎች",
        guideStep3Body = "ገንዘብዎ ወዴት እንደሚሄድ ለማየት የቀን ወይም ዋና ግብይቶችን በወርቅ፣ ብር እና ነሐስ ሜዳሊያዎች ይመልከቱ።",
        guideStep4Title = "4. እንቅስቃሴ እና ስታቲስቲክስ",
        guideStep4Body = "ግብይቶችን በፍጥነት ለመፈለግ እንቅስቃሴን፣ ለቻርቶች እና ዝርዝር መግለጫዎች ደግሞ ስታቲስቲክስን ይጠቀሙ።",
        guideStep5Title = "5. የግል እና 100% ከመስመር ውጭ",
        guideStep5Body = "በእጅ ለመመዝገብ የመሀከለኛውን + ቁልፍ ይጫኑ። የPocketNest መረጃዎ በስልክዎ ላይ ብቻ ይቀመጣል፣ ፍጹምም የተጠበቀ ነው።",

        welcomeBack = "እንኳን ደህና መጡ",
        notificationsCd = "ማሳወቂያዎች",
        toggleThemeCd = "ገጽታ ቀይር",
        availableBalance = "ያለ ቀሪ ሂሳብ",
        fromSms = "ከSMS",
        manualLabel = "በእጅ",
        readyLabel = "ዝግጁ",
        latestBankBalances = "የቅርብ ጊዜ የባንክ ሂሳቦች",
        income = "ገቢ",
        incomes = "ገቢዎች",
        expense = "ወጪ",
        expenses = "ወጪዎች",
        myAccounts = "አካውንቶቼ",
        viewAll = "ሁሉንም ይመልከቱ",
        seeAll = "ሁሉንም ይመልከቱ",
        totalBalance = "ጠቅላላ ቀሪ ሂሳብ",
        balanceNotFoundInSms = "በSMS ቀሪ ሂሳብ አልተገኘም",
        excludedFromTotal = "ከድምሩ አልተካተተም",
        reasonNotFound = "ምክንያት፦ አልተገኘም",
        allowSmsCardsPrompt = "የCBE፣ አዋሽ፣ BOA እና ቴሌብር ካርዶችን ለማየት የመልዕክት ፈቃድ ይስጡ",
        allowLabel = "ፍቀድ",
        notNowLabel = "አሁን አይደለም",
        noBankBalanceInSmsYet = "እስካሁን በመልዕክቶች ውስጥ የባንክ ሂሳብ አልተገኘም",
        smsDialogTitle = "የባንክ መልዕክቶች ይነበቡ?",
        smsDialogIntro = "PocketNest የባንክ እና የቴሌብር ቀሪ ሂሳብዎን ከስልክዎ SMS በራስ-ሰር ማንበብ ይችላል።",
        smsDialogBullets = "• የCBE፣ አዋሽ፣ አቢሲኒያ እና ቴሌብር መልዕክቶችን በስልክዎ ላይ ብቻ ያነባል\n• 100% ከመስመር ውጭ — ምንም መረጃ አይላክም\n• አማራጭ ነው — በእጅ መመዝገብ ሁልጊዜ ይሰራል",
        dailyTransactions = "የዕለት ግብይቶች",
        trendingTransactions = "ታዋቂ ግብይቶች",
        latestTransactions = "የቅርብ ጊዜ ግብይቶች",
        noTransactionsYetHome = "እስካሁን ግብይቶች የሉም። ለመጀመር + ይጫኑ።",
        openFullViewCd = "ሙሉ እይታ ክፈት",
        yesterdayNotice = "ዛሬ ምንም ግብይት የለም • የትላንትናው እየታየ ነው",
        emptyToday = "ዛሬ ምንም ግብይቶች የሉም",
        emptyWeek = "በዚህ ሳምንት ምንም ግብይቶች የሉም",
        emptyMonth = "በዚህ ወር ምንም ግብይቶች የሉም",
        emptyExpensesYesterday = "ትላንት ምንም ወጪ የለም",
        emptyIncomesYesterday = "ትላንት ምንም ገቢ የለም",
        emptyExpensesToday = "ዛሬ ምንም ወጪ የለም",
        emptyIncomesToday = "ዛሬ ምንም ገቢ የለም",
        emptyExpensesPeriodPrefix = "ምንም ወጪ የለም በ",
        emptyIncomesPeriodPrefix = "ምንም ገቢ የለም በ",
        pendingSmsTapReview = "ለማረጋገጥ እና ለመመደብ ይንኩ",

        periodDaily = "ዕለታዊ",
        periodWeekly = "ሳምንታዊ",
        periodMonthly = "ወርሃዊ",
        periodMonth = "ወር",
        periodThreeMonths = "3 ወራት",
        periodYear = "ዓመት",
        todayLabel = "ዛሬ",
        yesterdayLabel = "ትላንት",
        thisWeekLabel = "ይህ ሳምንት",
        thisMonthLabel = "ይህ ወር",
        moneyIn = "ገቢ",
        moneyOut = "ወጪ",
        netLabel = "የተጣራ",
        rankedLabel = "በደረጃ",
        newestLabel = "አዲስ መጀመሪያ",
        oldestLabel = "ቆየት ያለ",
        highestAmountLabel = "ከፍተኛ መጠን",
        lowestAmountLabel = "ዝቅተኛ መጠን",
        filterInLabel = "ገቢ",
        filterOutLabel = "ወጪ",

        activityEmptySubtitle = "የጸደቁ ግብይቶች ታሪክ",
        pendingReview = "ማረጋገጫ የሚጠብቁ",
        approvedHistory = "የጸደቁ ታሪኮች",
        searchPlaceholder = "ምክንያት፣ ምድብ ወይም ባንክ ይፈልጉ...",
        searchCd = "ፈልግ",
        clearSearchCd = "ፍለጋ አጽዳ",
        filterLabel = "አጣራ",
        clearFilters = "ማጣሪያዎችን አጽዳ",
        typeLabel = "አይነት",
        amountLabel = "መጠን",
        customGreaterThan = "የሚበልጥ መጠን",
        activityEmptyCard = "እስካሁን የጸደቀ እንቅስቃሴ የለም። ከመነሻ ግብይቶችን ይጨምሩ።",
        noTransactionsMatch = "ተዛማጅ ግብይቶች አልተገኙም",
        tryAnotherFilter = "ሌላ ምድብ፣ ቃል ወይም የመጠን ማጣሪያ ይሞክሩ።",
        approveLabel = "አጽድቅ",
        rejectLabel = "ውድቅ",
        pendingBadge = "በመጠባበቅ ላይ",
        reasonLabel = "ምክንያት",
        typeReasonPlaceholder = "ምክንያቱን ይጻፉ (አማራጭ)",

        statsSubtitle = "የጸደቁ ገቢ እና ወጪዎች",
        statsOlderDataHint = "በዚህ ጊዜ ውስጥ መረጃ የለም። የቆዩ መልዕክቶችን ለማየት 'ዓመት' ይምረጡ።",
        incomeVsExpenses = "ገቢ ከ ወጪ",
        statsNoCashflow = "በዚህ ጊዜ ውስጥ የጸደቀ ገቢ ወይም ወጪ የለም።",
        tapToClear = "ለማጽዳት ይንኩ",
        tapBarForFigures = "ዝርዝር ለማየት አንዱን ይንኩ",
        spendingByCategory = "ወጪ በምድብ",
        tapCategoryDetails = "ዝርዝር ለማየት አንድ ምድብ ይንኩ",
        whereMoneyComingFrom = "የገቢ ምንጮች",
        tapSourceDetails = "ዝርዝር ለማየት ምንጭ ይንኩ",
        topSpendingReasons = "ዋና የወጪ ምክንያቶች",
        tapForDetails = "ለዝርዝር ይንኩ",
        spendingHighlights = "የወጪ ማጠቃለያ",
        noExpensesRecordedPeriod = "በዚህ ጊዜ ውስጥ የተመዘገበ ወጪ የለም።",
        biggestSingleExpense = "ትልቁ ነጠላ ወጪ",
        biggestReasonTotal = "ትልቁ የምክንያት ድምር",
        smallestExpense = "ትንሹ ወጪ",
        dailyReview = "የዕለት ግምገማ",
        weeklyReview = "የሳምንት ግምገማ",
        spentLabel = "ወጪ",
        receivedLabel = "ገቢ",
        vsYesterday = "ከትላንት ጋር",
        vsPrevDay = "ከቀዳሚው ቀን",
        vsLastWeek = "ካለፈው ሳምንት",
        noExpensesToday = "ዛሬ ምንም ወጪ የለም።",
        noExpensesThisWeek = "በዚህ ሳምንት ምንም ወጪ የለም።",
        noExpensesThisMonth = "በዚህ ወር የጸደቀ ወጪ የለም።",
        noIncomeToday = "ዛሬ ምንም ገቢ የለም።",
        noIncomeThisWeek = "በዚህ ሳምንት ምንም ገቢ የለም።",
        noIncomeThisMonth = "በዚህ ወር የጸደቀ ገቢ የለም።",

        settingsProfileName = "የግል ስም",
        settingsProfileNameEditTitle = "የግል ስም",
        settingsProfileNameEditDesc = "ሰላምታውን እና ገጽዎን ለማዘጋጀት እባክዎ ስምዎን ያስገቡ።",
        settingsProfileNotSet = "አልተሞላም",
        editProfileNameCd = "ስም ያስተካክሉ",
        settingsDarkTheme = "ጨለማ ገጽታ",
        settingsDarkEnabled = "ጨለማ ገጽታ ነቅቷል",
        settingsLightEnabled = "ብሩህ ገጽታ ነቅቷል",
        settingsLanguage = "ቋንቋ",
        settingsLanguageDesc = "English • አማርኛ • Afaan Oromoo",
        settingsHowToUse = "እንዴት መጠቀም ይቻላል",
        settingsHowToUseDesc = "የአጠቃቀም መመሪያውን በማንኛውም ጊዜ ይመልከቱ",
        settingsSmsDetection = "የSMS መለያ",
        settingsSmsActiveDesc = "በዚህ ስልክ ላይ ነቅቷል (የቴሌብር፣ CBE፣ አዋሽ፣ BOA መልዕክቶች በመጠባበቅ ላይ ይቀመጣሉ)።",
        settingsSmsOffDesc = "በነባሪ ጠፍቷል። ማጥፋት መለየቱን ወዲያውኑ ያቆማል፣ የተቀመጠ መረጃም አይጠፋም።",
        settingsSmsDeniedNotice = "የSMS ፈቃድ ተከልክሏል። በእጅ መመዝገብ ሁልጊዜ ይሰራል።",
        settingsSmsRevokedNotice = "የSMS ፈቃድ ተነስቷል። በእጅ መመዝገብ ሁልጊዜ ይሰራል።",
        settingsExportBackup = "ላክ እና ምትኬ",
        settingsExportBackupDesc = "ያለ በይነመረብ ፋይል መላክ እና ወደ ነበረበት መመለስ።",
        settingsExportCsv = "CSV ላክ",
        settingsBackupJson = "ምትኬ (JSON)",
        settingsRestoreJson = "መልስ (JSON)",
        settingsRestoreDialogTitle = "ከምትኬ ይመለስ?",
        settingsRestoreConfirm = "ቀይር እና መልስ",
        settingsAboutSmsTitle = "ስለ SMS ፈቃድ",
        settingsAboutSmsBody = "የSMS ፈቃድ አማራጭ ነው፤ ከቴሌብር፣ CBE፣ አዋሽ እና BOA የሚመጡ መልዕክቶችን በስልክዎ ላይ ብቻ ለማሳየት ይጠቅማል። በእጅ መመዝገብ ያለ SMS ፈቃድ ሁልጊዜ ይሰራል።",
        settingsPrivacyTitle = "ግላዊነት እና ከመስመር ውጭ ማከማቻ",
        settingsPrivacyBody = "በPocketNest ውስጥ ያሉ ሁሉም ግብይቶች፣ ምድቦች፣ ቀሪ ሂሳቦች እና ምክንያቶች በስልክዎ ላይ ብቻ ይቀመጣሉ። PocketNest የበይነመረብ ፈቃድ የለውም እና 100% ከመስመር ውጭ ይሰራል።",
        settingsVersionPrefix = "ስሪት",
        settingsBalanceVisibility = "የቀሪ ሂሳብ እይታ",
        settingsBalanceVisibilityDesc = "እያንዳንዱ የቀሪ ሂሳብ ካርድ (ጠቅላላ እና ሂሳቦቼ) የራሱ የዓይን ምልክት አለው።",
        settingsShowAllBalances = "ሁሉንም ቀሪ ሂሳቦች አሳይ",
        settingsAllBalancesShown = "ሁሉም ይታያሉ",
        hideAmountsCd = "መጠኖችን ደብቅ",
        showAmountsCd = "መጠኖችን አሳይ",
        settingsExportCsvSuccess = "ግብይቶች ወደ CSV ተልከዋል።",
        settingsJsonBackupSuccess = "የስልክ ምትኬ እንደ JSON ተቀምጧል።",
        statsExpenseVsIncome = "ገቢ ከ ወጪ",
        statsAccountScope = "የአካውንት ምርጫ",
        allAccounts = "ሁሉም አካውንቶች",
        statsNoCashflowToday = "ዛሬ የጸደቀ ገቢ ወይም ወጪ አልተመዘገበም።",
        statsNoCashflowThisWeek = "በዚህ ሳምንት የጸደቀ ገቢ ወይም ወጪ አልተመዘገበም።",

        notificationsTitle = "ማሳወቂያዎች",
        markAllRead = "ሁሉንም የተነበቡ አድርግ",
        noNotificationsYet = "እስካሁን ማሳወቂያዎች የሉም",
        noNotificationsDesc = "የባንክ SMS ማሳወቂያዎች እና ወርሃዊ መግለጫዎች እዚህ ይታያሉ።",

        addTransactionTitle = "ግብይት ጨምር",
        editTransactionTitle = "ግብይት አርትዕ",
        categoryLabel = "ምድብ",
        dateLabel = "ቀን",
        reasonNoteOptional = "ምክንያት / ማስታወሻ (አማራጭ)",
        autoCategoryDefaultHint = "ምክንያት መጻፍ ምድቡን በራስ-ሰር ይመድባል",
        deleteTransactionTitle = "ግብይቱ ይጥፋ?",
        deleteTransactionConfirm = "ይህን ግብይት ከስልክዎ ላይ ያጥፉት? ይህን መመለስ አይቻልም።",
        dateAndTimeLabel = "ቀን እና ሰዓት",
        reasonTapEditLabel = "ምክንያት (ለመቀየር አርትዕ ይንኩ)",
        reasonNoteLabel = "ምክንያት / ማስታወሻ",
        accountAndSourceLabel = "አካውንት እና ምንጭ",
        accountLabel = "አካውንት",
        balanceAfterLabel = "ቀሪ ሂሳብ",
        referenceLabel = "ማጣቀሻ",
        contextAndInsightsLabel = "ዝርዝር መረጃ",
        shareOfMonthIncome = "ከወሩ ገቢ ድርሻ",
        shareOfMonthSpending = "ከወሩ ወጪ ድርሻ",
        totalSpentLabel = "ጠቅላላ ወጪ",
        countLabel = "ብዛት",
        averageLabel = "አማካይ",
        mostExpensiveLabel = "ከፍተኛው ወጪ",
        leastExpensiveLabel = "ዝቅተኛው ወጪ",

        categoryManager = CategoryManagerStrings(
            homeTabDaily = "ዕለታዊ",
            homeTabTrending = "ታዋቂ",
            settingsCategories = "ምድቦች",
            settingsCategoriesDesc = "ስም ይቀይሩ፣ አዶ እና ቀለም ያብጁ ወይም አዲስ ይጨምሩ",
            categoriesTitle = "ምድቦች",
            categoriesSubtitle = "የምክንያት ምድቦችን ስም፣ አዶ እና ቀለም ያስተካክሉ",
            newCategoryTitle = "አዲስ ምድብ",
            editCategoryTitle = "ምድብ አርትዕ",
            categoryNameLabel = "የምድብ ስም",
            categoryNamePlaceholder = "ለምሳሌ፦ ቡና፣ መጽሐፍ፣ ትራንስፖርት",
            categoryCustomBadge = "ብጁ",
            colorLabel = "ቀለም",
            iconLabel = "አዶ",
            addCategoryButton = "ምድብ ጨምር",
            saveChangesButton = "ለውጦችን አስቀምጥ",
            deleteCategoryTitle = "ምድቡ ይጥፋ?",
            moveTransactionsToLabel = "ግብይቶቹን ወደዚህ አዛውር",
            mergeCategoryLabel = "ከሌላ ምድብ ጋር አዋህድ",
            mergeIntoTitle = "ወደዚህ አዋህድ...",
            mergeButton = "አዋህድ",
            errCategoryNameEmpty = "እባክዎ የምድብ ስም ያስገቡ።",
            errCategoryDuplicate = "በዚህ ስም ሌላ ምድብ አስቀድሞ አለ።",
            errCategoryProtected = "\"Not found\" የስርዓት መጠባበቂያ ምድብ ስለሆነ መቀየር አይቻልም።",
            editCategoryCd = "ምድብ አርትዕ",
            addCategoryCd = "አዲስ ምድብ ጨምር",
            deleteCategoryCd = "ምድብ አጥፋ",
            notFoundCategoryProtectedHint = "ምድብ ያልተገኘላቸው ግብይቶች መጠባበቂያ።"
        ),
        sim = SimStrings(
            mainSimDefaultName = "ዋና SIM",
            unknownSimDefaultName = "ያልታወቀ SIM",
            activeSimLabel = "ንቁ SIM",
            simProfileLabel = "የSIM መገለጫ",
            settingsSimProfilesTitle = "የSIM መገለጫዎች",
            settingsSimProfilesDesc = "ቀሪ ሂሳብን፣ ስታቲስቲክስን እና ማሳወቂያዎችን በSIM ይለዩ",
            manageSimTitle = "የSIM መገለጫዎችን ያስተዳድሩ",
            manageSimSubtitle = "የእያንዳንዱን SIM ቀሪ ሂሳብ፣ እንቅስቃሴ እና ድምር በተናጠል ያስቀምጡ",
            editSimTitle = "የSIM መገለጫ አርትዕ",
            simNameLabel = "የSIM ስም",
            simNamePlaceholder = "ለምሳሌ፦ ዋና SIM፣ ጓደኛ፣ ሥራ",
            setAsMainSim = "ዋና SIM አድርግ",
            mainBadge = "ዋና",
            hiddenBadge = "የተደበቀ",
            hideFromHomeSwitch = "ከመነሻ ማዞሪያ ደብቅ",
            hideFromHomeDesc = "መረጃው አይጠፋም፤ እዚህ ማስተካከል ይቻላል",
            newSimDetectedTitle = "አዲስ SIM ተገኝቷል",
            newSimDetectedBody = "አዲስ SIM ካርድ ተገኝቷል። ከዚህ SIM የሚመጡ ቀሪ ሂሳቦች፣ ማሳወቂያዎች እና ስታቲስቲክስ ከዋናው SIMዎ ጋር እንዳይቀላቀሉ በተናጠል ይቀመጣሉ።",
            nameThisSimLabel = "ለዚህ SIM ስም ይስጡ (አማራጭ)",
            keepSeparateButton = "አስቀምጥና ለይተህ ያዝ",
            moveTransactionToSim = "ግብይቱን ወደ ሌላ SIM አዛውር",
            moveAccountToSim = "አካውንቱን ወደ ሌላ SIM አዛውር",
            chooseTargetSim = "መድረሻ SIM ይምረጡ",
            movedToSimSuccess = "ወደ ተመረጠው SIM በተሳካ ሁኔታ ተዛውሯል",
            unknownSimNotice = "አንዳንድ መልዕክቶች የየትኛው SIM እንደሆኑ ማወቅ ስላልተቻለ በጥንቃቄ እዚህ ተለይተው ተቀምጠዋል።",
            simPermissionHonestyNote = "የሁለት SIM ገደብ፦ አንድሮይድ ወይም የስልክ አምራቾች በቆዩ SMS ላይ የSIM መለያ ላያሳዩ ይችላሉ። ሲጠራጠር መልዕክቶች ከዋናው SIM እንዳይቀላቀሉ በ«ያልታወቀ SIM» ውስጥ ይቀመጣሉ፤ ሙሉ ስልክ ቁጥርም በፍጹም አይቀመጥም።",
            noAccountsForThisSim = "በዚህ SIM ላይ የተገኘ የባንክ አካውንት ገና የለም።",
            noTransactionsForThisSim = "በዚህ SIM ላይ የተመዘገበ ግብይት ገና የለም።"
        ),
        detection = AccountDetectionStrings(
            appName = "PocketNest",
            appTagline = "የገንዘብዎ ጎጆ በኪስዎ",
            aboutAppTitle = "ስለ PocketNest",
            newAccountDetectedTitle = "አዲስ አካውንት ተገኝቷል",
            newAccountDetectedQuestion = "እስካሁን ካልተመዘገበ ላኪ የባንክ መልዕክት ደርሷል። እንደ ራስዎ አካውንት ማከል ይፈልጋሉ?",
            addAsMyAccountButton = "እንደ አካውንቴ ጨምር",
            notMineButton = "የእኔ አይደለም",
            laterButton = "በኋላ",
            setupNewAccountTitle = "አዲስ አካውንት ያክሉ",
            accountNameLabel = "የአካውንት ስም",
            accountNamePlaceholder = "ለምሳሌ፦ ዳሸን ባንክ፣ ንብ ባንክ",
            senderLabel = "ላኪ",
            detectedBalanceLabel = "የተገኘ ቀሪ ሂሳብ",
            detectedAmountLabel = "የተገኘ መጠን",
            historyImportHint = "ከዚህ ላኪ የመጡ የቆዩ የSMS መልዕክቶች በራስ-ሰር ወደዚህ SIM ይገባሉ።",
            saveAndImportButton = "አስቀምጥና አስገባ",
            ignoredSendersTitle = "ችላ የተባሉ ላኪዎች",
            ignoredSendersDesc = "«የእኔ አይደለም» የተባሉ ላኪዎችን መልሰው እስኪፈቅዱ ድረስ አይጠየቁም",
            noIgnoredSenders = "እስካሁን ችላ የተባለ ላኪ የለም።",
            allowAgainButton = "እንደገና ፍቀድ",
            customAccountsTitle = "የተጨመሩ አካውንቶች"
        )
    )

    // Natural Wellega / Wallagga Afaan Oromoo — polite and respectful tone
    private val om = Strings(
        navHome = "Mana",
        navActivity = "Sochii",
        navStatistics = "Istaatistiksii",
        navSettings = "Qindaa'ina",
        addTransactionCd = "Galmee dabalaa",
        backCd = "Deebi'aa",
        cancelLabel = "Dhiisaa",
        saveLabel = "Olkaa'aa",
        deleteLabel = "Haqaa",
        editLabel = "Sirreessaa",
        selectLabel = "Filadhaa",
        clearLabel = "Haqaa",
        allLabel = "Hunda",
        continueLabel = "Itti fufaa",
        skipLabel = "Ammaaf irra darbaa",
        nextLabel = "Kan itti aanu",
        finishLabel = "Eegalaa",

        onboardingBadge = "Ofdanda'aa • Qarshii (ETB) • Iccitii",
        onboardingTitle = "Maallaqa Keessan Sirriitti To'adhaa",
        onboardingBody = "Galii fi baasii keessan Qarshii Itoophiyaatiin iccitii guutuun hordofaa. Odeeffannoon keessan bilbila keessan qofa irra taa'a; interneetii fi galmee hin barbaadu.",
        welcomeLangTitle = "Afaan filadhaa",
        welcomeLangSubtitle = "Appii kanaaf afaan isiniif tolu filadhaa.",
        settingsChooseLanguage = "Afaan filadhaa",
        langEnglishNative = "English",
        langAmharicNative = "አማርኛ",
        langOromoNative = "Afaan Oromoo",
        welcomeNameTitle = "Baga nagaan dhuftan! Maqaan keessan eenyu?",
        welcomeNameSubtitle = "Fuula keessan maqaa keessaniin bareechisaa. Yeroo barbaaddan Qindaa'ina keessatti jijjiiruu dandeessu.",
        namePlaceholder = "Maqaa keessan (fkn. Amartii)",
        clearNameCd = "Maqaa haqaa",
        profileAvatarCd = "Mallattoo maqaa",
        guideTitle = "Akkaataa PocketNest itti fayyadaman",
        guideSubtitle = "PocketNest keessatti maallaqa keessan salphaatti fi tasgabbiin to'achuuf qajeelfama gabaabaa.",
        guideStep1Title = "1. Ergaa Baankii (SMS)",
        guideStep1Body = "PocketNest ergaa Telebirr fi baankota keessanii ofumaan dubbisee herrega keessan akka agarsiisuuf, maaloo eeyyama SMS kennaa.",
        guideStep2Title = "2. Qarshii Hafe fi Kaardiiwwan",
        guideStep2Body = "Qarshii harkaa qabdanii fi kaardiiwwan herregaa keessan bakka tokkotti ilaalaa.",
        guideStep3Title = "3. Sadarkaa Guyyaa fi Yeroo",
        guideStep3Body = "Maallaqni keessan eessatti akka oolu sadarkaa meedaaliyaa warqee, meetii fi naahaasaatiin ilaalaa.",
        guideStep4Title = "4. Sochii fi Istaatistiksii",
        guideStep4Body = "Sochii keessatti galmeewwan dafanii barbaadaa; chaartii fi xiinxalaaf immoo Istaatistiksii fayyadamaa.",
        guideStep5Title = "5. Iccitii Guutuu fi Ofdanda'aa",
        guideStep5Body = "Harkaatiin galchuuf mallattoo + gidduu tuqaa. Odeeffannoon PocketNest keessan bilbila keessan qofa irra taa'a; iccitiin keessan guutummaatti eegamaadha.",

        welcomeBack = "Baga nagaan deebitan",
        notificationsCd = "Beeksisa",
        toggleThemeCd = "Bifa jijjiiraa",
        availableBalance = "Qarshii Jiru",
        fromSms = "SMS irraa",
        manualLabel = "Harkaan",
        readyLabel = "Qophaa'aa",
        latestBankBalances = "Herrega baankii dhihoo",
        income = "Galii",
        incomes = "Galiiwwan",
        expense = "Baasii",
        expenses = "Baasiiwwan",
        myAccounts = "Herrega koo",
        viewAll = "Hunda ilaalaa",
        seeAll = "Hunda ilaalaa",
        totalBalance = "Qarshii Waliigalaa",
        balanceNotFoundInSms = "SMS keessatti qarshiin hin argamne",
        excludedFromTotal = "Waliigala keessa hin jiru",
        reasonNotFound = "Sababa: Hin argamne",
        allowSmsCardsPrompt = "Kaardiiwwan CBE, Awash, BOA fi Telebirr arguuf eeyyama ergaa kennaa",
        allowLabel = "Eeyyamaa",
        notNowLabel = "Amma miti",
        noBankBalanceInSmsYet = "Ammaaf ergaa keessatti herregni baankii hin argamne",
        smsDialogTitle = "Ergaa Baankii Dubbisuu?",
        smsDialogIntro = "PocketNest ergaa SMS bilbila keessanii irraa herrega baankii fi Telebirr ofumaan argachuu danda'a.",
        smsDialogBullets = "• Ergaa CBE, Awash, Abyssinia fi Telebirr bilbila qofa irratti dubbisa\n• 100% ofdanda'aa — odeeffannoon gara alaa hin ergamu\n• Dirqama miti — harkaan galchuun yeroo hunda ni hojjeta",
        dailyTransactions = "Hojii guyyaa",
        trendingTransactions = "Gurguddoo",
        latestTransactions = "Galmeewwan dhihoo",
        noTransactionsYetHome = "Ammaaf galmeen hin jiru. Jalqabuuf + tuqaa.",
        openFullViewCd = "Guutuu isaa banaa",
        yesterdayNotice = "Har'a galmeen hin jiru • Kan kaleessaa agarsiisaa jira",
        emptyToday = "Har'a ammaaf galmeen hin jiru",
        emptyWeek = "Torban kana ammaaf galmeen hin jiru",
        emptyMonth = "Ji'a kana ammaaf galmeen hin jiru",
        emptyExpensesYesterday = "Kaleessa baasiin hin jiru",
        emptyIncomesYesterday = "Kaleessa galiin hin jiru",
        emptyExpensesToday = "Har'a ammaaf baasiin hin jiru",
        emptyIncomesToday = "Har'a ammaaf galiin hin jiru",
        emptyExpensesPeriodPrefix = "Baasiin hin jiru:",
        emptyIncomesPeriodPrefix = "Galiin hin jiru:",
        pendingSmsTapReview = "Ilaaluu fi ramaduuf tuqaa",

        periodDaily = "Guyyaa",
        periodWeekly = "Torban",
        periodMonthly = "Ji'a",
        periodMonth = "Ji'a",
        periodThreeMonths = "Ji'a 3",
        periodYear = "Waggaa",
        todayLabel = "Har'a",
        yesterdayLabel = "Kaleessa",
        thisWeekLabel = "Torban kana",
        thisMonthLabel = "Ji'a kana",
        moneyIn = "Galii",
        moneyOut = "Baasii",
        netLabel = "Hafe",
        rankedLabel = "Sadarkaa",
        newestLabel = "Haaraa dura",
        oldestLabel = "Kan duraa",
        highestAmountLabel = "Qarshii guddaa",
        lowestAmountLabel = "Qarshii xiqqaa",
        filterInLabel = "Galii",
        filterOutLabel = "Baasii",

        activityEmptySubtitle = "Seenaa galmeewwan mirkanaa'anii",
        pendingReview = "Mirkaneessa eegaa jira",
        approvedHistory = "Seenaa mirkanaa'e",
        searchPlaceholder = "Sababa, gosa, ykn baankii barbaadaa...",
        searchCd = "Barbaadaa",
        clearSearchCd = "Barbaacha haqaa",
        filterLabel = "Calalaa",
        clearFilters = "Calala haqaa",
        typeLabel = "Gosa",
        amountLabel = "Qarshii",
        customGreaterThan = "Kana caalu",
        activityEmptyCard = "Ammaaf sochiin mirkanaa'e hin jiru. Mana irraa galmee dabalaa.",
        noTransactionsMatch = "Galmeen walsimu hin argamne",
        tryAnotherFilter = "Gosa biraa, jecha ykn calala qarshii yaalaa.",
        approveLabel = "Mirkaneessaa",
        rejectLabel = "Dhiisaa",
        pendingBadge = "Eegaa jira",
        reasonLabel = "Sababa",
        typeReasonPlaceholder = "Sababa barreessaa (dirqama miti)",

        statsSubtitle = "Galii fi baasii mirkanaa'e",
        statsOlderDataHint = "Yeroo kana keessa galmeen hin jiru. Ergaa duraa arguuf 'Waggaa' yaalaa.",
        incomeVsExpenses = "Galii fi Baasii",
        statsNoCashflow = "Yeroo kana keessa galii ykn baasiin mirkanaa'e hin jiru.",
        tapToClear = "Haquuf tuqaa",
        tapBarForFigures = "Lakkoofsa arguuf tokko tuqaa",
        spendingByCategory = "Baasii gosaan",
        tapCategoryDetails = "Bal'ina arguuf gosa tokko tuqaa",
        whereMoneyComingFrom = "Madda galii",
        tapSourceDetails = "Bal'ina arguuf madda tokko tuqaa",
        topSpendingReasons = "Sababoota baasii gurguddoo",
        tapForDetails = "Bal'inaaf tuqaa",
        spendingHighlights = "Guduunfaa baasii",
        noExpensesRecordedPeriod = "Yeroo kana keessa baasiin galmaa'e hin jiru.",
        biggestSingleExpense = "Baasii guddaa tokko",
        biggestReasonTotal = "Ida'ama sababa guddaa",
        smallestExpense = "Baasii xiqqaa",
        dailyReview = "Gamaaggama guyyaa",
        weeklyReview = "Gamaaggama torbanii",
        spentLabel = "Baasii",
        receivedLabel = "Galii",
        vsYesterday = "kaleessaan yoo ilaalamu",
        vsPrevDay = "guyyaa duraa waliin",
        vsLastWeek = "torban darbe waliin",
        noExpensesToday = "Har'a baasiin hin jiru.",
        noExpensesThisWeek = "Torban kana baasiin hin jiru.",
        noExpensesThisMonth = "Ji'a kana baasiin mirkanaa'e hin jiru.",
        noIncomeToday = "Har'a galiin hin jiru.",
        noIncomeThisWeek = "Torban kana galiin hin jiru.",
        noIncomeThisMonth = "Ji'a kana galiin mirkanaa'e hin jiru.",

        settingsProfileName = "Maqaa",
        settingsProfileNameEditTitle = "Maqaa Keessan",
        settingsProfileNameEditDesc = "Nagaa fi fuula keessan bareechisuuf maaloo maqaa keessan galchaa.",
        settingsProfileNotSet = "Hin galchine",
        editProfileNameCd = "Maqaa sirreessaa",
        settingsDarkTheme = "Bifa dukkanaa'aa",
        settingsDarkEnabled = "Bifni dukkanaa'aan banameera",
        settingsLightEnabled = "Bifni ifaan banameera",
        settingsLanguage = "Afaan",
        settingsLanguageDesc = "English • አማርኛ • Afaan Oromoo",
        settingsHowToUse = "Akkaataa itti fayyadaman",
        settingsHowToUseDesc = "Qajeelfama yeroo barbaaddan ilaalaa",
        settingsSmsDetection = "Sakatta'iinsa SMS",
        settingsSmsActiveDesc = "Bilbila kana irratti banaadha (ergaan Telebirr, CBE, Awash, BOA eegaa jirutti olkaa'ama).",
        settingsSmsOffDesc = "Cufaadhuma. Cufuun sakatta'iinsa dhaaba; odeeffannoon olkaa'ame garuu ni tura.",
        settingsSmsDeniedNotice = "Eeyyamni SMS hin kennamne. Harkaan galchuun yeroo hunda ni hojjeta.",
        settingsSmsRevokedNotice = "Eeyyamni SMS dhaabameera. Harkaan galchuun yeroo hunda ni hojjeta.",
        settingsExportBackup = "Erguu fi Kuufama",
        settingsExportBackupDesc = "Interneetii malee faayilii baasuu fi deebisuuf.",
        settingsExportCsv = "CSV Baasaa",
        settingsBackupJson = "Kuufama (JSON)",
        settingsRestoreJson = "Deebisaa (JSON)",
        settingsRestoreDialogTitle = "Kuufama irraa deebisuu?",
        settingsRestoreConfirm = "Bakka buusii deebisi",
        settingsAboutSmsTitle = "Waa'ee eeyyama SMS",
        settingsAboutSmsBody = "Eeyyamni SMS dirqama miti; ergaa Telebirr, CBE, Awash fi BOA bilbila keessan qofa irratti agarsiisuuf gargaara. Harkaan galchuun eeyyama SMS malee yeroo hunda ni hojjeta.",
        settingsPrivacyTitle = "Iccitii fi Kuusaa Ofdanda'aa",
        settingsPrivacyBody = "Galmeen, gosoonni, qarshiin hafee fi sababoonni PocketNest hundi bilbila keessan qofa irratti olkaa'amu. PocketNest eeyyama interneetii hin qabu; 100% ofdanda'aadha.",
        settingsVersionPrefix = "Gosa",
        settingsBalanceVisibility = "Mul'ina baalaansii",
        settingsBalanceVisibilityDesc = "Kaardiin baalaansii tokkoon tokkoon isaa (Waliigalaa fi Herrega koo) mallattoo ijaa ofii isaa qaba.",
        settingsShowAllBalances = "Baalaansii hunda agarsiisi",
        settingsAllBalancesShown = "Hundi ni mul'atu",
        hideAmountsCd = "Qarshii dhoksi",
        showAmountsCd = "Qarshii agarsiisi",
        settingsExportCsvSuccess = "Galmeen gara CSVtti baheera.",
        settingsJsonBackupSuccess = "Kuufamni akka JSONtti olkaa'ameera.",
        statsExpenseVsIncome = "Galii fi Baasii",
        statsAccountScope = "Filannoo herregaa",
        allAccounts = "Herrega hunda",
        statsNoCashflowToday = "Har'a galii ykn baasiin mirkanaa'e hin galmoofne.",
        statsNoCashflowThisWeek = "Torban kana galii ykn baasiin mirkanaa'e hin galmoofne.",

        notificationsTitle = "Beeksisa",
        markAllRead = "Hunda dubbifame godhaa",
        noNotificationsYet = "Ammaaf beeksisni hin jiru",
        noNotificationsDesc = "Beeksisni SMS baankii fi gabaasni ji'aa asitti mul'atu.",

        addTransactionTitle = "Galmee Dabalaa",
        editTransactionTitle = "Galmee Sirreessaa",
        categoryLabel = "Gosa",
        dateLabel = "Guyyaa",
        reasonNoteOptional = "Sababa / Yaadannoo (dirqama miti)",
        autoCategoryDefaultHint = "Sababa barreessuun gosa isaa ofumaan ramada",
        deleteTransactionTitle = "Galmee haquu?",
        deleteTransactionConfirm = "Galmee kana bilbila keessan irraa haquu barbaadduu? Deebisuun hin danda'amu.",
        dateAndTimeLabel = "Guyyaa fi yeroo",
        reasonTapEditLabel = "Sababa (sirreessuuf tuqaa)",
        reasonNoteLabel = "Sababa / Yaadannoo",
        accountAndSourceLabel = "Herregaa fi Madda",
        accountLabel = "Herrega",
        balanceAfterLabel = "Qarshii hafe",
        referenceLabel = "Lakk. wabi",
        contextAndInsightsLabel = "Odeeffannoo dabalataa",
        shareOfMonthIncome = "Qooda galii ji'aa",
        shareOfMonthSpending = "Qooda baasii ji'aa",
        totalSpentLabel = "Baasii waliigalaa",
        countLabel = "Lakkoofsa",
        averageLabel = "Giddugaleessa",
        mostExpensiveLabel = "Isa guddaa",
        leastExpensiveLabel = "Isa xiqqaa",

        categoryManager = CategoryManagerStrings(
            homeTabDaily = "Guyyaa",
            homeTabTrending = "Gurguddoo",
            settingsCategories = "Gosoota",
            settingsCategoriesDesc = "Maqaa, mallattoo fi bifa sirreessaa ykn haaraa dabalaa",
            categoriesTitle = "Gosoota",
            categoriesSubtitle = "Maqaa, mallattoo fi bifa sababoota keessanii to'adhaa",
            newCategoryTitle = "Gosa Haaraa",
            editCategoryTitle = "Gosa Sirreessaa",
            categoryNameLabel = "Maqaa Gosa",
            categoryNamePlaceholder = "fkn. Buna, Kitaaba, Geejjiba",
            categoryCustomBadge = "Kan mataa",
            colorLabel = "Bifa",
            iconLabel = "Mallattoo",
            addCategoryButton = "Gosa Dabalaa",
            saveChangesButton = "Jijjiirama Olkaa'aa",
            deleteCategoryTitle = "Gosa kana haquu?",
            moveTransactionsToLabel = "Galmeewwan isaa gara kanaatti dabarsi",
            mergeCategoryLabel = "Gosa biraa waliin maki",
            mergeIntoTitle = "Gara kanaatti maki...",
            mergeButton = "Maki",
            errCategoryNameEmpty = "Maaloo maqaa gosaa galchaa.",
            errCategoryDuplicate = "Gosti maqaa kana qabu duraan jira.",
            errCategoryProtected = "\"Not found\" gosa eegduu sirnaa waan ta'eef jijjiiramuu hin danda'u.",
            editCategoryCd = "Gosa sirreessaa",
            addCategoryCd = "Gosa haaraa dabalaa",
            deleteCategoryCd = "Gosa haqaa",
            notFoundCategoryProtectedHint = "Gosa eegduu galmee sababa hin qabneef."
        ),
        sim = SimStrings(
            mainSimDefaultName = "SIM Ijoo",
            unknownSimDefaultName = "SIM Hin Beekamne",
            activeSimLabel = "SIM Hojjechaa",
            simProfileLabel = "Haala SIM",
            settingsSimProfilesTitle = "Qindaa'ina SIM",
            settingsSimProfilesDesc = "Qarshii, istaatistiksii fi beeksisa SIM dhaan addaan baasaa",
            manageSimTitle = "SIM Keessan To'adhaa",
            manageSimSubtitle = "Qarshii fi sochii tokkoon tokkoon SIM addaan eegaa",
            editSimTitle = "Haala SIM Sirreessaa",
            simNameLabel = "Maqaa SIM",
            simNamePlaceholder = "fkn. SIM Ijoo, Hiriyaa, Hojii",
            setAsMainSim = "SIM Ijoo godhaa",
            mainBadge = "Ijoo",
            hiddenBadge = "Dhokfame",
            hideFromHomeSwitch = "Filannoo Manaa irraa dhoksi",
            hideFromHomeDesc = "Odeeffannoon olkaa'ame ni tura; asitti sirreessuun ni danda'ama",
            newSimDetectedTitle = "SIM haaraan argameera",
            newSimDetectedBody = "Kaardiin SIM haaraan argameera. Qarshiin, beeksisnii fi istaatistiksiin isaa SIM Ijoo keessan waliin akka hin makamne addaan ni eegama.",
            nameThisSimLabel = "Maqaa SIM kanaa kennaa (dirqama miti)",
            keepSeparateButton = "Olkaa'ii Addaan Eegi",
            moveTransactionToSim = "Galmee gara SIM biraatti dabarsi",
            moveAccountToSim = "Herrega gara SIM biraatti dabarsi",
            chooseTargetSim = "SIM itti darbu filadhaa",
            movedToSimSuccess = "Gara SIM filatameetti milkaa'inaan darbeera",
            unknownSimNotice = "Ergaawwan tokko tokko SIM kamitti akka dhufan addaan baasuun waan hin danda'amneef asitti addaan eegamaniiru.",
            simPermissionHonestyNote = "Daangaa SIM lamaa: Android ykn hojjettoonni bilbilaa ergaawwan durii irratti ID SIM dhiisuu danda'u. Yoo hin mirkanaa'in, ergaawwan SIM Ijoo waliin akka hin makamne SIM Hin Beekamne keessa taa'u; lakkoofsi bilbilaa guutuun gonkumaa hin olkaa'amu.",
            noAccountsForThisSim = "Ammaaf SIM kana irratti herregni baankii hin argamne.",
            noTransactionsForThisSim = "Ammaaf SIM kana irratti galmeen hin galmaa'in."
        ),
        detection = AccountDetectionStrings(
            appName = "PocketNest",
            appTagline = "Man'ee maallaqa keessanii kiisii keessan keessa",
            aboutAppTitle = "Waa'ee PocketNest",
            newAccountDetectedTitle = "Herregni haaraan argameera",
            newAccountDetectedQuestion = "Ergaan baankii fakkaatu ergaa galmaa'e ala irraa dhufeera. Akka herrega keessaniitti dabaluu barbaadduu?",
            addAsMyAccountButton = "Akka herrega kootti dabalaa",
            notMineButton = "Kan koo miti",
            laterButton = "Booda",
            setupNewAccountTitle = "Herrega Haaraa Dabalaa",
            accountNameLabel = "Maqaa herregaa",
            accountNamePlaceholder = "fkn. Dashen Bank, Nib Bank",
            senderLabel = "Ergaa",
            detectedBalanceLabel = "Baalaansii argame",
            detectedAmountLabel = "Qarshii argame",
            historyImportHint = "Ergaawwan SMS duraan ergaa kana irraa dhufan ofumaan gara SIM kanaatti ni galu.",
            saveAndImportButton = "Olkaa'aa fi Galchaa",
            ignoredSendersTitle = "Ergitoota dhiifaman",
            ignoredSendersDesc = "Ergitoota «Kan koo miti» jettan hanga deebistanii eeyyamtanitti hin gaafatamtan",
            noIgnoredSenders = "Ammaaf ergaan dhiifame hin jiru.",
            allowAgainButton = "Ammalle eeyyamaa",
            customAccountsTitle = "Herregawwan dabalame"
        )
    )

    fun get(languageCode: String): Strings = when (languageCode.lowercase()) {
        "am" -> am
        "om" -> om
        else -> en
    }
}
