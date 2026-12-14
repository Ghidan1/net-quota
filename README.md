# حصة النت — Net Quota

Family home-Wi-Fi data quota for Android. The admin creates a room, registers
the home Wi-Fi network(s), and assigns each family member a monthly GB quota.
Each member's phone counts its own home-Wi-Fi usage and pauses its internet
(local blackhole VPN) when blocked or out of quota. Cloud sync via Firebase
(Firestore + anonymous auth) lets the admin monitor and block/unblock from
anywhere.

- Kotlin + Jetpack Compose, Arabic RTL + English, Material 3, Cairo font
- Counting: `NetworkStatsManager` OS counters sampled every ~60s; deltas count
  only while connected to a registered home SSID/BSSID. Mobile data and other
  networks are never counted. Accuracy is approximate (±5–10%).
- Enforcement is cooperative and on-device, not router-level: a member can
  uninstall the app or revoke permissions; the admin then sees silence /
  missing-permission flags. While paused, the phone briefly reconnects every
  few minutes to check for a remote unblock.
- Sideload only: Google Play policy does not allow using `VpnService` as a
  kill-switch like this.

## Firebase setup (required before cloud works)

This repo ships a **placeholder** `app/google-services.json`
(project `netquota-placeholder`) so the code compiles. To go live:

1. Create a Firebase project at https://console.firebase.google.com
2. Add an Android app with package name `com.ahmed.netquota`
3. Enable **Authentication → Sign-in method → Anonymous**
4. Create **Firestore Database** (production mode is fine with the rules below)
5. Download the real `google-services.json`, replace `app/google-services.json`, rebuild

Suggested Firestore rules (anonymous-auth users only; the 6-digit room code is
the shared secret — treat it like a password):

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /rooms/{code} {
      allow read, write: if request.auth != null;
      match /members/{uid} {
        allow read, write: if request.auth != null;
      }
    }
  }
}
```

## Build

CI (GitHub Actions) builds the debug APK, runs unit tests, checks AR/EN string
parity, re-signs with v1+v2+v3, and hard-verifies with apksigner/aapt2/zipalign
before publishing the release.
