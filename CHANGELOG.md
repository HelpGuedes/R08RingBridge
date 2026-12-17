# Changelog: R08 Ring Bridge

All APK releases of the bridge app, **newest first**. Each entry holds the commit message and the
result of testing it on the real ring, phone and glasses.

Releases that change the HID layout (the "Report Map" the glasses read) need the phone to be
**re-paired** in the MemoMind app. The others install as a plain update (from release 5 on, when
the fixed signing key was added).

---

## Release 20: No more screen off when the ring moves

```
Stop the ring from turning the screen off when it moves

Custom ring firmware that counts taps can send the power key whenever
the ring moves. Android acts on that key before any app sees it, so the
app now tells the ring not to send it.

- "Silence ring movement" on Home, on by default: sets the ring's
  movement type to 9 (does nothing) over its command channel and reads
  it back. Type 0 would come back by itself with this firmware
- Checked each time the ring connects, because the ring forgets it when
  it restarts; tried again by itself when the ring doesn't answer. A
  change of touch mode keeps it too
- Ring keys: Mute counts as 3 taps, and Stop as 2 taps when the ring has
  a power key. Your own choices under Ring keys stay
- The event log is kept when the app restarts, holds 150 lines and
  records crashes; failed pairings show Android's reason
- Pairing the ring now points to Android's Bluetooth settings first:
  only those can connect it after pairing
- Status shows whether the ring has a power key

No change to gesture timing or the HID layout: installs as an update,
no re-pairing with the glasses needed.
```

**Result:** not tested yet on the ring. Worked out from the firmware image and tested on the PC against a simulated ring
that behaves like it (automatic reset of type 0, ring restart, no answer).

---

## Release 19: Editable ring keys

```
Editable ring keys: choose what each key from the ring counts as

Which key a gesture sends depends on the ring's firmware, but the app
had a fixed list. Newer custom firmware counts 2 and 3 taps itself
(sent as Left and Right) and sends Stop whenever the ring moves.

- Gestures > Ring keys lists every key the ring has sent and what it
  counts as: 1-4 taps, slide up, slide down or Ignore
- "Add a key" records the next key from the ring and asks what it
  should count as; "Defaults" goes back
- New defaults: Left = 2 taps, Right = 3 taps, Stop = Ignore. All other
  keys count as before
- An ignored key that repeats is logged at most every 10 seconds, and
  no longer redraws the display
- Explains the fix when moving the ring turns the screen off: Android
  still uses the old firmware's key list until the ring is paired again

Timing, gesture mapping and the HID layout are unchanged: installs as
an update, no re-pairing with the glasses needed.
```

**Result:** keys arrive. After pairing the ring again three times it still sends the old key list (2 taps = Stop, 3 taps =
Mute), and moving the ring still turns the screen off (addressed in release 20).

---

## Release 18: Page turning for e-readers, E-ink look, 3D glasses

```
Page turning for e-readers, E-ink look, 3D glasses

- "Use the ring for: Glasses / E-reader". On an e-reader the ring service
  turns the pages itself with a swipe or a tap, and the bridge, the
  background service and the locked-phone mode stay off. The ring stays
  in Music mode, so it works with ring firmware that is fixed to Music
- Its own gesture list (next page, previous page, tap the middle, back),
  stored apart from the mapping for the glasses
- E-ink look: white page, black lines, dots kept, shade shown by dot
  size, no motion. Chosen by itself on a Boox, like the e-reader use
- Glasses drawn in 3D dots, projected from the model of the MemoMind One
  "Archive" frame; the e-reader has its own drawing
- Runs on Android 10 and 11 too (was 12 and newer), for older readers
- The ring service may now perform touches (needed to turn pages)

For the glasses nothing changes: same gestures, timing, saved settings
and HID layout. Installs as an update, no re-pairing needed.
```

**Result:** not tested yet on a device. Page turns, switching between the two uses and the bridge staying off were
tested on the PC with a simulated Android 14; Android 10 and 11 were only checked by reading which calls are used.

---

## Release 17: 3D ring, ring pairing, mode-switch fix

```
3D ring, ring pairing in setup, and no more mode-switch loop

- Mode switch: when the ring answered but stayed in another mode, the app
  sent the command again and again until its 40 s limit. It now waits,
  tries twice more and then says that the ring's firmware doesn't accept
  the mode; the dropdown goes back to the mode the ring is really in
- Also fixed: an answer arriving before Android confirmed the write made
  the retry skip the mode command, and a link lost while waiting for the
  answer was never asked again
- Setup has a new step before Accessibility: search for the ring and pair
  it (new permission BLUETOOTH_SCAN, part of "Nearby devices"). Home
  offers it when no ring is paired
- Dot display: finer dots, and the ring is smaller and drawn in 3D with
  half-lit dots. The red dot now sits on the ring and runs to the glasses
  with each gesture that was sent

No change to gestures, timing, saved settings or the HID layout:
installs as an update, no re-pairing needed.
```

**Result:** not tested yet on the phone. The mode switch was tested on the PC against a simulated ring
(Music-only firmware, normal firmware with link drop, answer before write confirmation).

---

## Release 16: App icon and dot-matrix theme

```
Add an app icon and a dot-matrix theme with three tabs

The app had Android's default icon, and its single long page still
looked like a settings list.

- App icon: a ring made of dots with one red dot. Adaptive, with a
  one-color version for themed icons. The notification uses the ring too
- Dot display on Home: ring, phone and glasses with the links between
  them, and one word for the state (READY, E-BOOK, NO RING...). Each
  gesture shows on it for two seconds, and a red dot runs along the
  links when it was sent. An amber cross marks a broken link
- Three tabs: Home (display, ring touch mode, locked phone), Gestures
  (mapping, timing), Setup (steps, test keys, ring name, status, log)
- The gesture made last is marked red in the gesture list
- Always black: replaces the light and dark themes
- Long names no longer squeeze the action with large text

No change to gestures, timing, saved settings or the HID layout:
installs as an update, no re-pairing needed.
```

**Result:** installed and seen on the phone. Switching the ring to E-book looped: the ring kept reporting mode 1
(fixed in release 17).

---

## Release 15: Redesigned screen and E-book mode

```
Redesign the app's screen and add E-book mode for the ring

The screen was one long list in which everything looked equally
important. It now answers "is the ring working with the glasses?" first
and folds away what is rarely needed.

- Ring, phone and glasses drawn as a chain at the top: a broken link
  changes color, and one button offers the next thing to fix
- Ring touch mode is a fold-out panel with a dropdown (Music, E-book),
  "Switch ring" and "Check mode". E-book sends the same commands as
  Music with mode 4, the number QRing's own mode picker uses
- Gestures drawn as marks (a dot per tap, an arrow per slide)
- Test keys laid out as a direction pad; media keys fold out
- Setup stays open at the top until its four steps are done, then folds
- Status details and timing fold out; the event log has a Copy button
- Dark theme, follows the phone
- Timing and ring name are also saved when leaving the app, not only
  when the field loses focus; an empty ring name is ignored
- Removed outdated help about importing a map for Double and Long

No change to gestures, timing, saved settings or the HID layout:
installs as an update, no re-pairing needed.
```

**Result:** not tested yet. Code and resources compile; not yet seen on a phone, and E-book mode not tried on
the ring.

---

## Release 14: Updates through Obtainium

```
Publish every build as a GitHub Release for Obtainium

Obtainium follows GitHub Releases (not Actions artifacts, which have no
stable link and need a login), so the workflow now publishes one.

- Workflow "Build and release R08 Ring Bridge":
  - builds the APK on every push to main, as before
  - names it R08RingBridge-0.3.<run>.apk and publishes a GitHub Release
    tagged v0.3.<run> (matches the app's versionName 0.3.<run>, which
    Obtainium compares) with the commit message as release notes
  - pushes that only change *.md files don't make a release
  - contents: write permission; releases never run in parallel
  - the APK is still kept as a build artifact (14 days)
- README: install and update with Obtainium

No app code change.
```

**Result:** not tested yet.

---

## Release 13: New default gestures

```
Use the working gesture configuration as defaults

- Defaults now match the configuration in daily use:
  slide up/down -> Up/Down, 1 tap -> nothing, 2 taps -> Enter (single
  press), 3 taps -> Escape (back), 4 taps -> Pause/Resume,
  tap then slide up/down -> Left/Right, slide up then tap -> Next track,
  slide down then tap -> Previous track
- Combo buffer default lowered from 900 ms to 500 ms (a measured
  tap->slide gap was 167 ms)
- README and replication guide updated

Defaults only apply to gestures without a saved setting: existing
installs keep their current choices. No HID layout change.
```

**Result:** not tested yet (defaults only).

---

## Release 12: Ring → Music mode button

```
Add "Ring -> Music mode" and "Read ring mode" buttons

After using the ring in another touch mode (e.g. E-book on the Boox),
it had to be switched back to Music mode in QRing. The bridge can now
do it itself over the ring's QRing command channel.

- New RingConfigurator:
  - finds the ring among the phone's paired devices (name filter)
  - connects to the ring's command service (6E40FFF0) and enables
    notifications on 6E400003
  - writes 3B 02 00 01 05 (Music, 5 min sleep), 3B 02 01 00 00
    (gesture off), 3B 02 02 01 01 (wake), then reads 3B 01 00
  - handles the ring dropping the link to apply a new mode: reconnects
    (up to 4 attempts), continues without resending the mode packet,
    and reports success only when the read-back shows mode 1
  - 40 s overall timeout with a hint when the e-reader still holds
    the ring
- UI: new "Ring touch mode" section with both buttons and a status line
- Event log: each step logged as "ring: ..."
- README and replication guide updated

No HID layout change: installs as an update, no re-pairing needed.
```

**Result:** not tested on hardware yet. Packet bytes verified identical to the known-good ones.

---

## Release 11: Ring keeps control of the glasses while the phone is locked

```
Ring keeps control of the glasses while the phone is locked

With the screen off, Android sends media keys to the app that most
recently started audio, not to the Accessibility service. The bridge
claimed the media buttons only once at screen-off, so after the next
song started the music app took them back and ring slides skipped
tracks instead of controlling the glasses.

- MediaKeyCatcher rewritten:
  - claim the media buttons at screen-off (MediaSession + 250 ms silence)
  - re-claim on every AudioPlaybackCallback change while the screen is
    off (ignore our own silence for 700 ms, at most one claim per 3 s)
  - swallow all media keys while locked: ring keys go to the recognizer,
    other keys (headphones, the glasses' own music controls) are ignored
    and logged
  - release on screen-on (session inactive, receiver cleared), so the
    glasses' music controls work normally when the phone is unlocked
- BridgeCore: route screen on/off broadcasts to the catcher
- UI: status shows "off / waiting for screen off / holding media
  buttons"; the switch text explains the locked-phone trade-off
- README and replication guide updated (failure, fix, options A/B/C)

No HID layout change: installs as an update, no re-pairing needed.
```

**Result:** the app works fundamentally OK with this release.

---

## Release 10: Media keys inside the single keyboard report

```
Replace unrecognized extra keys with media keys in the same report

The MemoMind app can only map keys the glasses firmware recognizes.
Keyboard Home/PgUp/PgDn/Menu/Application/Mute/Volume are not among
them. Consumer media keys are (seen from the ring itself).

- Report map: byte 0 unchanged (Up, Down, Left, Right, Enter, Escape,
  Keypad Enter, Space); byte 1 now holds Consumer-page Next 0xB5,
  Previous 0xB6, Play/Pause 0xCD, Mute 0xE2, Volume Up 0xE9,
  Volume Down 0xEA + 2 padding bits, still one report in one Keyboard
  collection
- Actions trimmed to keys the glasses recognize: Up, Down, Left, Right,
  Single press, Back, Next/Previous track, Pause/Resume, Mute,
  Volume up/down (Keypad Enter, Space and held actions removed)
- Defaults: 1 tap = Single press, 2 taps = Next track, 3 taps = Back,
  4 taps = Pause/Resume
- Test buttons for all 12 keys; long-press hold setting removed

HID layout change: re-pair the phone in the MemoMind app.
```

**Result:** connected; keyboard keys kept working; **the media keys did nothing**. The firmware only
recognizes media keys from a Consumer collection, not inside a Keyboard collection.

---

## Release 9: Back to one HID report, keyboard extra keys

```
Back to one HID report; extra keys Home/PgUp/PgDn/Menu/App/Mute/Vol

With a second report the glasses connected but received no keys, so
the bridge returns to a single keyboard report (the structure of the
working builds).

- Report map: one report (ID 1), 2 bytes; byte 0 identical to the
  first working version; byte 1 = keyboard Home 0x4A, Page Up 0x4B,
  Page Down 0x4E, Menu 0x76, Application 0x65, Mute 0x7F,
  Volume Up 0x80, Volume Down 0x81
- Consumer report and its characteristic removed
- New actions and test buttons for the eight extra keys

HID layout change: re-pair the phone in the MemoMind app.
```

**Result:** connected; Up, Down, Left, Right, single press and Back worked; **none of the eight extra
keys did anything** (not recognized by the firmware).

---

## Release 8: Extra keys as a second (Consumer) report

```
Extra keys as media keys the glasses recognize; keyboard report unchanged

Keyboard letters A-H are not recognized by the glasses firmware, so the
MemoMind app can't record them.

- Keyboard report (ID 1) restored to the exact original 1-byte layout
- New Consumer Control report (ID 2) with Next, Previous, Play/Pause,
  Mute, Volume up/down, AC Home, Menu, in its own collection like the
  ring's own report
- Actions "Media: ..." and test buttons for them; Button A-H removed
- Status shows whether the media-key report is subscribed

HID layout change: re-pair the phone in the MemoMind app.
```

**Result:** connected, but **no keys reached the glasses at all** (even the Up test button did
nothing), and re-pairing then failed. Second HID reports are not worth it.

---

## Release 7: Back to the single keyboard report + Button A-H

```
Back to the single keyboard report + Button A-H

The gamepad report is removed completely. Extra mappable keys are added
to the existing keyboard report instead.

- Report map: one report (ID 1), 2 bytes; byte 0 unchanged; byte 1 =
  keyboard keys A-H (0x04-0x0B)
- Actions "Button A" ... "Button H" for any gesture; A/B/C/D test buttons
- Gamepad switch and gamepad code removed

HID layout change: re-pair the phone in the MemoMind app.
```

**Result:** connected; Up, Down, Left, Right, single press and Back worked; **Button A-H were not
recognized by the MemoMind app's recorder** (the firmware doesn't know letters).

---

## Release 6: Gamepad report opt-in, pairing diagnostics

```
Gamepad report opt-in (default = original layout), log link and pairing events

After the gamepad report was added, the glasses found the phone but
could not connect.

- Default HID layout is byte-for-byte the first working version
  (keyboard only); the gamepad report is behind a "Gamepad buttons"
  switch (off by default, needs re-pairing when changed)
- Event log: "link UP/DOWN <addr> (status N)" for every glasses
  connection change, "bond <addr>: PAIRED / PAIRING FAILED" for
  pairing results
- Gamepad actions report "NOT sent: gamepad report is switched off"

HID layout change back to the original: re-pair the phone in the
MemoMind app.
```

**Result:** superseded before full testing (the gamepad approach was dropped).

---

## Release 5: Fixed signing key, foreground service, event log

```
Fixed signing key, foreground service, media button receiver, event log

- Fixed debug keystore committed (app/ringbridge-debug.keystore) and
  used for every build; versionCode = GitHub run number, so new APKs
  install as updates instead of requiring an uninstall
- BridgeService: foreground service (connectedDevice | mediaPlayback)
  with an ongoing notification, so the bridge isn't frozen while the
  phone is locked
- MediaButtonReceiver registered on the media session as a fallback
  route for media buttons
- Event log (last 40 entries): ring keys with path, gestures, sent /
  NOT sent, screen on/off, media-button claims
- Notification permission requested; "Start / restart the bridge"
  also starts the service
- README: updating, locked-phone checks, troubleshooting

One last uninstall needed to switch to the fixed key.
```

**Result:** after the clean uninstall/reinstall the glasses found the phone but couldn't connect
(leftover pairing keys + the gamepad report from release 4).

---

## Release 4: Gamepad buttons, combo buffer

```
Gamepad buttons, combo buffer for tap+slide, gap display

- Second HID report (ID 2): 12-button gamepad + 4 padding bits, with
  its own Report characteristic and subscription
- Actions "Gamepad A ... R3" for any gesture; Pad A/B/X/Y test buttons
- GestureRecognizer: separate combo buffer (default 900 ms) for
  "tap, then slide" and "slide, then tap". The ring only reports a slide
  after recognizing the swipe, so the 350 ms tap window was too short
- Status shows the last measured tap->slide and slide->tap gaps
- README: gamepad, combo buffer, tuning

HID layout change: re-pair the phone in the MemoMind app.
```

**Result:** led to the connection failures of releases 5-6. Gamepad report later removed.

---

## Release 3: Work while the phone is locked (first version)

```
Work while the phone is locked (media session path) + README

With the screen off, Android delivers media keys to the media-button
session instead of the Accessibility service, so the ring stopped
working when the phone was locked.

- MediaKeyCatcher: media session that receives media buttons, passes
  ring keys (device-name filter) to the recognizer, and plays 250 ms of
  silence at screen-off so Android routes media buttons to the bridge
- Partial wake lock after each ring event, so the tap window and held
  keys aren't delayed by sleep
- "Work while the phone is locked" switch (on by default), battery
  optimization button, locked-mode status line
- "Last ring key" shows (screen on) / (screen off)
```

**Result:** not enough on its own: the ring still stopped working while locked (fixed further in
releases 5 and 11).

---

## Release 2: README setup flow

```
README: real setup flow, map actions by recording in the MemoMind app

- Setup now ends with mapping actions in the MemoMind app by recording
  them with the ring (the app has no JSON import)
- Example mapping: double tap -> double press (enter menu),
  triple tap -> long press (back / exit)
- "Restricted setting" tip for enabling Accessibility on sideloaded apps
- Troubleshooting section; JSON input map moved to "Advanced"
```

**Result:** documentation only (no app change).

---

## Release 1: Initial bridge

```
R08 Ring Bridge

Android bridge between the R08 ring and MemoMind One glasses: the ring
(Music touch mode) pairs with the phone, the app counts taps, and the
phone acts as a BLE HID keyboard for the glasses.

- HidPeripheral: GATT server (HID 1812, Device Info, Battery) with one
  keyboard report (ID 1, 1 byte, 8 one-bit keys: Up, Down, Left, Right,
  Enter, Escape, Keypad Enter, Space); encrypted HID characteristics;
  advertises 0x1812 + device name (falls back to the scan response);
  remembers subscribed hosts across reconnects
- RingAccessibilityService: catches key events from the ring only
  (input device name contains "R08") and swallows them
- GestureRecognizer: slide up/down, 1-4 taps, tap+slide, slide+tap;
  only waits when a longer gesture is mapped
- Mapping UI per gesture, tap window, long-press hold, ring name filter,
  Up/Down/Double/Long test buttons
- GitHub Actions workflow builds the debug APK
```

**Result:** **known-good baseline.** Up, Down, Left, Right, single press (Enter) and Back (Escape)
work on the glasses through their built-in keyboard mapping.
