#!/usr/bin/env python3
"""
One emulator with an Android so old that its Bluetooth reaches nobody. Everything else has to work
there as well: the first minute, writing, keeping what was written, coming back with the password,
the languages and running in the background.
"""
import time

from phones import (
    PACKAGE, NotThere, Phone, every_language, finish, first_minute, install, no_crash, seconds_until, start, step,
)

# The public key of somebody who is never there. The last digit checks the others.
MARKOS = "31415926535897932383"
TEXT = "Whenever you come by"

daphne = Phone("emulator-5554", "Daphne")

step("The phone starts", vital=True)(start)
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)


@step("It says how the radio is doing")
def _():
    daphne.await_("This phone has no Bluetooth LE", "Bluetooth is off", "Looking for company")
    daphne.picture("chats")


@step("A message waits for somebody who is not here")
def _():
    daphne.write_to(MARKOS, "Markos")
    daphne.write(TEXT)
    daphne.await_("Waiting")
    daphne.picture("waiting")


@step("It is still there after the app was killed")
def _():
    before = daphne.kill()
    time.sleep(3)
    daphne.open()
    daphne.await_(TEXT)
    after = daphne.sh(f"pidof {PACKAGE}")
    if before == after:
        raise NotThere("The app was not killed")
    daphne.picture("back")


@step("The other screens")
def _():
    daphne.leave_chat()
    daphne.tap("Radar")
    time.sleep(3)
    daphne.picture("radar")
    daphne.tap("Journeys")
    time.sleep(3)
    daphne.picture("journeys")
    daphne.tap("Settings")
    time.sleep(2)
    daphne.picture("settings")
    if daphne.read_key() != daphne.key:
        raise NotThere(f"The public key was {daphne.key}, but it became {daphne.read_key()}")


step("It speaks three languages")(lambda: every_language(daphne))


@step("The password opens the chats again")
def _():
    daphne.log_out()
    daphne.picture("logged-out")
    daphne.tap("Daphne")
    daphne.await_("Welcome back")
    time.sleep(2)
    daphne.log_in()
    note = seconds_until(lambda: daphne.await_(TEXT, seconds=90))
    daphne.picture("logged-in")
    return f"It took {note}"


@step("It runs in the background, also after a restart")
def _():
    daphne.sh("input keyevent KEYCODE_HOME")
    daphne.await_service(20)
    daphne.reboot()
    note = seconds_until(lambda: daphne.await_service(240))
    return f"Back {note} after the start"


step("Nothing crashed")(no_crash)
finish()
