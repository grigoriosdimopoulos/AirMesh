#!/usr/bin/env python3
"""
Two emulators have had version 2 of AirMesh for a while, where nobody needed a password, and get the
new one after one another. Nobody may lose anything, and what was on its way still has to arrive.

BEFORE is the APK of the older version. It has to be signed with the same key.
"""
import os
import re
import time

from phones import ALLOW, APK, NotThere, Phone, finish, no_crash, phones, seconds_until, start, step

BEFORE = os.environ["BEFORE"]
QUESTION = "Written long ago"
ANSWER = "Answered long ago"
UNDERWAY = "Written before the update"
NEWS = "Written with the new key"
LOCKED = "To write here you need the public key of this person."
# The states of a message before it is read.
UNREAD = re.compile("Waiting|On its way|Delivered")

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")


def update(phone):
    """The phone gets the new version while nobody touches it. Then its owner chooses a password."""
    phone.sh("input keyevent KEYCODE_HOME")
    before = phone.version()
    phone.install(APK)
    now = phone.version()
    if now == before:
        raise NotThere(f"{phone.name} still has {before}")
    phone.await_notification("Your name now has a password", 60)
    phone.sh("cmd statusbar expand-notifications")
    time.sleep(3)
    phone.picture("asked")
    phone.sh("cmd statusbar collapse")
    phone.open()
    phone.await_(f"Welcome back, {phone.name}", seconds=90)
    # During the intro a tap only skips ahead.
    time.sleep(5)
    phone.picture("welcome")
    phone.tap("Choose a password")
    phone.await_("Your name and password")
    phone.await_(phone.name, seconds=10)
    time.sleep(2)
    phone.choose_password()
    # Android has been asked before the update.
    phone.take_off()
    phone.picture("updated")
    return f"{before} became {now}, and {phone.name} is {phone.key}"


def go_on(phone, other):
    """The chat from before the update is still there, but it only goes on with the new public key."""
    phone.await_(LOCKED)
    for text in QUESTION, ANSWER:
        phone.await_(text)
    phone.picture("locked")
    phone.tap("Enter the public key")
    phone.await_(f"Public key of {other.name}")
    phone.enter_key(other.key)
    for text in QUESTION, ANSWER:
        phone.await_(text)
    phone.picture("unlocked")


@step("Both phones get the older version", vital=True)
def _():
    note = start()
    for phone in phones:
        phone.install(BEFORE)
    return f"{note}, both have AirMesh {nikos.version()}"


@step("The first minute with the older version", vital=True)
def _():
    for phone in phones:
        phone.open()
    for phone in phones:
        phone.await_("Your name", seconds=90)
        time.sleep(5)
        phone.fill("Your name", phone.name)
        phone.tap("Strike the coin")
        phone.tap("Allow and take off")
        phone.await_(ALLOW)
        phone.allow_until("Open the radar")


@step("They talk", vital=True)
def _():
    ariadne.tap("Radar")
    ariadne.tap("Right next to you", seconds=120)
    ariadne.write(QUESTION)
    nikos.tap(QUESTION, seconds=60)
    nikos.write(ANSWER)
    ariadne.await_(ANSWER)


@step("One of them gets the new version", vital=True)
def _():
    note = update(nikos)
    # Nikos does not get this any more, and Ariadne cannot know why.
    ariadne.write(UNDERWAY)
    return note


@step("The new version says why it does not reach the old one")
def _():
    nikos.tap("Radar")
    nikos.await_("Needs the new version of AirMesh", seconds=90)
    nikos.picture("outdated")
    nikos.tap("Chats")


@step("The other one gets it as well", vital=True)
def _():
    return update(ariadne)


@step("The chat goes on with the new public key", vital=True)
def _():
    nikos.tap(ANSWER)
    go_on(nikos, ariadne)
    nikos.write(NEWS)
    note = seconds_until(lambda: ariadne.await_(NEWS))
    ariadne.picture("two-chats")
    return f"The first message took {note}"


@step("What was written before the update still arrives", vital=True)
def _():
    # Whoever wrote just now says to be Nikos. Only the key shows that it is the one from before.
    names = ariadne.labels().count("Nikos")
    ariadne.tap(UNDERWAY)
    go_on(ariadne, nikos)
    note = seconds_until(lambda: nikos.await_(UNDERWAY))
    ariadne.await_(NEWS)
    ariadne.wait(lambda: not any(map(UNREAD.fullmatch, ariadne.labels())), 60, "does not know that everything was read")
    ariadne.picture("read")
    ariadne.leave_chat()
    if ariadne.labels().count("Nikos") != names - 1:
        raise NotThere(f"Two chats should have become one, but there is {ariadne.labels()}")
    return f"It took {note}"


@step("Everything else is in order")
def _():
    for phone in phones:
        phone.leave_chat()
        phone.tap("Settings")
        if phone.read_key() != phone.key:
            raise NotThere(f"The key of {phone.name} was {phone.key}, but now it is {phone.read_key()}")
        phone.scroll_to("Visible to others and searching")
        phone.picture("settings")


step("Nothing crashed")(no_crash)
finish()
