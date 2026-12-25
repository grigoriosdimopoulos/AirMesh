#!/usr/bin/env python3
"""
Two emulators have had an older version of AirMesh for a while, and get the new one after one
another. Nobody may lose anything, and the two versions have to understand each other.

BEFORE is the APK of the older version. It has to be signed with the same key.
"""
import os
import re
import time

from phones import APK, PACKAGE, NotThere, Phone, finish, first_minute, no_crash, phones, seconds_until, start, step

BEFORE = os.environ["BEFORE"]
OLD_NEWS = ["Written long ago", "Answered long ago"]
# The states of a message before it is read.
UNREAD = re.compile("Waiting|On its way|Delivered")

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")


def update(phone, other):
    """The phone gets the new version while nobody touches it. Then the chat is opened."""
    phone.sh("input keyevent KEYCODE_HOME")
    before = phone.version()
    phone.install(APK)
    now = phone.version()
    if now == before:
        raise NotThere(f"{phone.name} still has {before}")
    news = f"Written to {phone.name} and {now}"
    other.write(news)
    note = seconds_until(lambda: phone.await_notification(news, 120))
    phone.sh(f"am start -W -n {PACKAGE}/.MainActivity")
    phone.tap(news, seconds=60)
    OLD_NEWS.append(news)
    for text in OLD_NEWS:
        phone.await_(text)
    phone.picture("updated")
    return f"{before} became {now}, the first message took {note}"


def all_read(phone):
    labels = [label for label, _ in phone.screen()]
    return "Read" in labels and not any(UNREAD.fullmatch(label) for label in labels)


def talk(asking, answering):
    """In both directions. Each of them has to learn that the other one has read it."""
    note = []
    for writer, reader, text in (
        (asking, answering, f"Can you read this, {answering.name}?"),
        (answering, asking, f"I can, {asking.name}"),
    ):
        writer.write(text)
        note.append(seconds_until(lambda: reader.await_(text)))
        writer.wait(lambda: all_read(writer), 60, f'does not know that "{text}" was read')
    return f"{note[0]} there and {note[1]} back"


@step("Both phones get the older version", vital=True)
def _():
    note = start()
    for phone in phones:
        phone.install(BEFORE)
    return f"{note}, both have AirMesh {nikos.version()}"


step("The first minute with the app", vital=True)(first_minute)


@step("They talk", vital=True)
def _():
    ariadne.tap("Radar")
    ariadne.tap("Right next to you", seconds=120)
    ariadne.write(OLD_NEWS[0])
    nikos.tap(OLD_NEWS[0], seconds=60)
    nikos.write(OLD_NEWS[1])
    ariadne.await_(OLD_NEWS[1])


@step("One of them gets the new version")
def _():
    return update(nikos, ariadne)


@step("The old and the new version understand each other")
def _():
    return talk(ariadne, nikos)


@step("Bluetooth goes off and on again")
def _():
    nikos.sh("svc bluetooth disable")
    time.sleep(6)
    nikos.sh("svc bluetooth enable")
    return talk(nikos, ariadne)


@step("The other one gets it as well")
def _():
    return update(ariadne, nikos)


@step("The names are still the same")
def _():
    for phone in phones:
        phone.sh("input keyevent KEYCODE_BACK; sleep 1; input keyevent KEYCODE_BACK; sleep 1")
        phone.sh(f"am start -W -n {PACKAGE}/.MainActivity")
        phone.tap("Settings", seconds=30)
        phone.await_(phone.name)
        phone.await_("Visible to others and searching")
        phone.picture("settings")


step("Nothing crashed")(no_crash)
finish()
