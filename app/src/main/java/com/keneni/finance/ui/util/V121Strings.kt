package com.keneni.finance.ui.util

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Localized strings for PocketNest v1.2.1 Preservation in English (en),
 * Amharic (am), and Wellega Afaan Oromoo (om).
 */
data class V121Strings(
    val preservedMoneyTitle: String,
    val totalBalanceLabel: String,
    val preservedLabel: String,
    val freeToSpendLabel: String,
    val tapToManageHint: String,
    val nonePreservedYet: String,
    val shortfallWarning: (String) -> String,
    val shortfallShortBadge: (String) -> String,
    val dueTodayBadge: (Int) -> String,
    val dueReminderBanner: (String, String) -> String,
    val addButton: String,
    val editButton: String,
    val deleteButton: String,
    val markPaidButton: String,
    val cancelPreserveButton: String,
    val saveButton: String,
    val closeButton: String,
    val reasonLabel: String,
    val reasonPlaceholder: String,
    val amountLabel: String,
    val payDateOptionalLabel: String,
    val pickDateButton: String,
    val clearDateButton: String,
    val accountOptionalLabel: String,
    val allAccountsOption: String,
    val noteOptionalLabel: String,
    val validationReasonRequired: String,
    val validationAmountPositive: String,
    val emptyListTitle: String,
    val emptyListBody: String,
    val predictionCardTitle: String,
    val predictionWithPreserved: (Int, String, String, String, String?) -> String,
    val predictionNoPreserved: (Int, String) -> String,
    val predictionAlreadyEmpty: String,
    val predictionInsufficientData: String,
    val predictionZeroSpend: String,
    val predictionNoBalance: String,
    val predictionCompactLine: (Int, String) -> String,
    val predictionCompactEmpty: String,
    val chartTitle: String,
    val chartPlannedLegend: String,
    val chartActualLegend: String,
    val chartEmptyState: String,
    val markPaidDialogTitle: (String) -> String,
    val markPaidDialogBody: (String) -> String,
    val markPaidRecordExpenseToggle: (String) -> String,
    val markPaidConfirmButton: String,
    val cancelPreserveDialogTitle: (String) -> String,
    val cancelPreserveDialogBody: String,
    val deleteDialogTitle: (String) -> String,
    val deleteDialogBody: String,
    val payDatePrefix: (String) -> String,
    val spendWarningMessage: (String, String, String) -> String,
    val spendWarningShortfallMessage: (String, String, String) -> String,
    val spendWarningTitle: String,
    val accountPreservedNote: (String, String) -> String,
    val hiddenMask: String = "••••"
)

object V121Localization {

    val english = V121Strings(
        preservedMoneyTitle = "Preserved money",
        totalBalanceLabel = "Total balance",
        preservedLabel = "Preserved",
        freeToSpendLabel = "Free to spend",
        tapToManageHint = "Tap to manage",
        nonePreservedYet = "No money preserved yet",
        shortfallWarning = { short -> "Shortfall: balance is $short below your preserved money." },
        shortfallShortBadge = { short -> "Short by $short" },
        dueTodayBadge = { count -> if (count == 1) "1 due today" else "$count due" },
        dueReminderBanner = { reason, amount -> "Pay day arrived for $reason ($amount). Mark paid when done." },
        addButton = "Add",
        editButton = "Edit",
        deleteButton = "Delete",
        markPaidButton = "Mark Paid",
        cancelPreserveButton = "Cancel preserve",
        saveButton = "Save",
        closeButton = "Cancel",
        reasonLabel = "Reason",
        reasonPlaceholder = "e.g. Laundry, Rent, School fee",
        amountLabel = "Amount (ETB)",
        payDateOptionalLabel = "Pay date (optional)",
        pickDateButton = "Pick date",
        clearDateButton = "Clear",
        accountOptionalLabel = "Account / SIM (optional)",
        allAccountsOption = "Any account (total balance)",
        noteOptionalLabel = "Note (optional)",
        validationReasonRequired = "Please enter a reason name.",
        validationAmountPositive = "Please enter an amount greater than 0.",
        emptyListTitle = "Nothing preserved yet",
        emptyListBody = "Set aside money for laundry, bills, or upcoming payments. Your bank balance stays unchanged, while warnings protect it.",
        predictionCardTitle = "When free money may finish",
        predictionWithPreserved = { days, date, reason, amount, payDate ->
            val untilText = if (!payDate.isNullOrBlank()) " until $payDate" else ""
            "At your usual spending, your free money may finish in about $days days (around $date). Preserved $reason $amount stays safe$untilText."
        },
        predictionNoPreserved = { days, date ->
            "At your usual spending, your free money may finish in about $days days (around $date)."
        },
        predictionAlreadyEmpty = "Your free-to-spend money is at 0 right now because your balance is fully reserved or below your preserved total.",
        predictionInsufficientData = "Not enough recent spending history yet to estimate a date honestly.",
        predictionZeroSpend = "No recent spending detected, so your free money is not declining right now.",
        predictionNoBalance = "No bank balance detected yet to calculate a prediction.",
        predictionCompactLine = { days, date -> "Free money may last ~$days days ($date)" },
        predictionCompactEmpty = "No free money left",
        chartTitle = "Free money trend",
        chartPlannedLegend = "Planned decline",
        chartActualLegend = "Recent trend",
        chartEmptyState = "Add a few days of transactions to see your trend chart.",
        markPaidDialogTitle = { reason -> "Mark $reason as Paid?" },
        markPaidDialogBody = { amount -> "This releases $amount from your preserved money so it is no longer held aside." },
        markPaidRecordExpenseToggle = { reason -> "Also record as expense ($reason)" },
        markPaidConfirmButton = "Mark Paid",
        cancelPreserveDialogTitle = { reason -> "Cancel preserving $reason?" },
        cancelPreserveDialogBody = "This releases the money back to free-to-spend without recording any expense.",
        deleteDialogTitle = { reason -> "Delete $reason?" },
        deleteDialogBody = "This removes the preservation entry permanently without changing your balance.",
        payDatePrefix = { date -> "Pay date: $date" },
        spendWarningMessage = { reason, freeLeft, preserved ->
            val label = if (reason.isNotBlank()) "preserved $reason money" else "preserved money"
            "Careful: this touches your $label. Free money left $freeLeft, preserved $preserved."
        },
        spendWarningShortfallMessage = { reason, shortfall, preserved ->
            val label = if (reason.isNotBlank()) "preserved $reason money" else "preserved money"
            "Careful: this dips $shortfall into your $label (preserved $preserved)."
        },
        spendWarningTitle = "Preserved money alert",
        accountPreservedNote = { preserved, free -> "Preserved: $preserved • Free: $free" }
    )

    val amharic = V121Strings(
        preservedMoneyTitle = "የተቀመጠ ገንዘብ",
        totalBalanceLabel = "ጠቅላላ ቀሪ ሂሳብ",
        preservedLabel = "የተጠበቀ",
        freeToSpendLabel = "ለወጪ ነፃ",
        tapToManageHint = "ለማስተዳደር ይንኩ",
        nonePreservedYet = "እስካሁን የተቀመጠ ገንዘብ የለም",
        shortfallWarning = { short -> "ጉድለት፡ ቀሪ ሂሳብዎ ከተጠበቀው ገንዘብ በ$short ያንሳል።" },
        shortfallShortBadge = { short -> "በ$short ያንሳል" },
        dueTodayBadge = { count -> if (count == 1) "1 ዛሬ የሚከፈል" else "$count የሚከፈሉ" },
        dueReminderBanner = { reason, amount -> "ለ$reason ($amount) የመክፈያ ቀን ደርሷል። ሲከፍሉ 'ተከፍሏል' ይበሉ።" },
        addButton = "ጨምር",
        editButton = "አስተካክል",
        deleteButton = "ሰርዝ",
        markPaidButton = "ተከፍሏል",
        cancelPreserveButton = "ማስቀመጥ ሰርዝ",
        saveButton = "አስቀምጥ",
        closeButton = "ዝጋ",
        reasonLabel = "ምክንያት",
        reasonPlaceholder = "ለምሳሌ፡ ልብስ ማጠብ፣ ኪራይ",
        amountLabel = "መጠን (ETB)",
        payDateOptionalLabel = "የመክፈያ ቀን (አማራጭ)",
        pickDateButton = "ቀን ምረጥ",
        clearDateButton = "አጽዳ",
        accountOptionalLabel = "መለያ / ሲም (አማራጭ)",
        allAccountsOption = "ማንኛውም መለያ (ጠቅላላ)",
        noteOptionalLabel = "ማስታወሻ (አማራጭ)",
        validationReasonRequired = "እባክዎ ምክንያት ያስገቡ።",
        validationAmountPositive = "እባክዎ ከ0 በላይ መጠን ያስገቡ።",
        emptyListTitle = "ምንም የተጠበቀ ገንዘብ የለም",
        emptyListBody = "ለልብስ ማጠብ፣ ለክፍያ ወይም ለሚመጣ ወጪ ገንዘብ ይጠብቁ። ጠቅላላ ሂሳብዎ አይቀየርም፣ ማስጠንቀቂያዎች ግን ይጠብቁታል።",
        predictionCardTitle = "ነፃ ገንዘብ መቼ ሊያልቅ ይችላል",
        predictionWithPreserved = { days, date, reason, amount, payDate ->
            val untilText = if (!payDate.isNullOrBlank()) " እስከ $payDate" else ""
            "በተለመደው ወጪዎ ነፃ ገንዘብዎ በግምት በ$days ቀናት ውስጥ ($date አካባቢ) ሊያልቅ ይችላል። ለ$reason የተጠበቀው $amount$untilText ደህንነቱ የተጠበቀ ነው።"
        },
        predictionNoPreserved = { days, date ->
            "በተለመደው ወጪዎ ነፃ ገንዘብዎ በግምት በ$days ቀናት ውስጥ ($date አካባቢ) ሊያልቅ ይችላል።"
        },
        predictionAlreadyEmpty = "ሂሳብዎ ሙሉ በሙሉ ስለተጠበቀ ወይም ስለሚያንስ ለወጪ ነፃ ገንዘብ አሁን 0 ነው።",
        predictionInsufficientData = "ቀንን በትክክል ለመገመት በቂ የቅርብ ጊዜ የወጪ መረጃ የለም።",
        predictionZeroSpend = "የቅርብ ጊዜ ወጪ ስላልተገኘ ነፃ ገንዘብዎ አሁን እየቀነሰ አይደለም።",
        predictionNoBalance = "ግምት ለማስላት የባንክ ቀሪ ሂሳብ ገና አልተገኘም።",
        predictionCompactLine = { days, date -> "ነፃ ገንዘብ ~$days ቀናት ($date)" },
        predictionCompactEmpty = "ነፃ ገንዘብ አልቀረም",
        chartTitle = "የነፃ ገንዘብ ሂደት",
        chartPlannedLegend = "የታቀደ ቅናሽ",
        chartActualLegend = "የቅርብ ጊዜ ሂደት",
        chartEmptyState = "ግራፉን ለማየት የጥቂት ቀናት ግብይቶችን ያክሉ።",
        markPaidDialogTitle = { reason -> "$reason ተከፍሏል?" },
        markPaidDialogBody = { amount -> "ይህ $amount ከተጠበቀ ገንዘብዎ ይለቃል።" },
        markPaidRecordExpenseToggle = { reason -> "እንደ ወጪም መዝግብ ($reason)" },
        markPaidConfirmButton = "ተከፍሏል",
        cancelPreserveDialogTitle = { reason -> "የ$reason ማስቀመጥ ይሰረዝ?" },
        cancelPreserveDialogBody = "ይህ ምንም ወጪ ሳይመዘግብ ገንዘቡን ወደ ነፃ ገንዘብ ይመልሳል።",
        deleteDialogTitle = { reason -> "$reason ይሰረዝ?" },
        deleteDialogBody = "ይህ ቀሪ ሂሳብዎን ሳይቀይር መዝገቡን ያስወግዳል።",
        payDatePrefix = { date -> "የመክፈያ ቀን፡ $date" },
        spendWarningMessage = { reason, freeLeft, preserved ->
            val label = if (reason.isNotBlank()) "ለ$reason የተጠበቀ ገንዘብ" else "የተጠበቀ ገንዘብ"
            "ጥንቃቄ፡ ይህ $label ይነካል። የቀረ ነፃ $freeLeft፣ የተጠበቀ $preserved።"
        },
        spendWarningShortfallMessage = { reason, shortfall, preserved ->
            val label = if (reason.isNotBlank()) "ለ$reason የተጠበቀ ገንዘብ" else "የተጠበቀ ገንዘብ"
            "ጥንቃቄ፡ ይህ ከ$label ውስጥ $shortfall ይነካል (የተጠበቀ $preserved)።"
        },
        spendWarningTitle = "የተጠበቀ ገንዘብ ማስጠንቀቂያ",
        accountPreservedNote = { preserved, free -> "የተጠበቀ: $preserved • ነፃ: $free" }
    )

    val oromo = V121Strings(
        preservedMoneyTitle = "Maallaqa eegame",
        totalBalanceLabel = "Haftee waliigalaa",
        preservedLabel = "Kan eegame",
        freeToSpendLabel = "Baasuuf bilisa",
        tapToManageHint = "To'achuuf tuqi",
        nonePreservedYet = "Maallaqni eegame amma hin jiru",
        shortfallWarning = { short -> "Hir'ina: hafteen keessan maallaqa eegame irraa $short hir'ata." },
        shortfallShortBadge = { short -> "$short hir'ata" },
        dueTodayBadge = { count -> if (count == 1) "1 har'a kaffalamu" else "$count kan kaffalaman" },
        dueReminderBanner = { reason, amount -> "Guyyaan kaffaltii $reason ($amount) ga'eera. Yoo kaffaltan 'Kaffalame' jedhaa." },
        addButton = "Dabali",
        editButton = "Sirreessi",
        deleteButton = "Haqi",
        markPaidButton = "Kaffalame",
        cancelPreserveButton = "Eeguu dhiisi",
        saveButton = "Olkaa'i",
        closeButton = "Cufi",
        reasonLabel = "Sababa",
        reasonPlaceholder = "fakkeenyaaf Uffata miiccaa, Kiraa",
        amountLabel = "Hanga (ETB)",
        payDateOptionalLabel = "Guyyaa kaffaltii (filannoo)",
        pickDateButton = "Guyyaa fili",
        clearDateButton = "Qulqulleessi",
        accountOptionalLabel = "Herrega / SIM (filannoo)",
        allAccountsOption = "Herrega kamiyyuu (waliigala)",
        noteOptionalLabel = "Yaadannoo (filannoo)",
        validationReasonRequired = "Maaloo maqaa sababaa galchaa.",
        validationAmountPositive = "Maaloo hanga 0 ol galchaa.",
        emptyListTitle = "Homtuu hin eegamne",
        emptyListBody = "Uffata miiccaa, kaffaltii ykn dhimma dhufuuf maallaqa eegaa. Hafteen baankii hin jijjiiramu; akeekkachiisni garuu ni eega.",
        predictionCardTitle = "Maallaqni bilisaa yoom dhumuu danda'a",
        predictionWithPreserved = { days, date, reason, amount, payDate ->
            val untilText = if (!payDate.isNullOrBlank()) " hanga $payDate" else ""
            "Akka baasii keessan baratamaatti maallaqni bilisaa guyyaa ~$days keessatti (naannoo $date) dhumuu danda'a. $reason tiif kan eegame $amount$untilText nagaan jira."
        },
        predictionNoPreserved = { days, date ->
            "Akka baasii keessan baratamaatti maallaqni bilisaa guyyaa ~$days keessatti (naannoo $date) dhumuu danda'a."
        },
        predictionAlreadyEmpty = "Hafteen keessan guutummaatti eegamee waan jiruuf ykn gadi bu'eef maallaqni bilisaa amma 0 dha.",
        predictionInsufficientData = "Guyyaa dhugaan tilmaamuuf ragaan baasii dhihoo gahaan hin jiru.",
        predictionZeroSpend = "Baasiin dhihoo waan hin argamneef maallaqni bilisaa keessan amma hin hir'atu.",
        predictionNoBalance = "Tilmaama herreguuf hafteen baankii amma hin argamne.",
        predictionCompactLine = { days, date -> "Maallaqni bilisaa ~$days guyyaa ($date)" },
        predictionCompactEmpty = "Maallaqni bilisaa hin hafne",
        chartTitle = "Adeemsa maallaqa bilisaa",
        chartPlannedLegend = "Hir'ina karoorfame",
        chartActualLegend = "Adeemsa dhihoo",
        chartEmptyState = "Chaartii arguuf galmeewwan guyyoota muraasaa dabalaa.",
        markPaidDialogTitle = { reason -> "$reason kaffalamee?" },
        markPaidDialogBody = { amount -> "Kun $amount maallaqa eegame keessaa gadhiisa." },
        markPaidRecordExpenseToggle = { reason -> "Akka baasiittis galmeessi ($reason)" },
        markPaidConfirmButton = "Kaffalame",
        cancelPreserveDialogTitle = { reason -> "$reason eeguu haquu?" },
        cancelPreserveDialogBody = "Kun baasii homaa osoo hin galmeessin gara maallaqa bilisaatti deebisa.",
        deleteDialogTitle = { reason -> "$reason haquu?" },
        deleteDialogBody = "Kun haftee keessan osoo hin jijjiirin galmee kana ni haqa.",
        payDatePrefix = { date -> "Guyyaa kaffaltii: $date" },
        spendWarningMessage = { reason, freeLeft, preserved ->
            val label = if (reason.isNotBlank()) "maallaqa $reason eegame" else "maallaqa eegame"
            "Of eeggannoo: kun $label tuqa. Kan hafe bilisa $freeLeft, kan eegame $preserved."
        },
        spendWarningShortfallMessage = { reason, shortfall, preserved ->
            val label = if (reason.isNotBlank()) "maallaqa $reason eegame" else "maallaqa eegame"
            "Of eeggannoo: kun $label irraa $shortfall tuqa (kan eegame $preserved)."
        },
        spendWarningTitle = "Akeekkachiisa maallaqa eegamee",
        accountPreservedNote = { preserved, free -> "Eegame: $preserved • Bilisa: $free" }
    )

    fun get(languageCode: String): V121Strings = when (languageCode.lowercase()) {
        "am" -> amharic
        "om", "or", "om-et" -> oromo
        else -> english
    }
}

val LocalV121Strings = staticCompositionLocalOf<V121Strings> {
    V121Localization.english
}
