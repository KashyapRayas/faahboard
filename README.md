# UPI Sound

Plays a sound of your choice when a bank SMS confirms a UPI payment. Nothing has to be open.

| Platform | How it works | Folder |
|---|---|---|
| **Android** | Small native app. Android wakes it for each incoming SMS, even when closed or after a reboot. | [`android/`](android/) |
| **iPhone** | iOS blocks every app from reading SMS, so it's a Shortcuts automation instead. | [`ios-shortcut/`](ios-shortcut/README.md) |

## Android app

### What it does
- Detects UPI **money sent** and (optionally) **money received** from your bank's SMS:
  HDFC, SBI, ICICI, Axis, Kotak and any bank that writes "UPI", "VPA" or a UPI handle.
- Ignores OTPs, collect requests, AutoPay reminders, failed payments, promos and card spends.
- **My sounds**: add any number of your own MP3, M4A, WAV or OGG clips, preview them, and pick one
  for "sent" and another for "received". Three built-in sounds are included: **Faaah** (the default
  for money sent), Cha-ching and Chime (the default for money received).
- Respects silent mode by default; one switch makes it play on alarm volume instead.
- Ducks music or video briefly instead of stopping it.
- Skips the duplicate when a bank and a UPI app both text you about the same payment.
- Shows the last 20 detections, and has a **Test** box to paste one of your bank's messages into.

### Effect on the phone
None while idle. There is no background service, no persistent notification, no polling and no
wake lock. Android starts the app's process only when an SMS arrives; it checks the text in
about a millisecond, plays the clip, and lets Android reclaim it. The APK is about 2 MB.

Permissions: **Receive SMS** only. It never reads your inbox, has no internet permission, and
nothing leaves the phone.

### Install
1. Copy `UpiSound.apk` to the phone and open it. Allow installs from that source if asked.
   - *"Blocked by Play Protect"?* In India, Play Protect blocks any app installed from a browser,
     messaging app or file manager that asks for SMS access ([Google's announcement](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/)).
     Install over USB or wireless debugging with `adb install UpiSound.apk` instead, or turn off
     *Play Store → profile → Play Protect → ⚙ → Scan apps with Play Protect* just for the install.
2. Open **UPI Sound** → **Allow SMS access**.
   - *Greyed out or "Restricted setting"?* Android 13+ guards SMS access for sideloaded apps:
     go to **Settings → Apps → UPI Sound → ⋮ (top right) → Allow restricted settings**, then try again.
3. Pick your sounds, then close the app. Done.

**Xiaomi / Redmi / POCO, Vivo / iQOO, Oppo / Realme, OnePlus:** these phones block closed apps
from waking up unless you allow it. In the app tap **Open app settings** and turn on
**Autostart** (sometimes under *Battery* or *Permissions*). Also tap **Don't restrict battery**.
Pixel, Samsung, Motorola and Nothing phones normally need neither.

If you force-stop the app from Settings, Android stops waking it until you open it once again.

### When no sound plays
Open the app and look at **Recent**. Each detected payment says what happened:
- *played (notification volume 3/7)*: it played. If it was too quiet, raise that volume: the volume keys
  inside the app change it (outside the app they usually change media volume instead), or tap **Adjust**.
  **Make sounds louder** (on by default) adds about 6 dB on top.
- *silent: phone is on vibrate* (or silent, or Do Not Disturb): turn on **Play even when phone is on silent**.
- Payment missing from Recent: the bank sent no SMS. Many banks skip SMS for small UPI payments
  (HDFC: ₹100 and under today, ₹500 and under from 1 Jan 2027; ICICI: ₹500 and under from 7 Jan 2027).

### Build it yourself
Needs JDK 17+ and the Android SDK (Android Studio installs both).

```bash
cd android
./gradlew assembleRelease      # → app/build/outputs/apk/release/app-release.apk
./gradlew test                 # parser unit tests
```

Or open the `android/` folder in Android Studio and press Run.

### Files
- `SmsReceiver.kt`: the manifest-declared receiver Android calls for each SMS
- `UpiParser.kt`: decides "UPI sent / received / not a payment" and pulls out the amount
- `SoundLibrary.kt`: built-in sounds plus your added files (copied into private app storage)
- `SoundPlayer.kt`: plays one clip with audio ducking
- `MainActivity.kt`: settings screen
- `UpiParserTest.kt`: tests against real-world message formats

### Not on the Play Store
Google only lets default SMS apps hold SMS permissions on the Play Store, so this is installed by
APK. That's also why the battery-exemption button is allowed here.
