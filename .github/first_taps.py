#!/usr/bin/env python3
"""Tries every way to touch the tabs, to find out why Android 13 ignores them."""
import re
import time

from phones import PACKAGE, Phone, finish, first_minute, install, middle, phones, start, step

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos", runs_free=False)

step("Both phones start", vital=True)(start)
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)


def attempt(phone, title, action):
    phone.sh("logcat -c")
    action()
    time.sleep(3)
    screen = phone.screen()
    labels = [label for label, _ in screen]
    lost = "Nothing has flown in yet" in labels or not labels
    print(f"\n    {phone.name}: {title}: {'LOST' if lost else 'opened'}")
    print("     ", screen if lost else labels)
    print(phone.sh("logcat -d -v time -s AirMesh:V"))
    events = [line.strip() for line in phone.sh("dumpsys input").splitlines() if "MotionEvent(" in line]
    print("      " + "\n      ".join(event[-420:] for event in events[-2:]), flush=True)
    if not lost:
        phone.sh("input keyevent KEYCODE_BACK")
        time.sleep(3)


def again(phone, *commands):
    phone.sh(f"am force-stop {PACKAGE}")
    for command in commands:
        phone.sh(command)
    time.sleep(4)
    phone.sh(f"am start -W -n {PACKAGE}/.MainActivity")
    phone.await_("Open the radar")
    time.sleep(4)


def everything(phone):
    where = middle(phone.await_("Radar"))
    attempt(phone, f"tap at {where} without looking first", lambda: phone.sh(f"input tap {where}"))
    attempt(phone, "tap after looking", lambda: phone.tap("Radar"))
    attempt(phone, "touch for 80 ms", lambda: phone.sh(f"input swipe {where} {where} 80"))
    attempt(phone, "down and up", lambda: phone.sh(f"input motionevent DOWN {where}; input motionevent UP {where}"))
    attempt(phone, "the big button", lambda: phone.tap("Open the radar"))
    size = [int(number) for number in re.findall(r"\d+", phone.sh("wm size").splitlines()[-1])]
    y = size[1] // 2
    attempt(phone, "swipe", lambda: phone.sh(f"input swipe {size[0] * 5 // 6} {y} {size[0] // 6} {y} 250"))


@step("What Android thinks")
def _():
    for phone in phones:
        said = phone.sh("dumpsys input")
        print(f"    {phone.name}")
        for line in said.splitlines():
            if re.search(r"^\s+\d+: name=", line):
                print("     ", line.strip()[:1500])
        hierarchy = phone.sh(f"dumpsys activity {PACKAGE}/.MainActivity")
        begin = hierarchy.find("View Hierarchy")
        print(hierarchy[begin:begin + 3000], flush=True)


@step("Right after the first minute")
def _():
    everything(ariadne)


@step("After the app was started again")
def _():
    again(ariadne)
    everything(ariadne)


@step("With all the pixels")
def _():
    again(nikos, "wm size reset", "wm density reset")
    everything(nikos)


@step("With animations")
def _():
    again(nikos, *(f"settings put global {kind}_scale 1"
                   for kind in ("animator_duration", "window_animation", "transition_animation")))
    everything(nikos)


@step("With the pixels of the test and animations")
def _():
    again(nikos, "wm size 540x1200", "wm density 210")
    everything(nikos)


finish()
