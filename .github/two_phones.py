#!/usr/bin/env python3
"""
Two emulators share a room, with Bluetooth between them. This installs AirMesh on both, uses it
the way two people do and checks that every message arrives.
"""
import re
import time

from phones import (
    PACKAGE, PAGE, PASSWORD, NotThere, Phone, every_language, finish, first_minute, hidden, install, no_crash, phones,
    seconds_on_air, seconds_until, start, step,
)

IN_REACH = re.compile(r"\d+ phones? in reach")
AWAY = re.compile("Last seen .+")
REPLY = re.compile("reply", re.IGNORECASE)

ariadne = Phone("emulator-5554", "Ariadne")
# This one has a harder life: it is killed and restarted, without the right to always run.
nikos = Phone("emulator-5556", "Nikos", runs_free=False)

step("Both phones start", vital=True)(start)
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(lambda: first_minute(nikos))


# With the password of Nikos it would be his account, and welcome on a second phone. Somebody else
# who likes the name comes with another password. It differs in length, which tells the two fields apart
# while they are filled in again.
GUESS = "amber41cliffs"


@step("Nobody can take the name of somebody who is near", vital=True)
def _():
    print("   ", ariadne.name, ariadne.open())
    ariadne.sign_up(name="nikos", password=GUESS)
    ariadne.allow(until=re.compile("Somebody near you is already called nikos.+"))
    ariadne.picture("taken")
    ariadne.fill("nikos", "Ariadne", erase=5)
    for _ in range(2):
        ariadne.fill(hidden(GUESS), PASSWORD, secret=True, erase=len(GUESS))
    ariadne.picture("name-again")
    ariadne.tap("Forge my key")
    ariadne.take_off()
    if ariadne.key == nikos.key:
        raise NotThere(f"Both have the key {nikos.key}")
    return f"Nikos is {nikos.key} and Ariadne is {ariadne.key}"


@step("They find each other")
def _():
    for phone in phones:
        phone.await_(IN_REACH, seconds=120)
    for phone in phones:
        phone.picture("found")


@step("Nobody can write without the public key")
def _():
    ariadne.tap("Radar")
    ariadne.await_("Right next to you")
    ariadne.await_("Public key needed")
    ariadne.picture("radar")
    ariadne.tap("Right next to you")
    ariadne.await_("Public key of Nikos")
    wrong = nikos.key[:-1] + str((int(nikos.key[-1]) + 1) % 10)
    for key, answer in (wrong, "One of the digits is wrong."), (ariadne.key, "This is your own key."):
        ariadne.type_key(key)
        ariadne.await_(answer, seconds=30)
        ariadne.picture("wrong-key")
    ariadne.enter_key(nikos.key)
    ariadne.picture("right-key")


@step("The first message is delivered")
def _():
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


@step("The key that came along with the message is the right one")
def _():
    nikos.tap("Ariadne")
    if nikos.read_key() != ariadne.key:
        raise NotThere(f"Nikos has got {nikos.read_key()} instead of {ariadne.key}")
    time.sleep(2)
    nikos.picture("compare")
    nikos.tap("It is the same")
    nikos.await_("You got this key from its owner, so nobody else can be behind the name.")
    nikos.back()
    nikos.await_("Message…")


@step("A long text arrives in one piece")
def _():
    text = "Long words travel in many pieces, 1234567890."
    written = nikos.write(text, length=1000)
    note = seconds_until(lambda: ariadne.await_(written, seconds=120))
    ariadne.picture("long")
    return f"{len(written)} characters took {note}"


@step("A message reaches an app in the background")
def _():
    nikos.sh("input keyevent KEYCODE_HOME")
    time.sleep(3)
    ariadne.write("Are you asleep?")
    note = seconds_until(lambda: nikos.await_notification("Are you asleep?", 60))
    nikos.picture("heads-up")
    nikos.sh("cmd statusbar expand-notifications")
    nikos.await_("Are you asleep?")
    nikos.picture("notification")
    return f"The notification took {note}"


@step("It is answered from the notification")
def _():
    nikos.tap(REPLY)
    time.sleep(2)
    nikos.type("Not any more")
    nikos.picture("reply")
    # There is a button, too. But as long as something moves next to it, nobody can tell where it is.
    nikos.sh("input keyevent KEYCODE_ENTER")
    note = seconds_until(lambda: ariadne.await_("Not any more"))
    ariadne.await_("Read")
    nikos.sh("cmd statusbar collapse")
    return f"The answer took {note}"


@step("Bluetooth goes off and on again")
def _():
    begin = time.time()
    nikos.sh("svc bluetooth disable")
    try:
        time.sleep(6)
        ariadne.write("Written during the silence")
        time.sleep(5)
        if nikos.notification("Written during the silence"):
            raise NotThere("Bluetooth was not off")
        ariadne.picture("waiting")
        print(f"    The radio of {nikos.name} was on the air for {seconds_on_air(nikos, begin)} s after that")
    finally:
        nikos.sh("svc bluetooth enable")
    note = seconds_until(lambda: nikos.await_notification("Written during the silence", 120))
    return f"It arrived {note} after Bluetooth was back"


# With Bluetooth off the radio of most real phones stays awake to look for beacons. An app that does not
# stop by itself could then still be seen by everybody around.
@step("Bluetooth goes off, but the radio stays awake")
def _():
    nikos.sh("settings put global ble_scan_always_enabled 1")
    print(f"    Android answers: {nikos.sh('cmd bluetooth_manager enableBle 2>&1 | head -n 3')}")
    nikos.sh("svc bluetooth disable")
    try:
        time.sleep(4)
        begin = time.time()
        time.sleep(12)
        state, _ = nikos.bluetooth()
        heard = seconds_on_air(nikos, begin)
        looked = seconds_on_air(nikos, begin, "Sending LE Scan request")
    finally:
        nikos.sh("cmd bluetooth_manager disableBle; svc bluetooth enable")
    ariadne.write("Written after a light sleep")
    note = seconds_until(lambda: nikos.await_notification("Written after a light sleep", 60))
    found = f"Android said {state}, it was heard for {heard} s and looked for others for {looked} s"
    # Not every Android can be told to stay awake
    if state == "BLE_ON" and (heard or looked):
        raise NotThere(found)
    return f"{found}. The message took {note}"


# Everything is over when the app hears of it.
@step("Bluetooth goes off and is on again at once")
def _():
    nikos.sh("svc bluetooth disable; svc bluetooth enable")
    ariadne.write("Written after a blink")
    note = seconds_until(lambda: nikos.await_notification("Written after a blink", 60))
    return f"The message took {note}"


# Android can end without Bluetooth after this. What counts is that the app never believes anything else.
@step("Bluetooth is switched back and forth in haste")
def _():
    nikos.sh("svc bluetooth disable")
    time.sleep(12)
    nikos.sh("svc bluetooth enable; svc bluetooth disable; svc bluetooth enable")
    time.sleep(20)
    android, app = nikos.bluetooth()
    if android in ("ON", "OFF") and android != app:
        raise NotThere(f"Android says {android}, but AirMesh says {app}")
    if app == "OFF":
        nikos.sh("svc bluetooth enable")
    ariadne.write("Written after some haste")
    note = seconds_until(lambda: nikos.await_notification("Written after some haste", 60))
    return f"Android ended with {android}, AirMesh with {app}. The message took {note}"


# Bluetooth keeps the connection when only the app ends that accepted it. Which one of them that is
# depends on their ids, so both have to go through this.


@step("The app is killed and comes back by itself")
def _():
    before = nikos.kill()
    ariadne.write("Written for a dead app")
    note = seconds_until(lambda: nikos.await_notification("Written for a dead app", 60))
    return f"Process {before} became {nikos.sh(f'pidof {PACKAGE}')}, the message took {note}"


@step("The other app is killed as well")
def _():
    before = ariadne.kill()
    time.sleep(2)
    ariadne.open()
    after = ariadne.sh(f"pidof {PACKAGE}")
    if before == after:
        raise NotThere("The app was not killed")
    ariadne.await_("Written for a dead app")
    time.sleep(3)
    ariadne.tap("Written for a dead app")
    ariadne.write("Written after my own end")
    note = seconds_until(lambda: nikos.await_notification("Written after my own end", 60))
    return f"The message took {note}"


@step("The phone restarts and nobody opens the app")
def _():
    nikos.reboot(meanwhile=lambda: ariadne.write("Written during the restart"))
    note = seconds_until(lambda: nikos.await_notification("Written during the restart", 240))
    nikos.sh("wm dismiss-keyguard")
    nikos.picture("restarted")
    return f"It arrived {note} after the start"


@step("Everything is in order in the end")
def _():
    nikos.open()
    nikos.tap("Written during the restart", seconds=60)
    nikos.await_("Message…")
    time.sleep(2)
    nikos.picture("chat")
    ariadne.leave_chat()
    ariadne.tap("Journeys")
    time.sleep(3)
    ariadne.picture("journeys")
    ariadne.tap("Settings")
    time.sleep(2)
    ariadne.picture("settings")
    ariadne.scroll_to("Visible to others and searching")
    ariadne.picture("state")


@step("Nothing arrives after logging out, and everything after logging in")
def _():
    nikos.leave_chat()
    nikos.log_out()
    nikos.picture("logged-out")
    ariadne.tap("Chats")
    ariadne.tap("Written during the restart")
    ariadne.await_(AWAY)
    nikos.wait(lambda: not nikos.runs_service(), 20, "still runs AirMesh in the background")
    ariadne.write("Written for nobody")
    nikos.tap("Nikos")
    nikos.await_("Welcome back")
    time.sleep(2)
    nikos.log_in("not the password")
    nikos.await_("This is not the password of Nikos.")
    nikos.picture("wrong-password")
    nikos.fill(hidden("not the password"), PASSWORD, secret=True, erase=16)
    nikos.tap("Log in")
    back = seconds_until(lambda: nikos.await_("Written for nobody", seconds=120))
    nikos.picture("logged-in")
    ariadne.await_("Delivered")
    return f"The message arrived {back} after logging in"


@step("The password brings the same key to every phone")
def _():
    ariadne.leave_chat()
    ariadne.log_out()
    ariadne.tap("I already have a name")
    ariadne.await_("Welcome back")
    time.sleep(2)
    ariadne.fill("Your name", "nikos")
    ariadne.log_in()
    ariadne.await_("Is this your public key?", seconds=90)
    time.sleep(5)
    ariadne.picture("same-key")
    if ariadne.read_key() != nikos.key:
        raise NotThere(f"The other phone makes {ariadne.read_key()} of it instead of {nikos.key}")
    ariadne.scroll_to("No, try again", low=PAGE)
    ariadne.tap("No, try again")
    ariadne.await_("Welcome back")
    ariadne.back()
    ariadne.tap("Ariadne")
    ariadne.await_("Welcome back")
    time.sleep(2)
    ariadne.log_in()
    ariadne.tap("Written for nobody", seconds=90)
    ariadne.write("Here I am again")
    note = seconds_until(lambda: nikos.await_("Here I am again"))
    ariadne.leave_chat()
    return f"Ariadne is back as well, the message took {note}"


@step("A deleted chat leaves nothing behind")
def _():
    def shortcuts():
        # The account and the number of the chat.
        return re.findall(r"\b[0-9a-f]{12}-\d+", nikos.sh(f"cmd shortcut get-shortcuts {PACKAGE}"))
    if not shortcuts():
        raise NotThere("There is no shortcut to the chat")
    nikos.hold("Here I am again")
    nikos.await_("Delete the chat with Ariadne?")
    nikos.picture("delete")
    nikos.tap("Delete")
    nikos.await_("Nothing has flown in yet")
    nikos.wait(lambda: not shortcuts(), 10, "still has a shortcut to the chat")


@step("It speaks three languages")
def _():
    every_language(ariadne, in_company=True)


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


step("Nothing crashed")(no_crash)
finish()
