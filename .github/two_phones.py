#!/usr/bin/env python3
"""
Two emulators share a room, with Bluetooth between them. This installs AirMesh on both, uses it
the way two people do and checks that every message arrives.

    two_phones.py AirMesh.apk [folder for the pictures]

ANIMATIONS=0 switches the animations of Android off, which makes the emulators a lot faster.
RENDERER picks the way Android draws.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree

PACKAGE = "com.airmesh"
APK = sys.argv[1]
PICTURES = sys.argv[2] if len(sys.argv) > 2 else "pictures"
ANIMATIONS = os.environ.get("ANIMATIONS", "1") != "0"
RENDERER = os.environ.get("RENDERER", "skiagl")
TAGS = [f"AirMesh{part}:V" for part in ("", "Radio", "Host", "Client", "Advertiser", "Scanner", "Service", "Messenger")]
IN_REACH = re.compile(r"\d+ phones? in reach")
ALLOW = re.compile("allow", re.IGNORECASE)


class NotThere(Exception):
    pass


class Phone:
    pictures = 0
    old_log = ""

    def __init__(self, serial, name):
        self.serial, self.name = serial, name

    def adb(self, *command, timeout=60):
        try:
            return subprocess.run(["adb", "-s", self.serial, *command], capture_output=True, timeout=timeout)
        except subprocess.TimeoutExpired as expired:
            print(f"    {self.name} did not answer to {command} for {timeout} s", flush=True)
            return subprocess.CompletedProcess(command, -1, expired.stdout or b"", expired.stderr or b"")

    def sh(self, command, timeout=60):
        return self.adb("shell", command, timeout=timeout).stdout.decode(errors="replace").strip()

    # Looking ---------------------------------------------------------------------------------

    def screen(self):
        """Everything on the screen as (label, bounds)."""
        raw = self.adb("exec-out", "uiautomator dump /dev/tty", timeout=40).stdout.decode(errors="replace")
        end = raw.rfind("</hierarchy>")
        if end < 0:
            return []
        try:
            nodes = ElementTree.fromstring(raw[raw.index("<"):end + len("</hierarchy>")]).iter("node")
        except ElementTree.ParseError as error:
            print(f"    {self.name} shows something unreadable: {error}", flush=True)
            return []
        found = []
        for node in nodes:
            bounds = [int(number) for number in re.findall(r"-?\d+", node.get("bounds"))]
            for label in (node.get("text"), node.get("content-desc")):
                if label:
                    found.append((label, bounds))
        return found

    def find(self, wanted):
        """The last thing on the screen with this label, which is the one furthest down."""
        matches = [
            bounds for label, bounds in self.screen()
            if (wanted.fullmatch(label) if isinstance(wanted, re.Pattern) else label == wanted)
        ]
        return matches[-1] if matches else None

    def await_(self, *wanted, seconds=60):
        until = time.time() + seconds
        while True:
            for one in wanted:
                bounds = self.find(one)
                if bounds:
                    return bounds
            if time.time() > until:
                raise NotThere(f"{self.name} does not see {wanted}, but {[label for label, _ in self.screen()]}")
            time.sleep(0.4)

    def picture(self, title):
        Phone.pictures += 1
        path = os.path.join(PICTURES, f"{Phone.pictures:02d}-{self.name}-{title}.png".replace(" ", "-"))
        with open(path, "wb") as file:
            file.write(self.adb("exec-out", "screencap -p").stdout)

    # Touching --------------------------------------------------------------------------------

    def tap(self, wanted, seconds=60):
        self.tap_at(self.await_(wanted, seconds=seconds))

    def tap_at(self, bounds):
        left, top, right, bottom = bounds
        self.sh(f"input tap {(left + right) // 2} {(top + bottom) // 2}")

    def type(self, text):
        # Android drops keys that had to wait for ten seconds, so a slow phone gets them one by one.
        size = 1 if ANIMATIONS else 6
        for start in range(0, len(text), size):
            self.sh("input text '" + text[start:start + size].replace(" ", "%s") + "'")

    def press(self, *keys):
        self.sh("input keycombination " + " ".join(f"KEYCODE_{key}" for key in keys))

    def write(self, text, copies=1):
        """Types the text and sends it. More [copies], a power of two, are pasted behind it."""
        self.tap("Message…")
        time.sleep(1)
        self.type(text)
        whole = text * copies
        while copies > 1:
            for key in "ACVV":
                self.press("CTRL_LEFT", key)
            copies //= 2
        self.await_(whole, seconds=20)
        self.tap("Send")

    def allow_until(self, wanted, seconds=90):
        """Android asks more than once, depending on its version."""
        until = time.time() + seconds
        while not self.find(wanted):
            if time.time() > until:
                raise NotThere(f"{self.name} never got to {wanted}")
            question = self.find(ALLOW)
            if question:
                self.tap_at(question)
                time.sleep(1.5)

    def notification(self, text):
        return text in self.sh("dumpsys notification --noredact")

    def await_notification(self, text, seconds):
        until = time.time() + seconds
        while not self.notification(text):
            if time.time() > until:
                raise NotThere(f"{self.name} was not told about \"{text}\"")
            time.sleep(1)

    def speed(self, package, action):
        """How long Android takes for one picture of an app during the action."""
        self.sh(f"dumpsys gfxinfo {package} reset")
        action()
        said = self.sh(f"dumpsys gfxinfo {package}")
        frames, *percentiles = (
            (re.search(wanted + r": (\d+)", said) or ["", "?"])[1]
            for wanted in ("Total frames rendered", "50th percentile", "90th percentile")
        )
        return f"{frames} frames, half of them within {percentiles[0]} ms, 90 % within {percentiles[1]} ms"

    # The phone itself ------------------------------------------------------------------------

    def await_boot(self, seconds=420):
        until = time.time() + seconds
        while self.sh("getprop sys.boot_completed; getprop init.svc.bootanim").split() not in (["1"], ["1", "stopped"]):
            if time.time() > until:
                raise NotThere(f"{self.name} does not start")
            time.sleep(3)

    def log(self):
        return self.sh("logcat -d -v time " + " ".join(TAGS) + " AndroidRuntime:E *:S")


results = []


def step(title, vital=False):
    """Runs a step, whatever happened to the ones before it, unless one of them was [vital]."""
    def run(action):
        print(f"\n--- {title}", flush=True)
        start = time.time()
        try:
            note = action() or ""
            results.append((True, title, time.time() - start, note))
            print(f"    done in {time.time() - start:.1f} s. {note}", flush=True)
        except Exception as error:
            results.append((False, title, time.time() - start, str(error)))
            print(f"    FAILED after {time.time() - start:.1f} s: {error}", flush=True)
            for phone in phones:
                phone.picture("failed")
            if vital:
                finish()
    return run


def finish():
    for phone in phones:
        print(f"\n=== Log of {phone.name}\n{phone.old_log}\n{phone.log()}")
        print(f"Keys that Android dropped: {phone.sh('logcat -d -s InputDispatcher | grep -ci stale')}")
    print("\n=== Result")
    for good, title, seconds, note in results:
        print(f"{'ok    ' if good else 'FAILED'} {title} ({seconds:.0f} s) {note if good else ''}")
    sys.exit(0 if all(result[0] for result in results) else 1)


def seconds_until(action):
    start = time.time()
    action()
    return f"{time.time() - start:.1f} s"


ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")
phones = [ariadne, nikos]
os.makedirs(PICTURES, exist_ok=True)


@step("Both phones start", vital=True)
def _():
    for phone in phones:
        phone.await_boot()
        phone.adb("root")
    time.sleep(4)
    for phone in phones:
        phone.adb("wait-for-device")
        phone.sh("svc power stayon true; wm dismiss-keyguard; settings put global package_verifier_enable 0")
        phone.sh("settings put secure stylus_handwriting_enabled 0")
        # Less pixels. Without a graphics card every one of them costs time.
        phone.sh("wm size 360x800; wm density 140" if ANIMATIONS else "wm size 540x1200; wm density 210")
        for kind in ("animator_duration", "window_animation", "transition_animation"):
            phone.sh(f"settings put global {kind}_scale {int(ANIMATIONS)}")
        phone.sh("svc bluetooth enable")
        phone.sh("logcat -G 4M; logcat -c")
    time.sleep(8)
    for phone in phones:
        phone.sh(f"setprop debug.hwui.renderer {RENDERER}")
        phone.picture("started")
    return ", ".join(f"Bluetooth of {phone.name}: {phone.sh('settings get global bluetooth_on')}" for phone in phones)


@step("Installing", vital=True)
def _():
    for phone in phones:
        done = phone.adb("install", "-r", APK, timeout=240)
        if b"Success" not in done.stdout:
            raise NotThere(done.stdout.decode() + done.stderr.decode())


@step("The first minute with the app", vital=True)
def _():
    for phone in phones:
        print("   ", phone.name, " ".join(phone.sh(f"am start -W -n {PACKAGE}/.MainActivity").split()))
    for phone in phones:
        phone.tap("Your name", seconds=90)
        phone.type(phone.name)
        phone.await_(phone.name, seconds=20)
        phone.picture("name")
        phone.tap("Strike the coin")
        phone.tap("Allow and take off")
        phone.await_(ALLOW)
        phone.picture("question")
        phone.allow_until("Open the radar")


@step("They find each other")
def _():
    for phone in phones:
        phone.await_(IN_REACH, seconds=120)
    for phone in phones:
        phone.picture("found")


@step("The first message is delivered")
def _():
    ariadne.tap("Radar")
    ariadne.await_("Right next to you")
    ariadne.picture("radar")
    ariadne.tap("Right next to you")
    ariadne.write("Do you hear me without any network?")
    note = seconds_until(lambda: ariadne.await_("Delivered", "Read"))
    ariadne.picture("sent")
    nikos.await_("Do you hear me without any network?")
    nikos.picture("received")
    return f"Delivered within {note}"


@step("It is read, and the answer comes back")
def _():
    nikos.tap("Do you hear me without any network?")
    nikos.await_("Message…")
    ariadne.await_("Read")
    nikos.write("Loud and clear!")
    note = seconds_until(lambda: ariadne.await_("Loud and clear!"))
    nikos.await_("Read")
    for phone in phones:
        phone.picture("answered")
    return f"The answer took {note}"


@step("A long text arrives in one piece")
def _():
    text = "Long words travel in many pieces, 1234567890."
    nikos.write(text, copies=32)
    note = seconds_until(lambda: ariadne.await_(text * 32, seconds=120))
    ariadne.picture("long")
    return f"{len(text) * 32} characters took {note}"


@step("A message reaches an app in the background")
def _():
    nikos.sh("input keyevent KEYCODE_HOME")
    time.sleep(3)
    ariadne.write("Are you asleep?")
    note = seconds_until(lambda: nikos.await_notification("Are you asleep?", 60))
    nikos.sh("cmd statusbar expand-notifications")
    time.sleep(2)
    nikos.picture("notification")
    nikos.sh("cmd statusbar collapse")
    return f"The notification took {note}"


@step("Bluetooth goes off and on again")
def _():
    nikos.sh("svc bluetooth disable")
    time.sleep(6)
    ariadne.write("Written during the silence")
    time.sleep(5)
    if nikos.notification("Written during the silence"):
        raise NotThere("Bluetooth was not off")
    ariadne.picture("waiting")
    nikos.sh("svc bluetooth enable")
    note = seconds_until(lambda: nikos.await_notification("Written during the silence", 120))
    return f"It arrived {note} after Bluetooth was back"


@step("The app is killed and comes back by itself")
def _():
    before = nikos.sh(f"pidof {PACKAGE}")
    nikos.sh(f"kill -9 {before}")
    ariadne.write("Written for a dead app")
    note = seconds_until(lambda: nikos.await_notification("Written for a dead app", 180))
    return f"Process {before} became {nikos.sh(f'pidof {PACKAGE}')}, the message took {note}"


@step("The phone restarts and nobody opens the app")
def _():
    nikos.old_log = nikos.log()
    nikos.adb("reboot")
    time.sleep(15)
    ariadne.write("Written during the restart")
    nikos.adb("wait-for-device", timeout=300)
    nikos.await_boot()
    note = seconds_until(lambda: nikos.await_notification("Written during the restart", 240))
    nikos.sh("wm dismiss-keyguard")
    nikos.picture("restarted")
    return f"It arrived {note} after the start"


@step("Everything is in order in the end")
def _():
    nikos.sh(f"am start -W -n {PACKAGE}/.MainActivity")
    nikos.tap(re.compile("Written during the restart"), seconds=60)
    nikos.await_("Message…")
    time.sleep(2)
    nikos.picture("chat")
    ariadne.sh("input keyevent KEYCODE_BACK; sleep 1; input keyevent KEYCODE_BACK; sleep 1")
    ariadne.tap("Journeys")
    time.sleep(3)
    ariadne.picture("journeys")
    ariadne.tap("Settings")
    ariadne.await_("Visible to others and searching")
    ariadne.picture("settings")
    crashes = [phone.sh("logcat -b crash -d | grep -A 20 'com.airmesh'") for phone in phones]
    if any(crashes):
        raise NotThere("Something crashed: " + "\n".join(crashes))


@step("Drawing is not much more work than for other apps")
def _():
    nikos.sh("input keyevent KEYCODE_HOME")
    for tab in ("Chats", "Radar", "Journeys", "Settings"):
        ariadne.tap(tab)
        time.sleep(4)
        print(f"    {tab}:", ariadne.speed(PACKAGE, lambda: time.sleep(8)))
    ariadne.sh("am start -W -a android.settings.SETTINGS")
    time.sleep(4)

    def scroll():
        for _ in range(6):
            ariadne.sh("input swipe 180 600 180 200 400; input swipe 180 200 180 600 400")
    print("    Settings of Android:", ariadne.speed("com.android.settings", scroll))


finish()
