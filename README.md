# Faahboard

**Your UPI payments go *faaah*.** Faahboard is a tiny Android soundboard that plays a meme sound whenever a bank SMS
confirms a UPI payment: **Faaah** when money goes out, a **cash register** when money comes in. Nothing has to be open.

| Platform | How it works | Folder |
|---|---|---|
| **Android** | A small native app. Android wakes it for each incoming SMS, even when it's closed or after a reboot. | [`android/`](android/) |
| **iPhone** | iOS blocks every app from reading SMS, so it's a Shortcuts automation instead (no amounts, no soundboard). | [`ios-shortcut/`](ios-shortcut/README.md) |

## What it does

- Detects UPI **money sent** and **money received** from your bank's SMS. That covers HDFC, SBI, ICICI, Axis, Kotak
  and any bank that writes "UPI", "VPA" or a UPI handle.
- Ignores OTPs, collect requests, AutoPay reminders, failed payments, promos and card spends.
- Plays a sound from your **soundboard** for each payment. There are two built-ins, and you can add your own.
- Can play a different sound for **big payments** (amount rules, below).
- Respects silent mode by default. One switch makes it play on alarm volume instead.
- Ducks music or video briefly instead of stopping it.
- Skips the duplicate when a bank and a UPI app both text you about the same payment.
- Shows the last 20 payments, with the sound that played, and has a **Test** box for pasting in one of your bank's
  messages.

## The soundboard

### Built-in sounds (the defaults)

| Sound | Plays for | Length |
|---|---|---|
| **Faaah** | Money sent | 2.0 s |
| **Cash register** | Money received | 1.3 s |

These are the defaults. Any payment that no amount rule catches plays them, and so does a bank SMS without an amount.
They can't be renamed or removed. If you remove a sound you'd picked instead, that event goes back to its default.

### Adding your own sounds

Tap **Soundboard → Add** (or **Add a sound from your files** in a sound's picker) and choose one or more files. Each
file is copied into the app, so it keeps working if you move or delete the original.

| | Required | Preferred |
|---|---|---|
| **Format** | Audio Android can play: MP3, M4A/AAC, OGG, WAV, FLAC | MP3 or M4A |
| **Length** | Up to **10 seconds** | **1–3 seconds**: the sound plays after every payment |
| **Size** | Up to **5 MB** | Under 500 KB |
| **Loudness** | | Loud, with the sound starting right away. It plays at notification volume, so quiet clips get lost |

The app checks each file when you add it. If a file breaks a rule, it isn't added and you're told what to fix, e.g.
*"Song.mp3 is 3:42 long. Sounds can be up to 10 s: trim it and add it again."*

The file name becomes the sound's name, tidied up: `cash-register_sound_effect.mp3` becomes
*Cash register sound effect*.

### Managing a sound

Tap any sound on the Soundboard to open its sheet:

| Action | What it does |
|---|---|
| **Play** | Previews it. The ▶ on each row does the same. |
| **Play for money sent / received** | Makes it the usual sound for that event (✓ shows where it's used). Tap a ✓ row again to go back to the default. |
| **Big money sent / received** | Sets an amount rule (next section). |
| **Rename** | Your sounds only. Up to 40 characters. |
| **Remove from soundboard** | Your sounds only. The confirmation says what changes, e.g. *"Money sent goes back to Faaah."* Your original file isn't touched. |

Each row on the Soundboard shows what the sound is doing, e.g. *"1.2 s · Plays for money sent from ₹500"*.

### Amount rules: different sounds for big payments

Any sound, built-in or yours, can have a **minimum amount** for money sent and another for money received. Open the
sound → **Big money sent** (or **Big money received**) → enter the amount, e.g. ₹500.

- A payment at or above a sound's minimum plays that sound **instead of** the usual one.
- When several rules match, the **highest minimum wins**.
- Every other payment plays the usual sound (Faaah or Cash register unless you changed it). So does an SMS that
  doesn't state an amount.
- To turn a rule off, open the dialog again and tap **Turn off**. Removing a sound removes its rules.

Example, for money sent:

| Rule | ₹120 | ₹650 | ₹12,000 |
|---|---|---|---|
| Faaah (usual sound) | ▶ | | |
| *Bell* from ₹500 | | ▶ | |
| *Airhorn* from ₹5,000 | | | ▶ |

The **Sounds** card shows the rules at a glance (*"Faaah · Bell from ₹500"*, or *"Faaah · 2 amount rules"*).
**Recent** names the sound each payment played.

## Effect on the phone

None while idle. There is no background service, no persistent notification, no polling and no wake lock. Android
starts the app only when an SMS arrives. The app checks the text in about a millisecond, plays the clip, and lets
Android reclaim it. The APK is about 2 MB.

Permissions: **Receive SMS** only. It never reads your inbox, has no internet permission, and nothing leaves the phone.

## Install

1. Download **[Faahboard.apk](https://github.com/KashyapRayas/faahboard/releases/latest/download/Faahboard.apk)** (the
   latest stable release) onto the phone and open it. Allow installs from that source if asked.
   - *"Blocked by Play Protect"?* In India, Play Protect blocks any app installed from a browser, messaging app or
     file manager that asks for SMS access ([Google's announcement](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/)).
     There are two ways round it:
     - Install over USB or wireless debugging with `adb install Faahboard.apk`.
     - Turn off *Play Store → profile → Play Protect → ⚙ → Scan apps with Play Protect* just for the install.
2. Open **Faahboard** → **Allow SMS access**.
   - *Greyed out, or "Restricted setting"?* Android 13+ guards SMS access for sideloaded apps. Go to **Settings → Apps →
     Faahboard → ⋮ (top right) → Allow restricted settings**, then try again.
3. Pick your sounds, then close the app. Done.

Earlier builds were called **UPI Sound**. Faahboard installs over them and keeps your sounds and settings: the package
id is unchanged.

**Xiaomi / Redmi / POCO, Vivo / iQOO, Oppo / Realme, OnePlus:** these phones block closed apps from waking up unless
you allow it.
- In the app, tap **Autostart** and turn it on (it's sometimes under *Battery* or *Permissions*).
- Also tap **Battery** and lift the restriction.

Pixel, Samsung, Motorola and Nothing phones normally need neither.

If you force-stop the app from Settings, Android stops waking it until you open it once more.

## Releases

There are two channels, both on this repo's [Releases](https://github.com/KashyapRayas/faahboard/releases) page:

| Channel | What it is | Where |
|---|---|---|
| **Stable** | Tagged versions (`v1.0.0`, …) built from `main`, marked **Latest** | [Latest release](https://github.com/KashyapRayas/faahboard/releases/latest); the APK is always at [`releases/latest/download/Faahboard.apk`](https://github.com/KashyapRayas/faahboard/releases/latest/download/Faahboard.apk) |
| **Test** | Pre-releases titled *Test build: branch (commit)*, for trying a change before it merges. Deleted after the merge | Listed under Releases as *Pre-release* |

Every build installs over the one before, stable or test, and keeps your sounds and settings. The repo is private, so
the links need a GitHub account with access.

To publish a stable release from an up-to-date `main`:

```bash
scripts/release.sh 1.1.0            # builds, tests, tags v1.1.0 and publishes it as Latest
scripts/release.sh 1.1.0 --dry-run  # everything except publishing
```

Each release's notes list the merged pull requests, the commit, and the APK's SHA-256 checksum.

## When no sound plays

Open the app and look at **Recent**. Each payment says what happened:

- *Played Faaah · volume 3/7*: it played. If it was too quiet, raise that volume.
  - The volume keys work inside the app. Outside it, they usually change media volume instead.
  - Or tap **Adjust**.
  - **Make sounds louder** (on by default) adds about 6 dB on top.
- *Silent: phone is on vibrate* (or silent, or Do Not Disturb): turn on **Play on silent**.
- *Skipped · duplicate SMS*: a second alert for a payment that already played.
- The payment is missing from Recent: the bank sent no SMS. Many banks skip SMS for small UPI payments:
  - HDFC: ₹100 and under today, ₹500 and under from 1 Jan 2027.
  - ICICI: ₹500 and under from 7 Jan 2027.

## Build it yourself

Needs JDK 17+ and the Android SDK (Android Studio installs both).

```bash
cd android
./gradlew assembleRelease      # → app/build/outputs/apk/release/app-release.apk
./gradlew test                 # unit tests: parser, amount rules, file rules, log
```

Or open the `android/` folder in Android Studio and press Run.

## Files

- `SmsReceiver.kt`: the manifest-declared receiver Android calls for each SMS
- `UpiParser.kt`: decides "UPI sent / received / not a payment" and pulls out the amount
- `SoundLibrary.kt`: the soundboard (built-ins plus your files), file rules and renaming
- `AmountRule.kt`: "this sound from ₹X up"; the highest matching minimum wins
- `SoundPlayer.kt`: plays one clip with audio ducking and the loudness boost
- `MainActivity.kt`: the app's one screen and its sheets
- `docs/features/`: the plan for each feature, including the screen layout and the phone checks
- `scripts/release.sh`, `scripts/test-apk.sh`: the stable and test release channels

## Not on the Play Store

On the Play Store, Google only lets default SMS apps hold SMS permissions, so Faahboard is installed from an APK. That's
also why the battery-exemption button is allowed here.
