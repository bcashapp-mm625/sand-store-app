# تطبيق سند (SAND store Android app)

Android wrapper for the SAND store: opens https://sand-store.vercel.app in a
WebView with working back button, external links (wa.me, tel:, other sites)
opened outside, receipt-photo file upload, and local notifications for order
stage changes (polls /api/orders with the customer's token every 15 min;
WebView has no Web Push and no Firebase account is used).

## Build
GitHub Actions (`.github/workflows/android.yml`) runs
`gradle testDebugUnitTest assembleRelease` and publishes `SAND-<ver>.apk` as a
release asset when the commit message contains `[release]`.

## Signing
Signed with the B Cash release key, checked out from the private
`bcashapp-mm625/bcash-keys` repo (`keys/signing.properties` + JKS) via the
`KEYS_PAT` Actions secret. The workflow prints the APK, keystore and latest
B Cash release certificate SHA-256 and fails if they differ.
