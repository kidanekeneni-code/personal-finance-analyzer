# Personal Finance Analyzer (v1.0.2)

> **Understand your money. Control your spending.**  
> A lightweight, offline-first personal finance tracker built specifically for Ethiopian Birr (ETB) with Jetpack Compose, Material 3, and the RichPath (Deep Black & Neon Orange) design system.

---

## Overview

Personal Finance Analyzer is designed to deliver crystal-clear visibility into your personal cashflow without complexity, account logins, subscriptions, or cloud tracking. All financial records and settings reside exclusively on your physical device.

- **Application ID**: `com.keneni.finance`
- **Version**: `1.0.2` (versionCode `3`)
- **Target OS**: Android 8.0+ (API level 26+)
- **Primary Currency**: Ethiopian Birr (ETB)
- **Demo Asset**: [`docs/demo/intro-video.mp4`](docs/demo/intro-video.mp4) *(Demo animation preview; trim to 4–5s if converting to GIF)*

---

## What's New in v1.0.2

1. **Local SMS Reason Detection**:
   - Extends the on-device SMS parser for allowlisted Ethiopian providers (**Telebirr**, **CBE**, **Awash**, **BOA**) to extract short, clean transaction reasons (e.g. `Transfer to Abebe Kebede`, `Received from Sara`, `Payment to Ethio Telecom`, `Paid for airtime`, `Salary`, `Purchase at Shoa Supermarket`, `Cash withdrawal at ATM`, `Service charge`).
   - Strips balances, transaction amounts, reference numbers, OTPs, URLs, and full account/phone numbers so sensitive or noisy text is never placed in the reason.
   - When a bank message does not contain a clear reason, it is stored as blank and displayed honestly as **`Reason: Not found`**.
2. **Type & Edit Reasons Anywhere**:
   - **Pending SMS Review Card**: Shows the detected reason (or `Reason: Not found`) plus an inline **Reason** text field so you can type or fix the reason before tapping **Approve** or **Edit**. Persists across app restarts before approval.
   - **Activity & Transaction Details**: Shows the reason under each item (or `Reason: Not found` in muted grey on SMS items without a reason). Tap any transaction → **Edit** to type or update the reason anytime.
   - **Home "My accounts"**: Displays the detected reason (or `Reason: Not found`) under each detected bank balance and caches it locally in DataStore for instant display on launch.
3. **CSV & JSON Export Updates**:
   - CSV export uses `date,type,amount,category,reason,source`.
   - JSON backup includes `reason` alongside `note` and remains fully backwards-compatible when restoring older v1.0.0/v1.0.1 backups without a `reason` field.
4. **Honest Limitation**:
   - Ethiopian bank and mobile-money SMS templates vary across accounts, channels, and languages, so some real-world messages will not include a recognizable reason and will show **`Reason: Not found`** until you type one.

---

## What's New in v1.0.1

1. **Fixed Startup App Entry Crash**:
   - Replaced XML `AdaptiveIconDrawable` call in Compose's `painterResource` with raster foreground rendering, completely eliminating the startup crash on physical devices.
   - Added robust `try-catch` font loading fallbacks in `Type.kt` and mathematical division-by-zero / NaN / Infinity guards across all chart and currency components.
2. **Fixed Bottom Navigation Tab Bug**:
   - Replaced fragile `NavController` backstack transitions (`popUpTo(findStartDestination) saveState/restoreState`) with a deterministic `FinanceNavigationState` machine.
   - Tapping the Home bottom tab from Statistics or Activity now works instantly and reliably every time across all tab combinations.
   - System Back navigates back to Home from Statistics/Activity, returns from Settings to the prior tab, and exits cleanly from Home.
3. **SMS Balance Detection & Home "My Accounts"**:
   - Declared `android.permission.READ_SMS` (local-only, zero network).
   - Scans up to 500 recent SMS inbox messages exclusively from allowlisted Ethiopian providers: **Commercial Bank of Ethiopia (CBE)**, **Awash Bank**, **Bank of Abyssinia (BOA)**, and **Telebirr**.
   - Displays latest detected account balances with timestamp in a dedicated "My accounts" section on the Home screen.
   - Persists detected balances in DataStore so they appear immediately on launch.
   - One-time explanation dialog post-onboarding with clear opt-in ("Allow" / "Not now") and zero nag loops.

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
- **Form Fields Only**: Type toggle (Income / Expense), numeric Amount, Category selector, Date picker (defaults to Today), and an optional Note.
- **Strictly Built-in Categories**:
  - *Income*: Salary, Business, Gift, Other income.
  - *Expense*: Food, Transport, Shopping, Bills, Other.
- **Inline Validation**: Rejects zero, negative, non-numeric amounts, or missing categories before writing to Room.

### 3. Local SMS Pending Review & Balance Detection Flow
- **Opt-in Detection**: Turned **OFF** by default. Controlled via an honest post-onboarding dialog or the Settings switch.
- **Inbox Balance Detection**: Detects latest balances per provider (e.g. `balance is ETB 30.00`, `available balance`, `current balance`, Amharic `ቀሪ ሂሳብ`). Strictly display-only; never auto-creates transactions.
- **Incoming Money Alerts**: Supports allowlisted senders: **Telebirr** (`127`), **Commercial Bank of Ethiopia** (`CBE`), **Awash Bank** (`AwashBank`), and **Bank of Abyssinia** (`BOA`).
- **Strict Deduplication & Safety**: Outgoing debits, airtime/recharges, reversals, failures, promo messages, and OTP codes are strictly ignored. Duplicate alerts are blocked by reference ID or daily cryptographic hash.
- **Separate Pending Store**: Incoming SMS alerts are placed in a quarantined pending list (`isApproved = false`) and **never** alter your balance, statistics, or activity until you review them.
- **3 Simple Actions per Item**:
  - **Approve**: Converts to an approved transaction (`source = SMS`) and updates totals.
  - **Reject**: Permanently removes the alert and records its deduplication key so it never reappears.
  - **Edit**: Pre-fills the transaction sheet so you can adjust the category, amount, or note before approving.

### 4. Settings & Offline Data Portability
- **CSV Export**: Exports all approved transactions into standard format (`date,type,amount,category,reason,source`) via the Android Storage Access Framework (SAF) file picker.
- **JSON Backup & Restore**: Exports full database state (transactions, categories, settings) to a JSON file. Restore includes schema validation and a confirmation warning before replacing local data.
- **Privacy & Permissions Explanations**: Plain-language explanations of offline data storage and optional SMS permissions.

---

## Simple User Guide

1. **First Launch**:
   - On opening the app for the first time, you are greeted with a welcome screen. Tap **Get Started** to enter Home. This flag is saved in local DataStore and will never appear again.
   - You will see a one-time explanation dialog regarding SMS balance reading. Tap **Allow** to detect bank balances, or **Not now** to keep manual entry only.
2. **Add a Transaction**:
   - On **Home**, tap the orange floating action button (`+`).
   - Select **Income** or **Expense**, enter the amount in ETB, select a built-in category, verify the date, and tap **Save**.
   - Your Available Balance, monthly totals, and latest transactions update immediately.
3. **Review an Incoming SMS Alert**:
   - When SMS detection is enabled in Settings and an incoming credit arrives from Telebirr, CBE, Awash, or BOA, a **Pending Review** banner appears on Home.
   - Tap the banner or switch to **Activity**.
   - Under the Pending section at the top, review the sender, amount, and reference. Tap **Approve** to accept, **Reject** to dismiss, or **Edit** to change the category before saving.
4. **Inspect Analytics**:
   - Navigate to **Statistics**.
   - Switch periods using the `Month`, `3 months`, or `Year` selector.
   - Tap any bar group to see exact income and expense amounts, or tap a category slice in the donut chart to highlight that category's spending.
5. **Backup Your Data**:
   - On **Home**, tap the gear icon in the top right to open **Settings**.
   - Under **Data Management**, tap **Export CSV** to save a spreadsheet file, or tap **Backup (JSON)** to create a complete restoration archive.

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
| `READ_SMS` | Runtime / Restricted | Optional. Used solely to scan local SMS inbox for allowlisted bank balances to populate the Home "My accounts" section. |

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
3. Alternatively, export the project as an APK via the project settings menu.

### Sideloading the Debug APK
1. Download `app-debug.apk` to your Android device.
2. In your device settings, enable **Install unknown apps** for your browser or file manager (under *Settings > Apps > Special app access > Install unknown apps*).
3. Open the downloaded `.apk` file and tap **Install**.

---

## Building from Source

### Prerequisites
- **JDK**: Java Development Kit 17 or newer.
- **Android SDK**: API 36 (Build Tools 36.0.0).
- **Gradle**: Uses the Gradle Wrapper included in the repository.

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

## Release Signing Instructions (For Keneni)

> [!CAUTION]
> **DO NOT COMMIT KEYSTORES OR PASSWORDS TO GIT.**  
> The repository's `.gitignore` explicitly excludes `*.keystore`, `*.jks`, and `local.properties`. Keep your signing key strictly on your private local workstation.

The debug APK assembled by AI Studio is signed with a generic development key suitable for testing. To produce a production-ready signed release APK or Android App Bundle (AAB):

1. **Generate your private release keystore** (run locally on your workstation):
   ```bash
   keytool -genkey -v -keystore my-release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias personal-finance-key
   ```
2. **Build and sign your release build**:
   ```bash
   ./gradlew :app:assembleRelease
   ```
   Or sign via `apksigner`:
   ```bash
   apksigner sign --ks my-release-key.jks --out app-release-signed.apk app/build/outputs/apk/release/app-release-unsigned.apk
   ```

---

## License & Author
- **Developer**: Keneni
- **App Name**: Personal Finance Analyzer
- **Package**: `com.keneni.finance`
- **License**: Private & Proprietary
