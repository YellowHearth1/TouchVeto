"""Tests of the tools without a phone: python3 -m unittest discover -s tools"""
import contextlib
import io
import unittest
from unittest import mock

import touch_doctor as doctor
import touchscreen as ts

PANELS = """add device 1: /dev/input/event7
  name:     "touchpad"
  events:
    ABS (0003): ABS_MT_POSITION_X     : value 0, min 0, max 999, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_Y     : value 0, min 0, max 999, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_POINTER
add device 2: /dev/input/event3
  name:     "example_ts"
  events:
    ABS (0003): ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_X     : value 0, min 0, max 1000, fuzz 0, flat 0, resolution 0
                ABS_MT_POSITION_Y     : value 0, min 0, max 2000, fuzz 0, flat 0, resolution 0
  input props:
    INPUT_PROP_DIRECT
"""
PANEL = ts.Panel("/dev/input/event3", "example_ts", 0, 1000, 0, 2000)


def frames(*entries):
    """getevent lines, ended by \\r\\n as from a terminal: (time, name, value) with SYN after each time."""
    lines, previous = [], None
    for time, name, value in entries:
        if previous is not None and time != previous:
            lines.append(f"[{previous:12.6f}] EV_SYN       SYN_REPORT           00000000")
        lines.append(f"[{time:12.6f}] EV_ABS       {name:<20} {value & 0xFFFFFFFF:08x}")
        previous = time
    lines.append(f"[{previous:12.6f}] EV_SYN       SYN_REPORT           00000000")
    return "\r\n".join(lines)


ID, X, Y, SLOT = "ABS_MT_TRACKING_ID", "ABS_MT_POSITION_X", "ABS_MT_POSITION_Y", "ABS_MT_SLOT"


class Reading(unittest.TestCase):
    def test_only_a_panel_on_a_screen_is_a_touchscreen(self):
        self.assertEqual([PANEL], ts.find_touchscreens(PANELS))
        self.assertEqual([], ts.find_touchscreens(""))

    def test_a_tap(self):
        touch, = ts.read_touches(frames((1.0, ID, 5), (1.0, X, 500), (1.0, Y, 1500), (1.1, ID, -1)), PANEL)
        self.assertEqual((0.5, 0.75, 0.1, False), (touch.x, touch.y, touch.seconds, touch.held))
        self.assertFalse(ts.looks_false(touch))

    def test_the_kernel_does_not_repeat_an_unchanged_position(self):
        text = frames((1.0, ID, 5), (1.0, X, 500), (1.0, Y, 0), (2.0, ID, -1), (3.0, ID, 6), (3.5, ID, -1))
        self.assertEqual([(0.5, 0.0)] * 2, [(t.x, t.y) for t in ts.read_touches(text, PANEL)])

    def test_the_position_may_come_before_the_id(self):
        touch, = ts.read_touches(frames((1.0, X, 500), (1.0, Y, 0), (1.0, ID, 5), (4.0, ID, -1)), PANEL)
        self.assertFalse(touch.began_before)
        self.assertTrue(ts.looks_false(touch))

    def test_a_stuck_touch_and_a_finger_at_once(self):
        text = frames((1.0, ID, 5), (1.0, X, 500), (1.0, Y, 0), (2.0, SLOT, 1), (2.0, ID, 6), (2.0, X, 100),
                      (2.0, Y, 1800), (2.2, X, 300), (2.4, ID, -1), (9.0, SLOT, 0), (9.0, "ABS_MT_PRESSURE", 3))
        finger, stuck = ts.read_touches(text, PANEL)
        self.assertAlmostEqual(0.2, finger.travel)
        self.assertEqual((True, 8.0), (stuck.held, stuck.seconds))
        self.assertEqual([False, True], [ts.looks_false(finger), ts.looks_false(stuck)])

    def test_a_touch_that_was_there_before(self):
        touch, = ts.read_touches(frames((5.0, X, 501), (6.0, Y, 2), (8.0, ID, -1)), PANEL)
        self.assertTrue(touch.began_before)
        self.assertEqual((0.501, 0.001, 3.0), (touch.x, touch.y, touch.seconds))

    def test_noise_gives_nothing(self):
        self.assertEqual([], ts.read_touches("could not open\n[ 1.0] EV_KEY BTN_TOUCH DOWN\n", PANEL))


class Judging(unittest.TestCase):
    def test_a_firm_press_is_a_finger_but_nobody_keeps_still_for_long(self):
        self.assertFalse(ts.looks_false(ts.Touch(0.5, 0.2, seconds=3)))
        self.assertTrue(ts.looks_false(ts.Touch(0.5, 0.8, seconds=5)))
        self.assertFalse(ts.looks_false(ts.Touch(None, None, seconds=5, held=True)))

    def test_fingers_on_the_edges_that_hands_hold_are_not_false(self):
        for x, y in ((0, 0.6), (1, 0.1), (1, 0.6), (0.4, 1), (0.02, 0.5), (1, 0)):
            self.assertFalse(ts.looks_false(ts.Touch(x, y, seconds=0.1)), (x, y))
            self.assertFalse(ts.looks_false(ts.Touch(x, y, seconds=60, held=True)), (x, y))
        self.assertTrue(ts.looks_false(ts.Touch(0.57, 0, seconds=0.1)))

    def test_near_touches_are_one_place(self):
        touches = [ts.Touch(0.50, 0.0, 1), ts.Touch(0.9, 0.5, 1), ts.Touch(0.53, 0.01, 7), ts.Touch(0.56, 0.0, 2)]
        places = ts.group_places(touches)
        self.assertEqual([3, 1], [place.count for place in places])
        self.assertEqual("Top middle: 53% of the width from the left, 0% of the height from the top; "
                         "3 touches, the longest 7.0 s", ts.describe(places[0]))
        self.assertEqual(places, ts.load_places(ts.dump_places(places)))


def window(frame, size, rotation, flags="NOT_FOCUSABLE", package=doctor.PACKAGE):
    return (f"  Window #0 Window{{1 u0 TouchVeto}}:\n    package={package} appop=X\n      fl={flags}\n"
            f"    x={{mBounds=Rect(0, 0 - {size}) mDisplayRotation=ROTATION_{rotation}}}\n"
            f"    Frames: parent=[0,0][9,9] frame={frame} last=[0,0][1,1]\n")


class Covers(unittest.TestCase):
    camera = ts.Place(0.5, 0.0, 0.52, 0.01)

    def test_a_cover_is_the_same_spot_however_the_phone_is_turned(self):
        for frame, size, rotation in (("[400,0][600,100]", "1000, 2000", 0), ("[0,400][100,600]", "2000, 1000", 90),
                                      ("[400,1900][600,2000]", "1000, 2000", 180),
                                      ("[1900,400][2000,600]", "2000, 1000", 270)):
            cover, = ts.read_covers(window(frame, size, rotation))
            for expected, side in zip((0.4, 0.0, 0.6, 0.05), (cover.left, cover.top, cover.right, cover.bottom)):
                self.assertAlmostEqual(expected, side, msg=f"rotation {rotation}")
            self.assertEqual([], ts.uncovered([self.camera], [cover]))

    def test_a_cover_that_lets_touches_through_protects_nothing(self):
        covers = ts.read_covers(window("[400,0][600,100]", "1000, 2000", 0, "NOT_FOCUSABLE NOT_TOUCHABLE"))
        self.assertEqual([self.camera], ts.uncovered([self.camera], covers))

    def test_two_windows_over_one_spot_are_one_cover(self):
        # At the top edge the app keeps a second window under the first, for when that one steps aside.
        one = window("[400,0][600,100]", "1000, 2000", 0, "NOT_FOCUSABLE NOT_TOUCHABLE")
        other = window("[400,0][600,100]", "1000, 2000", 0).replace("#0", "#1")
        cover, = ts.read_covers(one + other)
        self.assertTrue(cover.swallows)

    # What a phone showed with TouchVeto open: the drawing of the spot, and two windows over its upper part.
    opened = (window("[457,0][979,173]", "1440, 3120", 0, "NOT_FOCUSABLE NOT_TOUCHABLE NOT_TOUCH_MODAL")
              + window("[457,0][979,145]", "1440, 3120", 0) + window("[457,0][979,145]", "1440, 3120", 0))

    def test_a_drawing_and_the_windows_under_it_are_one_cover(self):
        cover, = ts.read_covers(self.opened)
        self.assertTrue(cover.swallows)
        self.assertAlmostEqual(173 / 3120, cover.bottom)

    def test_a_drawing_with_nothing_under_it_is_a_resting_spot(self):
        middle = window("[600,1500][800,1700]", "1440, 3120", 0, "NOT_FOCUSABLE NOT_TOUCHABLE")
        self.assertEqual([False, True], sorted(cover.swallows for cover in ts.read_covers(self.opened + middle)))

    def test_the_lock_screen_has_to_block_only_the_status_bar(self):
        text = "  InsetsSource id=e8eb0000 type=statusBars frame=[0,0][1440,145] visible=true flags= sideHint=TOP\n"
        bar = ts.status_bar(text, 3120)
        self.assertAlmostEqual(145 / 3120, bar)
        self.assertIsNone(ts.status_bar("", 3120))
        tall, low = ts.Place(0.4, 0.0, 0.5, 0.055), ts.Place(0.4, 0.5, 0.5, 0.6)
        locked = ts.read_covers(window("[457,0][979,145]", "1440, 3120", 0))
        self.assertEqual([tall], ts.uncovered([tall], locked))
        self.assertEqual([], ts.uncovered(ts.within_bar([tall, low], bar), locked))
        self.assertEqual(1, len(ts.within_bar([tall, low], bar)))

    def test_every_tap_of_the_check_lies_on_the_cover(self):
        cover, = ts.read_covers(window("[457,0][979,173]", "1440, 3120", 0))
        points = ts.tap_points(cover)
        self.assertEqual(5, len(set(points)))
        self.assertTrue(all(cover.contains(x, y) for x, y in points))

    def test_windows_of_other_apps_are_not_covers(self):
        self.assertEqual([], ts.read_covers(window("[0,0][9,9]", "10, 20", 0, package="org.example.other")))


class Doctor(unittest.TestCase):
    phone, emulator = ("ABC", "device", ""), ("emulator-5554", "device", "")

    def test_it_never_guesses_the_device(self):
        self.assertEqual("ABC", doctor.choose([self.phone, self.emulator], None))
        self.assertEqual("emulator-5554", doctor.choose([self.phone, self.emulator], "emulator-5554"))
        for rows, wanted in (([self.emulator], None), ([self.phone, ("192.0.2.10:5555", "device", "")], None),
                             ([("ABC", "unauthorized", "")], None), ([self.phone], "OTHER")):
            with self.assertRaises(doctor.Problem):
                doctor.choose(rows, wanted)

    def test_nothing_changes_without_permission(self):
        commands = []

        def fake(command, timeout=30):
            commands.append(" ".join(command))
            text = "List\nABC device\n" if "devices" in command else "1\n"
            return mock.Mock(stdout=text, stderr="", returncode=0)

        with mock.patch.object(doctor, "run", fake), contextlib.redirect_stderr(io.StringIO()):
            for what in ("side", "lock", "stuck", "taps"):
                self.assertEqual(3, doctor.main(["verify", what]))
            self.assertEqual(3, doctor.main(["install", "--apk", __file__]))
        for word in ("keyevent", "am start", "user-rotation", "uinput", " install "):
            self.assertFalse([c for c in commands if word in c], word)

    def test_the_rotation_is_put_back_after_a_failure(self):
        phone = mock.Mock()
        phone.shell.return_value = "lock 0\n"
        with self.assertRaises(ValueError), doctor.kept_rotation(phone):
            raise ValueError
        phone.shell.assert_any_call("cmd window user-rotation lock 0")

    def test_an_unknown_rotation_setting_is_left_alone(self):
        phone = mock.Mock()
        phone.shell.return_value = "Unknown command\n"
        with self.assertRaises(doctor.Problem), doctor.kept_rotation(phone):
            self.fail("must not run")
        self.assertEqual(1, phone.shell.call_count)

    def test_a_touch_that_nobody_holds_is_swallowed(self):
        head = "0: name='1 {}', targetFlags={}SPLIT\n"
        overlay = head.format("PointerEventDispatcherOverlay0", "")
        veto = head.format("TouchVeto", "FOREGROUND | ")
        app = head.format(f"{doctor.PACKAGE}/{doctor.PACKAGE}.MainActivity", "FOREGROUND | ")
        other = head.format("NotificationShade", "FOREGROUND | ")
        self.assertEqual(set(), doctor.holders(overlay))
        self.assertEqual({"cover"}, doctor.holders(overlay + veto))
        self.assertEqual({"app", "elsewhere"}, doctor.holders(app + other))

    def test_a_finger_on_the_virtual_screen(self):
        down = doctor.touch_events(0, x=7, y=9, tracking=1, key=1)["events"]
        self.assertEqual([3, 0x2F, 0, 3, 0x39, 1, 3, 0x35, 7, 3, 0x36, 9, 3, 0x3A, 20, 1, 0x14A, 1, 0, 0, 0], down)
        ranges = {a["code"]: a["info"]["maximum"] for a in doctor.virtual_screen(1000, 2000)["abs_info"]}
        self.assertEqual((999, 1999), (ranges[0x35], ranges[0x36]))


if __name__ == "__main__":
    unittest.main()
