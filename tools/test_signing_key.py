"""Tests of make_signing_key.py: only in temporary folders, with an invented password."""

import os
import pty
import shutil
import stat
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import make_signing_key as maker

PASSWORD = r"Invented\pass=word#1"


def mode(path):
    return stat.S_IMODE(path.stat().st_mode)


class Rules(unittest.TestCase):
    def test_a_password_has_to_be_repeated_long_and_typed_in_latin(self):
        self.assertIsNone(maker.password_fault(PASSWORD, PASSWORD))
        for password, repeated in ((PASSWORD, PASSWORD + "x"), ("short", "short"), ("парольпароль", "парольпароль"),
                                   ("with spaces in it", "with spaces in it")):
            self.assertIsNotNone(maker.password_fault(password, repeated), password)

    def test_a_folder_with_anything_in_it_is_left_alone(self):
        with tempfile.TemporaryDirectory() as folder:
            home = Path(folder) / "key"
            home.mkdir()
            (home / "release.p12").write_text("precious")
            with mock.patch.object(maker, "keytool"), mock.patch.object(maker, "fingerprint"), \
                    mock.patch.object(Path, "chmod"), self.assertRaises(maker.Problem):
                maker.make_key(home / "signing.properties", PASSWORD)
            self.assertEqual(["release.p12"], os.listdir(home))
            self.assertEqual("precious", (home / "release.p12").read_text())
            self.assertEqual(["key"], os.listdir(folder))

    def test_the_password_is_not_on_the_command_line_nor_in_an_error(self):
        failed = subprocess.CompletedProcess([], 1, stdout=f"bad {PASSWORD}", stderr="")
        with mock.patch.object(maker, "find_keytool", return_value="keytool"), \
                mock.patch.object(subprocess, "run", return_value=failed) as run, \
                self.assertRaises(maker.Problem) as raised:
            maker.keytool(["-list"], PASSWORD)
        self.assertNotIn(PASSWORD, " ".join(run.call_args.args[0]))
        self.assertNotIn(PASSWORD, str(raised.exception))


@unittest.skipUnless(shutil.which("keytool") and shutil.which("7z"), "needs keytool and 7z")
class WholeWay(unittest.TestCase):
    """The program as a person meets it: in a terminal, with typed answers."""

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        self.properties = self.folder / "config" / "touchveto" / "signing.properties"
        self.key = self.properties.parent / maker.KEY_FILE
        self.home = self.folder / "home"
        self.home.mkdir()

    def talk(self, *answers):
        """Types each answer when the program asks for it; returns the exit status and all that was shown."""
        pid, terminal = pty.fork()
        if pid == 0:
            os.environ.update(TOUCHVETO_SIGNING=str(self.properties), HOME=str(self.home))
            os.execv(sys.executable, [sys.executable, maker.__file__])
        shown, waiting = b"", list(answers)
        asked = 0
        while True:
            try:
                piece = os.read(terminal, 4096)
            except OSError:
                break
            if not piece:
                break
            shown += piece
            prompts = sum(shown.count(prompt.encode()) for prompt in ("/ Пароль: ", "/ Ще раз: "))
            while asked < prompts and waiting:
                os.write(terminal, waiting.pop(0).encode() + b"\n")
                asked += 1
        os.close(terminal)
        return os.waitstatus_to_exitcode(os.waitpid(pid, 0)[1]), shown.decode()

    def test_key_archive_and_second_start(self):
        status, shown = self.talk(PASSWORD, PASSWORD + "x", PASSWORD, PASSWORD)
        self.assertEqual(0, status, shown)
        self.assertIn("The two passwords differ", shown)
        self.assertNotIn(PASSWORD, shown)
        self.assertEqual(0o700, mode(self.properties.parent))
        self.assertEqual([0o600, 0o600], [mode(self.key), mode(self.properties)])
        self.assertEqual(PASSWORD, maker.saved_password(self.properties))
        self.assertIn(maker.fingerprint(self.key, PASSWORD), shown)
        self.assertEqual([self.properties.parent.name], os.listdir(self.properties.parent.parent))
        text = maker.keytool(["-list", "-v", "-J-Duser.language=en", "-keystore", str(self.key)], PASSWORD)
        self.assertIn("Owner: CN=TouchVeto\n", text)
        self.assertIn("4096-bit RSA", text)

        archive, = self.home.iterdir()
        self.assertRegex(archive.name, r"^touchveto-signing-key-\d{4}-\d\d-\d\d\.7z$")
        self.assertIn(str(archive), shown)
        self.assertEqual(0o600, mode(archive))
        self.assertEqual(self.key.read_bytes(), self.unpacked(archive, maker.KEY_FILE, PASSWORD).stdout)
        self.assertIn("release.p12", self.unpacked(archive, "README.txt", PASSWORD).stdout.decode())
        wrong = maker.seven_zip(["l", str(archive)], "not the password", self.folder)
        self.assertNotEqual(0, wrong.returncode)
        self.assertNotIn(b"release.p12", wrong.stdout + wrong.stderr)

        # Started again: the key and the first archive stay, a new archive may have another password.
        before = self.key.read_bytes(), self.properties.read_bytes(), archive.read_bytes()
        other = "Another-invented-1"
        status, shown = self.talk(other, other)
        self.assertEqual(0, status, shown)
        self.assertIn("there already", shown)
        self.assertEqual(before, (self.key.read_bytes(), self.properties.read_bytes(), archive.read_bytes()))
        second, = set(self.home.iterdir()) - {archive}
        self.assertEqual(self.properties.read_bytes(), self.unpacked(second, self.properties.name, other).stdout)

    def unpacked(self, archive, name, password):
        return maker.seven_zip(["x", "-so", str(archive), name], password, self.folder)

    def test_without_a_terminal_it_does_not_start(self):
        done = subprocess.run([sys.executable, maker.__file__], stdin=subprocess.DEVNULL, capture_output=True,
                              text=True, env={**os.environ, "TOUCHVETO_SIGNING": str(self.properties)})
        self.assertEqual(2, done.returncode)
        self.assertFalse(self.properties.parent.exists())


if __name__ == "__main__":
    unittest.main()
