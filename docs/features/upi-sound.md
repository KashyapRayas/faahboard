# UPI Sound: play a sound when a UPI payment SMS arrives

## What the owner sees

- An Android app, **UPI Sound**, with one settings screen. After allowing SMS access once, the app can be closed.
- When a bank SMS confirms a UPI payment **sent**, the phone plays **Faaah** (or any sound picked instead).
  Money **received** can play a second sound; it is off by default.
- **My sounds**: add any number of audio files, preview, delete, and choose one per event.
- Options: play on silent (alarm volume), only react to bank sender IDs (on by default).
- A **Test** box to paste a real bank SMS and see whether it is detected, and a **Recent** list of the last 20 detections.
- iPhone: no app (iOS gives no app access to SMS). A Shortcuts automation guide does the same job.

## How it works

```mermaid
flowchart LR
  SMS[Bank SMS arrives] --> OS[Android broadcasts SMS_RECEIVED]
  OS -->|starts the app's process if closed| R[SmsReceiver]
  R --> P{UpiParser}
  P -- not a payment --> X[Nothing happens]
  P -- sent / received --> E{Event switched on?}
  E -- no --> X
  E -- yes --> D{Same alert within 45 s?}
  D -- yes --> L[Log: skipped duplicate]
  D -- no --> S[SoundPlayer plays the chosen sound] --> L2[Log: played]
```

- **No background service.** The receiver is declared in the manifest, so Android starts the app only when an SMS
  arrives and reclaims it afterwards. Idle cost is zero.
- The receiver holds the broadcast (`goAsync`) until the clip ends or 8 s; audio itself plays in the media server.
- Detection rules (`UpiParser`): the message must mention UPI, a VPA or a UPI handle; must not be an OTP, request,
  reminder, AutoPay notice or failure; direction is whichever of the debit or credit words comes first.

## Files

| File | Role |
|---|---|
| `android/app/src/main/AndroidManifest.xml` | `RECEIVE_SMS`, the manifest receiver |
| `.../SmsReceiver.kt` | Joins multi-part SMS, parses, de-duplicates, plays |
| `.../UpiParser.kt` | Pure Kotlin detection and amount extraction |
| `.../SoundLibrary.kt` | Built-in sounds plus imported files (copied into app storage) |
| `.../SoundPlayer.kt` | One `MediaPlayer` at a time, transient audio focus with ducking |
| `.../Settings.kt` | SharedPreferences: switches, chosen sounds, recent log |
| `.../MainActivity.kt` + `res/layout/*` | Settings screen |
| `.../res/raw/faaah.mp3` | The owner's sound, default for money sent |
| `android/app/src/test/.../UpiParserTest.kt` | 16 cases: 8 bank formats detected, 8 non-payments ignored |
| `ios-shortcut/README.md` | iPhone Shortcuts automation guide |
| `scripts/test-apk.sh` | Build and share test APKs as GitHub pre-releases |

## Out of scope

- Play Store distribution (Google allows SMS permissions only for default SMS apps).
- A native iPhone app (not possible) or generating a signed `.shortcut` file.
- Reading the SMS inbox, the network, accounts or analytics.

## Phone checks

1. Install the APK. Open UPI Sound and tap **Allow SMS access**. The warning disappears and the status says Ready.
2. Under Money sent, tap **Preview**. Faaah plays.
3. Tap **Add sounds**, pick an audio file. It appears under My sounds with a delete button.
4. Choose it for Money sent, then switch back to Faaah.
5. In **Test with a message**, tap **Test** on the sample. It says "Detected: Money sent · ₹150.00" and plays Faaah.
6. Paste a real UPI SMS from your bank and tap **Test**. It is detected.
7. Close the app (swipe it away from recents). Make a small UPI payment. Faaah plays when the bank SMS arrives, and
   the payment shows under **Recent**.
8. On Xiaomi, Vivo, Oppo, Realme or OnePlus: if step 7 stays silent, turn on Autostart via **Open app settings** and try
   again.
