# PocketNest (v1.2.2)

*(formerly Personal Finance Analyzer)*

> **Your money nest in your pocket.**  
> EN: *Your money nest in your pocket* · አማርኛ: *የገንዘብዎ ጎጆ በኪስዎ* · Afaan Oromoo (Wallagga): *Man'ee maallaqa keessanii kiisii keessan keessa*  
> A lightweight, offline-first personal finance tracker built for Ethiopian Birr (ETB) with Jetpack Compose, Material 3, and the Payno App clean light/dark design system.

---

## Overview

**PocketNest** is designed to deliver crystal-clear visibility into your personal cashflow without complexity, account logins, subscriptions, or cloud tracking. All financial records and settings reside exclusively on your physical device.

- **Application ID**: `com.keneni.finance` *(kept unchanged so v1.2.2 updates seamlessly over v1.2.1 with all local data preserved)*
- **Version**: `1.2.2` (versionCode `23`)
- **Target OS**: Android 8.0+ (API level 26+)
- **Primary Currency**: Ethiopian Birr (ETB)
- **Demo Asset**: [`docs/demo/intro-video.mp4`](docs/demo/intro-video.mp4) *(Demo animation preview; trim to 4–5s if converting to GIF)*

---

## What's New in v1.2.2

1. **5 Selectable Top-Anchored Popup Templates (Design Only — Zero Logic Changes)**:
   - Open **Settings → Popup → Template** to pick any of 5 distinct designs, preview it live (strictly non-saving), and tap **Test** on any row (or **Test popup now**) to launch the real top-anchored popup in that template. Your choice is saved in existing DataStore preferences (no Room schema change), persists across restarts, and applies automatically to the live SMS popup, Test popup, and in-app Home reason dialog (including the locked/redacted view).
   - **Shared Layout Rules**: All 5 templates use a transparent window with a light dim scrim, stay anchored at the **top** below the status bar (`~86%` width, max `380.dp`, wrap height), handle small screens and open keyboards (`imePadding` + `verticalScroll`) so **Confirm** stays reachable, and render the exact same content through one parameterized composable.
   - **1. Glass Morphism (Default)**: Always dark frosted translucent glass matching the reference photo (blurred orange top-left & electric-blue bottom-right orbs, thin 3D gold rings, `28.dp` corners, light border, lime/orange-red accents, solid lime Confirm pill, ghost Later pill, safe API 31+ blur behind).
   - **2. Holo-Grid** *(design suggestion by Gemini; ChatGPT was unreachable)*: Crisp neo-HUD telemetry card with `3.dp` left accent bar, `12.dp` corners, 8% diagonal accent wash, uppercase letterspaced monospace labels, tabular numerals, hairline chips, and light/dark adaptation.
   - **3. Aurora Ribbon** *(design suggestion by Gemini)*: Matte `28.dp` squircle card with `1.5.dp` emerald→teal (income) / vermilion→rose (expense) luminous gradient border, colored ambient shadow, recessed borderless input, tonal chips, and gradient Confirm pill.
   - **4. Daylight Frost** *(design suggestion by Gemini)*: Minimal ceramic/white frosted glass with vertical gradient border, top inner sheen, soft `8.dp` neutral shadow, calm mint-jade/terracotta accents, white-text Confirm pill, filled neutral Later pill, and safe API 31+ blur behind.
   - **5. Cyber Wire** *(design suggestion by Gemini)*: Neon-outline terminal with `2.dp` chamfered `CutCornerShape(10.dp)` outer border, outer neon bloom, `0.5.dp` inset hairline, underline-only input, chamfered chips & Confirm CTA, and monospace uppercase labels with contrast-checked hyper-lime / laser magenta-red accents.
   - **Unchanged**: All SMS detection, queueing, permissions, overlay/full-screen-intent delivery, notifications, saving, learning rules, App Lock/redaction, SIM handling, preserved-money maths, Room schema, package ID (`com.keneni.finance`), signing, and `.github/workflows` are completely unchanged. Version stays `1.2.2` (`versionCode 23`).
2. **Honest Phone Test Steps**:
   - Real-phone SMS delivery, window blur behind, and overlay positioning cannot be verified in this environment. On your phone: (1) Open **Settings → Popup → Template** and tap each of the 5 options to inspect the live preview (tapping Confirm/Later inside preview must never save anything); (2) Tap **Test** on each row (**Glass Morphism**, **Holo-Grid**, **Aurora Ribbon**, **Daylight Frost**, **Cyber Wire**) to verify each opens at the **top** below the status bar with transparent/dimmed screen below it; (3) Open the keyboard in any template to confirm **Confirm** remains reachable via scroll; (4) Switch app light/dark theme to confirm Glass Morphism stays dark glass while Holo-Grid, Aurora Ribbon, Daylight Frost, and Cyber Wire adapt cleanly; (5) Receive a real bank or Telebirr SMS with your chosen template selected to confirm the live popup uses it.

---

## What's New in v1.2.1

1. **Preserved Money (Protect Upcoming Obligations Like Laundry)**:
   - **Quiet Home Card**: Added one small quiet **Preserved money** card on Home displaying **Total balance** (true bank balance), **Preserved**, and **Free to spend** (`balance - preserved`), respecting the existing eye/hide toggle. Shows a red shortfall warning if balance drops below preserved total.
   - **Preservation Panel**: Tap the Home card to add, edit, or delete multiple preservations (reason name, amount ETB, optional pay date, optional account/SIM, optional note). Includes **Mark Paid** (releases the reserve with an optional toggle to also record an expense using the reason name, with zero double-counting) and **Cancel preserve** (releases with no expense).
   - **Honest Maths Everywhere**: Total bank balance never changes just by preserving. Daily spending limit and runway predictions now use **free-to-spend** (`balance - goal reserve - preserved`). Stored per SIM profile with zero-loss Room migration (`MIGRATION_14_15`, DB version 14 → 15) and included in JSON backup/restore (old backups without preservations still restore cleanly).
   - **Gentle Non-Blocking Warnings**: Manual expenses, live bank SMS expenses, and the transaction reason popup gently warn when spending dips into preserved money (never blocking real transactions).
   - **When Free Money May Finish + Chart**: Calculates estimated days/date from recent spending on **free-to-spend**, shows honest insufficient-data or zero-spend messages instead of inventing dates, and plots a Payno/coal **planned free-money decline vs. recent trend** `Canvas` chart.
   - **Pay-Date Reminder & Languages**: Posts an in-app reminder and notification on/past the pay date while active (checked on app start and when opening Home — no new intrusive permissions or paid background services). Localized in English, Amharic, and Wellega Afaan Oromoo.
2. **Honest Phone Test Steps**:
   - Real-phone carrier SMS, background notifications, and exact timing cannot be verified in this environment. On your phone: (1) Open **Preserved money** from Home and add **Laundry** with an amount and today's pay date; (2) Confirm Home shows true Total balance unchanged, Preserved increased, and Free to spend lowered (and toggle the eye icon to verify masking); (3) Record an expense larger than Free to spend (or trigger a bank SMS) to verify the gentle non-blocking warning appears; (4) Tap **Mark Paid** with and without the expense toggle and confirm free-to-spend updates without double-counting; (5) Reopen PocketNest on the pay date with notifications allowed to confirm the reminder notification arrives.

---

## What's New in v1.2.0

1. **Immediate Transaction Reason Popup Fix (Live SMS Cascade)**:
   - **Root causes fixed**: Added missing `USE_FULL_SCREEN_INTENT` permission, `SMS_RECEIVED` `android:priority="999"`, and `showWhenLocked`/`turnScreenOn` attributes on `VerifyReasonPopupActivity` (with API 26/27+ window flags and `onNewIntent` for `singleTop`). Switched default popup settings to **ON** (`verifyPopupEnabled = true`, `EVERY_TRANSACTION`, `verifyPopupOverlayEnabled = true`) with a one-time v1.2.0 migration for upgraded installs.
   - **Universal transaction detection**: Every incoming bank/Telebirr SMS (and new/unknown bank-like senders matching amount + debit/credit/transfer/balance wording via `UnknownBankDetector`) is saved and triggers an immediate prompt, while OTPs, promos, personal chats, and failures/reversals stay rejected. Multipart SMS segments are joined cleanly in order.
   - **Full immediate delivery cascade**: (a) If overlay permission is granted, opens `VerifyReasonPopupActivity` right away; (b) **always also** posts a HIGH-importance heads-up notification with `RemoteInput` inline reply and `contentIntent` pointing directly to `VerifyReasonPopupActivity`, attaching `setFullScreenIntent` when allowed (Android 14+); (c) falls back cleanly to heads-up notification if neither overlay nor full-screen intent is granted. Duplicate SMS never double-save, yet still prompt once if the transaction reason is still unverified. One transaction never launches two popups; App Lock redacts details when locked.
2. **Settings → Popup Controls, Test Preview & Live Diagnostics**:
   - Added 4 clear permission status rows + **Grant** buttons (**SMS**, **Notifications**, **Overlay**, and **Full-screen intent** for Android 14+ with guide text), refreshed on return/`ON_RESUME`.
   - Added **Test popup now** button launching a clearly-labelled sample preview (balance + editable reason + quick chips + Confirm/Later) without creating or editing any Room record.
   - Added **Live SMS popup diagnostics** showing last received live SMS timestamp, sender/bank, classification, popup shown yes/no, and skip/delivery reason.
3. **Permissions to Allow on Phone (for immediate popup over other apps / lockscreen)**:
   - **SMS** (`READ_SMS` + `RECEIVE_SMS`)
   - **Notifications** (`POST_NOTIFICATIONS`, Android 13+)
   - **Overlay** (*Display over other apps* — `SYSTEM_ALERT_WINDOW`)
   - **Full-screen intent** (*Full-screen notifications*, Android 14+ — `Settings → Popup → Grant`)
4. **Honest Phone Retest Steps**:
   - Automated unit/Robolectric tests cannot receive real carrier SMS or test OEM background popup restrictions. On your phone: open **Settings → Popup**, grant all 4 permissions above, tap **Test popup now** to verify the popup card appears immediately, then close PocketNest (or open another app) and send/receive a real bank or Telebirr transaction SMS. If anything doesn't pop up, check the **Live SMS popup diagnostics** box right inside **Settings → Popup** to see the exact sender, classification, and reason.

---

## What's New in v1.1.8

1. **SMS Reading ("Allow") Crash & Permission Loop Fix**:
   - **Single Guarded Background Scan on Allow**: Fixed the Home permission callback + `ON_RESUME` + `LaunchedEffect` triple-scan race when allowing `READ_SMS` / `RECEIVE_SMS`, returning directly to Home/Settings without flashing or re-prompting.
   - **Uncaught Background Coroutine & Malformed SMS Isolation**: Added `CancellationException`-safe `try/catch` guards across `DashboardViewModel`, `AppSettingsViewModel`, `FinanceApplication`, `SmsTransactionReceiver`, and per-message isolation inside `FinanceRepository.scanAndImportInbox`, plus safe bounds/date parsing (`Instant.ofEpochMilli`) so one unexpected device SMS or OEM telephony error never crashes the app.
   - **Error-Safe State Flows**: Added `.catch` guards on ViewModel `uiState` background flows and wrapped `ActivityResultLauncher` calls in `runCatching` with clear snackbar error handling in Settings and Manual SMS Import.
2. **All Permission & Lock Flows Hardened (Overlay, Notifications, Biometrics & App Lock)**:
   - **Overlay Popup & Settings Return**: Fixed the frame-1 `VerifyReasonPopupActivity` auto-close race by waiting for the first non-null Room queue emission (`initialValue = null`), removed `FLAG_ACTIVITY_NEW_TASK` from Settings overlay launch, and added fallback to App Info settings.
   - **Notifications (`POST_NOTIFICATIONS`)**: Added explicit API 33+ notification permission status and non-looping **Allow notifications** control in Verify Reason Settings, plus `runCatching` guards on notification dispatches.
   - **Biometrics & App Lock Preservation**: Added `Context.findFragmentActivity()`, `ON_RESUME` biometric availability refresh + safe **Set up in device settings** launcher (`ACTION_BIOMETRIC_ENROLL`), external-flow suppression in `AppLockSession` so permission/Settings/file-picker returns never re-lock the app under `Immediately`, and kept `FinanceAppShell` mounted underneath `AppLockScreen` so active navigation state is preserved.

---

## What's New in v1.1.7

1. **Optional App Security Lock (`Settings → Security`, strictly OFF by default)**:
   - Choose your preferred primary lock — **Off**, **Pattern** (3×3 grid, min 4 dots), **PIN** (4–6 digits), or **Password** (min 6 characters) — with optional **Biometrics (fingerprint)** unlock using Android's `BiometricPrompt` (and PIN/Pattern/Password or device-credential fallback). Existing and new installs stay **Off** with only a gentle dismissible Settings note and never force or lock users out on upgrade.
   - **Device-Only Salted Cryptography & Privacy**: Locks are stored solely as salted `PBKDF2WithHmacSHA256` hashes (120,000 iterations, 16-byte `SecureRandom` salt, constant-time compare) in DataStore — plaintext secrets are never stored or logged. Turning lock on sets `FLAG_SECURE` dynamically to hide balances in the Android recent-apps switcher.
   - **Safe Backoff & Honest Recovery**: Setup confirms twice; changing or turning off lock verifies the current lock first. Wrong unlock attempts trigger progressive temporary cooldowns (15s → 30s → 60s → 120s) without ever wiping user data. **Forgot lock?** clearly warns there is no backdoor, offers biometric/device unlock if active, or an explicit double-confirmed **Reset app data** option. Available in **English**, **አማርኛ**, and **Wellega Afaan Oromoo**.
2. **New Message Verify Reason Popup (`Settings → Verify reason on new bank SMS`)**:
   - When a live bank or Telebirr transaction SMS imports (excluding OTPs, promos, personal chats, duplicates, and hidden SIMs), PocketNest queues it cleanly (`verify_reason_queue`, Room schema v14 with zero-loss `MIGRATION_13_14`) and lets you confirm or edit the name-only reason, tap quick chips (`Coffee`, `Internet`, `Transport`, `Food`, `Lunch`, `Breakfast`, `Airtime`), choose **Only this one** or **Always for similar**, or tap **Later** (keeping a gentle in-app Home reminder banner).
   - **Friend / Secondary SIM Awareness**: Transactions arriving on a non-main or removed SIM display a clear SIM warning badge.
   - **Honest Android Delivery & Lock-Screen Redaction**: Uses a high-priority heads-up notification with inline quick-reply (`RemoteInput`) by default, plus an optional **Popup on screen** overlay card when enabled and granted `Settings.canDrawOverlays` permission (automatically falling back to heads-up notifications if not permitted). When App Lock is enabled and locked, both overlay popups and notifications redact bank names, amounts, and reasons until unlocked.

---

## What's New in v1.1.6

1. **Exact Date-Aware Bank Balance Rule (Awash Bank, Telebirr, CBE & All Banks)**:
   - Treats the current/available balance written inside any bank SMS as the exact truth **at that message's date/time** (reading the bank transaction date inside the SMS body when present and plausible, falling back to SMS receipt date).
   - Account balance per SIM is anchored strictly to the **latest dated balance-carrying bank SMS** — never double-counting that message's own credited/debited amount, and never letting older or delayed messages overwrite a newer balance regardless of scan/import order.
   - Only **amount-only** transactions strictly after the latest balance SMS adjust the balance in chronological order; repeated rescans are 100% idempotent, and upgrading to v1.1.6 automatically repairs any previously miscomputed stored balances (Room schema v13 with zero-loss `MIGRATION_12_13`).
   - **Transparent Balance Date**: Both **Account Detail** and **Total Detail** now show the exact bank message date the balance came from (e.g., *"Balance from Awash message, 14 Dec 2026 19:05"* in EN / አማርኛ / Wellega Afaan Oromoo), plus an honest note whenever later amount-only transactions adjusted it.
2. **Faster Startup, Incremental SMS Scanning & Smooth Scrolling**:
   - Eliminated redundant full-inbox 2,000-SMS rescans on app enter/resume: entering Home now defers until after the first frame renders and performs a single guarded **incremental SQL-filtered check** for SMS newer than the last scan watermark (with a 5-minute overlap window + dedupe). Full authoritative rescans run only when you tap **Rescan** in Settings or once on version upgrade.
   - Moved SMS parsing, balance reconciliation, dashboard/savings/runway calculations, statistics aggregations, and debounced Activity search filtering off the main thread (`Dispatchers.Default` / `Dispatchers.IO`) with coalescing and single-pass inbox parsing.
   - Eliminated N+1 database queries during balance reconciliation and gated startup greeting cleanup so it runs once per app version instead of on every cold launch.

---

## What's New in v1.1.5

1. **Zero False Account Prompts & Strict Account vs. Counterparty Separation**:
   - Separated **account identity**, **transaction identity**, and **balance state**: an account identity is strictly `bank/provider + canonical own-account tail (from explicit own-account phrases only) + SIM profile`.
   - Known banks and Telebirr (`127`) with an existing account on that SIM never trigger false "New account detected" or "unregistered sender" prompts when regular transactions arrive.
   - Counterparty/recipient masked phone numbers (`transferred to Haftu Areya (2519****7002)`), package phone tails (`purchase made for ••••4848`), and sender numbers never create account candidates and never appear in transaction reasons (reason is strictly name-only, e.g. `Haftu Areya`, `Internet`; masked counterparty digits stay in Transaction Detail only).
   - Detection decisions (**Import** / **Not mine** / **Later**) are persisted per identity in Room across rescans and restarts, and an automatic upgrade cleanup removes stale false v1.1.4 pending candidates and merges duplicates.
2. **Deterministic Ledger + Snapshot Balance Reconciliation (Awash Bank Balance Fix)**:
   - Expanded Awash Bank and Ethiopian bank SMS parsing for credit alerts and balance phrasing (`Current Balance`, `Cur Bal`, `Avail Bal`, `Net Bal`, `Ledger Bal`, `Acc Bal`, `A/C Bal`, `Bal.`, `Bal of`, `Cr ETB`, `credited by/of`).
   - Stores an explicit balance snapshot anchor (`explicitBalance` + timestamp, Room schema v12 with zero-loss `MIGRATION_11_12`) and deterministically folds post-anchor credits/debits in date order (`balance = latest trusted snapshot + signed movements after it`), so amount-only Awash/bank credits always update your balance accurately without double-counting, and older historical balance SMS never overwrite newer balances.
   - Home Available Balance, My Accounts cards, and Account Detail now always reconcile to the exact same single source of truth.
3. **Saving Mode Improvements (EN / አማርኛ / Wellega Afaan Oromoo)**:
   - **Income-to-Savings Prompt & Notification**: When real income arrives (excluding own-account transfers, tiny/fee/interest credits, and friend/hidden/removed SIMs) while a saving plan is active, PocketNest respectfully asks in-app and via local notification: *"Money came in X ETB. Add some to your saving plan?"* with **Add all**, **Add part** (enter amount), or **Not now** (remembered per income so it never nags).
   - **Daily Spending Limit**: Shows *"Your daily limit you can spend is X ETB"* calculated from spendable balance, goal reserve, days left, and spending routine — compactly on the quiet Home savings card and in full inside the Savings Panel, with gentle no-blame near/over-limit warnings and manual adjustment + reset to automatic.

---

## What's New in v1.1.4

1. **Awash Bank & Expanded Ethiopian Bank Registry (`ProviderRegistry`)**:
   - Supports 33+ Ethiopian banks and mobile wallets (including Awash Bank / AwashBirr Pro variants `AwashBank`, `AIB`, `A.W.A.S.H.`, `AwashBirrPro`, `AwashB`, `+251889`, CBE, Telebirr, BOA, Dashen, Cooperative Bank / eBirr, Oromia Bank, Nib, Wegagen, Hibret, Zemen, Bunna, Berhan, Abay, Enat, Siinqee, Amhara, Ahadu, Tsehay, Goh, Gadaa, Hijra, ZamZam, Shabelle, M-Pesa, Kacha, and more) with punctuation/case-insensitive matching and safe body-based fallback (while rejecting OTPs and promotions).
   - Scans up to 2,000 recent inbox messages with OEM SIM slot column awareness.
2. **Settings → Rescan SMS Inbox & Manual Message Import**:
   - **Rescan SMS inbox**: On-demand rescan with honest last-scan timestamp and per-provider counts; duplicates are always skipped cleanly.
   - **Import messages manually**: Three workflows — **Rescan**, **Paste SMS**, and **Recent inbox picker** — with a full **Parse preview** (bank, masked account, amount, balance, name-only reason, date, and SIM profile chooser), duplicate check, new-account confirmation flow, and inline reason hint option.
3. **Strict Dual-SIM Attribution, Removed-SIM Tracking & Deletion with Undo**:
   - Prevents friend/guest SIM messages from contaminating your Main SIM: Main SIM only receives messages explicitly on slot 0 (or uniquely matched to a Main SIM account tail); ambiguous slot-less messages stay isolated in **Unknown SIM**.
   - Tracks removed SIM cards (`Removed` badge) and offers a **Merge with previous SIM / Keep separate** prompt when a removed SIM is reinserted.
   - **Delete SIM profile** (choose **Delete data** or **Move data then delete**, plus **Undo**) and **Delete bank account card** (choose **Delete card & data** or **Remove card only**, plus **Undo**).
4. **Smarter Reason Extraction, "What Was This For?" Hint & Learned Rules**:
   - Distinguishes bank/wallet transfers (e.g. Telebirr → CBE shows `CBE` cleanly) from person names (name-only, never showing full phone/account digits).
   - Tapping **"What was this for?"** in Transaction Detail lets you label unclear transactions with quick chips or custom text, choose **Only this one** or **Always for similar** (with safe retroactive updates that never overwrite manually edited transactions), and manage/edit/delete saved rules under **Settings → Learned reason rules**.
   - Adds an **"Exclude from spending routine"** toggle per transaction for one-off spikes.
5. **Savings Plan, Winsorised Money Runway, Result Breakdown & Plan Comparison**:
   - **Quiet Home Card**: Before starting, Home shows only a quiet **"Saving plan — Start when you're ready"** card with no questions or pressure. Once active, Home shows only a compact progress card (goal name, `%`, saved/target, remaining, quiet progress bar, and honest runway estimate); tapping opens the dedicated **Savings Panel**.
   - **Explain-on-Enter & 3-Step Wizard**: Explains how savings works in English, Amharic, and Wellega Afaan Oromoo before creating a goal (name + target ETB, target date/open-ended, daily/weekly/monthly frequency, starting amount). Supports adding contributions, editing, pausing/resuming, deleting, and tracking multiple plans.
   - **Winsorised Money Runway**: Uses an outlier-capped (3× non-zero median) 30-day average including zero-spend calendar days (excluding income, own-account internal transfers, and excluded one-offs) to show an honest whole-day range (*"At your usual spending, your money may last about X–Y days"*), cold-start calibration notice, stale-balance honesty, safe-to-spend today, and one dismissible kind routine tip.
   - **Destination Result & Two-Plan Comparison**: Automatically computes goal outcome statistics on the target day or early completion (with local destination-day notification), featuring clean Payno/coal charts: **Planned vs Actual** line chart, **Category routine change** bars (e.g. Coffee -30%), best saving days, highest spending days, and side-by-side **Compare two plans** grouped bar charts.

---

## What's New in v1.1.3

1. **Renamed to PocketNest**:
   - Updated the launcher label, in-app branding, About screen, How-to-Use guide, and bank/detection notifications to **PocketNest**, with the localized tagline in **English**, **አማርኛ**, and **Afaan Oromoo (Wellega)**.
   - Preserved `applicationId = "com.keneni.finance"` so existing installs upgrade cleanly without losing any data.
2. **Smart Unknown-Bank Account Detection (`UnknownBankDetector`)**:
   - Inspects incoming live SMS and local inbox scans for non-allowlisted financial alerts in **English**, **Amharic**, and **Afaan Oromoo** using a transparent weighted confidence scorer (balance/movement signals, currency, masked account digits, reference ID, bank keywords) with strict hard exclusions for **OTPs/verification codes**, **promotions/lotteries**, **airtime/data-bundle marketing**, **informal personal chats**, **reversals/failed notices**, and **amount-only messages**.
   - **Foreground Prompt & System Notification**: Live background qualifying messages raise a clean **PocketNest · New account detected** notification; opening or resuming the app displays a non-blocking **New account detected** dialog asking whether to add it.
   - **Add as my account**: Lets you customize the account name, icon, and accent color, imports matching past inbox SMS cleanly onto the right SIM profile without duplicates, creates a dedicated **My accounts** card (with its own per-card eye toggle), parses future SMS automatically, and adds an Account Scope chip in **Statistics**.
   - **Not mine & Later**: **Not mine** adds the sender to `ignored_senders` (manageable and reversible anytime under **Settings → Ignored senders** via **Allow again**); **Later** dismisses for the current session and asks again on your next app enter.
3. **"Dear" & Greeting Stripping Fix + Startup DB Cleanup**:
   - Strips leading/inline greetings (`Dear`, `Dear Keneni`, `Dear Customer`, `Selam`, `Akkam`, `ሰላም`, etc.) across `LocalSmsTransactionParser`, `ReasonCategoryClassifier`, and `SmsCategorizer` so greetings are never classified as a category, reason, or counterparty.
   - Runs a safe, targeted startup cleanup (`cleanGreetingDerivedData()`, Room `MIGRATION_9_10`) to repair any pre-existing greeting-derived entries while keeping all user-edited categories and custom notes untouched.

---

## What's New in v1.1.2

1. **Dual-SIM Separation (Borrow-Safe Profiles)**:
   - Separates bank SMS account cards, balances, pending SMS items, approved transactions, **Activity**, **Daily/Trending leaderboards**, **Statistics**, **Category totals**, **Budgets**, and **Notifications** cleanly per SIM profile (`SimProfileEntity` + `SimAccountEntity`, Room schema v9 with zero-loss `MIGRATION_8_9`).
   - If someone borrows your phone with a second SIM, their incoming SMS alerts and balances stay strictly on their SIM profile (`SIM 2` or custom name) and **never mix into your Main SIM totals or insights**.
2. **Quiet Home SIM Switcher & New SIM Prompt**:
   - When more than one visible SIM exists (or an `Unknown SIM` bucket has items), a compact horizontal pill switcher appears below the Home greeting (`Main SIM`, `SIM 2`, etc.). Defaults safely to `Main SIM` on launch.
   - Detecting a new SIM shows an optional non-blocking **New SIM detected** prompt where you can name it (or **Skip** to keep `"SIM 2"`).
3. **Settings → SIM Profiles Manager**:
   - View, rename, customize badge color/icon, set the default **Main SIM**, or **Hide from Home switcher** (which hides that SIM from Home and live/in-app notifications while preserving all saved records).
4. **Move Misrouted Items Safely**:
   - **Transaction Detail → Move transaction to SIM** moves an individual transaction cleanly between SIM profiles.
   - **Account Detail → Move account to SIM** moves a bank account card along with its transactions, pending alerts, and notifications to another SIM profile.
5. **Strict Number Masking & Unknown SIM Fallback**:
   - Full phone numbers and full bank account numbers are **never stored, logged, displayed, or exported** — only masked trailing digits (e.g. `•••• 1234`).
   - Honest **Unknown SIM** fallback: if Android or a device maker omits SMS `subscriptionId` and no unique masked account/SIM tail matches, messages are routed safely into **Unknown SIM** instead of silently merging into your Main SIM.
6. **Multi-SIM CSV & JSON Backup Portability**:
   - JSON backups include `simProfiles`, `simAccounts`, and per-transaction `simProfileId` while stripping full phone/account digits and keeping legacy v1.x backups restoring cleanly onto Main SIM.
   - CSV export adds `sim_profile` and `sim_masked` columns (`date,type,amount,category,reason,source,sim_profile,sim_masked`).

---

## What's New in v1.1.1

1. **Per-Card Eye Icon (Total & Each Account Card Only)**:
   - Removed the old global hide-all switch so amounts across **Daily/Trending leaderboards**, **Activity**, **Statistics** (charts, labels, tooltips, and reviews), **Budgets**, and **Transaction / Account Detail** screens always remain clearly visible.
   - **Total / Available Balance Hero Card**: Features its own eye toggle (`Icons.Outlined.Visibility` / `VisibilityOff`) that masks **only** the total balance (`•••• ETB`) and the account breakdown directly beneath it, leaving monthly Income/Expenses visible.
   - **My Accounts Credit Cards**: Each individual bank/mobile money card (`Telebirr`, `CBE`, `Awash`, `Abyssinia`) now has its own independent eye icon on the card that toggles **only that account's balance** (`•••• ETB`) without triggering card navigation.
2. **Independent Per-Card Persistence & Settings Reset**:
   - Each card's hidden state is persisted separately in local `DataStore` (total card independently + per-account key set), surviving app restarts.
   - Replaced the global Hide amounts switch in **Settings** with a localized **Balance visibility** card noting that each balance card has its own eye icon, plus a **Show all balances** reset when any card is currently hidden.
3. **Editable Categories Manager**:
   - Reachable from **Settings → Categories** and directly from any **Category Detail** header (edit icon or long-press on the category title).
   - Lists Expense and Income categories with icon, transaction count, and ETB total.
   - **Edit & Rename**: Rename categories (all matching transactions move cleanly with zero orphans while keeping totals, rankings, Activity, Home, and Statistics in sync), pick custom icons/colors, or merge two categories safely (even preserving non-conflicting budgets).
   - **Add Custom Categories & Quick Suggestions**: Create custom categories with icon + color that appear immediately in Add/Edit Transaction chips and reason suggestions.
   - **Safe Delete**: Confirmation dialog lets users move transactions to another existing category or `"Not found"` with zero loss of amounts, dates, or accounts (`"Not found"` itself is protected).
   - **Schema v8 & Backup Round-Trip**: Adds `isCategoryPinned` (`MIGRATION_7_8`) and exports/restores custom categories, icons, colors, and pinned category links cleanly in JSON backups with full backward compatibility.
4. **Cleaner Home Daily & Trending Controls**:
   - Replaced the stacked oval toggle bars inside Home's unified Daily/Trending card with clean text underline tabs (**Daily | Trending**) + **View all** on the header row, a compact **Expenses | Incomes** toggle tucked quietly beside the period total, and subtle **Daily | Weekly | Monthly** underline text links at the bottom.

---

## What's New in v1.1.0

1. **Multi-Language Support (`English`, `አማርኛ`, `Afaan Oromoo` — Wellega Dialect)**:
   - On first launch, the app opens with a clean **Choose your language** screen featuring **English**, **አማርኛ (Amharic)**, and **Afaan Oromoo** (respectful Wellega/Wallagga dialect) as large tappable cards in their native scripts.
   - All app navigation, onboarding, welcome screens, dashboard labels, leaderboard toggles, Activity tools, Statistics headings/reviews, Notifications, Modals, Details, and Settings adapt smoothly to the chosen language while keeping all user-entered names, reasons, and raw SMS data completely untouched.
   - Stored 100% locally in DataStore and changeable anytime from **Settings → Language**.
2. **User Name Prompt on First Enter**:
   - Directly after language selection and intro, on new installs and existing installs without a saved name, the app presents a clean Welcome Name screen before any SMS permission requests:
     - **Live reactive avatar circle**: displays the uppercase initial letter in real time as the user types, or a neutral person icon when empty.
     - **Heading**: localized `"Welcome! What is your name?"` with helpful subtitle.
     - **Name text field**: single-line with leading person icon and quick clear button.
     - **Continue button**: enabled only when a non-blank trimmed name is entered.
     - **Skip option**: allows skipping immediately if preferred.
   - Saved 100% locally in DataStore (offline only, zero network, no accounts). Never asked again once completed or skipped.
3. **Polite & Simple 5-Step How-to-Use Guide**:
   - Shown once right after the name step (before SMS permission prompts) and reopenable anytime via **Settings → How to use**.
   - Walks through 5 clear, respectful steps in the chosen language: SMS bank alerts, Home balance & matte account cards, Daily & Trending leaderboard ranking, Activity & Statistics, and 100% private offline manual entry (`+`).
4. **Clean Skip & Honest Fallbacks**:
   - Tapping Skip permanently records completion in DataStore so the name prompt is never shown on later launches.
   - When no name is saved, Home displays an honest localized `"Welcome back"` headline with strictly **zero fake names** (no `"Friend"`, no invented placeholder) and a neutral person icon in the avatar circle.
5. **Dynamic Home Greeting & Avatar Initial**:
   - With an entered name, Home greets the user with a localized `"Welcome back"` and their name on its own bold line matching the Payno design.
   - The top header avatar circle dynamically shows the uppercase first letter of the user's name (safely handling leading spaces and lowercase inputs).
6. **Settings Profile Name, Language & Guide Rows**:
   - **Profile name** row in Settings shows the current saved name (or localized `"Not set"`) and opens an edit dialog to update or clear it.
   - **Language** row allows switching between `English`, `አማርኛ`, and `Afaan Oromoo` immediately.
   - **How to use** row lets users revisit the 5-step guide anytime.
7. **Clean Permission Order & Zero UI Name Hardcoding**:
   - Removed all hardcoded personal user names from the UI.
   - First-enter flow cleanly sequences **Language → Intro → Name → How-to-Use Guide → SMS Permission → Main**, preventing any permission dialog flashes before or behind the welcome screens.
8. **Hide Amounts Privacy Toggle (`•••• ETB`)**:
   - Added an eye / eye-off toggle icon (`Icons.Outlined.Visibility` / `VisibilityOff`) directly in the Home **Available Balance** card and a persisted **Hide amounts** switch in **Settings** (`DataStore`-backed).
   - When enabled, every displayed monetary amount across Home (Available Balance, breakdown, account cards, Daily/Trending podium & rows, Latest transactions), Activity, Statistics (chart totals, details, reviews), Budgets, Account Detail, Total Wealth Breakdown, Movements Timeline, and Transaction Detail cleanly masks to `•••• ETB` with zero real digits or `+`/`-` leaks while keeping chart proportions and percentages intact.
9. **Statistics Account Scope & Daily Expense vs Income**:
   - Added an **Account scope** selector at the top of **Statistics** (`All accounts` plus only accounts present in user data such as `Telebirr`, `CBE`, `Awash`, `Abyssinia`) so every chart, total, highlight, Daily/Weekly review, and category detail filters cleanly by the chosen scope.
   - Added a **Daily | Weekly | Monthly** oval pill toggle to the **Money In vs Money Out** bar chart: `Daily` shows today's Money In vs Money Out (4-hour buckets when timed messages exist or a clean today comparison), `Weekly` shows Mon–Sun bars, and `Monthly` retains Month / 3 months / Year — all combining cleanly with the selected account scope and respecting `hideAmounts` (`•••• ETB`).

---

## What's New in v1.0.9

1. **Unified Home Daily / Trending Leaderboard Podium**:
   - Replaced the separate Trending section with **ONE unified Payno card** on Home positioned between **My accounts** and **Latest Transactions**:
     - **Top oval sliding pill toggle**: `Daily transactions | Trending transactions` (Payno navy thumb in light mode, white thumb in coal dark mode).
     - **Inside oval pill toggle**: `Expenses | Incomes` (default `Expenses`), strictly separating expense and income leaderboards.
     - **Top-3 Podium Layout**: **#1 in the centre** with a larger circular Reason Category icon, gold ring, gold crown above, and gold `1` badge; **#2 on the left** (smaller silver); **#3 on the right** (smaller bronze). Adapts gracefully when fewer than 3 categories exist (no empty fake slots).
     - **#4 & #5 Wide Pill Rows**: Rounded oval pill rows beneath the podium showing rank number, category icon circle, Reason Category name, `×N` count, and signed ETB total (red expenses / green incomes).
     - **Bottom oval sliding pill toggle**: `Daily | Weekly | Monthly` controlling BOTH modes — `Daily` (today with honest Yesterday fallback notice when today is empty, never mislabelled as today), `Weekly` (current Mon–Sun week), and `Monthly` (current calendar month).
2. **Tappable Leaderboard Details & Full View-All Screens**:
   - Every podium slot (`#1`, `#2`, `#3`) and every pill row (`#4`, `#5`, and `#6+`) opens **Reason Category Detail** (total, share `%`, count, average, most/least expensive, timeline chart, and matching transactions one by one → Transaction Detail with Edit/Delete).
   - **View all** opens the full **Daily Transactions** leaderboard screen (`< >` period arrows with forward disabled at current period, `Daily | Weekly | Monthly` & `Expenses | Incomes | All` & `Ranked | Newest` oval toggles, reconciled Money in / Money out / Net totals, full podium + pill rows for `#4+`, or chronological transactions in `Newest`) or the full **Trending** leaderboard screen. Back returns to Home with all toggles preserved.
3. **Matte Payno/Coal Credit-Card Style My Accounts**:
   - Redesigned **My accounts** on Home into a horizontal scrollable row of matte credit-card proportioned (`~1.6:1`, `20dp` corners) cards with the next card peeking at the right edge and a `View all` shortcut on the heading.
   - Strictly uses our **matte Payno light / coal dark palette** (no glossy gradients) with each provider's colour used only as a small icon chip & accent dot, contactless icon top-right, clear `Total Balance` in ETB, honest reason, real masked account digits (`•••• 1234` only when present in SMS, otherwise `••••`), and real latest SMS date (`MM/yy`) bottom-right. Tapping any card opens its Account Detail.
4. **Clean Reason Display — Name Only Everywhere & Separate Masked Account**:
   - In all lists, rows, cards, and charts (Home leaderboard podium & pill rows, Latest transactions, Activity rows, Trending, Statistics charts/legends for expenses and incomes, Category Detail, search, export reason column, notifications): reasons display **NAME ONLY** (e.g. `Amerti`, `Coffee`, `Internet`, `Lunch`, `Breakfast`, `Transport`). Strips all action prefixes (`Received from`, `Transferred to`, `Sent to`, `Paid for`, etc.) and all account/phone/reference digits.
   - Grouping: `Received` grouped by sender name, `Sent` grouped by receiver name, other reasons by category (Coffee, Internet, Lunch, etc.).
   - Counterparty accounts are cleanly isolated: full wording (e.g. `Received from Amerti Kidane` / `Transferred to <Name>`) and the separate masked account row (`Account: ••••1234`, only when real digits are known) appear exclusively inside the **Transaction Detail** card.
   - Automatic idempotent Room database migration (v6 → v7) adds `counterpartyAccountMasked` to transactions and pending SMS tables, cleans legacy notes, and separates masked digits without data loss.
5. **Statistics Chart Periods (`Daily | Weekly | Monthly`)**:
   - Both **Spending by Category** (expense donut) and **Where money is coming from** (income donut) now feature an animated oval sliding pill toggle (`Daily | Weekly | Monthly`), defaulting to **Monthly**.
   - `Daily` shows today's transactions by Reason Category (with date, amount, %, and coloured segments); `Weekly` covers the current Mon–Sun week; `Monthly` covers the active calendar month, with honest date subtitles and honest empty states per period.

---

## What's New in v1.0.8

1. **Accurate Available Balance Calculation + Account Breakdown**:
   - Fixed the inflated balance bug where Home Available Balance summed historical imported SMS `Total In - Total Out` instead of reading each account's latest true balance.
   - Home Available Balance, **My accounts**, **Total Wealth Breakdown**, and **Account Detail** now all reconcile to the exact sum of the **latest true SMS balance per unique provider** (`Telebirr`, `CBE`, `Awash`, `BOA`), ignoring older balance messages, never double-counting accounts, and excluding (with an honest label) any account whose SMS does not report a balance.
   - Added a compact breakdown line directly under Home Available Balance (e.g., `Telebirr 1.19 + CBE 30`) so you can verify the total at a glance.
2. **Reason Categories Everywhere + Automatic Upgrade Migration**:
   - Replaced payment-nature buckets (`Bills`, `Fees`, `Transfer`) with meaningful **Reason Categories** across Home Trending, Statistics, Activity, and Add/Edit:
     - **Expense**: `Coffee`, `Internet`, `Transport`, `Food`, `Airtime`, `Electricity`, `Water`, `Shopping`, `Rent`, `Health`, `Education`, `Cash`, `Transfer to <Name>` / `Transfer to person`, `Other`, and `Not found`.
     - **Income**: `Salary`, `Business`, `Gift`, `Received from <Source>` / `Received from`, `Other income`, and `Not found`.
   - Typing a reason when adding or editing a transaction automatically maps it to its matching Reason Category (e.g., `"Coffee"` → `Coffee`) or creates a clean title-cased custom category (e.g., `"gym membership"` → `Gym Membership`).
   - Included an idempotent startup migration that automatically re-categorizes existing imported/legacy transactions into Reason Categories with zero duplicates and zero data loss.
3. **Compact Home Trending Transactions**:
   - Slimmed down **Trending transactions** on Home to save vertical space: small `28dp` circular icons in compact rows displaying only the reason/category name, repeat count (`×N`), expense total in ETB, and share `%`. Tapping any row opens its Reason Category Detail breakdown.
4. **Activity Find Tools (Categories, Search, Sort & Amount Filters)**:
   - Added compact Payno find tools in **Activity**: horizontal scrollable **Reason Category chips** (only categories present in your history), instant **search** (by reason, category, or provider), **Sort menu** (`Newest`, `Oldest`, `Highest amount`, `Lowest amount`), and a compact **Filter** panel with `All / In / Out` toggle plus amount thresholds (`All`, `>100`, `>500`, `>1000`, and custom `> ETB` input).
   - All filters combine seamlessly, show live result count + filtered total, include a one-tap **Clear filters** button and honest `"No transactions match"` empty state, and stay preserved when viewing a transaction detail and returning back.

---

## What's New in v1.0.7

1. **Full SMS-to-Transactions Pipeline & Auto-Categorization**:
   - Inbox scan for allowlisted Ethiopian providers (**Telebirr**, **CBE**, **Awash**, **BOA**) now imports **both incoming and outgoing** movements directly into Room as approved transactions with strong deduplication (provider + reference or provider + timestamp + amount + reason hash), so **Activity**, **Statistics**, and **Trending** immediately reflect real SMS data without duplicates across rescans or restarts.
   - Automatic categorization maps Internet/data bundles (`Internet` under `Bills`), electricity/water (`Bills`), Food, Transport, Shopping, Salary, Business, Gift, and Other — while keeping every imported transaction fully editable/deletable.
   - New live SMS alerts auto-add deduplicated movements and show a dynamic provider notification (`"New <Provider> movement added · Tap to review or edit"`).
2. **Trending Transactions (Expenditure) on Home**:
   - Replaced Quick Actions with real monthly **Trending transactions** (Greatest expenditure + Top 3 ranked reasons with repeat counts `×N`, ETB totals, share `%`, and honest previous-month arrows) while preserving the Payno Home layout exactly.
   - Tapping a trending reason or category opens its **Category / Reason Detail** breakdown directly.
3. **Clickable Money In, Money Out & All Movements Timelines**:
   - In **Account Detail** and **Total Wealth Breakdown**, tapping **Total In** opens `"Money In"` (incoming only, newest first) and tapping **Total Out** opens `"Money Out"` (outgoing only, newest first), with reconciled totals and entry counts.
   - Added a single **"All movements"** button showing both incoming (`+` green) and outgoing (`-` red) together in one newest-first timeline with running balance when known.
4. **Richer Statistics — Income Sources, Extremes, Daily & Weekly Reviews**:
   - Added **"Where money is coming from"** income-source donut & percentage breakdown chart alongside Spending by Category and grouped Top Spending Reasons (e.g. `Internet ×3`, total ETB, `%`).
   - Added **Expense Extremes** (`Biggest single expense`, `Biggest reason total`, and `Smallest expense`), all tappable to open Transaction Detail.
   - Added **Daily Review** (today vs yesterday, `< date >` day arrows, 4-hour mini spending bars, simple English summary) and **Weekly Review** (this week vs last week Mon–Sun bars, honest `%` change hidden when no prior data exists, simple English summary).
   - Smart latest-month fallback ensures Statistics automatically displays your latest active month when the current month has no entries yet.
5. **Category / Reason Detail & Rich Individual Transaction Detail Everywhere**:
   - Tapping any repeated reason or category opens **Category / Reason Detail** showing total, share `%`, count, average, most/least expensive, timeline chart, and every transaction **one by one** (newest first).
   - Every individual transaction row across the entire app (Activity, Recent transactions, All movements, Money In/Out, Category Detail, Daily/Weekly Review, Statistics extremes) opens **Transaction Detail** with signed green/red amount, prominent editable reason, category, date & time, provider icon, source, running balance (when known), category/month share `%`, repeated reason count & total, and Edit/Delete actions.
6. **Coal / Charcoal Dark Mode Theme**:
   - Replaced the old blueish dark palette with neutral **coal / charcoal dark** surfaces (`#121214` background with subtle white-alpha pinstripes, `#1B1B1E` / `#202024` charcoal cards, `#2C2C30` borders, white highlights, charcoal floating bottom pill with white centre `+` circle and dark `+` icon).
   - Preserved **green income (`+`) / red expense (`-`)** amounts and **coloured charts** in both dark and light modes, while leaving Payno light mode 100% unchanged.

---

## What's New in v1.0.6

1. **Bottom Bar Corrected (Payno Floating Pill)**:
   - Rebuilt `PaynoBottomBar` as a `70dp` fully rounded floating pill (`35dp` corner radius, `18dp` horizontal inset, `12dp` bottom margin above the system gesture bar) with 5 equal-width slots: **Home**, **Activity** (wallet icon), integrated centre **`+`**, **Statistics**, and **Settings**.
   - Removed the awkward `-14dp` raised offset — the `50dp` navy centre `+` circle now sits cleanly centred (`0dp` offset) inside the pill with zero cutout or floating box, and every screen scrolls clear above the pill.
2. **Startup Permission & Onboarding Flash Fixed**:
   - Eliminated the brief flash of the SMS permission dialog (and onboarding screen) on relaunch by tracking DataStore load completion (`isPreferencesLoaded`) in `DashboardUiState` and `SettingsUiState`, checking `READ_SMS` synchronously on frame 1, and gating all startup prompts through `StartupPromptGate`.
3. **Single Add Button App-Wide**:
   - Removed the duplicate Home FAB and Quick Actions "Add" button so the bottom bar's navy centre `+` is the **only** Add button in the app.
   - Replaced Home Quick Actions with 4 clean non-Add shortcuts: **Activity**, **Statistics**, **Notifications**, and **Settings**.

---

## What's New in v1.0.5 (Payno App Layout Replica)

1. **Payno Design System & Measurement-Accurate Layouts**:
   - Canvas background with vertical pinstripes (`#F4F7FA` light / `#0B1220` dark).
   - Top row avatar greeting and round notification bell.
   - Available Balance hero block with thin elegant typography, trend pill, and top-right arrow button opening Total Detail.
   - 4 round circular quick action buttons.
   - Single soft 28dp-radius card grouping "My accounts" (with consistent provider icons) and "Recent transactions".
   - Custom floating white/dark pill bottom bar with raised centre add button.
2. **Local Notifications & Bell Unread Badge**:
   - Room database persistence for local notifications (`notifications` table).
   - In-app Notifications Screen and real system notifications for pending SMS items.
3. **Robust Local SMS Reason Parser & Portability**:
   - On-device detection of Ethiopian bank/mobile money alerts (Telebirr, CBE, Awash, BOA) with reason parsing and typing support.
   - CSV and JSON export/import.

---

## What's New in v1.0.2

1. **Local SMS Reason Detection**:
   - Extends the on-device SMS parser for allowlisted Ethiopian providers (**Telebirr**, **CBE**, **Awash**, **BOA**) to extract short, clean transaction reasons (e.g. `Transfer to Abebe`, `Received from Sara`, `Payment to Ethio Telecom`, `Paid for airtime`, `Salary`, `Purchase at Shoa Supermarket`, `Cash withdrawal at ATM`, `Service charge`).
   - Strips balances, transaction amounts, reference numbers, OTPs, URLs, and full account/phone numbers so sensitive or noisy text is never placed in the reason.
   - When a bank message does not contain a clear reason, it is stored as blank and displayed honestly as **`Reason: Not found`**.
2. **Type & Edit Reasons Anywhere**:
   - **Pending SMS Review Card**: Shows the detected reason (or `Reason: Not found`) plus an inline **Reason** text field so you can type or fix the reason before tapping **Approve** or **Edit**. Persists across app restarts before approval.
   - **Activity & Transaction Details**: Shows the reason under each item (or `Reason: Not found` in muted grey on SMS items without a reason). Tap any transaction → **Edit** to type or update the reason anytime.
   - **Home "My accounts"**: Displays the detected reason (or `Reason: Not found`) under each detected bank balance and caches it locally in DataStore for instant display on launch.
3. **CSV & JSON Export Updates**:
   - CSV export uses `date,type,amount,category,reason,source`.
   - JSON backup includes `reason` alongside `note` and remains fully backwards-compatible when restoring older v1.0.0/v1.0.1/v1.0.2 backups.

---

## What's New in v1.0.1

1. **Fixed Startup App Entry Crash**:
   - Replaced XML `AdaptiveIconDrawable` call in Compose's `painterResource` with raster foreground rendering, completely eliminating the startup crash on physical devices.
   - Added robust `try-catch` font loading fallbacks in `Type.kt` and mathematical division-by-zero / NaN / Infinity guards across all chart and currency components.
2. **Fixed Bottom Navigation Tab Bug**:
   - Replaced fragile `NavController` backstack transitions with a deterministic `FinanceNavigationState` machine.
   - Tapping the Home bottom tab from Statistics or Activity now works instantly and reliably every time across all tab combinations.
   - System Back navigates back to Home from Statistics/Activity, returns from Settings to the prior tab, and exits cleanly from Home.
3. **SMS Balance Detection & Home "My Accounts"**:
   - Declared `android.permission.READ_SMS` (local-only, zero network).
   - Scans up to 500 recent SMS inbox messages exclusively from allowlisted Ethiopian providers: **Commercial Bank of Ethiopia (CBE)**, **Awash Bank**, **Bank of Abyssinia (BOA)**, and **Telebirr**.
   - Displays latest detected account balances with timestamp in a dedicated "My accounts" section on the Home screen.

---

## Key Features

### 1. Three Essential Navigation Tabs
- **Home**: Clean financial dashboard featuring your current Available Balance with high-contrast scrim, dedicated "My accounts" balance card, this month's Income & Expense metrics, an instant-action floating Add button (`+`), your latest 3 transactions, and an unobtrusive Settings gear.
- **Activity**: A single chronological list of all approved income and expenses. Each row clearly indicates the date, amount in ETB, category badge, direction (positive orange vs. neutral expense), and source (`Manual` or `SMS`). Tapping any row opens transaction details with a single Edit button.
- **Statistics**: Exactly two focused charts with a 3-way period selector (`Month`, `3 months`, `Year`):
  1. **Monthly Cashflow Bar Chart**: Compares total income vs expenses per month. Tap any bar group to view exact numeric totals.
  2. **Spending by Category Donut Chart**: Visualizes expense allocation across built-in categories. Tap any segment or legend row to inspect the transactions in that category.

### 2. Streamlined Transaction Entry & Editing
- **One Reusable Bottom Sheet**: Used for both adding and editing transactions.
- **Form Fields Only**: Type toggle (Income / Expense), numeric Amount, Category selector, Date picker (defaults to Today), and an optional Note / Reason.
- **Strictly Built-in Categories**:
  - *Income*: Salary, Business, Gift, Other income.
  - *Expense*: Food, Transport, Shopping, Bills, Other.

### 3. Local SMS Pending Review & Balance Detection Flow
- **Opt-in Detection**: Turned **OFF** by default. Controlled via an honest post-onboarding dialog or the Settings switch.
- **Inbox Balance Detection**: Detects latest balances per provider (e.g. `balance is ETB 30.00`, `available balance`, `current balance`, Amharic `ቀሪ ሂሳብ`). Strictly display-only; never auto-creates transactions.
- **Separate Pending Store**: Incoming SMS alerts are placed in a quarantined pending list (`isApproved = false`) and **never** alter your balance, statistics, or activity until you review them.
- **3 Simple Actions per Item**: **Approve**, **Reject**, or **Edit** (pre-fills the transaction sheet to adjust category, amount, or reason before saving).

### 4. Settings & Offline Data Portability
- **CSV Export**: Exports all approved transactions into standard format (`date,type,amount,category,reason,source`) via the Android Storage Access Framework (SAF) file picker.
- **JSON Backup & Restore**: Exports full database state (transactions, categories, settings) to a JSON file with validation and confirmation warnings.

---

## Simple User Guide

1. **First Launch**:
   - On opening the app for the first time, you are greeted with a welcome screen. Tap **Get Started** to enter Home. This flag is saved in local DataStore and will never appear again.
   - You will see a one-time explanation dialog regarding SMS balance reading. Tap **Allow** to detect bank balances, or **Not now** to keep manual entry only.
2. **Add a Transaction**:
   - Tap the navy centre **`+`** button in the floating bottom bar from any tab.
   - Select **Income** or **Expense**, enter the amount in ETB, select a built-in category, verify the date, and tap **Save**.
3. **Review an Incoming SMS Alert**:
   - When SMS detection is enabled in Settings and an incoming credit arrives from Telebirr, CBE, Awash, or BOA, a **Pending Review** banner appears on Home.
   - Tap the banner or switch to **Activity** to approve, reject, or edit.
4. **Inspect Futuristic Details**:
   - Tap any **My Accounts** card on Home to open the **Account Detail** screen with its balance history chart and inbox movements.
   - Tap the **Hero Balance Card** at the top of Home to open the **Total Wealth Breakdown** screen across all accounts.
   - Tap any transaction row to open its detailed breakdown sheet with edit/delete actions.
5. **Backup Your Data**:
   - On **Home**, tap the gear icon in the top right to open **Settings** to export CSV or backup/restore JSON.

---

## Privacy & Offline Architecture

- **Zero Network Permissions**: The `AndroidManifest.xml` contains **no `android.permission.INTERNET`** declaration. The Android operating system sandbox strictly prevents this application from making any network calls.
- **100% Device-Local Storage**: All data is managed using an embedded SQLite database through Android Jetpack Room and Android Jetpack DataStore.
- **No Cloud or AI Telemetry**: No third-party analytics SDKs, advertising trackers, or external LLM/AI APIs are bundled. SMS parsing occurs entirely via regular expressions and local string matching on your device.

---

## Permissions & SMS Availability

| Permission | Protection Level | Purpose |
|---|---|---|
| `RECEIVE_SMS` | Runtime / Restricted | Optional. Used solely to detect incoming credit alerts from allowlisted Ethiopian financial institutions when SMS Detection is switched **ON**. |
| `READ_SMS` | Runtime / Restricted | Optional. Used solely to scan local SMS inbox for allowlisted bank balances to populate the Home "My accounts" section and Account Detail charts. |
| `READ_PHONE_STATE` | Runtime (Optional) | Optional. Used solely when granted to read active `SubscriptionManager` SIM slot / carrier / masked trailing digits for dual-SIM profile separation. Never blocks app use if denied. |

### Dual-SIM Android & OEM Limitations
- Android and some OEM messaging stacks omit or clear `sub_id` on older inbox SMS messages or across certain dual-SIM chipsets, and carrier names/masked digits depend on optional `READ_PHONE_STATE` access and carrier SIM metadata.
- When SIM metadata cannot reliably distinguish two SIM cards, Personal Finance Analyzer keeps uncertain SMS items isolated in an **Unknown SIM** bucket rather than silently merging them into your Main SIM, and provides manual **Move account to SIM** / **Move transaction to SIM** actions.

### Distribution Policy Note
As documented in [`docs/SMS_POLICY.md`](docs/SMS_POLICY.md):
- This application is distributed as a **direct APK** (sideloaded / internal distribution).
- On Google Play, `RECEIVE_SMS` and `READ_SMS` are classified as Restricted Permissions. Because this app is an offline finance tracker and not a default SMS client, direct APK installation is the intended distribution method.
- Manual transaction entry is always available and fully functional even when SMS permissions are permanently denied or unavailable on non-telephony devices.

---

## Installation Guide

### Minimum Requirements
- **Operating System**: Android 8.0 (Oreo / API level 26) or newer.
- **Architecture**: `arm64-v8a`, `armeabi-v7a`, `x86_64`.

### Installing from AI Studio
1. Open the project in the **Google AI Studio** workspace.
2. Click the **Install** / **Run** action in the Streaming Emulator bar to install the debug build directly to the live browser emulator.

### Sideloading the Debug APK
1. Download `app-debug.apk` to your Android device.
2. Enable **Install unknown apps** for your browser or file manager.
3. Open the downloaded `.apk` file and tap **Install**.

---

## Building from Source

### Commands

To run all unit tests:
```bash
./gradlew :app:testDebugUnitTest
```

To compile and assemble the debug APK:
```bash
./gradlew :app:assembleDebug
```
The resulting package will be output to:
`app/build/outputs/apk/debug/app-debug.apk`

---

## License & Author
- **Developer**: Keneni
- **App Name**: Personal Finance Analyzer
- **Package**: `com.keneni.finance`
- **License**: Private & Proprietary

## What's New in v1.1.9

1. SMS Allow now reads existing messages: granting SMS permission on Home or Settings, returning from phone settings with permission granted, and Settings Rescan all run an immediate full scan of the existing inbox (not only messages newer than a stored timestamp); balances and transactions update without restarting. Partial grant (READ_SMS allowed) still scans.
2. Honest status and diagnostics: Settings shows SMS Granted / Not granted refreshed on return, plus screenshot-ready diagnostics (SMS permission granted yes/no, last scan time, scanned/imported counts, count per bank/provider). Manual import remains as fallback. No dead buttons, no exit on Allow/Deny.
3. Deny, permanent deny and restricted settings: retry, Open phone settings (App info directly) and manual import are shown. If Android/Samsung restricted settings blocks SMS permission for this sideloaded app, follow the in-app English / Amharic / Wellega Afaan Oromoo guide: App info > menu > Allow restricted settings, then Permissions > SMS > Allow.
4. Phone retest required: install v1.1.9 over v1.1.8, tap Allow, confirm existing bank/Telebirr messages, balances and transactions appear, then screenshot Settings diagnostics. Not phone-verified until Keneni confirms on his phone.
