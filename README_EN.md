<div align="center">

<img src="docs/screenshots/v062/en/cover.webp" width="880" alt="MoreMoney icon, ledger, and income and expense calendar" />

# MoreMoney · 有余记账

> Track daily spending effortlessly, and see every day clearly on the calendar.

[简体中文](README.md) · **English**

<p>
  <a href="https://github.com/Vinevil/MoreMoney/releases/tag/v0.6.2"><img src="https://img.shields.io/badge/Release-v0.6.2-2F6F4E?style=flat-square" alt="Release v0.6.2" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(ARM64)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+ ARM64" />
  <img src="https://img.shields.io/badge/Kotlin-2.1%20%7C%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin & Compose" />
  <img src="https://img.shields.io/badge/Privacy-Zero%20Network-1F2937?style=flat-square" alt="Zero Network Permission" />
</p>

</div>

An offline-first personal expense tracker for Android built for everyday life. No account required, zero network permissions, and no cloud sync—all financial records stay strictly on your device. Features on-device Chinese–English neural translation, six atmospheric themes, and progressive complexity from simple income/expense logging to multi-ledger budgets and account tracking.

## Download

- **Standard Build (with On-Device ZH–EN Translation)**: [Download MoreMoney-0.6.2-install.apk](https://github.com/Vinevil/MoreMoney/releases/download/v0.6.2/MoreMoney-0.6.2-install.apk) (`Android 8.0+` · `ARM64` · `131.98 MB` · supports in-place upgrade over identically signed builds)
- **Lightweight Build**: [v0.5.1 Lightweight Release](https://github.com/Vinevil/MoreMoney/releases/tag/v0.5.1) (without bundled offline translation models)
- **More Releases**: [v0.6.2 Release Notes](https://github.com/Vinevil/MoreMoney/releases/tag/v0.6.2) · [Historical APK Archive](https://github.com/Vinevil/MoreMoney/releases/tag/apk-archive)

> A built-in **Demo Sandbox** is available on first launch. The app defaults to pure income/expense mode; multiple personal ledgers can be switched and managed from the top-left corner of the home screen.

## Features

| Area | Highlights |
| :--- | :--- |
| **Quick Entry** | Tap `+` to open a built-in expression keypad with categories, subcategories, tags, receipt attachments, and refund-to-original-entry linking. |
| **Monthly Review** | Switch seamlessly between transaction lists and a monthly income/expense calendar; jump directly to any month and search by note, tag, category, or amount. |
| **Budgets & Planning** | Monthly budgets, category envelopes, dynamic daily budgets, charts, wishlists, and recurring entries. Enable Account Tracking anytime for balances, transfers, and reconciliation. |
| **On-Device Bilingual NMT** | Powered by ONNX Runtime for offline bidirectional Chinese–English translation, bilingual search, and original-text editing. |
| **Import & Encrypted Backup** | Local import of WeChat Pay and Alipay statements (`.csv` / `.xlsx`), plus manual BouncyCastle-encrypted local backup packages. |
| **Privacy by Design** | Zero network permissions, app-private storage, biometric lock, one-tap amount masking, and privacy-masked home screen widgets. |
| **Atmospheric Themes** | 6 curated themes, wallpaper dynamic color extraction, ZH/EN UI switching, motion toggles, and progressive-blur floating navigation on Android 13+. |

v0.6.2 adds a floating glass-island calculator, an optional seasonal crown on the add button, drag-to-select navigation, and per-ledger currency symbols. Settings also lets you inspect and clear local translation storage.

## Screenshots

| Ledger | Glass-island calculator | Income & expense calendar | Charts |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/v062/en/ledger.webp" width="210" alt="Ledger" /> | <img src="docs/screenshots/v062/en/quick-entry.webp" width="210" alt="Glass-island calculator" /> | <img src="docs/screenshots/v062/en/calendar.webp" width="210" alt="Income & expense calendar" /> | <img src="docs/screenshots/v062/en/charts.webp" width="210" alt="Charts" /> |

| Envelope budgets | Entry search | Appearance & settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v062/en/budget.webp" width="210" alt="Envelope budgets" /> | <img src="docs/screenshots/v062/en/search.webp" width="210" alt="Entry search" /> | <img src="docs/screenshots/v062/en/settings.webp" width="210" alt="Appearance & settings" /> |

### Themes

| First Snow | Autumn Ginkgo | Cherry Blossoms | Song Dynasty Rain |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/v062/en/theme-hyper_glass.webp" width="210" alt="First Snow" /> | <img src="docs/screenshots/v062/en/theme-turbo_coral.webp" width="210" alt="Autumn Ginkgo" /> | <img src="docs/screenshots/v062/en/theme-monet_lavender.webp" width="210" alt="Cherry Blossoms" /> | <img src="docs/screenshots/v062/en/theme-ru_celadon.webp" width="210" alt="Song Dynasty Rain" /> |

| Midnight Gold OLED | Ink Bamboo | Wallpaper Colors |
| :---: | :---: | :---: |
| <img src="docs/screenshots/v062/en/theme-obsidian_gold.webp" width="210" alt="Midnight Gold OLED" /> | <img src="docs/screenshots/v062/en/theme-eink_mono.webp" width="210" alt="Ink Bamboo" /> | <img src="docs/screenshots/v062/en/theme-dynamic_wallpaper.webp" width="210" alt="Wallpaper Colors" /> |

Captured in the English UI on Android 15 with sample data. Midnight Gold uses OLED dark mode. The seasonal crown has its own switch under **Settings → Appearance and Haptics**.

## Architecture

```mermaid
flowchart TB
    subgraph UI["Presentation & Widgets (ui/ · platform/)"]
        A["MoreMoneyApp / MainActivity<br/>Jetpack Compose · Material 3 · 6 Themes"]
        B["Glance AppWidget<br/>4×2 Budget Feed · 2×2 Quick Add"]
    end

    subgraph DOMAIN["Domain & Session Layer (domain/)"]
        C["Ledger & Budget Domain Logic<br/>Multi-Ledger · Envelopes · Dynamic Daily Budget · Accounts"]
        D["LedgerEditSession<br/>Expression Keypad · Refund Linking · Receipt Drafts"]
    end

    subgraph CORE["Local Data & On-Device Engines (Zero Network)"]
        E["data/ · Local Persistence<br/>Room (SQLite v1) · DataStore"]
        F["translation/ · On-Device AI<br/>ONNX Runtime ZH–EN NMT · Bilingual Search"]
        G["offline/ · Import & Encrypted Backup<br/>WeChat/Alipay CSV·XLSX · BouncyCastle"]
        H["platform/ · Security & System<br/>Biometric Lock · WorkManager Reminders"]
    end

    A --> C
    A --> D
    B --> C
    C --> E
    D --> E
    C --> F
    C --> G
    A --> H
    B --> H
```

## Tech Stack

- **Language & UI**: Kotlin `2.1.21` · Jetpack Compose (BOM `2025.05.01`, Material 3) · Activity Compose `1.10.1` with Edge-to-Edge layout
- **Home Screen Widgets**: Jetpack Glance AppWidget `1.1.1` (`4×2` Budget Feed & `2×2` Quick Add)
- **Architecture & Persistence**: Hilt `2.56.2` · Room `2.7.1` (SQLite, KSP, Schema v1) · DataStore Preferences `1.1.4` · Lifecycle / ViewModel `2.8.7` · WorkManager `2.12.0`
- **On-Device AI**: ONNX Runtime Android `1.20.0` (bidirectional ZH–EN NMT models and tokenizers bundled under `app/src/main/assets/nmt/`)
- **Security & Crypto**: AndroidX Biometric `1.1.0` · BouncyCastle `1.87` for local encrypted backups
- **Testing**: JUnit 4 · `kotlinx-coroutines-test` · ONNX Runtime JVM · SQLite JDBC

## Project Structure

Core application code resides in `app/src/main/java/com/moremoney/app/`:

```text
app/src/main/java/com/moremoney/app/
├── data/                   # Data layer (Room persistence, LedgerRepository, etc.)
├── domain/                 # Domain logic (budgets, analytics, ledger rules)
├── offline/                # Offline storage, bill import, and encrypted backup
├── platform/               # Platform integrations (local reminders, widgets, biometrics)
├── translation/            # On-device ONNX ZH–EN translation & bilingual search
├── ui/                     # Jetpack Compose screens, themes, and components
├── AppPreferences.kt       # App preference definitions
├── LedgerEditSession.kt    # Transaction editing session state
├── LedgerSystemPickers.kt  # System file & image picker wrappers
├── MainActivity.kt         # Entry activity (Edge-to-Edge, BiometricPrompt, Compose)
├── MoreMoneyApp.kt         # Top-level app container & navigation
└── MoreMoneyApplication.kt # Application class (Hilt initialization)
```

Other repository directories: `design-tokens/` (design tokens), `docs/` (PRD, UI guidelines, HyperOS adaptation notes), and `app/schemas/` (exported Room database schemas).

## Build & Verification

**Requirements**: JDK 17 · Android SDK Platform 35 (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`) · Android SDK Build Tools `35.0.0` · AGP `8.9.2` · `applicationId = com.moremoney.app`

Open in Android Studio, or run from the repository root on Windows:

```powershell
# Run local unit tests
.\gradlew.bat :app:testDebugUnitTest

# Privacy gate: verify merged Debug/Release manifests declare zero network permissions
.\gradlew.bat :app:verifyDebugPrivacy :app:verifyReleasePrivacy

# Build APKs (Debug output: app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat :app:assembleDebug :app:assembleRelease
```

Release signing is optional. Set the properties in the root `local.properties` file or use environment variables. Non-blank environment variables take precedence. With all four unset, Release builds are unsigned and Debug builds use the default debug signing. Relative keystore paths resolve from the repository root. Keep the keystore and passwords local or in CI secrets.

| `local.properties` | Environment variable |
| --- | --- |
| `moremoney.release.storeFile` | `MOREMONEY_RELEASE_STORE_FILE` |
| `moremoney.release.storePassword` | `MOREMONEY_RELEASE_STORE_PASSWORD` |
| `moremoney.release.keyAlias` | `MOREMONEY_RELEASE_KEY_ALIAS` |
| `moremoney.release.keyPassword` | `MOREMONEY_RELEASE_KEY_PASSWORD` |

## Privacy Architecture & Known Limits

- **Build-Time Privacy Gate**: The APK declares no `INTERNET` permission. `:app:verifyDebugPrivacy` and `:app:verifyReleasePrivacy` inspect the merged `AndroidManifest.xml` before packaging to ensure no dependency introduces network access.
- **Widget Privacy Masking**: `4×2` Budget Feed and `2×2` Quick Add widgets (adapted for Redmi HyperOS) hide monetary amounts by default and stay masked whenever biometric lock or amount hiding is active.
- **Encrypted Backup Limits**: Personal backups include ledgers and receipts while demo sandbox backups are stored separately. Max encrypted backup size is `40 MiB`; max single receipt image is `8 MiB`.
- **Statement Import Limits**: WeChat Pay and Alipay imports support `.csv` and `.xlsx`, up to `16 MiB` and `30,000` rows per file.
- **Drafts & Signing**: Unsaved entry drafts with attached receipts persist only within the active process. Default Release builds are unsigned; in-place upgrades require signing with the same certificate as the installed build.

## Roadmap

- [x] Multi-ledger, categories/subcategories, tags, receipts, and linked refunds
- [x] Monthly calendar, charts, monthly budgets, and dynamic daily budgets
- [x] Account tracking, transfers, reconciliation, wishlists, and recurring entries
- [x] Six atmospheric themes, wallpaper color extraction, onboarding, and help center
- [x] Zero network permissions, biometric lock, local import, and encrypted backup
- [x] On-device ZH–EN translation, bilingual search, and original-text editing
- [x] Automated tests, Debug/Release privacy gates, and same-signature upgrades
- [ ] Physical device verification of bilingual display for the 4×2 widget on Redmi HyperOS

## Docs & Notices

[PRD & Interaction Spec](docs/PRD_与交互逻辑规范.md) · [UI & Theme Guidelines](docs/UI视觉规范与主题库.md) · [Redmi HyperOS Adaptation](docs/红米HyperOS专项适配与技术架构.md) · [NMT Model Sources & Notices](app/src/main/assets/nmt/NOTICE.txt)
