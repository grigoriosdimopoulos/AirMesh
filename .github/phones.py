"""
Everything a script needs to use AirMesh on emulators the way people do.

    <script> AirMesh.apk [folder for the pictures]

ANIMATIONS=0 switches the animations of Android off, which makes the emulators a lot faster.
RENDERER picks the way Android draws, for emulators where its own choice does not work.
"""
import glob
import os
import re
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ElementTree

PACKAGE = "com.airmesh"
APK = sys.argv[1]
PICTURES = sys.argv[2] if len(sys.argv) > 2 else "pictures"
ANIMATIONS = os.environ.get("ANIMATIONS", "1") != "0"
RENDERER = os.environ.get("RENDERER", "")
TAGS = [f"AirMesh{part}:V" for part in (
    "", "Radio", "Host", "Client", "Advertiser", "Scanner", "Service", "Messenger", "Alerts",
)]
# Up to Android 11 the question is about the location, with an answer of its own.
ALLOW = re.compile("allow|allow only while using the app|while using the app|yes", re.IGNORECASE)
DENY = re.compile("deny|no", re.IGNORECASE)
# What Android says about parts of itself when the computer is too slow for the emulators.
HANGS = re.compile("(?!AirMesh).+ isn't responding")
# The last question, in the words of new and of old Androids.
BACKGROUND = re.compile(r"Let app always run in background\?|Ignore battery optimizations\?")

phones = []
results = []


class NotThere(Exception):
    pass


class Phone:
    pictures = 0
    # What a restart would wipe out.
    old_log = old_crash = ""
    # Seconds that went by with the tool that reads the screen getting no answer.
    silent = 0.0

    def __init__(self, serial, name, runs_free=True):
        """[runs_free] is the answer to the question whether the app may always run in the background."""
        self.serial, self.name, self.runs_free = serial, name, runs_free
        self.tapped = []
        phones.append(self)

    def adb(self, *command, timeout=60):
        try:
            return subprocess.run(["adb", "-s", self.serial, *command], capture_output=True, timeout=timeout)
        except subprocess.TimeoutExpired as expired:
            print(f"    {self.name} did not answer to {command} for {timeout} s", flush=True)
            return subprocess.CompletedProcess(command, -1, expired.stdout or b"", expired.stderr or b"")

    def sh(self, command, timeout=60):
        return self.adb("shell", command, timeout=timeout).stdout.decode(errors="replace").strip()

    def wait(self, check, seconds, complaint):
        until = time.time() + seconds
        while not check():
            if time.time() > until:
                raise NotThere(f"{self.name} {complaint}")
            time.sleep(1)

    # Looking ---------------------------------------------------------------------------------

    def screen(self, patience=90):
        """
        Everything on the screen as (label, bounds).

        The tool that reads it gives an app one second to answer. A slow computer that has to draw all
        the animations often needs longer, so the tool may have to ask again and again.
        """
        until = time.time() + patience
        while True:
            begin = time.time()
            found = self.look()
            if found is not None:
                return found
            self.silent += time.time() - begin
            if time.time() > until:
                return []

    def look(self):
        """What [screen] returns, or None when there was no answer."""
        done = self.adb("exec-out", "uiautomator dump /dev/tty", timeout=40)
        raw = done.stdout.decode(errors="replace")
        end = raw.rfind("</hierarchy>")
        if end < 0:
            print(f"    {self.name} does not tell what it shows: {(raw + done.stderr.decode())[-200:].strip()}", flush=True)
            return None
        try:
            hierarchy = ElementTree.fromstring(raw[raw.index("<"):end + len("</hierarchy>")])
        except ElementTree.ParseError as error:
            print(f"    {self.name} shows something unreadable: {error}", flush=True)
            return None
        found = []

        def collect(node, around):
            bounds = [int(number) for number in re.findall(r"-?\d+", node.get("bounds"))]
            # The tool of Android 13 cuts off the end of the screen, and what lies in there
            # completely loses its place. The upper part of what it belongs to is still there.
            if not any(bounds):
                bounds = around
            for label in (node.get("text"), node.get("content-desc")):
                if label:
                    found.append((label, bounds))
            for child in node:
                collect(child, bounds)

        for node in hierarchy:
            collect(node, [0, 0, 0, 0])
        for label, _ in found:
            if HANGS.fullmatch(label):
                print(f"    {self.name} says that {label}", flush=True)
                self.tap_at(dict(found)["Wait"])
        return found

    def find(self, wanted):
        """The last thing on the screen with this label, which is the one furthest down."""
        matches = [
            bounds for label, bounds in self.screen()
            if (wanted.fullmatch(label) if isinstance(wanted, re.Pattern) else label == wanted)
        ]
        return matches[-1] if matches else None

    def await_(self, *wanted, seconds=60):
        """Where the first one of these appears. The time without an answer does not count, up to a limit."""
        begin, silent = time.time(), self.silent
        while True:
            for one in wanted:
                bounds = self.find(one)
                if bounds:
                    return bounds
            if time.time() - begin - min(self.silent - silent, 3 * seconds) > seconds:
                labels = [label for label, _ in self.screen()]
                if not labels:
                    print(f"    What it is busy with:\n{self.sh('timeout 5 uiautomator events')[-3000:]}", flush=True)
                raise NotThere(f"{self.name} does not see {wanted}, but {labels}")
            time.sleep(0.4)

    def picture(self, title):
        Phone.pictures += 1
        path = os.path.join(PICTURES, f"{Phone.pictures:02d}-{self.name}-{title}.png".replace(" ", "-"))
        with open(path, "wb") as file:
            file.write(self.adb("exec-out", "screencap -p").stdout)

    # Touching --------------------------------------------------------------------------------

    def tap(self, wanted, seconds=60):
        bounds = self.await_(wanted, seconds=seconds)
        # What still moves would be somewhere else by the time the finger arrives.
        for _ in range(5):
            before, bounds = bounds, self.await_(wanted, seconds=seconds)
            if bounds == before:
                break
        self.tap_at(bounds)

    def tap_at(self, bounds):
        self.tapped = self.tapped[-4:] + [middle(bounds)]
        complaint = self.sh(f"input tap {middle(bounds)} 2>&1")
        if complaint:
            print(f"    {self.name} could not be touched: {complaint}", flush=True)

    def hold(self, wanted):
        point = middle(self.await_(wanted))
        self.sh(f"input swipe {point} {point} 1500")

    def type(self, text):
        # Android drops keys that had to wait for ten seconds, so a slow phone gets them one by one.
        size = 1 if ANIMATIONS else 6
        for start_ in range(0, len(text), size):
            self.sh("input text '" + text[start_:start_ + size].replace(" ", "%s") + "'")

    def press(self, *keys):
        self.sh("input keycombination " + " ".join(f"KEYCODE_{key}" for key in keys))
        # What is selected or copied only counts once it has been drawn.
        time.sleep(2 if ANIMATIONS else 0.7)

    def write_to_name(self, name):
        """Opens the chat with somebody who is not here."""
        self.tap("Radar")
        self.await_("Write to a name")
        # On a low screen the field is behind the tabs at first.
        self.scroll_down()
        self.tap("Name")
        self.type(name)
        self.picture("name-of-somebody")
        self.tap("Start chat")

    def scroll_down(self):
        width, height = re.findall(r"(\d+)x(\d+)", self.sh("wm size"))[-1]
        x = int(width) // 2
        self.sh(f"input swipe {x} {int(height) * 3 // 5} {x} {int(height) // 5} 300")
        time.sleep(2)

    def write(self, text, length=0):
        """Types the text and sends it, pasted again and again until it has this [length]. Returns what was sent."""
        self.tap("Message…")
        time.sleep(1)
        self.type(text)
        self.await_(text, seconds=20)
        for _ in range(12):
            written = self.repeated(text)
            if len(written) >= length:
                break
            # A slow phone may miss one of these. Then there is less than twice as much.
            for key in "ACVV":
                self.press("CTRL_LEFT", key)
        else:
            labels = [label for label, _ in self.screen()]
            raise NotThere(f"{self.name} has only {len(written)} of {length} characters, but {labels}")
        self.tap("Send")
        return written

    def repeated(self, text):
        """The longest thing on the screen that is this text, once or several times."""
        several = re.compile(f"({re.escape(text)})+")
        return max((label for label, _ in self.screen() if several.fullmatch(label)), key=len, default="")

    def allow_until(self, wanted, seconds=90):
        """Android asks more than once, depending on its version."""
        until = time.time() + seconds
        while not self.find(wanted):
            if time.time() > until:
                raise NotThere(f"{self.name} never got to {wanted}")
            last = self.find(BACKGROUND)
            if last:
                self.picture("background")
            question = self.find(DENY if last and not self.runs_free else ALLOW)
            if question:
                self.tap_at(question)
                time.sleep(1.5)

    # The phone itself ------------------------------------------------------------------------

    def notification(self, text):
        """Whether one of the notifications that are there right now contains the text."""
        keys = [key for key in self.sh("cmd notification list").split() if f"|{PACKAGE}|" in key]
        return any(text in self.sh(f"cmd notification get '{key}'") for key in keys)

    def await_notification(self, text, seconds):
        self.wait(lambda: self.notification(text), seconds, f'was not told about "{text}"')

    def bluetooth(self):
        """What Android and AirMesh say about Bluetooth, like ("ON", "ON") or ("BLE_ON", "OFF")."""
        said = self.sh("dumpsys bluetooth_manager")
        found = re.search(r"\bstate: *(\w+)", said, re.IGNORECASE)
        believed = "OFF" if self.notification("Bluetooth is off") else "ON"
        return found[1] if found else f"nothing but: {' '.join(said.split())[:300]}", believed

    def await_service(self, seconds):
        self.wait(
            lambda: "isForeground=true" in self.sh(f"dumpsys activity services {PACKAGE}"),
            seconds, "does not run AirMesh in the background",
        )

    def await_boot(self, seconds=420):
        self.wait(
            lambda: self.sh("getprop sys.boot_completed; getprop init.svc.bootanim").split() in (["1"], ["1", "stopped"]),
            seconds, "does not start",
        )

    def install(self, apk):
        done = self.adb("install", "-r", apk, timeout=240)
        if b"Success" not in done.stdout:
            raise NotThere(done.stdout.decode() + done.stderr.decode())

    def version(self):
        return self.sh(f"dumpsys package {PACKAGE} | grep -m 1 versionName").split("=")[-1]

    def kill(self):
        """What Android does to an app when the memory gets short."""
        before = self.sh(f"pidof {PACKAGE}")
        self.sh(f"kill -9 {before}")
        return before

    def reboot(self, meanwhile=lambda: None):
        self.old_log, self.old_crash = self.log(), self.crash()
        self.adb("reboot")
        time.sleep(15)
        meanwhile()
        self.adb("wait-for-device", timeout=300)
        self.await_boot()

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

    def log(self):
        return self.sh("logcat -d -v time " + " ".join(TAGS) + " AndroidRuntime:E *:S")

    def touches(self):
        """What Android did with the last touches, to find out why one of them had no effect."""
        said = self.sh("dumpsys input")
        lines = said[said.find("Input Dispatcher State"):].splitlines()
        return f"      The last ones went to {', '.join(self.tapped)}\n" + "\n".join(f"      {line[:260]}" for line in lines[:110] if line.strip())

    def crash(self):
        return self.old_crash + self.sh(f"logcat -b crash -d | grep -A 20 '{PACKAGE}'")


def middle(bounds):
    left, top, right, bottom = bounds
    return f"{(left + right) // 2} {(top + bottom) // 2}"


def seconds_on_air(phone, since, does="Accepting LE Scan request"):
    """
    How long a phone still answered to others after that moment, as its virtual radio has written down.
    With "Sending LE Scan request" it is about how long it has still looked for others itself.

    A real radio loses its power together with Bluetooth. The virtual one goes on for as long as
    nobody tells it to stop, and Android 17 never does. The others call the phone in vain then.
    """
    begin = time.strftime("%m-%d %H:%M:%S", time.localtime(since))
    answer = re.compile(rf"netsim \w (\d\d-\d\d [\d:]{{8}}).* - \[{phones.index(phone)}\] {does}")
    seconds = set()
    for name in glob.glob(f"{tempfile.gettempdir()}/**/*netsim*/**/*.log", recursive=True):
        with open(name, errors="replace") as file:
            seconds |= {found[1] for found in map(answer.match, file) if found and found[1] >= begin}
    return len(seconds)


def seconds_until(action):
    begin = time.time()
    action()
    return f"{time.time() - begin:.1f} s"


def step(title, vital=False):
    """Runs a step, whatever happened to the ones before it, unless one of them was [vital]."""
    def run(action):
        print(f"\n--- {title}", flush=True)
        begin = time.time()
        try:
            note = action() or ""
            results.append((True, title, time.time() - begin, note))
            print(f"    done in {time.time() - begin:.1f} s. {note}", flush=True)
        except Exception as error:
            results.append((False, title, time.time() - begin, str(error)))
            print(f"    FAILED after {time.time() - begin:.1f} s: {error}", flush=True)
            for phone in phones:
                phone.picture("failed")
                android, app = phone.bluetooth()
                print(f"    Bluetooth of {phone.name}: Android says {android}, AirMesh says {app}")
                print(f"    --- Touches of {phone.name}\n{phone.touches()}", flush=True)
            if vital:
                finish()
    return run


def finish():
    for phone in phones:
        print(f"\n=== Log of {phone.name}\n{phone.old_log}\n{phone.log()}")
        print(f"Keys that Android dropped: {phone.sh('logcat -d -s InputDispatcher | grep -ci stale')}")
        print(f"Scans that Android refused: {phone.sh('logcat -d | grep -c "scanning too [f]requently"')}")
    print("\n=== Result")
    for good, title, seconds, note in results:
        print(f"{'ok    ' if good else 'FAILED'} {title} ({seconds:.0f} s) {note if good else ''}")
    sys.exit(0 if all(result[0] for result in results) else 1)


# How every test begins ---------------------------------------------------------------------------


def start():
    os.makedirs(PICTURES, exist_ok=True)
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
        if RENDERER:
            phone.sh(f"setprop debug.hwui.renderer {RENDERER}")
        phone.picture("started")
    return ", ".join(f"{phone.name} has Android {phone.sh('getprop ro.build.version.release')}" for phone in phones)


def install():
    for phone in phones:
        phone.install(APK)


def first_minute():
    for phone in phones:
        print("   ", phone.name, " ".join(phone.sh(f"am start -W -n {PACKAGE}/.MainActivity").split()))
    for phone in phones:
        phone.await_("Your name", seconds=90)
        # During the intro a tap only skips ahead.
        time.sleep(5)
        phone.tap("Your name")
        phone.type(phone.name)
        phone.await_(phone.name, seconds=20)
        phone.picture("name")
        phone.tap("Strike the coin")
        phone.tap("Allow and take off")
        phone.await_(ALLOW)
        phone.picture("question")
        phone.allow_until("Open the radar")
        if (PACKAGE in phone.sh("dumpsys deviceidle whitelist")) != phone.runs_free:
            raise NotThere(f"Android did not hear the last answer of {phone.name}")


def no_crash():
    crashes = [phone.crash() for phone in phones]
    if any(crashes):
        raise NotThere("Something crashed: " + "\n".join(crashes))
