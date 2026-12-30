<p align="center">
  <a href="https://standforukraine.com/"><img src="docs/img/stand-with-ukraine.webp" alt="Stand with Ukraine" width="520"></a><br>
  <sub>Drawing by <a href="https://buffyhunter21.neocities.org/">BuffyHunter21</a>, <a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a>, scaled down</sub>
</p>

<p align="center">
  <b>Ukraine is defending itself against Russia's full-scale invasion.</b><br>
  Support the Armed Forces of Ukraine and humanitarian aid through vetted funds and charities:<br>
  <a href="https://standforukraine.com/"><b>standforukraine.com</b></a>
</p>

---

<div align="center">

<img src="docs/img/icon.png" alt="TouchVeto icon: the corner of a screen with an orange paw print on it" width="96"><br>
<sub>Icon by <a href="https://buffyhunter21.neocities.org/">BuffyHunter21</a>, <a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a>, scaled down</sub>

# TouchVeto

**English** · [Українська](README.uk.md)

**Ghost touch blocker for Android: it switches off the damaged part of the touchscreen, so the phone stops pressing
itself.**

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/YellowHearth1/TouchVeto"><img alt="Add to Obtainium" src="https://img.shields.io/badge/add%20to-Obtainium-6438B5?style=for-the-badge&logo=obtainium&logoColor=white"></a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/YellowHearth1/TouchVeto"><img alt="Add to Discoverium" src="https://img.shields.io/badge/add%20to-Discoverium-921658?style=for-the-badge"></a>

<img alt="Kotlin 2.5" src="https://img.shields.io/badge/Kotlin-2.5-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white">
<img alt="Jetpack Compose, Material 3" src="https://img.shields.io/badge/Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white">
<img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B-34A853?style=for-the-badge&logo=android&logoColor=white">

<img alt="Root: not needed" src="https://img.shields.io/badge/root-not%20needed-4E9A06?style=for-the-badge">
<img alt="Internet permission: none" src="https://img.shields.io/badge/internet%20permission-none-4E9A06?style=for-the-badge">

<a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/license-Apache--2.0-1E5AA8?style=for-the-badge"></a>
<img alt="UI: English, Українська" src="https://img.shields.io/badge/UI-English%20%C2%B7%20%D0%A3%D0%BA%D1%80%D0%B0%D1%97%D0%BD%D1%81%D1%8C%D0%BA%D0%B0-0057B7?style=for-the-badge">
<img alt="Written by Claude (AI)" src="https://img.shields.io/badge/written%20by-Claude%20(AI)-D97757?style=for-the-badge&logo=claude&logoColor=white">
<img alt="Vibecoded from scratch" src="https://img.shields.io/badge/vibecoded-from%20scratch-8A2BE2?style=for-the-badge">

</div>

> [!WARNING]
> **This software was written entirely by artificial intelligence.**
> All of its code and documentation were written by [Claude](https://claude.com/product/claude-code),
> a large language model made by [Anthropic](https://www.anthropic.com), at the request of the
> repository owner. Models used: **Claude Opus 5.6 (`claude-opus-5-6`)**.
> Nobody has independently reviewed the code or audited it for security. Use it at your own risk
> and expect mistakes.

> [!NOTE]
> **Who made what.** The code is Claude's work: the owner did not write it and does not claim to
> have. The idea, the decisions about how everything should look and behave, and the testing
> belong to the owner, [YellowHearth1](https://github.com/YellowHearth1).
> It grew out of a real fault: the burnt screen of their own phone.

> [!CAUTION]
> **This is an experimental project.** It is run by a person who is not a programmer and cannot
> check the code by reading it — only by trying the program out. Things may break, change or
> disappear between versions (the current one is 0.0.11, alpha). There is no warranty of any kind;
> see [LICENSE](LICENSE).

## Is this your phone?

- The screen presses itself: apps open, letters appear, nobody touched anything (ghost touches, or phantom touches).
- The notification bar keeps coming down by itself, often in the middle of a video.
- One spot is always “pressed”, for example at a burn-in mark or near the camera hole, and your own finger stops working.

If the ghost touches always come from the same places, TouchVeto can help. You mark these places, and touches there do
nothing. The rest of the screen works as before.

It does not repair anything. A damaged screen usually gets worse, so **back up your phone now** and plan a repair.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/img/main-en-dark.png">
    <img src="docs/img/main-en-light.png" alt="Main screen of TouchVeto: the switch “Block ghost touches” is on, one spot at the top is protected" width="270">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/img/spot-en-dark.png">
    <img src="docs/img/spot-en-light.png" alt="Page of one spot: a picture of the phone, buttons to make the spot smaller or larger, exact edges, removing" width="270">
  </picture>
</p>

## Install and set up

You need Android 7.0 or newer; [older versions can do a little less](#older-versions-of-android). Root is not needed.

1. On the phone, open [Releases](https://github.com/YellowHearth1/TouchVeto/releases), download the file that ends with
   `.apk` and open it. Android asks whether your browser may install apps: allow it. (On Android 7 turn on **Unknown
   sources** in Settings → Security instead.)
2. Open **TouchVeto** and tap **Open accessibility settings**. Choose **TouchVeto** and turn it on.
3. **Is the switch gray, or do you see “Restricted setting”?** This is how Android 13 and newer treat an app that does
   not come from a store. In TouchVeto tap **Android says “Restricted setting”?**, then **⋮** in the corner, then **Allow
   restricted settings**. Repeat step 2.
4. Find the damaged spots. Both ways last as long as you want, until you tap **Done**:
   - **Search hands-off**: put the phone down and do not touch it. Every touch it feels then is a ghost touch.
   - **Search by hand**: shake and tilt the phone, press the sore spots, do whatever makes the screen act up. **Do not type
     your real PIN or a password**: the journal keeps the places of these touches in order.
5. On the result, dots look like ghost touches and rings like touches of a hand. Tap **Show in the journal**. Tap a touch
   to light up its place on the screen. Tick the touches you did not make and tap **Block the ticked places**. After a search
   by hand the app does not guess at the sides and at the bottom of the screen, because hands hold the phone there.

Do you use [Obtainium](https://github.com/ImranR98/Obtainium) or
[Discoverium](https://github.com/cygnusx-1-org/Discoverium)? Instead of step 1, open this page on the phone, tap its badge at
the top and add the app there. It will also tell you about new versions.

The phone refuses, you want updates without a store, or you want to check the file? See
[Installing and updating](docs/INSTALL.md).

Only the area around the camera acts up? Tap **Protect the camera area** instead of steps 4 and 5.

Every spot has a page of its own under **Protected spots**: make it larger or smaller there, set its edges exactly or
remove it.

## Let Claude Code do the searching

With a computer and [Claude Code](https://claude.com/product/claude-code) you do not have to guess where the fault is.
Download this repository, open Claude Code in its folder, connect the phone and write:

> Find where my screen is stuck and set up TouchVeto.

It connects to the phone, records the raw touches of the screen while nobody touches it and while you move it, names the
damaged places in plain words, installs the app and checks that the protection works. It asks before it changes anything
on the phone. The instructions are in [the project skill](.claude/skills/diagnose-ghost-touches/SKILL.md). The same tools
work without AI: see `python3 tools/touch_doctor.py --help` and [how to connect a phone](docs/CONNECT.md).

What the tools print goes to the company that runs the AI: the serial number of the phone and the places of the touches.
Without AI it stays on your computer.

## How it works

TouchVeto is an accessibility service. It lays invisible windows over the damaged spots. Android gives a touch to the
top window under it, so a ghost touch lands on such a window and nothing happens. An ordinary overlay would lie below the
status bar, where ghost touches pull the shade down; the windows of an accessibility service lie above it.

When a touch slides down from the top edge, Android 12 and newer take it away from the window that holds it and open the
shade. So at the top edge TouchVeto lets go of a ghost touch at once: a touch that nobody holds cannot be given to the
shade. A touch that jumps down in the very first moment is faster than that. Then the shade shows, and TouchVeto closes
it again and again until that touch is over.

**A way out stays open.** Spots can take at most a fifth of the screen. At least one navigation button stays free, and
on a tablet or an unfolded phone all of them do. On the lock screen and in TouchVeto itself only the status bar stays
blocked (with the phone on its side, the strip beside the camera), so that you can type the PIN and remove a spot. But a
large spot can still cover something you need in another app, such as two rows of keys for dialing. To call an emergency
number, lock the phone and tap **Emergency call**.

## What it cannot do

- Help when ghost touches jump all over the screen, or when a large part of it is damaged.
- Make a dead spot work again. A blocked spot ignores your finger too.
- Show touches made in other apps: Android does not tell them to anyone. The journal holds only touches on the blocked
  spots and touches recorded during a search.
- Stop every flash of the shade. When a ghost touch jumps down from the top edge at once, the shade may show, usually
  for less than a second, before it is closed. The same can happen when two touches land on a spot almost at once. If
  such a touch does not end, the shade may stay until it does.
- Stop every ghost touch while TalkBack is on. TalkBack reads the glass before any window does, so a double ghost touch may
  press what it has highlighted. The search does not see touches then.
- Promise anything about a lock screen that is on its side: this was not tried on a real phone.
- Move a touch. If the glass itself reports your finger in the wrong place, for example presses the key beside the one you
  touch, no app can correct that. **Search by hand** shows it: the mark is not under your finger. Turn the screen off and
  on, or restart the phone.
- Know where the maker of your phone has put the navigation buttons. TouchVeto keeps one free by the layout of Android
  itself; another layout may differ.
- Fit foldable phones and tablets whose natural position is on the side. The spots may land in the wrong place there.

## Tested on one phone only

**Version 0.0.9 was tried on a Google Pixel 6 Pro with GrapheneOS (Android 17)**, the only real device, and on emulators
with Android 7.0, 8.0, 10, 11 and 16. On the phone, a finger kept working beside a simulated stuck touch and the shade
stayed closed. After unlocking, the spot was blocked in full again, also after a restart. The search worked, and
TalkBack read the pages of the app aloud.

Not tried on the phone: an emergency call and two late corrections. The journal no longer loses short touches, and
TalkBack is told whether a switch is on or off.

**Version 0.0.10** has a new icon and no longer shows a message on the lock screen after a touch on a protected spot. It was
installed on the same phone over 0.0.9: the spot was kept and still blocked, and the shade stayed closed. The lock screen
without the message was tried only on emulators, with Android 8.0 and 16.

**Version 0.0.11** has the two searches without a time limit. It was tried on the same phone on 30 December 2026 with
simulated touches: a finger going along the edges was no longer taken for a fault, a fault at the camera was found, the
shade closed after a ghost touch that was held for seconds, and with the phone on its side the person's own swipe opened
it. Real ghost touches have not been searched for with it yet. On emulators with Android 8.0, 10, 11 and 16 the blocking,
both searches, the lock screen and the protection after a restart worked. On Android 16 the shade sometimes stayed open
after a very quick ghost touch: a slow emulator took it for a long press on the status bar, and then Android itself
refused to close the shade. This did not happen on the phone.

0.0.9 was on the phone on 26 and 27 December 2026 and did not crash. Before that, 0.0.8 ran there for several days: it
blocked hundreds of ghost touches and did not crash, but after the phone was unlocked, a part of a spot could stay open.
0.0.9 corrected that.

On the emulators, blocking, the lock screen with a PIN, the journal and the search worked. An emulator has no real glass
and no changes made by phone makers, so Samsung, Xiaomi and other phones remain untested. Android 9 and 12 to 15 have
not been tried at all.

It uses only standard Android functions, so it should work on other phones. If you try it, please
[tell how it went](https://github.com/YellowHearth1/TouchVeto/issues): phone, Android version, what worked.

## Older versions of Android

The app installs on Android 7.0 and newer. Blocking works the same way everywhere; these things are different:

| Your Android | What is different |
|---|---|
| 12 and older | The app has no language setting of its own and follows the language of the phone. |
| 11 and older | The colors are plain light or dark ones, not those of your wallpaper. |
| 10 and 11 | Touches exactly in the camera hole go to Android itself: they press nothing, but the search and the journal do not see them. |
| 9 and older | Android does not tell where the camera hole is: **Protect the camera area** takes the middle of the top edge. If the camera is in a corner, use one of the searches. |
| 9 and older | On a phone with a notch or a camera hole that lies on its side, spots beside it are not blocked on the lock screen and in TouchVeto itself. In other apps they are. |
| 9 and older | Phones usually have no dark theme, so the pages of the app are light. |
| 7 to 9 | Some phones ask for the PIN before Android has started. No app runs at that moment, so the protection begins after it. |
| 7 | The icon is always round and does not take the colors of the theme. |

## Privacy

- No internet permission. The app cannot send anything anywhere.
- No other permissions either. The accessibility service asks for no events and cannot read what is on the screen.
- The spots and the journal (time, place and duration of the last 200 blocked touches and 200 touches from searches)
  stay on the phone. **Clear** empties the journal, and uninstalling the app removes everything.
- The protection begins before the first unlock after a restart. So the settings, the spots and the blocked touches lie in
  the part of the storage that Android opens without your PIN. Touches from searches stay encrypted until you unlock.
- No ads, no analytics, no accounts.

## Questions

**Why does my phone touch itself?** Common causes are a cracked or burnt screen, a screen that has come unglued after a
drop or a repair, moisture, and a bad charger. Clean the screen, take off the protective film, unplug the charger and
restart first. If the touches stay in the same places, the screen itself is probably damaged.

**The notification bar keeps coming down by itself. Will this stop it?** Yes, if a ghost touch near the top edge does it.
That was the fault this app was written for.

**Can I disable only a part of the touchscreen on Android?** Android has no such setting. TouchVeto does it with
invisible windows, without root.

**Does it work on the lock screen and after a restart?** Yes, in the status bar, even before the first unlock
([some old phones](#older-versions-of-android) are an exception). The rest of a spot is not blocked on the lock screen, so
that the PIN can be typed.

**I blocked the wrong place and a button is under it.** Open TouchVeto, tap the spot under **Protected spots**, then
**Remove this spot**. You can also turn the phone on its side, or switch the service off in the accessibility settings.
Android can switch the service with both volume keys if you turn on the shortcut on the same settings page.

**Does it use much battery?** This was not measured. The windows are empty and do nothing until something touches them.

**Is there a version for iPhone?** No. iOS does not let an app lie over other apps.

## Build it yourself

```sh
./gradlew :app:assembleRelease -PdebugKey
```

You need JDK 17 or newer and the Android SDK. [AGENTS.md](AGENTS.md) describes the code,
[docs/SIGNING.md](docs/SIGNING.md) tells how releases are signed, and [SECURITY.md](SECURITY.md) how to report a
vulnerability.

## Licence

[Apache-2.0](LICENSE): use, change and share it freely, keep the notices. The libraries inside are listed in
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). The icon is drawn by
[BuffyHunter21](https://buffyhunter21.neocities.org/) and licensed under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
