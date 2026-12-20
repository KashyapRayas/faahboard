# Faahboard: a UPI soundboard

Date: 2026-12-21. Branch `feat/faahboard`, stacked on `feat/linear-ui`.

The owner asked for four changes:

- The cash-register meme clip becomes the sound for money received.
- Only two built-in sounds remain: Faaah and the cash register.
- The app, the repo and the README become Faah and soundboard themed.
- Adding your own sounds gets good UX: the file rules (required and preferred) are stated up front, and sounds can be
  removed and assigned. The two built-ins are the defaults.

## What the owner will see

- **Name:** the app is called **Faahboard** (launcher, title, README). The repo is renamed from `upi-audio` to
  `faahboard` when the branch is pushed. GitHub redirects the old URLs.
  - The package id stays `com.upiaudio`, so the new build installs over the current one and keeps your sounds and
    settings.
- **Icon:** a 2×2 soundboard pad, with one pad lit in the brand green, replacing the speaker.
- **Built-in sounds:**

  | Sound | Default for | Notes |
  |---|---|---|
  | Faaah | Money sent | |
  | Cash register | Money received | Your clip, 1.3 s, levelled to roughly match Faaah's loudness (it was about 11 dB quieter) |

  - Cha-ching and Chime are removed. Anyone who had picked them moves to that event's default.
  - Money received is now **on by default**, since it has its own sound. This applies to new installs and to anyone
    who never touched the switch.
- **"My sounds" becomes "Soundboard".** Each row shows the name, length and where it plays, e.g.
  "Built in · 1.3 s · Plays for money received", with ▶ on the right.
- **Tapping a sound** opens a sheet with:
  - Play for money sent (✓ when it already does)
  - Play for money received (✓ when it already does)
  - Rename (your sounds only)
  - Remove (your sounds only, in red, with a confirmation that names what changes, e.g. "Money sent goes back to
    Faaah")
  - The delete icon in the row goes away, so a stray tap can't start a removal.
- **File rules** sit under the Soundboard card and under "Add a sound" in the sound sheet. The app checks them when
  you add a file and says exactly what failed.

  | | Required | Preferred |
  |---|---|---|
  | Format | Audio Android can play: MP3, M4A/AAC, OGG, WAV, FLAC | MP3 or M4A |
  | Length | Up to 10 s | 1 to 3 s |
  | Size | Up to 5 MB | Under 500 KB |
  | Loudness | | Loud and clipped tight at the start; the phone plays it at notification volume |

  - Error examples: "Song.mp3 is 3:42 long. Sounds can be up to 10 s: trim it and add it again." "notes.pdf isn't
    audio this phone can play."
- **Names** come from the file name, tidied: "cash-register-sound-effect-meme-mp3.mp3" becomes "Cash register sound
  effect meme". Rename lets you change the name.
- **Faah-flavoured copy** where it doesn't cost clarity:
  - The empty Recent says "No payments yet. Your next UPI payment goes faaah."
  - Status and alerts stay plain.
- **Amount rules** (asked for mid-build): any sound can have a minimum for money sent and one for money received
  ("Big money sent: ₹500 or more").
  - A payment at or above it plays that sound instead of the usual one, and the highest matching minimum wins.
  - The usual sound (the defaults unless changed) plays for everything else and for SMS with no amount.
  - The Sounds rows show "Faaah · Bell from ₹500" (or "· 2 amount rules"), and Recent names the sound that played
    ("Played Bell · volume 3/7").
  - Renaming a sound keeps its rules; removing a sound removes them.
- **README** is rewritten as Faahboard: what it is, the defaults, how to add your own sounds (the table above),
  install, and troubleshooting. The iPhone guide points at the two new built-ins.

- **Release channel** (asked for at approval): stable releases are GitHub Releases tagged `vX.Y.Z` from `main` and
  marked Latest. `scripts/release.sh` publishes them, with `Faahboard.apk` at a fixed `releases/latest/download`
  link. Test builds stay pre-releases. A build's versionCode is the minutes since 2026-01-01, so every newer build
  installs over an older one, whichever channel it comes from. v1.0.0 is published once this merges.

## Code

- `SoundLibrary`:
  - Two built-ins.
  - `defaultFor(direction)`.
  - `isKnown(id)`, so stale ids fall back.
  - `durationMs(id)`, cached.
  - `import` validates size, playability and length, and deletes the copy on failure.
  - `rename(id, name)` returns the new id.
  - The pure rules (`tidyName`, `check`) are unit-tested.
- `AmountRule`: `pick` (the highest matching minimum, skipping removed sounds) and a line-based encoding, unit-tested.
  `Settings.soundFor(direction, amount)` is what `SmsReceiver` plays.
- `Settings.sentSound`/`receivedSound` fall back to the event's default when the stored id is unknown: a removed
  built-in or a deleted file. `receivedEnabled` defaults to true.
- `MainActivity`:
  - The sound action sheet.
  - The rename dialog.
  - Remove moves to the sheet.
  - The rules caption.
  - Durations in rows.
- New layout `sheet_sound_actions.xml`.
- New launcher foreground.
- `app_name`.

## Checks

- Unit tests: `SoundRulesTest` (name tidying, limits, error text), `AmountRuleTest` (inclusive minimum, highest wins,
  per direction, no amount, removed sounds, encoding).
- Existing tests still pass, with 0 lint errors.
- Emulator:
  - Defaults on a fresh install.
  - Adding a 1 s clip (accepted), a 20 s clip (refused with the length) and a text file (refused).
  - Rename, then remove a sound that was assigned (falls back to the default).
  - Light and dark screenshots.

## Phone checks for the owner

1. Install over the current build. Sounds and settings are kept, and the app is now called Faahboard.
2. Money received plays the cash register; money sent plays Faaah.
3. Soundboard → Add: a short clip is added; a song is refused with a clear message.
4. Tap your sound → Play for money sent → pay → it plays.
5. Tap a sound → Big money sent → ₹500. Pay ₹500 or more: that sound plays. Pay less: Faaah plays.
6. Tap your sound → Remove → money sent goes back to Faaah.
