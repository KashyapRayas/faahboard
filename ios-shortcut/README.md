# iPhone setup (Shortcuts automation)

Apple does not let any App Store or sideloaded app read your SMS, so a regular iPhone app
cannot do this. The built-in **Shortcuts** app can: a Personal Automation fires on every
incoming message, checks it, and plays your sound with nothing open. It runs inside iOS, so it
adds no battery cost of its own.

Needs **iOS 17 or later** (so the automation can run without asking you each time).

## 1. Put your sound on the phone

AirDrop or save an audio file (MP3, M4A, WAV) into the **Files** app, for example in
*On My iPhone → Shortcuts*. **`faaah.mp3`** in this folder is your sound (the Android app's
default for money sent); `cha_ching.wav` and `chime.wav` are the other built-ins.

## 2. Create the automation

1. Open **Shortcuts → Automation → +** (top right) → **Message**.
2. **Message Contains:** `UPI`
   Almost every bank's UPI alert contains "UPI" (HDFC, SBI, ICICI, Axis, Kotak and more).
   Leave **Sender** empty.
3. Pick **Run Immediately** and turn **off** "Notify When Run". Tap **Next**.
4. Tap **New Blank Automation** and add these actions:

   **a. Match Text**
   - Pattern (copy exactly):
     ```
     (?is)^(?!.*\b(otp|request(ed|ing)?|will be debited|failed|declined)\b).*\b(debited|sent|paid|spent|transferred)\b
     ```
   - In: tap the field → **Shortcut Input**. If a menu offers **Content** or **Message**, pick it.
   - Leave "Case Sensitive" off.

   This matches money *sent* and skips OTPs, collect requests, AutoPay reminders and failed
   payments, the same rules the Android app uses.

   **b. If** → *Matches* → **has any value**

   **c. Play Sound** (inside the If block) → choose your audio file from Files.

   **d.** Leave **Otherwise** empty. **End If** is added for you.

5. Tap **Done**.

### Also play a sound for money received (optional)

Make a second automation the same way, with this pattern in step 4a and a different sound:

```
(?is)^(?!.*\b(otp|request(ed|ing)?|failed|declined)\b).*\b(credited|received|deposited)\b
```

A debit alert that also says "*payee* credited" will then fire both automations. If that bothers
you, keep only the "sent" one.

## 3. Test it

Ask someone to send you an SMS (iMessage works too) such as:

> Sent Rs.10.00 From HDFC Bank A/C \*1234 To TEST On 20/12/26 Ref 123 Not You? SMS BLOCK UPI

You should hear the sound within a second or two.

## Limits on iPhone

- If the Ring/Silent switch is on silent, iOS may keep the sound quiet.
- Menu names shift a little between iOS versions; the steps above are for iOS 17 and 18.
- Changing which sound plays means editing the automation's **Play Sound** action.
