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
# After so many seconds without an answer the animations of all phones stand still until the screen has been read.
BUSY = 20
# And so long between two questions from then on: a question is work for a phone as well.
REST = 4
# How far down a page without tabs goes, as a share of the height: only the keys of Android lie below it.
PAGE = 0.95
RENDERER = os.environ.get("RENDERER", "")
TAGS = [f"AirMesh{part}:V" for part in (
    "", "Radio", "Host", "Client", "Advertiser", "Scanner", "Service", "Messenger", "Alerts", "Agents", "Model", "Models",
)]
# Up to Android 11 the question is about the location, with an answer of its own.
ALLOW = re.compile("allow|allow only while using the app|while using the app|yes", re.IGNORECASE)
DENY = re.compile("deny|no", re.IGNORECASE)
# What Android says about parts of itself when the computer is too slow for the emulators.
HANGS = re.compile("(?!AirMesh).+ isn't responding")
# What Android says in front of one of its own apps that nobody has brought up to date.
OLD = re.compile("built for an older version of Android")
# The last question, in the words of new and of old Androids.
BACKGROUND = re.compile(r"Let app always run in background\?|Ignore battery optimizations\?")
# Short, because a slow phone gets it letter by letter, and just good enough for AirMesh.
PASSWORD = "olive57sail"
# The card with the public key of its owner, for those who cannot see it.
KEY = re.compile(r"Public key, .+: (\d{4}(?: \d{4}){4})")
KEY_FIELD = "Public key, 20 digits"
# What the button for a language says, the word for the settings in that language and how it counts phones.
LANGUAGES = {
    "el": ("Ελληνικά", "Ρυθμίσεις", "κινητό σε εμβέλεια"),
    "grc": ("Ἀρχαία", "Διάταξις", "Δέλτοι πλησίον"),
    "en": ("English", "Settings", "phone in reach"),
}

phones = []
results = []


class NotThere(Exception):
    pass


def among(found, wanted):
    """The last thing with this label in what a screen showed, which is the one furthest down."""
    matches = [
        bounds for label, bounds in found
        if (wanted.fullmatch(label) if isinstance(wanted, re.Pattern) else label == wanted)
    ]
    return matches[-1] if matches else None


class Phone:
    pictures = 0
    # What a restart would wipe out.
    old_log = old_crash = ""
    # What can be switched on the screen as it was read last, and whether it is on.
    switches = {}
    # What everything on that screen lies in, from the outside in, as Android describes it.
    lies_in = {}
    # Seconds that went by with the tool that reads the screen getting no answer.
    silent = 0.0
    # How often it was said what keeps a phone busy. The first times say it all.
    told = 0

    def __init__(self, serial, name, runs_free=True):
        """[runs_free] is the answer to the question whether the app may always run in the background."""
        self.serial, self.name, self.runs_free = serial, name, runs_free
        # The public key as soon as there is one, without the spaces.
        self.key = ""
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
        the animations often needs longer, so the tool may have to ask again and again. On a very slow
        one it could ask forever: what draws without a break never gets to the question. Then the
        animations stand still until there is an answer, as they do for whoever has switched them off.

        Those of all phones do: they share one computer, and a phone that nobody looks at draws as
        much as the one that is asked. And the questions come more slowly from then on, because every
        one of them makes all apps of a phone describe themselves, which keeps it from answering too.
        """
        since = time.time()
        still = False
        try:
            while True:
                begin = time.time()
                found = self.look()
                if found is not None:
                    return found
                if time.time() > since + patience:
                    self.silent += time.time() - begin
                    if still:
                        self.busy("although all animations stand still")
                    return []
                if ANIMATIONS and not still and time.time() > since + BUSY:
                    print(f"    {self.name} is too busy drawing to answer, so all animations have to wait", flush=True)
                    self.busy("while everything moves")
                    for phone in phones:
                        phone.animate(False)
                    still = True
                if still:
                    time.sleep(REST)
                self.silent += time.time() - begin
        finally:
            if still:
                for phone in phones:
                    phone.animate(True)

    def animate(self, moves):
        """Switches the animations of Android on or off. AirMesh looks at that every 20 seconds."""
        self.sh(f"settings put global animator_duration_scale {int(moves)}")

    def busy(self, when):
        """Says what a phone that does not answer is busy with, for whoever has to find out why."""
        if Phone.told >= 6:
            return
        Phone.told += 1
        drew = self.speed(PACKAGE, lambda: time.sleep(4))
        # Twice, because the first time is about everything since the phone started.
        threads = self.sh("top -H -b -n 2 -d 2 -m 8", timeout=30).split("\n\n")[-1].splitlines()[-9:]
        print(f"    What {self.name} is busy with {when}: AirMesh drew {drew} in four seconds, and these work the most:", flush=True)
        for thread in threads:
            print(f"      {' '.join(thread.split())[:150]}", flush=True)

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
        switches = {}
        lies_in = {}

        def collect(node, around, switch, path=()):
            bounds = [int(number) for number in re.findall(r"-?\d+", node.get("bounds"))]
            # The tool of Android 13 cuts off the end of the screen, and what lies in there
            # completely loses its place. The upper part of what it belongs to is still there.
            if not any(bounds):
                bounds = around
            # A row that switches something says so itself, and what it switches is said by what lies in it.
            if node.get("checkable") == "true":
                switch = node.get("checked") == "true"
            kind = (node.get("class") or "?").split(".")[-1]
            path += (kind + "".join(f" {said}" for said in ("checkable", "checked", "clickable", "selected") if node.get(said) == "true"),)
            for label in (node.get("text"), node.get("content-desc")):
                if label:
                    found.append((label, bounds))
                    lies_in[label] = path
                    if switch is not None:
                        switches[label] = switch
            for child in node:
                collect(child, bounds, switch, path)

        for node in hierarchy:
            collect(node, [0, 0, 0, 0], None)
        self.switches, self.lies_in = switches, lies_in
        for label, _ in found:
            if HANGS.fullmatch(label):
                print(f"    {self.name} says that {label}", flush=True)
                self.tap_at(dict(found)["Wait"])
        return found

    def labels(self):
        return [label for label, _ in self.screen()]

    def find(self, wanted):
        """The last thing on the screen with this label, which is the one furthest down."""
        return among(self.screen(), wanted)

    def switched(self, wanted):
        """Whether the switch with this label is on. None when the screen has no such switch."""
        self.screen()
        for label, on in self.switches.items():
            if wanted.fullmatch(label) if isinstance(wanted, re.Pattern) else label == wanted:
                return on
        return None

    def around(self, wanted):
        """What the thing with this label lies in on the screen as it was read last, for whoever has to find out why it was not understood."""
        return [
            " > ".join(path[-4:]) for label, path in self.lies_in.items()
            if (wanted.fullmatch(label) if isinstance(wanted, re.Pattern) else label == wanted)
        ]

    def await_(self, *wanted, seconds=60):
        """Where the first one of these appears. The time without an answer does not count, up to a limit."""
        begin, silent = time.time(), self.silent
        while True:
            for one in wanted:
                bounds = self.find(one)
                if bounds:
                    return bounds
            if time.time() - begin - min(self.silent - silent, 3 * seconds) > seconds:
                # What is there now counts as well: a phone that did not answer all that time may show it for long.
                found = self.screen()
                for one in wanted:
                    bounds = among(found, one)
                    if bounds:
                        return bounds
                labels = [label for label, _ in found]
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
            # An apostrophe would end what the shell of the phone takes for one word.
            self.sh("input text '" + text[start_:start_ + size].replace(" ", "%s").replace("'", "'\\''") + "'")

    def press(self, *keys):
        self.sh("input keycombination " + " ".join(f"KEYCODE_{key}" for key in keys))
        # What is selected or copied only counts once it has been drawn.
        time.sleep(2 if ANIMATIONS else 0.7)

    def back(self):
        self.sh("input keyevent KEYCODE_BACK; sleep 1")

    def leave_chat(self):
        """Back to the tabs. When there is a keyboard, it goes first."""
        for _ in range(12):
            if self.find("Settings"):
                return
            self.back()
        # Not for ever: from the home screen of the phone there is no way back to them.
        raise NotThere(f"{self.name} does not get back to its tabs, but shows {self.labels()}")

    def fill(self, field, text, secret=False, erase=0):
        """
        Types into a field. One with something in it does not show its label any more, so it is found by
        its content. Then [erase] says how many characters have to go first.
        """
        shown = hidden(text) if secret else text
        self.tap(field)
        if erase:
            self.erase(erase)
        before = self.labels().count(shown)
        self.type(text)
        self.wait(lambda: self.labels().count(shown) > before, 30, f'does not have "{text}" in the field "{field}"')

    def erase(self, count):
        """Empties the field that has just been tapped. It has this many characters."""
        # The finger has put the cursor into the text, and a field only knows that once it has been
        # drawn again. A key that comes sooner is answered from where the cursor was before, which is
        # the end, and from there the way to the end is no move at all.
        time.sleep(1)
        self.sh("input keyevent KEYCODE_MOVE_END")
        time.sleep(1)
        # Whatever is behind the cursor all the same goes as well.
        self.sh("input keyevent" + " KEYCODE_DEL" * count + " KEYCODE_FORWARD_DEL" * count)

    def scroll_to(self, wanted, back=False, swipes=10, low=0.84):
        """
        Down to something on a page that is higher than the screen, or [back] up to it. It has to end
        above [low], a share of the height: the tabs cover what lies further down. A page without tabs
        can show its end lower than that, and cannot be moved any further then: there [low] is [PAGE].
        """
        width, height = (int(side) for side in re.findall(r"(\d+)x(\d+)", self.sh("wm size"))[-1])
        for _ in range(swipes):
            place = self.find(wanted)
            # On the way back, the upper end is where things come in.
            if place and place[3] < height * low and (not back or place[1] > height * 0.12):
                return
            if back:
                self.sh(f"input swipe {width // 2} {height * 2 // 5} {width // 2} {height * 3 // 4} 400")
            else:
                self.sh(f"input swipe {width // 2} {height * 3 // 5} {width // 2} {height // 4} 400")
            time.sleep(2)
        raise NotThere(f"{self.name} does not get {'up' if back else 'down'} to {wanted}, only to {self.labels()}")

    def keyboard(self):
        """Whether a keyboard is on the screen."""
        return "mInputShown=true" in self.sh("dumpsys input_method")

    def hide_keyboard(self):
        """
        Makes room for what the keyboard covers, the way people do it: by going back. Without a
        keyboard the same key would close the page.
        """
        if self.keyboard():
            self.back()
            self.wait(lambda: not self.keyboard(), 15, "still has its keyboard after going back")

    # Accounts --------------------------------------------------------------------------------

    def sign_up(self, name=None, password=PASSWORD):
        """Fills in the form for a new account."""
        self.await_("I am new here", seconds=90)
        # During the intro a tap only skips ahead.
        time.sleep(5)
        self.picture("welcome")
        self.tap("I am new here")
        self.await_("Your name and password")
        time.sleep(2)
        self.fill("Your name", name or self.name)
        self.choose_password(password)

    def choose_password(self, password=PASSWORD):
        self.fill("Password", password, secret=True)
        self.fill("Password once more", password, secret=True)
        self.picture("name")
        self.tap("Forge my key")

    def allow(self, until="Take off"):
        """Says yes to everything that Android asks for, or almost everything."""
        self.tap("Allow and take off")
        self.await_(ALLOW)
        self.picture("question")
        self.allow_until(until)
        if (PACKAGE in self.sh("dumpsys deviceidle whitelist")) != self.runs_free:
            raise NotThere(f"Android did not hear the last answer of {self.name}")

    def take_off(self):
        """From the new public key into the app."""
        self.await_("Take off", seconds=90)
        # The digits are struck into the card one after the other.
        time.sleep(5)
        self.picture("key")
        self.key = self.read_key()
        self.tap("Take off")
        self.await_("Chats")

    def read_key(self):
        self.await_(KEY)
        return next(match[1] for match in map(KEY.fullmatch, self.labels()) if match).replace(" ", "")

    def log_out(self):
        self.tap("Settings")
        self.scroll_to("Log out")
        self.tap("Log out")
        self.await_("Log out?")
        time.sleep(1)
        self.picture("log-out")
        self.tap("Log out")
        self.await_("On this phone")
        time.sleep(2)

    def log_in(self, password=PASSWORD):
        """On the page that asks for the password of somebody."""
        self.fill("Password", password, secret=True)
        self.tap("Log in")

    # Messages --------------------------------------------------------------------------------

    def type_key(self, key):
        self.tap(KEY_FIELD)
        self.erase(len(key))
        self.type(key)

    def write_to(self, key, name=""):
        """Opens the chat with somebody whose public key one has, from the list of chats."""
        self.tap(re.compile("Enter a public key|New chat"))
        self.enter_key(key, name)

    def enter_key(self, key, name=""):
        """Opens the chat from the sheet that asks for a public key. It wants a [name] when nobody knows whose key it is."""
        self.type_key(key)
        if name:
            self.await_("Open! Nobody with this key has been near yet.", seconds=30)
            self.fill("Name of this person", name)
            self.picture("open")
            self.tap("Start chat")
        self.await_("Message…", seconds=30)
        time.sleep(1)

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
            raise NotThere(f"{self.name} has only {len(written)} of {length} characters, but {self.labels()}")
        self.tap("Send")
        return written

    def repeated(self, text):
        """The longest thing on the screen that is this text, once or several times."""
        several = re.compile(f"({re.escape(text)})+")
        return max(filter(several.fullmatch, self.labels()), key=len, default="")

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

    def runs_service(self):
        return "isForeground=true" in self.sh(f"dumpsys activity services {PACKAGE}")

    def await_service(self, seconds):
        self.wait(self.runs_service, seconds, "does not run AirMesh in the background")

    def await_boot(self, seconds=420):
        self.wait(
            lambda: self.sh("getprop sys.boot_completed; getprop init.svc.bootanim").split() in (["1"], ["1", "stopped"]),
            seconds, "does not start",
        )

    def install(self, apk):
        done = self.adb("install", "-r", apk, timeout=240)
        if b"Success" not in done.stdout:
            raise NotThere(done.stdout.decode() + done.stderr.decode())

    def open(self):
        return " ".join(self.sh(f"am start -W -n {PACKAGE}/.MainActivity").split())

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


def hidden(password):
    """What is to be seen of a password."""
    return "✦" * len(password)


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


# Agents ------------------------------------------------------------------------------------------

# What the phones call the file of the model, and what the model says it is called.
MODEL_FILE = "smollm2-135m.gguf"
MODEL_NAME = "SmolLM2 135M Instruct"


def saying(text):
    """Something that says this, alone or among other things: a row that can be tapped is read out as one."""
    return re.compile(f".*{re.escape(text)}.*", re.DOTALL)


def thoughts(phone):
    """What the model of a phone was asked for, as the app has noted it. What it answered is in no log."""
    return re.findall(r"AirMeshModel.*: (\w+) took \d+ ms", phone.log())


def brings_model(phone):
    """The file lies where downloads end up, and the user picks it there. MODEL is that file on this computer."""
    pushed = phone.adb("push", os.environ["MODEL"], f"/sdcard/Download/{MODEL_FILE}", timeout=300)
    if pushed.returncode != 0:
        raise NotThere(f"{phone.name} did not take the file: {pushed.stdout.decode()} {pushed.stderr.decode()}")
    phone.tap("Agents")
    phone.await_("No model yet")
    time.sleep(2)
    phone.picture("agents")
    if phone.find("New task"):
        raise NotThere("A task is offered although there is nobody who could do it")
    phone.scroll_to("Add a model file")
    phone.tap("Add a model file")
    phone.await_("Models in this phone")
    phone.await_("Nothing here yet")
    time.sleep(2)
    phone.tap("Add a model file")
    try:
        phone.tap(MODEL_FILE, seconds=40)
    except NotThere as lost:
        # The picker of this Android did not start where it was asked to.
        print(f"    {lost}", flush=True)
        phone.picture("picker")
        phone.tap(re.compile("Show roots|Open navigation drawer"))
        phone.tap("Downloads")
        phone.tap(MODEL_FILE)
    note = seconds_until(lambda: phone.await_(saying("Chosen"), seconds=180))
    time.sleep(1)
    phone.picture("model")
    phone.back()
    phone.await_(MODEL_NAME)
    phone.await_("Resting")
    return note


def gives_task(phone, text, before=lambda: None):
    """Writes a task into the sheet for it and sends it off. [before] changes what the sheet suggests."""
    phone.scroll_to("New task", back=True)
    phone.tap("New task")
    phone.await_("Who works on it")
    time.sleep(2)
    phone.fill("What should the mesh do?", text)
    if not phone.keyboard():
        raise NotThere(f"{phone.name} has no keyboard to write with")
    phone.hide_keyboard()
    # Going back is for the keyboard alone. The sheet stays, and so does what was written.
    if not phone.find(text) or not phone.find("Who works on it"):
        raise NotThere(f"Going back with the keyboard up took the task away that was being written: {phone.labels()}")
    before()
    phone.tap("Start")
    phone.await_("Task")


# The owner of a phone and its agent ----------------------------------------------------------------

# How a task can end, in the words of its page.
OVER = re.compile("Done|Came to nothing|Cancelled")
REFUSE = re.compile("Don.t allow|Deny", re.IGNORECASE)


def row(tool):
    """The line of a tool on a sheet: its name, alone or with what it is asked for example."""
    return re.compile(f"{re.escape(tool)}(?![\\w ]).*", re.DOTALL)


class Owner:
    """What the owner of a phone does with the agent on it, and what happens to that phone from outside."""

    def __init__(self, phone):
        self.phone = phone

    def rows(self, uri, projection=""):
        """What a part of Android keeps, as the lines that it prints."""
        said = self.phone.sh(f"content query --uri {uri}" + (f" --projection {projection}" if projection else ""))
        return [line for line in said.splitlines() if line.startswith("Row:")]

    def console(self, *command):
        """Something that happens to the phone from outside, which only the emulator can play."""
        done = self.phone.adb("emu", *command)
        said = (done.stdout.decode(errors="replace") + done.stderr.decode(errors="replace")).strip()
        print(f"    emu {' '.join(command)}: {said or 'nothing said'}", flush=True)
        return "KO" not in said and done.returncode == 0

    def granted(self, permission):
        """Whether Android lets the app do this, as Android says it."""
        said = self.phone.sh(f"dumpsys package {PACKAGE}")
        found = re.findall(rf"android\.permission\.{permission}: granted=(\w+)", said)
        return bool(found) and found[-1] == "true"

    def knows(self, name, number, birthday=""):
        """Somebody in the contacts of the phone, with a number and perhaps a birthday. Returns what the contacts say then."""
        self.phone.sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:")
        people = self.rows("content://com.android.contacts/raw_contacts", "_id")
        if people:
            person = max(int(found[1]) for found in (re.search(r"_id=(\d+)", line) for line in people) if found)
            data = "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:%d --bind mimetype:s:vnd.android.cursor.item/%s --bind data1:s:%s"
            self.phone.sh(data % (person, "name", name))
            self.phone.sh(data % (person, "phone_v2", number) + " --bind data2:i:2")
            if birthday:
                self.phone.sh(data % (person, "contact_event", birthday) + " --bind data2:i:3")
        return self.rows("content://com.android.contacts/data", "mimetype:data1")

    def calendar(self):
        """A calendar that belongs to no account. Returns its number, or None where Android keeps none."""
        self.phone.sh(
            "content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=daphne&account_type=LOCAL'"
            " --bind account_name:s:daphne --bind account_type:s:LOCAL --bind name:s:Mine --bind calendar_displayName:s:Mine"
            " --bind calendar_color:i:-14575885 --bind calendar_access_level:i:700 --bind ownerAccount:s:daphne --bind visible:i:1 --bind sync_events:i:1"
        )
        calendars = self.rows("content://com.android.calendar/calendars", "_id")
        return re.search(r"_id=(\d+)", calendars[-1])[1] if calendars else None

    def to_the_agents(self):
        # What went wrong before may have left another app in front.
        if self.front() != PACKAGE:
            self.comes_back()
        self.phone.leave_chat()
        self.phone.tap("Agents")
        time.sleep(1)

    def to_the_tools(self, kind):
        """Opens the sheet of one kind of tools, from wherever the page of the agents is."""
        self.to_the_agents()
        try:
            self.phone.scroll_to(saying(kind), swipes=5)
        except NotThere:
            self.phone.scroll_to(saying(kind), back=True)
        time.sleep(1)
        self.phone.tap(saying(kind))

    def switch_on(self, tool, seconds=30):
        """Waits for the switch of a tool to be on. The sheet is longer than the screen, so its row may have to be looked for."""
        phone = self.phone
        if phone.switched(row(tool)) is None:
            try:
                phone.scroll_to(row(tool), swipes=4, low=PAGE)
            except NotThere:
                phone.scroll_to(row(tool), back=True, swipes=6, low=PAGE)
        phone.wait(lambda: phone.switched(row(tool)), seconds, f"does not have {tool} switched on: {phone.switches}")

    def answered(self):
        """What the page of a task says that came of it, while its beginning is on the screen."""
        labels = self.phone.labels()
        if "Answer" not in labels:
            return ""
        end = labels.index("What it did") if "What it did" in labels else len(labels)
        return " ".join(" ".join(label.split()) for label in labels[labels.index("Answer") + 1:end] if label != "Copy")

    def ask(self, question, seconds=300):
        """Gives the agent a task, and returns what it answered and what its model was asked for it."""
        phone = self.phone
        self.to_the_agents()
        before = len(thoughts(phone))
        gives_task(phone, question)
        took = seconds_until(lambda: phone.await_(OVER, seconds=seconds))
        time.sleep(1)
        if not phone.find("Done"):
            raise NotThere(f"The task came to nothing: {phone.labels()}")
        phone.await_("Answer")
        answer = self.answered()
        asked = thoughts(phone)[before:]
        print(f"    {question!r} took {took}{', with the model asked for ' + str(asked) if asked else ', and no model was asked'}: {answer!r}", flush=True)
        return answer, asked

    def sure(self, question, *parts, either=()):
        """
        Asks something that a tool of the phone is sure about. The answer has to say all of [parts] and one of
        [either], and it has to be the tool's own: no model is asked for it, so it is the same on every phone.
        """
        answer, asked = self.ask(question)
        low = answer.lower()
        missing = [part for part in parts if part.lower() not in low]
        if missing or (either and not any(part.lower() in low for part in either)):
            raise NotThere(f"{question!r} was not answered with {missing or either}, but with {answer!r}")
        if asked:
            raise NotThere(f"The model was asked for {asked} about {question!r}, which a tool of the phone knows by itself")
        return answer

    def front(self):
        """The app whose page is in front, as Android says it."""
        said = self.phone.sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")
        found = re.search(r"mCurrentFocus=Window\{\S+ \S+ ([\w.]+)/", said) or re.search(r"mFocusedApp=.*? ([\w.]+)/", said)
        return found[1] if found else " ".join(said.split())[:200]

    def offered(self, title):
        """Where the button is that the agent has made ready and that says this, or None. It lies under what the answer says."""
        found = self.phone.screen()
        panel = among(found, "Ready for you")
        if not panel:
            return None
        wanted = saying(title)
        below = [bounds for label, bounds in found if bounds[1] >= panel[3] and wanted.fullmatch(label)]
        return below[0] if below else None

    def takes(self, title, seconds=40):
        """
        Taps a button that the agent has made ready, and returns the app that came to the front and what it shows.
        The page of the task is higher than the screen, so the button may have to be looked for.
        """
        phone = self.phone
        width, height = (int(side) for side in re.findall(r"(\d+)x(\d+)", phone.sh("wm size"))[-1])
        for _ in range(8):
            place = self.offered(title)
            if place and place[3] < height * PAGE:
                break
            phone.sh(f"input swipe {width // 2} {height * 3 // 5} {width // 2} {height // 4} 400")
            time.sleep(2)
        else:
            raise NotThere(f"{phone.name} has no button for {title!r} under the answer: {phone.labels()}")
        if self.front() != PACKAGE:
            raise NotThere(f"{self.front()} is in front before anybody has tapped the button for {title!r}")
        phone.picture("ready")
        phone.tap_at(place)
        phone.wait(lambda: self.front() != PACKAGE, seconds, f"tapped the button for {title!r}, and nothing came to the front: {phone.labels()}")
        time.sleep(4)
        # An app of Android itself that was made for an older one says so first, and shows what it was given behind that.
        for _ in range(2):
            found = phone.screen()
            ok = among(found, "OK")
            if not ok or not any(OLD.search(label) for label, _ in found):
                break
            print(f"    {self.front()} says first that it was made for an older Android", flush=True)
            phone.tap_at(ok)
            time.sleep(3)
        return self.front(), phone.labels()

    def handed(self, action):
        """What Android says it was asked to start for this action, the last time: its own line about it, or nothing."""
        said = self.phone.sh(f"logcat -d -s ActivityTaskManager:I | grep -F 'START u0' | grep -F 'act={action}' | tail -n 1")
        return " ".join(said.split(": ", 1)[-1].split())[:300]

    def broke(self, package):
        """
        How often an app of the phone that is not ours has ended on being opened, and how it said so the last time.
        Android writes that down when it has taken what it was handed, found the app for it, and the app has no such page.
        """
        said = self.phone.sh(f"logcat -d -s AndroidRuntime:E | grep -F 'Unable to instantiate activity ComponentInfo{{{package}/'").splitlines()
        return len(said), " ".join(said[-1].split(": ", 1)[-1].split())[:300] if said else ""

    def comes_back(self):
        """Back to AirMesh from whatever a button has opened, the way its owner would go."""
        for _ in range(4):
            if self.front() == PACKAGE:
                break
            self.phone.back()
            time.sleep(1)
        else:
            # Some apps open as something of their own, and going back from there ends on the home screen.
            self.phone.sh(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {PACKAGE}/.MainActivity")
            self.phone.wait(lambda: self.front() == PACKAGE, 30, f"does not come back to AirMesh, but stays with {self.front()}")
        time.sleep(2)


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
        # Less pixels. Without a graphics card every one of them costs time. The workflow gives the
        # emulators a screen of this size, so that nothing has to be enlarged either.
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
        # A hole for the camera makes the bar at the top higher, and it does not shrink with the screen.
        hole = re.search(r"DisplayCutout\{insets=Rect\(([^)]*)\)", phone.sh("dumpsys display"))
        print(f"    The screen of {phone.name}: {', '.join(phone.sh('wm size; wm density').splitlines())},"
              f" {'cut out of its edges: ' + hole[1] if hole else 'nothing is cut out of it'}", flush=True)
        # An emulator that was too slow to say so at its start gives every app 16 MB and no more.
        print(f"    Memory for an app of {phone.name}: {phone.sh('getprop dalvik.vm.heapgrowthlimit') or 'no limit'}"
              f" of {phone.sh('getprop dalvik.vm.heapsize') or 'nothing'}", flush=True)
    return ", ".join(f"{phone.name} has Android {phone.sh('getprop ro.build.version.release')}" for phone in phones)


def install():
    for phone in phones:
        phone.install(APK)


def first_minute(*who):
    """Everybody gets an account, or only these."""
    for phone in who or phones:
        print("   ", phone.name, phone.open())
        phone.sign_up()
        phone.allow()
        phone.take_off()
        phone.await_("Nothing has flown in yet")
    return ", ".join(f"{phone.name} is {phone.key}" for phone in who or phones)


def every_language(phone, in_company=False):
    """The app changes its language at once, and in the end it speaks English again."""
    phone.tap("Settings")
    phone.scroll_to(LANGUAGES["grc"][0])
    for tag, (language, settings, reach) in LANGUAGES.items():
        phone.tap(language)
        phone.await_(settings)
        if in_company:
            phone.await_notification(reach, 20)
        # A curtain falls in between.
        time.sleep(4)
        phone.picture(f"speaks-{tag}")


def no_crash():
    crashes = [phone.crash() for phone in phones]
    if any(crashes):
        raise NotThere("Something crashed: " + "\n".join(crashes))
