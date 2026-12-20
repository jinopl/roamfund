# Roamfund

Personal travel expense tracker for Android. Unlimited trips, any currency,
cost splitting on one phone, backup to a file (Google Drive backup is planned).

## Install

Download the latest APK from Releases and open it on the phone
(allow "install unknown apps" for your browser or file manager).

## Build

Needs JDK 17 and the Android SDK (`local.properties` → `sdk.dir=...`).

    ./gradlew assembleDebug

## Releases

Pushing a tag like `v1.2.3` runs `.github/workflows/release.yml`: unit tests, a signed
release APK (`roamfund-1.2.3.apk`, its SHA-256 and the R8 mapping file), published as a
GitHub Release. The app checks for a newer release once a day and offers to download it.
The signing key lives only in the repository secrets `ROAMFUND_KEYSTORE_BASE64` and
`ROAMFUND_KEYSTORE_PASSWORD`, never in git.
