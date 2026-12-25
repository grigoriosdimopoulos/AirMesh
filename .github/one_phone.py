#!/usr/bin/env python3
"""
One emulator with an Android so old that its Bluetooth reaches nobody. Everything else has to work
there as well: the first minute, writing, keeping what was written and running in the background.
"""
import time

from phones import PACKAGE, NotThere, Phone, finish, first_minute, install, no_crash, seconds_until, start, step

hermes = Phone("emulator-5554", "Hermes")

step("The phone starts", vital=True)(start)
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)


@step("It says how the radio is doing")
def _():
    hermes.await_("This phone has no Bluetooth LE", "Bluetooth is off", "Looking for company")
    hermes.picture("chats")


@step("A message waits for somebody who is not here")
def _():
    hermes.tap("Radar")
    hermes.await_("Write to a name")
    # On a low screen the field is behind the tabs at first.
    hermes.scroll_down()
    hermes.tap("Name")
    hermes.type("Markos")
    hermes.picture("radar")
    hermes.tap("Start chat")
    hermes.write("Whenever you come by")
    hermes.await_("Waiting")
    hermes.picture("waiting")


@step("It is still there after the app was killed")
def _():
    before = hermes.kill()
    time.sleep(3)
    hermes.sh(f"am start -W -n {PACKAGE}/.MainActivity")
    hermes.await_("Whenever you come by")
    after = hermes.sh(f"pidof {PACKAGE}")
    if before == after:
        raise NotThere("The app was not killed")
    hermes.picture("back")


@step("The other screens")
def _():
    if not hermes.find("Journeys"):
        hermes.sh("input keyevent KEYCODE_BACK; sleep 2")
    hermes.tap("Journeys")
    time.sleep(3)
    hermes.picture("journeys")
    hermes.tap("Settings")
    hermes.tap("Change name")
    hermes.await_("Save")
    time.sleep(2)
    hermes.type(" the Second")
    hermes.await_("Hermes the Second")
    hermes.picture("rename")
    hermes.tap("Save")
    hermes.await_("Hermes the Second")
    hermes.picture("settings")


@step("It runs in the background, also after a restart")
def _():
    hermes.sh("input keyevent KEYCODE_HOME")
    hermes.await_service(20)
    hermes.reboot()
    note = seconds_until(lambda: hermes.await_service(240))
    return f"Back {note} after the start"


step("Nothing crashed")(no_crash)
finish()
