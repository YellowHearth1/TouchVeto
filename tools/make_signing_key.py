#!/usr/bin/env python3
"""Makes the key that signs published builds of TouchVeto, once, and an encrypted archive with it.

    python3 tools/make_signing_key.py

It asks everything it needs. The archive lands in the home folder: keep it on other devices too, for
example on the phone. A key that is there already is never changed: then only a new archive is made.
The password is not shown, not logged and not passed on a command line; it is written only to
signing.properties beside the key, readable by you alone. See docs/SIGNING.md.

Needs keytool, a part of Java, 7-Zip (7z), and Python 3.10 or newer.
"""

import base64
import getpass
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
import warnings
from datetime import date
from pathlib import Path

ALIAS = "touchveto"
KEY_FILE = "release.p12"
ARCHIVE = "touchveto-signing-key"
# The archive may travel through a messenger, and there the password is all that protects the key.
SHORTEST_PASSWORD = 12
# The name in the certificate is public in every APK, so it is only the name of the app.
SUBJECT = "CN=TouchVeto"
# About 27 years: an app cannot be updated with another key.
VALID_DAYS = 10000
PASSWORD_VARIABLE = "TOUCHVETO_NEW_KEY_PASSWORD"
NOTE = f"""The key that signs TouchVeto, and its password. Whoever has both can publish updates as you.
To use it on a computer, put {KEY_FILE} and signing.properties into the folder ~/.config/touchveto.

Ключ, яким підписують TouchVeto, і його пароль. Хто має їх обидва, може випускати оновлення від вашого імені.
Щоб користуватися ним на комп'ютері, покладіть {KEY_FILE} і signing.properties у теку ~/.config/touchveto.
"""


class Problem(Exception):
    """Something the person has to know, in English and in Ukrainian."""


def say(english, ukrainian):
    print(f"\n{english}\n{ukrainian}", flush=True)


def properties_file():
    """The same place where app/build.gradle.kts looks for the key."""
    chosen = os.environ.get("TOUCHVETO_SIGNING")
    return Path(chosen).absolute() if chosen else Path.home() / ".config" / "touchveto" / "signing.properties"


def find_keytool():
    java_home = os.environ.get("JAVA_HOME")
    found = shutil.which("keytool") or (shutil.which("keytool", path=f"{java_home}/bin") if java_home else None)
    if not found:
        raise Problem("keytool was not found. Install Java (JDK 17 or newer) and start again.\n"
                      "Не знайдено keytool. Встановіть Java (JDK 17 або новішу) і запустіть знову.")
    return found


def find_7zip():
    found = shutil.which("7z") or shutil.which("7zz")
    if not found:
        raise Problem("7-Zip was not found. Install the package 7zip and start again.\n"
                      "Не знайдено 7-Zip. Встановіть пакунок 7zip і запустіть знову.")
    return found


def keytool(arguments, password):
    """Runs keytool. The password goes through the environment: other users cannot read it there."""
    done = subprocess.run([find_keytool(), *arguments, "-storepass:env", PASSWORD_VARIABLE], capture_output=True,
                          text=True, stdin=subprocess.DEVNULL, env={**os.environ, PASSWORD_VARIABLE: password})
    if done.returncode:
        details = (done.stdout + done.stderr).replace(password, "***").strip()
        raise Problem(f"keytool failed. / Помилка keytool.\n{details}")
    return done.stdout


def password_fault(password, repeated):
    """Why this password cannot be used, or None."""
    if password != repeated:
        return "The two passwords differ.", "Паролі не збігаються."
    if len(password) < SHORTEST_PASSWORD:
        return (f"Too short: at least {SHORTEST_PASSWORD} characters.",
                f"Закороткий: потрібно щонайменше {SHORTEST_PASSWORD} знаків.")
    if not re.fullmatch(r"[!-~]+", password):
        return ("Use only Latin letters, digits and signs, without spaces. Check the keyboard layout.",
                "Лише латинські літери, цифри й знаки, без пробілів. Перевірте розкладку клавіатури.")
    return None


def ask_password():
    say(f"Think of a password for the archive: at least {SHORTEST_PASSWORD} Latin letters, digits or signs. "
        "Nothing appears while you type, that is normal.",
        f"Придумайте пароль до архіву: щонайменше {SHORTEST_PASSWORD} латинських літер, цифр чи знаків. "
        "Поки ви друкуєте, на екрані нічого не з'являється, так і має бути.")
    while True:
        password = getpass.getpass("Password / Пароль: ")
        repeated = getpass.getpass("Once more / Ще раз: ")
        fault = password_fault(password, repeated)
        if not fault:
            return password
        say(*fault)


def properties_text(password):
    escaped = password.replace("\\", "\\\\")
    return f"storeFile={KEY_FILE}\nstorePassword={escaped}\nkeyAlias={ALIAS}\nkeyPassword={escaped}\n"


def saved_password(properties):
    line = re.search(r"^storePassword=(.*)$", properties.read_text(encoding="utf-8"), re.M)
    if not line:
        raise Problem(f"There is no storePassword in {properties}.\nУ файлі {properties} немає storePassword.")
    return line[1].replace("\\\\", "\\")


def fingerprint(key, password):
    """SHA-256 of the certificate. It opens the key, so it also proves that key and password fit."""
    text = keytool(["-exportcert", "-rfc", "-keystore", str(key), "-alias", ALIAS], password)
    body = re.search(r"-----BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE-----", text, re.S)
    digest = hashlib.sha256(base64.b64decode(body[1])).hexdigest().upper()
    return ":".join(digest[at:at + 2] for at in range(0, len(digest), 2))


def write_new(path, data):
    """Writes a file that must not be there yet, readable only by its owner."""
    with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as file:
        file.write(data)
        file.flush()
        os.fsync(file.fileno())


def make_key(properties, password):
    """Makes key and properties aside and moves them into place together: all or nothing."""
    folder = properties.parent
    folder.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".touchveto-", dir=folder.parent) as workshop:
        fresh = Path(workshop) / "key"
        fresh.mkdir(mode=0o700)
        key = fresh / KEY_FILE
        keytool(["-genkeypair", "-keystore", str(key), "-storetype", "PKCS12", "-alias", ALIAS, "-keyalg", "RSA",
                 "-keysize", "4096", "-sigalg", "SHA256withRSA", "-validity", str(VALID_DAYS), "-dname", SUBJECT],
                password)
        key.chmod(0o600)
        write_new(fresh / properties.name, properties_text(password).encode())
        fingerprint(key, password)
        try:
            fresh.rename(folder)  # succeeds only when the folder is missing or empty
        except OSError:
            raise Problem(f"{folder} is not empty. Nothing was changed.\n"
                          f"Тека {folder} не порожня. Нічого не змінено.") from None


def seven_zip(arguments, password, folder):
    """Runs 7-Zip. In a session without a terminal it reads the password from its input."""
    return subprocess.run([find_7zip(), *arguments], input=f"{password}\n{password}\n".encode(), cwd=folder,
                          capture_output=True, start_new_session=True)


def make_archive(properties, password, home):
    """Packs the key into a new encrypted archive in `home`, reads it back and returns its path."""
    folder = properties.parent
    with tempfile.TemporaryDirectory(prefix=".touchveto-", dir=home) as workshop:
        note, fresh = Path(workshop) / "README.txt", Path(workshop) / "key.7z"
        note.write_text(NOTE, encoding="utf-8")
        # -mhe=on hides the names of the files too.
        made = seven_zip(["a", "-t7z", "-mhe=on", "-p", str(fresh), KEY_FILE, properties.name, str(note)],
                         password, folder)
        if made.returncode:
            raise Problem(f"7-Zip failed. / Помилка 7-Zip.\n{made.stderr.decode(errors='replace').strip()}")
        for name in (KEY_FILE, properties.name):
            if seven_zip(["x", "-so", str(fresh), name], password, folder).stdout != (folder / name).read_bytes():
                raise Problem("The archive does not open properly. / Архів не відкривається як слід.")
        fresh.chmod(0o600)
        for number in range(1, 1000):
            archive = home / f"{ARCHIVE}-{date.today()}{f'-{number}' if number > 1 else ''}.7z"
            try:
                os.link(fresh, archive)  # unlike renaming, never replaces a file
                return archive
            except FileExistsError:
                continue
        raise Problem("Too many archives in the home folder. / Забагато архівів у домашній теці.")


def main():
    os.umask(0o077)
    warnings.simplefilter("error", getpass.GetPassWarning)  # rather stop than show the password
    if not sys.stdin.isatty():
        raise Problem("Start this in a terminal window.\nЗапустіть це у вікні термінала.")
    find_keytool()
    find_7zip()
    properties = properties_file()
    if properties.exists() and (properties.parent / KEY_FILE).exists():
        say(f"The key is there already, in {properties.parent}. It stays as it is; you get a new archive with it.",
            f"Ключ уже є, у теці {properties.parent}. Він лишається, як був, а ви отримаєте новий архів із ним.")
        password = ask_password()
    elif properties.parent.is_dir() and any(properties.parent.iterdir()):
        raise Problem(f"{properties.parent} is not empty, but holds no complete key. Nothing was changed.\n"
                      f"Тека {properties.parent} не порожня, але цілого ключа в ній немає. Нічого не змінено.")
    else:
        say("This makes the key that signs TouchVeto, once for all versions, and an encrypted archive with it.",
            "Ця програма створює ключ, яким підписують TouchVeto, один на всі версії, і зашифрований архів із ним.")
        password = ask_password()
        say("Making the key, a few seconds ...", "Створюю ключ, кілька секунд ...")
        make_key(properties, password)
        say(f"The key is in {properties.parent}, and only you can read it.",
            f"Ключ лежить у теці {properties.parent}, прочитати його можете лише ви.")
    say("Fingerprint of the certificate (SHA-256). It is public, people compare it with the app:",
        "Відбиток сертифіката (SHA-256). Він не таємний, за ним люди звіряють застосунок:")
    print(fingerprint(properties.parent / KEY_FILE, saved_password(properties)))
    archive = make_archive(properties, password, Path.home())
    say("Done. The archive was opened with your password, and it works:",
        "Готово. Архів відкрито вашим паролем, він справний:")
    print(archive)
    say("Copy it to your phone and send it to yourself in an encrypted messenger. Never send the password with it.\n"
        "Remember the password or write it down on paper: without it nobody can open the archive, not even you.",
        "Скопіюйте його на телефон і надішліть собі в зашифрованому месенджері. Пароля разом з ним не надсилайте.\n"
        "Запам'ятайте пароль або запишіть на папері: без нього архіву не відкриє ніхто, навіть ви.")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Problem as found:
        print(f"\n{found}", file=sys.stderr)
        sys.exit(2)
    except (KeyboardInterrupt, EOFError):
        print("\nStopped. / Зупинено.", file=sys.stderr)
        sys.exit(130)
