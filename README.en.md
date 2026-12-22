<img src="docs/icon.svg" width="88" alt="DualSIM Guard">

# DualSIM Guard

[简体中文](README.md) · [GPL-3.0](LICENSE) · Android 9+

A dual-SIM data monitor for phones used as Wi-Fi hotspots. It tries to switch data SIMs at a configurable reserve. If neither SIM has enough data or switching fails, it attempts to disable mobile data and notify you.

**Beta warning** — A previous build could incorrectly zero the second balance after switching and disable data. The updated counter logic compares samples within one connection only. Device verification is pending. Supervise your first switch and check your carrier balance.

## Setup

1. Disable any older guard and start your hotspot manually. Settings are separate across installations.
2. Start [Shizuku](https://shizuku.rikka.app/), grant phone, notification, usage access and Shizuku permissions as prompted. Check background operation after reboot.
3. Enter total and remaining data, reserve (default 100 MB), start date and cycle per SIM. Zero days means monthly and one means daily. Zero balances mean no data. Calibration is manual. No SMS access is required.
4. Enable monitoring and optionally hotspot recovery. Device firmware may block these actions. Redact personal details before sharing diagnostics. The guard dashboard is in Chinese.

## Build

Use JDK 21 or 26, Android SDK 37.2 and Build Tools 37.0.0 in an ASCII path. Run `bash gradlew --no-configuration-cache :app:assembleFullDebug` (use `gradlew.bat` on Windows). Find the APK under `app/build/outputs/apk/full/debug/`. The application ID is `dev.dualsimguard.android` with a separate `.debug` suffix for test builds.

## Release

The [workflow](.github/workflows/android.yml) checks guard logic and builds a debug artifact. Protect release tags and configure Actions secrets ANDROID_KEYSTORE_BASE64 (base64 of the signing keystore), ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD. Keep a secure offline backup. Increase versionCode and update versionName before pushing a matching v-prefixed tag. Review the draft prerelease, signed APK, matching source and checksums before publishing.

## Credits

Independent fork of [Traffic Light](https://github.com/leekleak/traffic-light/tree/bfb551d3ff9c647e0147bb25d3bcaa81f6b32884). Changes dated 2026-12-23 include dual-SIM protection, manual calibration, hotspot controls, branding and build configuration. Original copyrights remain with their respective holders. Distributed under [GNU GPL v3](LICENSE). Include corresponding source and build scripts with distributed APKs.
