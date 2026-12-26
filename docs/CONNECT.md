# Connect the phone to the computer

The tools in `tools/` talk to the phone through `adb`, a part of
[Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools). The phone needs no root.

1. On the phone open Settings → About phone and tap “Build number” seven times. Developer options appear.
2. Settings → System → Developer options → turn on “USB debugging”.
3. Connect the cable, unlock the phone and allow debugging from this computer.
4. `python3 tools/touch_doctor.py devices` must show the phone with the state `device`.

**Without a cable** (phone and computer on the same Wi-Fi): turn on “Wireless debugging” in Developer options, open it and
choose “Pair device with pairing code”. Run `adb pair ADDRESS:PORT` with the address from that window and type the code
yourself. Then run `adb connect ADDRESS:PORT` with the other address, from the main Wireless debugging screen. The port
changes every time.

If the damaged screen does not let you press these buttons, turn the phone on its side, or connect a USB mouse.

**Afterwards** turn debugging off again. While it is on, a computer you allowed can control the phone.
