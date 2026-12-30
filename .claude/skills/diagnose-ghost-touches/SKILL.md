---
name: diagnose-ghost-touches
description: Find where an Android phone's damaged screen touches itself (ghost or phantom touches, the notification bar coming down by itself, a stuck touch) and set up TouchVeto so those places stop reacting. Use when somebody says "find where my screen is stuck", "my screen presses itself", "set up TouchVeto", or asks whether the protection works.
---

# Find ghost touches and set up the protection

The person may know nothing about adb. Speak their language, give one step at a time and say what they will see.

## Rules

- Before every step that changes something, say what will happen and wait for a yes. Only then pass `--allow`. A yes to
  one step is not a yes to the next.
- Work only with the phone the person means. When the tool lists several devices, ask which one and pass `--serial`.
- Look only at touches and at TouchVeto. Do not read notifications, messages, files or other apps, take no screenshots.
- During a recording, and during a search in the app, nobody types a real PIN or a password: both keep the places of all
  touches in order.
- Before the first command say that you, and so the company that runs you, will see what the tools print: the serial number
  of the phone and the places of the touches.
- Never put serial numbers, addresses or recordings into an issue or a commit. `recordings/` is ignored by git.
- Never uninstall anything, restart the phone or type a PIN.
- The app needs Android 7.0 or newer. The tools were tried only with Android 17: on an older phone a command may fail or
  understand less. Say so, and rely on the search inside the app.
- Report only what a command showed. "Not checked" is a good answer.

## Steps

1. **Connect.** `python3 tools/touch_doctor.py devices`. Nothing there: go through
   [docs/CONNECT.md](../../../docs/CONNECT.md) with the person. The pairing code is theirs to type.
2. **Record at rest.** The phone lies on a table, unlocked, screen on, nobody touches it. Agree on the start, then
   `python3 tools/touch_doctor.py record still`. Every touch found now is certainly false.
3. **Record in motion.** `python3 tools/touch_doctor.py record moving` (`--seconds 300` for more time). The person shakes
   the phone and presses the sore spots. Here the tool guesses: touches that stand perfectly still in the top row of the
   screen, or for five seconds. At the sides and at the bottom it never guesses, because hands hold the phone there.
4. **Report.** `python3 tools/touch_doctor.py report`. Tell the places in plain words. Nothing found: the fault comes and
   goes, repeat when the screen acts up (warm phone, charging, pressure near the edges). If touches keep moving all
   over the screen, or cover a large part of it, say honestly that TouchVeto will not help and the screen needs repair.
5. **Install.** Take the APK from the project's releases, or build it: `./gradlew :app:assembleRelease -PdebugKey`. After a
   yes: `python3 tools/touch_doctor.py install --allow install` (`--apk FILE` for a downloaded one).
6. **Allow the service.** Only the person can do this: open TouchVeto → “Open accessibility settings” → TouchVeto → on.
   If the switch is gray (Android 13 and newer): in TouchVeto the line about “Restricted setting” → ⋮ → “Allow
   restricted settings”, then again.
7. **Block the places.** The tools cannot do it for the person, on purpose: an entrance for tools would be an entrance
   for any app. In TouchVeto: “Search hands-off” with the phone lying there, or “Search by hand” while the person shakes and
   presses it; both last until “Done”, then “Show in the journal”. Tapping a touch
   lights its place up; compare it with the report, tick the false touches, “Block the ticked places”. For faults only
   around the camera hole “Protect the camera area” is quicker. If the scan misses a place from the report, block any
   place and move it: “Protected spots” → the spot → “Set the edges exactly”.
8. **Check.** `python3 tools/touch_doctor.py check` compares the report with the blocked places. Then, each after its
   own yes:
   - `verify stuck --allow touch`: simulates a stuck touch on a protected spot; a finger must still work, the shade must
     stay closed;
   - `verify taps --allow touch`: opens the home screen and taps every protected spot in five places. Such taps do not go
     through the glass: they check the protection and cannot find damage;
   - `verify side --allow rotate`: turns the screen to both sides and puts the setting back;
   - `verify lock --allow lock`: locks the phone; the person unlocks it afterwards. On the lock screen only the part of a
     spot in the status bar is blocked, so the PIN can be typed. Do this check last.
9. **Finish.** Say what was found, what is blocked, what was checked and what was not. Remind the person to turn USB or
   wireless debugging off, and to back up the phone: a failing screen gets worse.

Exit status of the tool: 0 fine, 1 a finding, 2 no connection or wrong usage, 3 the person has to be asked first.
If a tool says that a setting was not put back, give the person its command at once.
