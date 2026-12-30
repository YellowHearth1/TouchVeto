"""Reads what Android tells about a touchscreen, without any phone: parsing and judging only.

Points are fractions (0..1) of the upright screen, as in the app itself, so nothing here depends
on the size of a particular phone. Standard library only.
"""
import json
import re
from dataclasses import asdict, dataclass, replace

PACKAGE = "org.neocities.yellowhearth1.touchveto"

# The title the app gives to its windows over the damaged spots.
WINDOW = "TouchVeto"

# The same rules as TouchRecord.looksFalse in the app.
STILL = 0.002
TOP_ROW = 0.005
HAND = 0.04
LONG_HOLD_SECONDS = 5.0

# Windows are placed in whole pixels, so their sides may differ this much from the spot.
EDGE = 0.005

# False touches wander around the fault, so touches this close belong to one place.
PLACE_REACH = 0.04

NO_TOUCH = -1


@dataclass(frozen=True)
class Panel:
    """A touchscreen as `getevent -lp` describes it."""

    path: str
    name: str
    min_x: int
    max_x: int
    min_y: int
    max_y: int

    def fraction_x(self, value):
        return (value - self.min_x) / (self.max_x - self.min_x)

    def fraction_y(self, value):
        return (value - self.min_y) / (self.max_y - self.min_y)


@dataclass
class Touch:
    """One touch. `seconds` is counted up to the end of the recording when `held` is true."""

    x: float | None
    y: float | None
    seconds: float = 0.0
    travel: float = 0.0
    held: bool = False
    began_before: bool = False


@dataclass
class Place:
    """A rectangle of the screen with the false touches that began in it."""

    left: float
    top: float
    right: float
    bottom: float
    count: int = 1
    longest: float = 0.0
    held: bool = False

    @property
    def x(self):
        return (self.left + self.right) / 2

    @property
    def y(self):
        return (self.top + self.bottom) / 2


@dataclass(frozen=True)
class Cover:
    """A window of the app over the screen, turned back to the upright screen."""

    left: float
    top: float
    right: float
    bottom: float
    swallows: bool
    quarter_turns: int

    def contains(self, x, y):
        return self.left <= x <= self.right and self.top <= y <= self.bottom


def find_touchscreens(text):
    """Panels in the output of `getevent -lp`: devices with touch positions that lie on a screen."""
    panels = []
    for block in re.split(r"^add device \d+: ", text, flags=re.M)[1:]:
        x = re.search(r"ABS_MT_POSITION_X\s*:.*?min (-?\d+), max (-?\d+)", block)
        y = re.search(r"ABS_MT_POSITION_Y\s*:.*?min (-?\d+), max (-?\d+)", block)
        name = re.search(r'name:\s*"(.*)"', block)
        # Touchpads report positions too, but they are not INPUT_PROP_DIRECT.
        if x and y and "INPUT_PROP_DIRECT" in block and int(x[1]) < int(x[2]) and int(y[1]) < int(y[2]):
            path = block.split("\n", 1)[0].strip()
            panels.append(Panel(path, name[1] if name else "", int(x[1]), int(x[2]), int(y[1]), int(y[2])))
    return panels


_EVENT = re.compile(r"\[\s*([\d.]+)\]\s+(EV_\w+)\s+(\w+)\s+([0-9a-f]{8})\b")


def read_touches(text, panel):
    """Touches in the output of `getevent -lt` for one panel (multi-touch protocol B)."""
    slot, frame, time = 0, {}, 0.0
    live, last, seen, done = {}, {}, set(), []

    def fraction(slot_number, axis):
        value = last.get(slot_number, {}).get(axis)
        if value is None:
            return None
        return panel.fraction_x(value) if axis == "x" else panel.fraction_y(value)

    def finish(slot_number, held=False):
        started, touch = live.pop(slot_number)
        touch.seconds = round(time - started, 3)
        touch.held = held
        done.append(touch)

    def apply_frame():
        # The kernel reports only what changed, and the order within a frame is not fixed, so the
        # frame is applied as a whole.
        for number, changes in frame.items():
            tracking = changes.get("id")
            last.setdefault(number, {}).update({k: v for k, v in changes.items() if k != "id"})
            if tracking is not None and number in live:
                finish(number)
            began = tracking is not None and tracking != NO_TOUCH
            # A finger, or a fault, that was already there when the recording began has no id here.
            older = tracking is None and number not in live and number not in seen
            if tracking is not None or older:
                seen.add(number)
            if began or older:
                live[number] = (time, Touch(fraction(number, "x"), fraction(number, "y"), began_before=older))
            elif number in live:
                touch = live[number][1]
                for axis in ("x", "y"):
                    now, start = fraction(number, axis), getattr(touch, axis)
                    if start is None:
                        setattr(touch, axis, now)
                    elif now is not None:
                        touch.travel = max(touch.travel, abs(now - start))
        frame.clear()

    names = {"ABS_MT_TRACKING_ID": "id", "ABS_MT_POSITION_X": "x", "ABS_MT_POSITION_Y": "y"}
    for line in text.splitlines():
        event = _EVENT.search(line)
        if not event:
            continue
        time = float(event[1])
        value = int(event[4], 16)
        value -= (value >> 31) << 32  # 32-bit two's complement
        if event[3] == "SYN_REPORT":
            apply_frame()
        elif event[3] == "ABS_MT_SLOT":
            slot = value
        elif event[3] in names:
            frame.setdefault(slot, {})[names[event[3]]] = value
    apply_frame()
    for number in list(live):
        finish(number, held=True)
    return done


def looks_false(touch):
    """The app's own guess for touches recorded while a person holds and presses the phone."""
    if touch.x is None or touch.y is None or touch.travel >= STILL:
        return False
    where_hands_hold = touch.x < HAND or touch.x > 1 - HAND or touch.y > 1 - HAND
    return not where_hands_hold and (touch.seconds >= LONG_HOLD_SECONDS or touch.y < TOP_ROW)


def group_places(touches):
    """Joins touches that began near each other; the place with most touches comes first."""
    places = []
    for touch in touches:
        if touch.x is None or touch.y is None:
            continue
        place = Place(touch.x, touch.y, touch.x, touch.y, 1, touch.seconds, touch.held)
        while near := next((p for p in places if _near(p, place)), None):
            places.remove(near)
            place = Place(
                min(place.left, near.left), min(place.top, near.top),
                max(place.right, near.right), max(place.bottom, near.bottom),
                place.count + near.count, max(place.longest, near.longest), place.held or near.held,
            )
        places.append(place)
    return sorted(places, key=lambda p: p.count, reverse=True)


def _near(a, b):
    return (a.left - PLACE_REACH <= b.right and b.left - PLACE_REACH <= a.right
            and a.top - PLACE_REACH <= b.bottom and b.top - PLACE_REACH <= a.bottom)


def words_for(x, y):
    """The name the app's journal gives to this ninth of the screen."""
    names = ["Top left", "Top middle", "Top right", "Middle left", "Centre", "Middle right",
             "Bottom left", "Bottom middle", "Bottom right"]
    third = lambda value: min(2, max(0, int(value * 3)))
    return names[third(y) * 3 + third(x)]


def describe(place):
    times = "1 touch" if place.count == 1 else f"{place.count} touches"
    held = ", still held at the end" if place.held else ""
    return (f"{words_for(place.x, place.y)}: {place.x:.0%} of the width from the left, "
            f"{place.y:.0%} of the height from the top; {times}, the longest {place.longest:.1f} s{held}")


def read_covers(text):
    """The app's windows in the output of `dumpsys window TouchVeto`, each spot once."""
    covers = {}
    for block in re.split(r"^  Window #\d+ ", text, flags=re.M)[1:]:
        if f"package={PACKAGE} " not in block:
            continue
        frame = re.search(r"\sframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", block)
        screen = re.search(r"mBounds=Rect\(0, 0 - (\d+), (\d+)\)", block)
        turned = re.search(r"mDisplayRotation=ROTATION_(\d+)", block)
        if not (frame and screen and turned):
            continue
        width, height = int(screen[1]), int(screen[2])
        left, top, right, bottom = (int(value) for value in frame.groups())
        turns = int(turned[1]) // 90
        sides = upright(left / width, top / height, right / width, bottom / height, turns)
        # At the top edge the app lays two windows over one spot: one of them always takes the touch.
        spot = (*sides, turns)
        covers[spot] = covers.get(spot, False) or "NOT_TOUCHABLE" not in block
    found = [Cover(*spot[:4], swallows=swallows, quarter_turns=spot[4]) for spot, swallows in covers.items()]
    # While TouchVeto is open, it draws each spot whole and blocks only the part of it in the status bar.
    drawings = [cover for cover in found if not cover.swallows]
    windows = [cover for cover in found if cover.swallows]
    spots = [replace(drawing, swallows=any(_inside(window, drawing) for window in windows)) for drawing in drawings]
    return spots + [window for window in windows if not any(_inside(window, drawing) for drawing in drawings)]


def _inside(inner, outer):
    return (outer.left - EDGE <= inner.left and inner.right <= outer.right + EDGE
            and outer.top - EDGE <= inner.top and inner.bottom <= outer.bottom + EDGE)


def status_bar(text, screen_height):
    """The height of the status bar in `dumpsys window` as a fraction of the upright screen, or None."""
    frame = re.search(r"type=statusBars frame=\[0,0\]\[\d+,(\d+)\]", text)
    return int(frame[1]) / screen_height if frame else None


def within_bar(places, bar):
    """The parts of the places that have to stay blocked on the lock screen: those in the status bar."""
    return [replace(place, bottom=min(place.bottom, bar)) for place in places if place.top < bar]


def upright(left, top, right, bottom, quarter_turns):
    """The place on the upright screen of a rectangle seen on a turned one."""
    if quarter_turns == 1:
        return 1 - bottom, left, 1 - top, right
    if quarter_turns == 2:
        return 1 - right, 1 - bottom, 1 - left, 1 - top
    if quarter_turns == 3:
        return top, 1 - right, bottom, 1 - left
    return left, top, right, bottom


def uncovered(places, covers):
    """Places that no cover protects in full."""
    active = [cover for cover in covers if cover.swallows]
    return [place for place in places if not any(
        cover.contains(place.left, place.top) and cover.contains(place.right, place.bottom) for cover in active)]


def tap_points(cover):
    """Points of a cover to tap: near its corners and in the middle."""
    def between(low, high, part):
        return low + (high - low) * part
    parts = [(0.1, 0.1), (0.9, 0.1), (0.5, 0.5), (0.1, 0.9), (0.9, 0.9)]
    return [(between(cover.left, cover.right, x), between(cover.top, cover.bottom, y)) for x, y in parts]


def dump_places(places):
    return json.dumps([asdict(place) for place in places], indent=2)


def load_places(text):
    return [Place(**entry) for entry in json.loads(text)]
