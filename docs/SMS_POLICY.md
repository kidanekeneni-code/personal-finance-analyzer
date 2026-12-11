# Local SMS Detection & Privacy Policy

## Distribution & Google Play Notice

- **Distribution channel:** Personal Finance Analyzer is distributed as a **direct APK** (sideload), not via the Google Play Store.
- **Google Play restricted permissions:** On Google Play, `RECEIVE_SMS` and `READ_SMS` are restricted permissions. Eligibility is **not automatic**, and this project does **not** claim Google Play policy compliance for SMS permissions. Any future Google Play release would require either an approved Google Play Console Permissions Declaration for a qualifying core use case or complete removal of SMS permissions and the SMS receiver.

## Permission Scope & Rationale

- **Declared permission:** `android.permission.RECEIVE_SMS` only.
- **Why `READ_SMS` is NOT declared:** The app only listens for *newly arriving* transaction alerts when opted in by the user. It does not scan or read historical inbox messages, avoiding broad `READ_SMS` access.
- **Hardware feature flag:** `android.hardware.telephony` is marked `required="false"` so devices without cellular telephony can still install and use the app normally.

## Explicit User Consent & Opt-In Gate

- **Default OFF:** SMS detection in Settings is **OFF by default**.
- **Runtime permission gate:** `RECEIVE_SMS` is requested **only** when the user explicitly turns the Settings SMS detection switch **ON**. It is never requested on app launch, on Home, Activity, or Statistics.
- **Graceful denial/revocation:** If permission is denied, revoked in system settings, or unavailable on the device, the switch remains off/unavailable with a short explanation. The app never crashes or nags.
- **Immediate stop:** Turning the Settings switch **OFF** stops SMS detection immediately without deleting any saved or pending data.
- **Manual fallback:** Full manual transaction entry, editing, statistics, and local CSV/JSON export/backup always work with SMS detection OFF and with no SMS permission granted.

## Local-Only Processing Guarantees

- **100% on-device parsing:** All SMS inspection runs locally on-device using deterministic Kotlin rules (`LocalSmsTransactionParser`).
- **No cloud, no AI, no analytics:** SMS contents are never sent to any server, analytics service, or cloud/Gemini AI API.
- **Strict sender allowlist:** Only alerts from recognized sender IDs (`Telebirr / 127`, `CBE`, `Awash`, `Abyssinia / BOA`) are inspected; all other senders are ignored immediately.
- **Incoming money only:** Outgoing/debit alerts, balance-only alerts, OTPs, promotional messages, and failed/reversed alerts are ignored.
- **Pending review only:** Detected incoming transactions are saved separately as **pending** records only (`pending_sms`) and never alter the user's balance, Activity list, or Statistics until explicitly reviewed and approved.
