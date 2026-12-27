# My Book Tracker for Android

- `web/` is the app's interface (HTML, CSS, JavaScript). It runs inside the Android app.
- `android/` is the Android shell (Java): storage, widgets, the reading-session notification,
  daily reminder, barcode scanner, camera text recognition, shortcuts, sharing and edge-to-edge display.

Build: `gradle assembleRelease` in `android/`, with `BT_KEYSTORE` and `BT_KS_PASS` set to the signing key.
The signing key is not in this repository. Keep your copy safe: updates must be signed with the same key.
