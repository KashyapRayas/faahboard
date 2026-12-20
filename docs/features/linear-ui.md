# Linear-style UI

Date: 2026-12-20. Branch `feat/linear-ui`.

The owner asked for a Linear-type UI like Pulse Mobile, using Pulse's design library and the colour scheme of the
owner's website (Website2025, kashyaprayas.com), with better accessibility and UX than either.

## Sources

- **Design library:** `KashyapRayas/pulse-mobile`.
  - `tailwind.config.js`: the type scale, radii and 4 px grid.
  - `global.css`: the token roles.
  - `docs/design/linear-mobile.md`: the Linear principles Pulse borrows (quiet chrome, grouped rows, left-aligned
    root title, one type scale).
  - `src/ui/Card.tsx`, `src/ui/Button.tsx`: the card and button shapes.
- **Colour:** `KashyapRayas/Website2025`, `src/index.css`. Off-black `#121312`, off-white `#FBFFFD`, dark green
  `#00A084` (`#005C47` under `prefers-contrast: more`), light green `#4EDF88`, off-teal `#C2E9E7`, light off-teal
  `#ECF8F5`.
- **Skills:** `ux-design` (hierarchy, states, contrast via `scripts/contrast.mjs`). The motion skills don't apply:
  this change adds no motion beyond the platform's ripples, switches and bottom sheets.

## What the owner will see

One screen, regrouped the way Linear and Pulse lay out settings. It has a left-aligned title and status, then flat
cards of grouped rows under small muted group headers.

```mermaid
flowchart TD
  H["UPI Sound (title) · master switch<br/>● Listening for UPI payments"] --> A
  A{"Problem?"} -- "SMS off / sounds silent / volume 0" --> B["Alert card: what is wrong + one fix button"]
  A -- no --> S
  B --> S["Sounds: Money sent · Money received<br/>(row → sound sheet, ▶ preview, switch)"]
  S --> R["Recent: latest 3 · dot, Sent ₹150, sender · outcome, time · Show N more · Clear"]
  R --> M["My sounds: list, ▶, delete · Add"]
  M --> P["Playback: Play on silent · Make louder · Volume (Adjust)"]
  P --> D["Detection: Only bank senders · Test with a message (sheet)"]
  D --> G["Background: Battery · Autostart"]
```

UX changes, each fixing something the current screen does badly:

| Before | After | Why |
|---|---|---|
| Status is one sentence inside the first card, and warnings are mixed into it | A status line under the title with a coloured dot. Problems get one alert card with the fix as a button ("Allow SMS access", "Play on silent") | Where am I, and what's wrong, in one glance (ux-design: five questions in 2 s) |
| Seven tall cards, each with its own title and paragraph, about 3.5 screens long | Six grouped cards of 48–64 dp rows, about 2 screens long | Density with hierarchy (Linear, Pulse) |
| Event cards with two big buttons each ("Choose sound", "Preview") | One row per event: tap the row to choose a sound, ▶ to preview, a switch to turn it on or off | Fewer controls, the same actions |
| The sound chooser is a radio dialog | A bottom sheet listing the sounds, with ▶ on each and "Add a sound" at the end | Preview before choosing, in thumb reach |
| "Test with a message" takes a card with a big text field on the main screen | A row that opens a sheet with the field, Test and the result | The test is occasional, so it shouldn't sit on the main screen |
| Recent is one block of text at the bottom of the screen | Second group, under Sounds. One row per payment: a coloured dot (played, silent, skipped), the amount as the title, sender · outcome underneath, and the time (or date, if not today) on the right. The latest 3 show, with "Show N more" | "Did my last payment play?" is the question people open the app with, so the answer sits on the first screen. The status doesn't rely on colour alone (the outcome is written out) |
| Built-in sounds are named "Faaah (built in)" | "Faaah", with "Built in · Plays for money sent" underneath | Names stay short in the rows and sheet; what each sound is used for is visible in My sounds |
| The volume line and the Adjust button sit inside Options | A Volume row ("Notification volume 3/7 · low") with Adjust | Same behaviour, one row |

## Tokens

### Type

Pulse's scale, measured off Linear's iOS app. Android has no Inter on the system, so the app uses its sans-serif
(Roboto) with Pulse's sizes and tracking.

| Role | Size / line | Weight | Use |
|---|---|---|---|
| Title | 24 / 30 | bold | Screen title |
| Heading | 17 / 24 | medium | Sheet titles |
| Body | 16 / 22 | regular, medium for row titles | Row titles, field text |
| Meta | 14 / 20 | regular; medium for group headers | Row subtitles, group headers, status |
| Caption | 13 / 18 | regular | Hints in sheets |

### Shape and space

- 4 dp grid.
- Cards have 10 dp corners and a 1 dp rim.
- Buttons have 8 dp corners and a 44 dp minimum height. Sheets have 24 dp top corners.
- Rows have 16 dp side padding and a 48 dp minimum height (64 dp with a subtitle).
- Dividers inside a card are hairlines inset 16 dp from the start.

### Colour

Website2025's colours, adjusted for contrast. The site's `#00A084` reaches only 3.27:1 on its off-white, which fails
AA for text and for a button with a white label, so light mode uses a deeper `#007A64` from the same hue. All ratios
were checked with `ux-design/scripts/contrast.mjs`.

| Token | Light | Dark | Checked |
|---|---|---|---|
| ground | `#FBFFFD` (site off-white) | `#121312` (site off-black) | text 18.5 / 16.5 : 1 |
| card | `#FFFFFF` with a black 8 % rim | `#1A1C1B` with a white 7 % rim | |
| fill (secondary buttons, sheet field) | `#EEF3F1` | `#242826` | |
| text | `#121312` | `#EEF2F0` | |
| text-secondary | `#3C4440` | `#C9D1CC` | 10.0 / 11.0 : 1 on card |
| text-muted | `#5E6662` | `#9AA39E` | 5.9 / 6.6 : 1 on card, 5.3 / 5.8 on fill |
| primary | `#007A64` (site green, deepened) | `#4EDF88` (site light green) | 5.3 / 10.0 : 1 on card |
| on-primary | `#FFFFFF` | `#121312` | 5.3 / 10.9 : 1 |
| primary-container | `#ECF8F5` (site light off-teal) | `#163A2C` | |
| on-primary-container | `#005C47` (site high-contrast green) | `#C2E9E7` (site off-teal) | 7.4 / 9.6 : 1 |
| warning | `#8A5300` on `#FFF4E0` | `#F0B060` on `#3A2A12` | 5.8 / 7.3 : 1 |
| danger | `#C62F35` | `#F28B82` | 5.4 / 7.2 : 1 on card |
| control outline (switch off) | `#8E9792` | `#6E7772` | 3.0 / 3.7 : 1 |

## Files

- `res/values/colors.xml`, `res/values-night/colors.xml`: the tokens above.
- `res/values/themes.xml`: the theme mapping, plus text appearances (Title, Heading, Body, Meta, Caption) and
  component styles (Card, Row, GroupHeader, buttons, switch, bottom sheet, snackbar).
- `res/layout/activity_main.xml`: the new screen.
- New layouts:
  - `row_event.xml`: Money sent or Money received.
  - `row_sound.xml`
  - `row_log.xml`
  - `sheet_sounds.xml`
  - `sheet_test.xml`
- Removed: `sound_slot.xml`.
- New drawables: chevron, add, warning, dot. `ic_play` and `ic_delete` are kept.
- `MainActivity.kt`: binds the new rows. Status and alert logic, the sound sheet and the test sheet.
- `Settings.LogEntry` gains `outcome()`, which turns a note into played, silent or skipped for the dot. It is
  unit-tested.

Nothing changes in detection, playback, settings storage or the receiver.

## Out of scope

- The Inter font. It would mean bundling a font file (OFL, about 800 KB). Ask the owner.
- Glass bars, motion and haptics: this is a single screen with no navigation.
- An app icon redraw.

## Phone checks

1. Open the app in light mode, then in dark mode. Off-white and off-black grounds with green accents, flat grouped
   cards, and a bold left-aligned "UPI Sound" title.
2. Under the title, the status reads "Listening for UPI payments" with a green dot. Turn the master switch off: it
   reads "Paused" with a grey dot.
3. Put the phone on vibrate. An alert card explains that sounds are silent and offers **Play on silent**. Tap it: the
   card goes away and the Play on silent switch is on.
4. Tap the **Money sent** row. A sheet lists the sounds with ▶ on each. Pick Cha-ching: the sheet closes and the row
   says Cha-ching. Pick Faaah again.
5. ▶ on a row plays the sound, and a second tap stops it.
6. **My sounds → Add** adds a file. It shows up with a delete button.
7. **Test with a message** opens a sheet with the sample SMS. Test shows "Detected: Money sent · ₹150.00" and plays it.
8. Make a payment. Recent, right under Sounds, shows it as a row with a green dot, the amount, and "played" in the
   line below, on one line. With more than three payments, "Show N more" expands the list. A payment that arrives
   while the app is open shows up without leaving the screen.
9. **Recent → Clear** empties the list; **Undo** on the toast brings it all back.
10. Text lines up down the left edge (title, group headers, row text) and switches line up on the right.
