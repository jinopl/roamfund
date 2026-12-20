# Roamfund

[![Check](https://github.com/jinopl/roamfund/actions/workflows/check.yml/badge.svg)](https://github.com/jinopl/roamfund/actions/workflows/check.yml)
[![Latest release](https://img.shields.io/github/v/release/jinopl/roamfund)](https://github.com/jinopl/roamfund/releases/latest)

Personal travel expense tracker for Android. Unlimited trips, any currency,
cost splitting on one phone, backup to a file (Google Drive backup is planned).

- Trip budget and today's spend at a glance
- Expenses in any currency, converted at the day's exchange rate (works offline)
- Split costs between travellers, see balances and settle up
- Stats: spend per day, by category and by payment method
- Search and filter, CSV export, backup and restore

## Install

Download `roamfund-x.y.z.apk` from the [latest release](https://github.com/jinopl/roamfund/releases/latest)
and open it on the phone (allow "install unknown apps" for your browser or file manager).
Android 9 or newer. Once installed, the app tells you when a newer release is out.

## Build

Needs JDK 17 and the Android SDK (`local.properties` → `sdk.dir=...`).

    ./gradlew assembleDebug

## Releases

Pushing a tag like `v1.2.3` runs `.github/workflows/release.yml`: unit tests, a signed
release APK (`roamfund-1.2.3.apk`, its SHA-256 and the R8 mapping file), published as a
GitHub Release whose notes list the `- ` bullet lines from the commit messages since the
previous tag. The app checks for a newer release once a day and offers to download it.
The signing key lives only in the repository secrets `ROAMFUND_KEYSTORE_BASE64` and
`ROAMFUND_KEYSTORE_PASSWORD`, never in git.
