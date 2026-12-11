# Local SMS Detection & Privacy Policy

## Distribution & Google Play Notice

- **Distribution channel:** Personal Finance Analyzer is distributed as a **direct APK** (sideload / GitHub releases), not via the Google Play Store.
- **Google Play restricted permissions:** On Google Play, `RECEIVE_SMS` and `READ_SMS` are restricted permissions. Eligibility is **not automatic**, and this project does **not** claim Google Play policy compliance for SMS permissions. Any future Google Play release would require either an approved Google Play Console Permissions Declaration for a qualifying core financial use case or complete removal of SMS permissions, the SMS receiver, and inbox scanning code.

## Permission Scope & Rationale

- **Declared permissions:** `android.permission.RECEIVE_SMS` and `android.permission.READ_SMS`.
- **Why `RECEIVE_SMS` is declared:** Listens for incoming transaction credit alerts from allowlisted Ethiopian financial providers when opted in by the user, queueing them for manual approval in the Activity tab.
- **Why `READ_SMS` is declared (v1.0.1):** Queries the local SMS inbox (`content://sms/inbox`, up to 500 newest messages) locally on the device to extract the user's latest account balances for allowlisted Ethiopian banks and Telebirr. Displays them in the dedicated "My accounts" section on the Home screen.
- **Display-only:** The inbox scan is strictly display-only for bank balances; it does NOT auto-create transactions.
- **Hardware feature flag:** `android.hardware.telephony` is marked `required="false"` so devices without cellular telephony or tablets can still install and use the app normally.

## Explicit User Consent & Opt-In Gate

- **Opt-in consent dialog:** Following first launch onboarding, an honest, plain-language explanation dialog is presented with "Allow" and "Not now" options. Choosing "Not now" leaves manual entry 100% functional with zero nag loops.
- **Settings switch:** SMS detection can also be toggled on/off at any time from Settings.
- **Graceful denial/revocation:** If permission is denied or revoked in system settings, the app operates cleanly without crashes or interruptions.
- **Manual fallback:** Full manual transaction entry, editing, category management, statistics, and local CSV/JSON export/backup always work with no SMS permissions granted.

## Local-Only Processing Guarantees

- **100% on-device parsing:** All SMS parsing runs locally on-device using deterministic Kotlin rules (`LocalSmsTransactionParser`).
- **Zero internet permission:** The application does NOT declare `android.permission.INTERNET`. It is physically impossible for the app to transmit SMS messages, balances, or financial data over any network.
- **No cloud, no AI, no analytics:** SMS contents are never sent to any server, analytics service, or cloud/Gemini AI API.
- **Strict sender allowlist:** Only alerts from recognized sender IDs (`Telebirr / 127`, `CBE`, `Awash`, `Abyssinia / BOA`) are inspected; all other senders are ignored immediately.
- **Sensitive message rejection:** One-time passwords (OTPs), verification codes, promotional broadcasts, and failed/reversed alerts are strictly discarded.
- **Pending review for transactions:** Detected incoming transactions are stored separately as **pending** records only (`pending_sms`) and never alter the user's balance, Activity list, or Statistics until explicitly reviewed and approved by the user.
