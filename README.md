# WalletFlow

> **100% Offline, Privacy-First Personal Finance, Party Ledger & Reimbursement Tracker for Android**

WalletFlow is a local-first Android finance app built with Kotlin, Jetpack Compose (Material 3), and Room SQLite. It runs completely on-device with zero internet permission, zero SMS/notification-listener permissions, disabled system cloud backups (`allowBackup=false`), and R8 release hardening—combining bank/cash accounts, credit cards, party-wise receivables/payables, office/internship reimbursement claims with PDF receipt bundles, investment P&L tracking, on-device multi-expense voice entry, and zero-permission UPI/bank alert import via Share or Paste.

---

### 📥 One-Click Download (Android APK)

[![Download WalletFlow APK](https://img.shields.io/badge/Download%20APK-WalletFlow%20v1.0-00C853?style=for-the-badge&logo=android&logoColor=white)](https://raw.githubusercontent.com/darkothers0/Wallet-Flow/main/releases/WalletFlow-v1.0.apk)
[![GitHub Releases](https://img.shields.io/badge/GitHub%20Releases-v1.0-24292F?style=for-the-badge&logo=github&logoColor=white)](https://github.com/darkothers0/Wallet-Flow/releases)
[![Release Notes v1.0](https://img.shields.io/badge/Release%20Notes-v1.0-1F6FEB?style=for-the-badge&logo=readthedocs&logoColor=white)](CHANGELOG.md)

> **Direct Download:** Clicking **Download APK** starts downloading `WalletFlow-v1.0.apk` directly without opening GitHub's file viewer. You can also download builds from the [Releases page](https://github.com/darkothers0/Wallet-Flow/releases) generated automatically by the [GitHub Actions workflow](.github/workflows/release.yml).

#### How to Install on Android
1. Tap the **Download APK** button above on your Android phone.
2. Open the downloaded `WalletFlow-v1.0.apk` file.
3. If prompted, allow **Install unknown apps** for your browser or Files app, then tap **Install**.

---

### 📌 GitHub Repository "About" Description (Ready to Copy)

- **Description:** `100% offline-first Android personal finance, credit card, party ledger, investment P&L, and reimbursement tracker with voice entry, zero-permission UPI alert import & local backup.`
- **Topics:** `android`, `kotlin`, `jetpack-compose`, `material3`, `room-database`, `personal-finance`, `expense-tracker`, `offline-first`

---

## ✨ Key Features

- **True Net Worth & Multi-Account Tracking**
  - Unified live Net Worth card combining Bank accounts, Cash wallets, Credit Card dues, Active Demat holdings, Pending Claims, and Net Ledger balance.
  - **As-On-Date Opening Balance**: Set an opening balance from any date to tally account balances and chronological passbooks forward without hiding earlier transactions.
  - **One-Tap Reconciliation & CSV Statement Import**: Match your bank app balance in one tap or import bank/UPI CSV statements with automatic duplicate detection.

- **Credit Cards & Due Tracker**
  - Track multiple credit cards, billing cycle dates, due countdown badges, credit limit utilization bars, card expenses, and bill payments without double-counting expenses.

- **Party-Wise Receivable & Payable Ledger**
  - Maintain running chronological party balances (*You Gave / Received / Took / Paid Back*), due dates, overdue alerts, partial settlements, and one-tap WhatsApp/SMS payment reminders.

- **Office & Internship Reimbursement Claims**
  - Log claims paid from Cash, Bank, or Credit Card (including via voice command), track *Charged to Office* vs. *Actual Paid* and extra profit, settle claims individually or in batches, attach bill photos via Android Photo Picker, and export clean PDF claim reports with embedded receipts.

- **Investments Portfolio**
  - Track active and exited Stocks, Mutual Funds, ETFs, and F&O across Demat accounts with separate Unrealized P&L and Realized Profit metrics.

- **On-Device Voice Entry & Custom Shortcuts**
  - Parse single or multi-item expenses spoken in one sentence (e.g., *"Spent 150 cash on snacks and 300 by UPI from HDFC for uber"*) entirely on-device and teach WalletFlow custom merchant shortcuts.

- **Zero-Permission UPI / Bank Alert Import**
  - Share any bank or UPI SMS directly to WalletFlow or paste an alert in Settings to parse and queue transactions on-device for 1-tap approval—without requiring `NotificationListenerService` or `READ_SMS` permissions.

- **Security, Analytics & Home Screen Widget**
  - `android:allowBackup="false"`, `FLAG_SECURE` screen-capture protection while PIN-locked, SHA-256 salted 4-digit PIN & Biometric unlock, balance masking, interactive Category Donut and Spending/Income Trend charts across Indian FY and rolling windows, monthly category budgets, home screen quick-add widget, and user-controlled JSON/CSV export & restore.

---

## 📦 Release Notes (`v1.0`)

See [CHANGELOG.md](CHANGELOG.md) for the full `v1.0` release summary.

---

## 🛠 Tech Stack & Building from Source

- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3
- **Persistence:** Room SQLite (with migrations & indexed queries), DataStore Preferences
- **Architecture:** MVVM with `StateFlow` and Kotlin Coroutines
- **Min / Target SDK:** Android 7.0 (API 24) / Android 16 (API 36)

```bash
# Run local unit tests
./gradlew :app:testDebugUnitTest --tests com.example.WalletFlowUnitTest

# Build APK locally
./gradlew assembleDebug
```
