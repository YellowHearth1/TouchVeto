# Installing and updating

**English** · [Українська](INSTALL.uk.md)

The steps for most phones are in the [README](../README.md#install-and-set-up). Here is the rest: updates, checking the
file, and what to do when the phone refuses.

## Updates without a store

[Obtainium](https://github.com/ImranR98/Obtainium) and its fork
[Discoverium](https://github.com/cygnusx-1-org/Discoverium) install apps straight from the page where their authors
publish them, and tell you about new versions. On the phone, tap the badge of the one you have, then add the app:

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/YellowHearth1/TouchVeto"><img alt="Add to Obtainium" src="https://img.shields.io/badge/add%20to-Obtainium-6438B5?style=for-the-badge&logo=obtainium&logoColor=white"></a>
<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/YellowHearth1/TouchVeto"><img alt="Add to Discoverium" src="https://img.shields.io/badge/add%20to-Discoverium-921658?style=for-the-badge"></a>

Both badges open the same link; if you have both apps, Android asks which one to use. The link goes through a page of
Obtainium's author, because GitHub does not let a link open an app. If nothing opens, tap the button on that page. Without the
badge: tap **Add App** and paste this address:

```text
https://github.com/YellowHearth1/TouchVeto
```

You can also download each new version from [Releases](https://github.com/YellowHearth1/TouchVeto/releases) yourself and
open it. An update keeps your spots and settings; do not uninstall the old version first.

## Is the file genuine?

Every published version is signed with the same key. Android refuses an update signed with another one. Before the first
installation you can check the file on a computer with `apksigner` from the
[Android SDK build tools](https://developer.android.com/tools/apksigner):

```sh
apksigner verify --print-certs touchveto-v0.0.10.apk
```

The SHA-256 digest of the certificate must be exactly this one. If it is not, do not install the file.

```text
e9d0f5d4a1942f102191fdcdfb353d72a0a2278b4d08e07b9e64a354f894392f
```

## The phone does not let you install the app or turn it on

**“Restricted setting”** (Android 13 and newer): step 3 in the README.

**Advanced Protection** is a mode of Android for people who are attacked more often than others. While it is on, Android
does not install or update apps from unknown sources, and it lets only verified accessibility tools use the
accessibility service ([Google's description](https://support.google.com/android/answer/16339980)). TouchVeto is not such
a tool, so the two do not work together. Think twice before you turn the mode off: it protects all of your phone,
TouchVeto only its screen.

**Developer verification.** Google wants to know who makes each app, and the author of TouchVeto is not registered. This
is about certified phones with Android 8 or newer ([Google's explanation](https://support.google.com/android/answer/17065026),
[questions and answers](https://developer.android.com/developer-verification/guides/faq)):

- since 30 September 2026, for apps from participating stores in Brazil, Indonesia, Singapore and Thailand;
- in 2027, for all apps and all over the world.

Where the rule applies, such an app is installed and updated only after you go once through the “advanced flow” in the
settings of the phone, which includes a wait of 24 hours. Installing from a computer through `adb` needs neither: see
[how to connect a phone](CONNECT.md), then run `adb install touchveto-v0.0.10.apk`.
