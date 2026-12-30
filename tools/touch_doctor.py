#!/usr/bin/env python3
"""Finds the spots where a phone's screen touches itself, and checks that TouchVeto covers them.

Needs adb and Python 3.10 or newer, nothing else. The phone needs no root.

    touch_doctor.py devices                 which phones are connected
    touch_doctor.py record still            false touches of a phone nobody touches
    touch_doctor.py record moving           false touches while the phone is tilted and pressed
    touch_doctor.py report                  the damaged places in plain words
    touch_doctor.py install --allow install put the built app on the phone
    touch_doctor.py check                   is the protection on, are the places covered
    touch_doctor.py verify side --allow rotate
    touch_doctor.py verify lock --allow lock
    touch_doctor.py verify stuck --allow touch
    touch_doctor.py verify taps --allow touch

Every step that changes something on the phone wants --allow with its name. Ask the person first.
Exit status: 0 fine, 1 the protection does not work or something was not found, 2 wrong usage or
no connection, 3 the person has to be asked first.
"""
import argparse
import json
import re
import subprocess
import sys
import time
from contextlib import contextmanager
from dataclasses import replace
from pathlib import Path

import touchscreen as ts

PACKAGE = ts.PACKAGE
ROOT = Path(__file__).resolve().parent.parent
RECORDINGS = ROOT / "recordings"  # ignored by git
APK = ROOT / "app/build/outputs/apk/release/app-release.apk"
PHASES = {
    "still": (20, "Lay the phone on a table with the screen on and do not touch it."),
    "moving": (45, "Shake and tilt the phone and press the sore spots. Do not type a PIN or a password."),
}


class Problem(Exception):
    """Something the person has to know; `status` is the exit status."""

    def __init__(self, text, status=2):
        super().__init__(text)
        self.status = status


def run(command, timeout=30):
    try:
        done = subprocess.run(command, capture_output=True, text=True, errors="replace", timeout=timeout)
    except FileNotFoundError:
        raise Problem("adb is not installed. It is part of Android SDK Platform-Tools.") from None
    except subprocess.TimeoutExpired:
        raise Problem(f"The phone did not answer within {timeout} s. Is it still connected?") from None
    return done


def connected():
    """(serial, state, model) of everything adb sees."""
    rows = []
    for line in run(["adb", "devices", "-l"]).stdout.splitlines()[1:]:
        parts = line.split()
        if len(parts) >= 2:
            model = next((p[6:] for p in parts if p.startswith("model:")), "")
            rows.append((parts[0], parts[1], model))
    return rows


def choose(rows, wanted):
    """The one device to work with. Never guesses between two and never picks an emulator by itself."""
    if wanted:
        state = next((row[1] for row in rows if row[0] == wanted), None)
        if state != "device":
            raise Problem(f"The chosen device is not ready (state: {state or 'not connected'}).")
        return wanted
    phones = [row for row in rows if not row[0].startswith("emulator-")]
    ready = [row[0] for row in phones if row[1] == "device"]
    if len(ready) == 1:
        return ready[0]
    if ready:
        raise Problem("Several devices are connected. Choose one with --serial; see `devices`. "
                      "One phone is listed twice when it is on USB and on Wi-Fi.")
    if any(row[1] == "unauthorized" for row in phones):
        raise Problem("The phone waits for a permission: unlock it and allow USB debugging.")
    raise Problem("No phone is connected. docs/CONNECT.md tells how to connect one.")


class Phone:
    def __init__(self, serial):
        self.adb = ["adb", "-s", serial]

    def shell(self, command, timeout=30):
        done = run([*self.adb, "shell", command], timeout)
        if done.returncode and re.search(r"not found|offline|no devices|closed", done.stderr):
            raise Problem("The connection to the phone was lost.")
        return done.stdout.replace("\r", "")

    def panel(self):
        panels = ts.find_touchscreens(self.shell("getevent -lp 2>/dev/null"))
        if not panels:
            raise Problem("No touchscreen found among the input devices of this phone.", 1)
        if len(panels) > 1:
            raise Problem("This phone has several touchscreens (a foldable?). That is not supported yet.", 1)
        return panels[0]

    def awake(self):
        return "Awake" in self.shell("dumpsys power 2>/dev/null | grep -m1 mWakefulness=")

    def locked(self):
        return "showing=true" in self.shell("dumpsys window policy 2>/dev/null | grep -m1 showing=")

    def covers(self):
        # The argument makes Android print only the windows with this title, not those of other apps.
        return ts.read_covers(self.shell(f"dumpsys window {ts.WINDOW} 2>/dev/null"))

    def screen(self):
        """Width and height of the screen as it is turned now, in pixels."""
        size = re.search(r"mBounds=Rect\(0, 0 - (\d+), (\d+)\)", self.shell(f"dumpsys window {ts.WINDOW}"))
        if not size:
            raise Problem("TouchVeto has no windows on the screen now. Run `check` first.", 1)
        return int(size[1]), int(size[2])

    def installed(self):
        return f"package:{PACKAGE}" in self.shell(f"pm list packages {PACKAGE}").split()

    def service_on(self):
        # Counted on the phone, so the names of other services never leave it.
        return self.shell(f"settings get secure enabled_accessibility_services | grep -c {PACKAGE}/").strip() != "0"

    def shade_open(self):
        return self.shell("dumpsys window displays | grep mCurrentFocus | grep -c NotificationShade").strip() != "0"

    def touched(self):
        """Who holds a touch now, see `holders`."""
        return holders(self.shell("dumpsys input | sed -n '/^  TouchStatesByDisplay/,/^  [A-Z]/p'"))


def holders(text):
    """Who holds the touches in this part of `dumpsys input`: 'cover', 'app', 'elsewhere' or nobody.

    Only a FOREGROUND window receives a touch; the others in the list merely watch. Names of other
    apps are not told apart and not reported.
    """
    found = set()
    for name in re.findall(r"name='([^']*)', targetFlags=[^,]*FOREGROUND", text):
        found.add("cover" if name.endswith(f" {ts.WINDOW}") else "app" if PACKAGE in name else "elsewhere")
    return found


def ask_first(args, what, consequence):
    if what not in (args.allow or []):
        raise Problem(f"Ask the person first: {consequence}\nIf they agree, repeat with --allow {what}.", 3)


def saved_places():
    file = RECORDINGS / "places.json"
    return ts.load_places(file.read_text()) if file.is_file() else []


def devices(_args):
    rows = connected()
    for serial, state, model in rows:
        kind = "emulator" if serial.startswith("emulator-") else "phone"
        print(f"{serial}\t{state}\t{kind}\t{model}")
    if not rows:
        raise Problem("No phone is connected. docs/CONNECT.md tells how to connect one.")
    return 0


def record(args):
    phone = Phone(choose(connected(), args.serial))
    seconds, instruction = PHASES[args.phase]
    seconds = args.seconds or seconds
    if not phone.awake():
        raise Problem("The screen is off. Ask the person to turn it on: a sleeping screen reports nothing.")
    panel = phone.panel()
    print(f"{instruction}\nRecording for {seconds} s ...", flush=True)
    # A terminal (-tt) makes getevent print every line at once; otherwise the last ones are lost.
    text = run([*phone.adb, "shell", "-tt", f"timeout {seconds} getevent -lt {panel.path}"], seconds + 20).stdout
    touches = ts.read_touches(text, panel)
    # Nobody touched the phone in the still phase, so nothing there has to be guessed.
    false = touches if args.phase == "still" else [t for t in touches if ts.looks_false(t)]
    unplaced = sum(t.x is None or t.y is None for t in false)
    RECORDINGS.mkdir(exist_ok=True)
    (RECORDINGS / f"{args.phase}.json").write_text(json.dumps([vars(t) for t in false], indent=2))
    print(f"Touches: {len(touches)}, of them false: {len(false)}.")
    if unplaced:
        print(f"{unplaced} of them did not tell their place: they were held all the time. Turn the screen off "
              "and on, then record again.")
    if not phone.awake():
        print("The screen went off meanwhile, so the recording is not complete. Repeat it.")
    return 0


def report(_args):
    touches = []
    for phase in PHASES:
        file = RECORDINGS / f"{phase}.json"
        if file.is_file():
            touches += [ts.Touch(**entry) for entry in json.loads(file.read_text())]
        else:
            print(f"Not recorded yet: {phase}.")
    places = ts.group_places(touches)
    RECORDINGS.mkdir(exist_ok=True)
    (RECORDINGS / "places.json").write_text(ts.dump_places(places))
    if not places:
        print("No false touches found. The fault may come and go: record again when the screen acts up.")
        return 1
    for number, place in enumerate(places, 1):
        print(f"{number}. {ts.describe(place)}")
    print("\nIn the app: “Search hands-off” or “Search by hand”, “Done”, “Show in the journal”, "
          "tap a touch to see its place and compare it with this list, tick the false ones, “Block the ticked places”.")
    if all(place.bottom < 0.06 and 0.2 < place.x < 0.8 for place in places):
        print("All places are at the top edge in the middle: if the camera hole is there too, "
              "“Protect the camera area” may be enough.")
    return 0


def install(args):
    apk = Path(args.apk) if args.apk else APK
    if not apk.is_file():
        raise Problem(f"No APK at {apk}. Build it: ./gradlew :app:assembleRelease -PdebugKey")
    phone = Phone(choose(connected(), args.serial))
    ask_first(args, "install", "TouchVeto will be installed on the phone or updated there.")
    done = run([*phone.adb, "install", "-r", str(apk)], 180)
    output = done.stdout + done.stderr
    if "UPDATE_INCOMPATIBLE" in output:
        raise Problem("The installed TouchVeto is signed with another key. Only the person can decide to "
                      "uninstall it first: the protected spots and the journal are lost then.", 1)
    if done.returncode:
        code = re.search(r"INSTALL_\w+", output)
        raise Problem(f"The phone refused the installation: {code[0] if code else 'no reason given'}.", 1)
    print("Installed. Now the person turns the service on: open TouchVeto and follow its first card.")
    return 0


def check_covers(places, covers):
    """Prints what is covered; returns the exit status."""
    active = [cover for cover in covers if cover.swallows]
    print(f"Covers on the screen: {len(covers)}, of them blocking touches now: {len(active)}.")
    for cover in active:
        print(f"  {cover.left:.0%}–{cover.right:.0%} of the width, {cover.top:.0%}–{cover.bottom:.0%} of the height")
    missing = ts.uncovered(places, covers)
    for place in missing:
        print(f"NOT COVERED: {ts.describe(place)}")
    if places and not missing:
        print("Every place that was found is covered.")
    if not places:
        print("No recorded places to compare with; run `record` and `report` to find them.")
    return 1 if missing or not active else 0


def check(args):
    phone = Phone(choose(connected(), args.serial))
    if not phone.installed():
        raise Problem("TouchVeto is not installed on this phone.", 1)
    if not phone.service_on():
        raise Problem("The service is off. The person turns it on: open TouchVeto and follow its first card.", 1)
    print("TouchVeto is installed and its service is on.")
    covers = phone.covers()
    status = check_covers(saved_places(), covers)
    if any(not cover.swallows for cover in covers):
        print("TouchVeto is open, and there spots below the status bar rest. Leave it and run `check` again.")
    return status


@contextmanager
def kept_rotation(phone):
    """Puts the rotation setting back, whatever happens in between."""
    before = phone.shell("cmd window user-rotation").strip()
    if not re.fullmatch(r"free|lock [0-3]", before):
        raise Problem("This phone does not tell its rotation setting, so it could not be put back. Skipped.", 1)
    try:
        yield
    finally:
        restore = f"cmd window user-rotation {before}"
        try:
            phone.shell(restore)
            back = phone.shell("cmd window user-rotation").strip() == before
        except Problem:
            back = False
        if not back:
            print(f"The rotation setting was NOT put back. Connect the phone and run: adb shell {restore}")


def verify_side(phone, args):
    ask_first(args, "rotate", "the screen will turn on both sides for a few seconds and then return.")
    if phone.locked():
        raise Problem("The phone is locked, and the lock screen does not turn. Ask the person to unlock it.")
    status = 0
    with kept_rotation(phone):
        phone.shell(f"am start -n {PACKAGE}/.MainActivity")
        for turns, side in ((1, "left"), (3, "right")):
            phone.shell(f"cmd window user-rotation lock {turns}")
            time.sleep(2.5)
            covers = phone.covers()
            print(f"\nTurned to the {side}:")
            if any(cover.quarter_turns != turns for cover in covers):
                print("The screen did not turn.")
                status = 1
                continue
            # TouchVeto is open here: a spot that it only draws now blocks touches as soon as it is closed.
            status |= check_covers(saved_places(), [replace(cover, swallows=True) for cover in covers])
    return status


def verify_lock(phone, args):
    ask_first(args, "lock", "the phone will be locked, and the person will have to unlock it again.")
    phone.shell("input keyevent SLEEP")
    time.sleep(2)
    phone.shell("input keyevent WAKEUP")
    time.sleep(2)
    if not phone.locked():
        raise Problem("The phone did not lock at once: it has no lock screen or locks after a delay.", 1)
    covers = phone.covers()
    bar = None
    if covers and not covers[0].quarter_turns:
        bar = ts.status_bar(phone.shell("dumpsys window | grep -m1 'type=statusBars frame='"), phone.screen()[1])
    if bar is None:
        phone.shell("input keyevent SLEEP")
        raise Problem("Nothing is blocked, or the phone lies on its side, so the lock screen was not checked.", 1)
    print("On the lock screen only the status bar is blocked, so the PIN can always be typed.")
    low = [cover for cover in covers if cover.swallows and cover.bottom > bar + ts.EDGE]
    if low:
        print("WRONG: a spot below the status bar is blocked on the lock screen.")
    status = check_covers(ts.within_bar(saved_places(), bar), covers)
    phone.shell("input keyevent SLEEP")
    return 1 if low else status


# Codes of linux/uinput.h and linux/input-event-codes.h: older versions of Android know no names.
SET_EVENT, SET_KEY, SET_ABSOLUTE, SET_PROPERTY = 100, 101, 103, 110
SYN, KEY, ABSOLUTE = 0, 1, 3
TOUCH_KEY, DIRECT = 0x14A, 1
SLOT, POSITION_X, POSITION_Y, TRACKING_ID, PRESSURE = 0x2F, 0x35, 0x36, 0x39, 0x3A


def virtual_screen(width, height):
    """The description of a second touchscreen for Android's `uinput` command."""
    ranges = {SLOT: 9, TRACKING_ID: 65535, POSITION_X: width - 1, POSITION_Y: height - 1, PRESSURE: 63}
    return {
        "id": 1, "command": "register", "name": "TouchVeto test screen", "vid": 0x1209, "pid": 1, "bus": "usb",
        "configuration": [
            {"type": SET_EVENT, "data": [KEY, ABSOLUTE]}, {"type": SET_KEY, "data": [TOUCH_KEY]},
            {"type": SET_ABSOLUTE, "data": list(ranges)}, {"type": SET_PROPERTY, "data": [DIRECT]},
        ],
        "abs_info": [{"code": code, "info": {"value": 0, "minimum": 0, "maximum": top, "fuzz": 0, "flat": 0,
                                             "resolution": 0}} for code, top in ranges.items()],
    }


def touch_events(slot, x=None, y=None, tracking=None, key=None):
    """One frame of events for a finger in `slot`."""
    values = {SLOT: slot, TRACKING_ID: tracking, POSITION_X: x, POSITION_Y: y}
    events = [number for code, value in values.items() if value is not None for number in (ABSOLUTE, code, value)]
    if tracking is not None and tracking != ts.NO_TOUCH:
        events += [ABSOLUTE, PRESSURE, 20]
    if key is not None:
        events += [KEY, TOUCH_KEY, key]
    return {"id": 1, "command": "inject", "events": [*events, SYN, 0, 0]}


class Finger:
    """A virtual touchscreen. It disappears, with its touches, when the process ends or adb is lost."""

    def __init__(self, phone, width, height):
        self.width, self.height = width, height
        self.process = subprocess.Popen([*phone.adb, "shell", "uinput -"], stdin=subprocess.PIPE,
                                        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, text=True)
        self.send(virtual_screen(width, height))
        time.sleep(2)  # Android has to notice the new device

    def send(self, message):
        try:
            self.process.stdin.write(json.dumps(message) + "\n")
            self.process.stdin.flush()
        except BrokenPipeError:
            raise Problem("This phone does not let adb make a virtual touchscreen. Skipped.", 1) from None

    def at(self, x, y):
        return {"x": round(x * (self.width - 1)), "y": round(y * (self.height - 1))}

    def close(self):
        try:
            self.process.stdin.close()
            self.process.wait(10)
        except (BrokenPipeError, subprocess.TimeoutExpired):
            self.process.kill()


def verify_stuck(phone, args):
    ask_first(args, "touch", "a touch will be simulated on a protected spot for a few seconds, and TouchVeto "
                             "will be opened. Nobody should use the phone meanwhile.")
    if not phone.awake():
        raise Problem("The screen is off. Ask the person to turn it on.")
    locked = phone.locked()
    if not locked:
        phone.shell(f"cmd statusbar collapse; am start -n {PACKAGE}/.MainActivity")
        time.sleep(2)
    covers = [cover for cover in phone.covers() if cover.swallows]
    if not covers or covers[0].quarter_turns:
        raise Problem("Nothing blocks touches now, or the phone lies on its side. Run `check` first.", 1)
    protected = [p for p in saved_places() if not ts.uncovered([p], covers)]
    spot = protected[0] if protected else covers[0]
    # Close to the upper side: in TouchVeto and on the lock screen only the part in the status bar is blocked.
    x, y = (spot.left + spot.right) / 2, min(spot.top + 2 * ts.EDGE, (spot.top + spot.bottom) / 2)
    finger = Finger(phone, *phone.screen())
    status = 0

    def result(good, text):
        nonlocal status
        print(f"{'ok' if good else 'WRONG'}: {text}")
        status |= not good

    try:
        finger.send(touch_events(0, **finger.at(x, y), tracking=1, key=1))
        time.sleep(1)
        # The window may already have stepped aside, so that the shade cannot take the touch: then nobody has it.
        result(not phone.touched() - {"cover"}, "a touch stuck on the protected spot reaches no app")
        if not locked:
            # Moving up scrolls the list of TouchVeto, so lifting this finger presses nothing.
            finger.send(touch_events(1, **finger.at(0.5, 0.6), tracking=2))
            for step in range(1, 11):
                time.sleep(0.03)
                finger.send(touch_events(1, **finger.at(0.5, 0.6 - step * 0.01)))
            time.sleep(0.5)
            holding = phone.touched()
            result("app" in holding and "elsewhere" not in holding,
                   "a finger still works elsewhere while that touch is stuck")
            finger.send(touch_events(1, tracking=ts.NO_TOUCH))
            for step in range(1, 21):
                time.sleep(0.012)
                finger.send(touch_events(0, **finger.at(x, min(1, y + step * 0.02))))
            finger.send(touch_events(0, tracking=ts.NO_TOUCH, key=0))
            time.sleep(2.5)
            stayed_open = phone.shade_open()
            result(not stayed_open, "the notification shade is closed after a false swipe from the spot")
            if stayed_open:
                phone.shell("cmd statusbar collapse")
        else:
            finger.send(touch_events(0, tracking=ts.NO_TOUCH, key=0))
            print("The phone is locked, so only the lock screen was checked. Unlock it for the rest.")
    finally:
        finger.close()
    return status


def verify_taps(phone, args):
    ask_first(args, "touch", "the home screen will be opened and the protected spots tapped there. "
                             "Nobody should use the phone meanwhile.")
    if not phone.awake() or phone.locked():
        raise Problem("The screen is off or locked. Ask the person to unlock the phone.")
    # In TouchVeto itself only the status bar is blocked, so the spots are tapped outside of it.
    phone.shell("cmd statusbar collapse; input keyevent HOME")
    time.sleep(2)
    covers = [cover for cover in phone.covers() if cover.swallows]
    if not covers or covers[0].quarter_turns:
        raise Problem("Nothing blocks touches now, or the phone lies on its side. Run `check` first.", 1)
    finger = Finger(phone, *phone.screen())
    status, tracking = 0, 0
    try:
        for number, cover in enumerate(covers, 1):
            points = ts.tap_points(cover)
            stopped = 0
            for x, y in points:
                tracking += 1
                finger.send(touch_events(0, **finger.at(x, y), tracking=tracking, key=1))
                time.sleep(0.15)
                stopped += not phone.touched() - {"cover"}
                # If the touch got through after all, sliding aside keeps it from pressing anything.
                finger.send(touch_events(0, **finger.at(min(1, x + 0.05), y)))
                finger.send(touch_events(0, tracking=ts.NO_TOUCH, key=0))
                time.sleep(0.3)
            print(f"{'ok' if stopped == len(points) else 'WRONG'}: spot {number} stopped {stopped} of {len(points)} taps")
            status |= stopped != len(points)
    finally:
        finger.close()
    print("These taps are made by software and do not go through the glass: they check the protection, "
          "they cannot find damage.")
    return int(status)


def verify(args):
    phone = Phone(choose(connected(), args.serial))
    if not phone.service_on():
        raise Problem("The service is off. Run `check` first.", 1)
    checks = {"side": verify_side, "lock": verify_lock, "stuck": verify_stuck, "taps": verify_taps}
    return checks[args.what](phone, args)


def parse(arguments):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--serial", help="the device to use, from `devices`")
    common.add_argument("--allow", action="append", choices=["install", "rotate", "lock", "touch"],
                        help="the person agreed to this step")
    commands = parser.add_subparsers(dest="command", required=True)
    for name, action in (("devices", devices), ("report", report), ("check", check)):
        commands.add_parser(name, parents=[common]).set_defaults(action=action)
    recording = commands.add_parser("record", parents=[common])
    recording.add_argument("phase", choices=PHASES)
    recording.add_argument("--seconds", type=int, choices=range(5, 301), metavar="5..300")
    recording.set_defaults(action=record)
    installing = commands.add_parser("install", parents=[common])
    installing.add_argument("--apk")
    installing.set_defaults(action=install)
    verifying = commands.add_parser("verify", parents=[common])
    verifying.add_argument("what", choices=["side", "lock", "stuck", "taps"])
    verifying.set_defaults(action=verify)
    return parser.parse_args(arguments)


def main(arguments=None):
    args = parse(arguments)
    try:
        return int(args.action(args))
    except Problem as problem:
        print(problem, file=sys.stderr)
        return problem.status


if __name__ == "__main__":
    sys.exit(main())
