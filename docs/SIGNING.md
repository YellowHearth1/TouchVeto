# Signing a release

Android installs an update only when it is signed with the same key as the installed app. The key of the published
builds is therefore made once, kept outside the repository and backed up. A lost key means that everybody has to
uninstall the app before the next version.

## Make the key (once)

You need Java (JDK 17 or newer) and [7-Zip](https://www.7-zip.org/) (`7z`). In a terminal, in the folder of the project:

```sh
python3 tools/make_signing_key.py
```

It explains each step in English and Ukrainian and asks for a new password twice; the password never appears on the
screen. It makes the key in `~/.config/touchveto`, shows the fingerprint of the certificate and puts an encrypted archive
with the key into your home folder, for example `touchveto-signing-key-2027-01-31.7z`. A key that exists already is never
changed: started again, the program only makes a new archive, and its password may be another one.

Keep the archive on other devices too: on a phone, or in an encrypted messenger as a message to yourself. Never send the
password with it. Without the password nobody can open the archive, so remember it or write it down on paper.

On the computer the password lies beside the key as plain text, in `signing.properties`, because the build needs it.
Whoever has that folder can sign as you. The certificate names only the app, `CN=TouchVeto`: it is public in every APK.

**On a new computer** open the archive and put `release.p12` and `signing.properties` into `~/.config/touchveto`.

### By hand

```sh
mkdir -p ~/.config/touchveto && chmod 700 ~/.config/touchveto
keytool -genkeypair -keystore ~/.config/touchveto/release.p12 -storetype PKCS12 -alias touchveto -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 10000 -dname "CN=TouchVeto"
```

`keytool` asks for a password. Then create `~/.config/touchveto/signing.properties`, readable only by you (`chmod 600`),
and keep a copy of the folder on another device:

```properties
storeFile=release.p12
storePassword=the password you chose
keyAlias=touchveto
keyPassword=the same password
```

Write a backslash in the password twice. `storeFile` is looked up next to this file. The variable `TOUCHVETO_SIGNING` can
name another properties file, for the build and for `make_signing_key.py`.

## Build

| Command | Result |
|---|---|
| `./gradlew :app:assembleRelease` with the key | a signed APK to publish |
| the same without the key | a warning and an unsigned APK, which no phone installs |
| `./gradlew :app:assembleRelease -PdebugKey` | an APK for your own phone, signed with this computer's debug key |

Check who signed an APK: `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`. Its SHA-256 digest
is the fingerprint without colons. For a published build it must be the one in [INSTALL.md](INSTALL.md#is-the-file-genuine).

Gradle always names the file `app-release.apk`. Rename it for the release, for example to `touchveto-v0.0.10.apk`: the tag is
then `v0.0.10`, the same as the version of the app.

## Changing the key

A phone that has a build with the debug key does not accept the published one as an update. Uninstall the app first,
install the published APK, allow the service again and find the damaged spots again: uninstalling removes them.
