#!/usr/bin/env python3
"""
Three emulators, but Ariadne and Markos keep missing each other: the Bluetooth of at least one of
them is off. Only Nikos is always there. Ariadne has the public key of Markos, and everything else
the two need to write to each other has to travel with Nikos, who must not learn a word of it.
Later they meet, and in the end they are too far apart to see each other, with Nikos in the middle.
"""
import re
import time

from phones import ALLOW, PACKAGE, NotThere, Phone, finish, first_minute, install, no_crash, seconds_until, start, step

QUESTION = "Shall we meet at the harbour?"
ANSWER = "At sunset near the lighthouse"
REQUEST = "Bring bread and olives"
CALL = "Can you hear me over there?"
REPLY = "Loud and clear"
NOBODY = "Looking for company"
# What the chat with somebody says who is not in reach, not even through somebody else.
AWAY = re.compile("Last seen .+")

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")
markos = Phone("emulator-5558", "Markos")


def leaves(phone):
    phone.sh("svc bluetooth disable")
    # Everything that comes now proves that the message is with Nikos and nowhere else.
    nikos.await_(NOBODY, seconds=60)


def comes(phone):
    phone.sh("svc bluetooth enable")


def loses_sight(phone, other):
    """All emulators share one room. But Android can hide a signal from the apps, as if it was too far away."""
    node = re.findall(r"Radio is on, node (\w+)", other.log())[-1]
    # The part of the signal that says who it is: length, type and company, see Beacon.kt.
    phone.sh(f"device_config put bluetooth location_denylist_advertising_data +09FFFFFF{node.upper()}")


def carries(on_board, carried):
    """Nikos looks at the journeys and goes back to the chats, where nothing may have appeared."""
    nikos.tap("Journeys")
    nikos.await_("Carried")
    time.sleep(5)
    nikos.picture("carries")
    labels = nikos.labels()
    seen = [label for label in labels if "on board" in label], labels[labels.index("Carried") - 1]
    if seen != (on_board, carried):
        raise NotThere(f"Nikos should carry {on_board}, {carried} in all, but it says {seen}")
    nikos.tap("Chats")
    nikos.await_("Nothing has flown in yet")


def has_text(phone, text):
    """Whether the text can be read anywhere in the files of the app."""
    return bool(phone.sh(f"grep -rl '{text}' /data/data/{PACKAGE}"))


def is_secret(text, writer):
    if not has_text(writer, text):
        raise NotThere(f"The files of {writer.name} do not contain the text, so looking for it proves nothing")
    if has_text(nikos, text) or nikos.notification(text):
        raise NotThere(f'Nikos can read "{text}"')


step("The phones start", vital=True)(start)
markos.sh("svc bluetooth disable")
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)


@step("Two of them find each other", vital=True)
def _():
    for phone in (ariadne, nikos):
        phone.await_("1 phone in reach", seconds=120)
    markos.await_("Bluetooth is off")
    markos.picture("bluetooth-off")


@step("Ariadne writes to somebody of whom nobody has heard yet", vital=True)
def _():
    ariadne.write_to(markos.key, "Markos")
    ariadne.write(QUESTION)
    ariadne.await_("Waiting")
    ariadne.await_("Not met yet")
    ariadne.picture("waiting")
    # It can only be sealed for Markos once somebody has met Markos.
    carries([], "0")


@step("Nikos meets Markos, and later takes the message along", vital=True)
def _():
    leaves(ariadne)
    markos.tap("Switch on")
    markos.tap(ALLOW)
    nikos.await_("1 phone in reach", seconds=120)
    markos.await_("1 phone in reach")
    leaves(markos)
    comes(ariadne)
    note = seconds_until(lambda: ariadne.await_("On its way", seconds=120))
    ariadne.await_(AWAY, seconds=15)
    ariadne.picture("on-its-way")
    is_secret(QUESTION, ariadne)
    carries(["1 message of others is on board right now"], "1")
    return f"Nikos had it {note} after Ariadne was back"


@step("It is delivered while Ariadne is away", vital=True)
def _():
    leaves(ariadne)
    comes(markos)
    note = seconds_until(lambda: markos.await_(QUESTION, seconds=120))
    # Only Nikos. A letter from Ariadne does not mean that she is around.
    markos.await_("1 phone in reach", seconds=15)
    markos.picture("received")
    markos.tap(QUESTION)
    markos.await_("Message…")
    markos.await_(AWAY, seconds=15)
    time.sleep(2)
    markos.tap(QUESTION)
    markos.await_("Carried by 1 phone")
    time.sleep(2)
    markos.picture("journey")
    markos.sh("input keyevent KEYCODE_BACK; sleep 2")
    return f"It arrived {note} after Markos was back"


@step("The answer takes the same way, and Nikos cannot read it", vital=True)
def _():
    # Without a public key. The one of Ariadne came along with the message.
    markos.write(ANSWER)
    markos.await_("On its way")
    is_secret(ANSWER, markos)
    leaves(markos)
    comes(ariadne)
    note = seconds_until(lambda: ariadne.await_(ANSWER, seconds=120))
    ariadne.await_("Read")
    ariadne.await_(AWAY, seconds=15)
    ariadne.picture("answered")
    ariadne.tap(ANSWER)
    ariadne.await_("Carried by 1 phone")
    ariadne.await_("End-to-end encrypted. The phones in between see nothing.")
    time.sleep(2)
    ariadne.picture("journey")
    ariadne.sh("input keyevent KEYCODE_BACK; sleep 2")
    return f"It arrived {note} after Ariadne was back"


@step("Neither can Nikos read the next message")
def _():
    ariadne.write(REQUEST)
    ariadne.await_("On its way")
    is_secret(REQUEST, ariadne)
    leaves(ariadne)
    comes(markos)
    note = seconds_until(lambda: markos.await_(REQUEST, seconds=120))
    return f"It arrived {note} after Markos was back"


@step("In the end they meet")
def _():
    comes(ariadne)
    nikos.await_("2 phones in reach", seconds=120)
    ariadne.await_("Right next to you")
    ariadne.await_("Read")
    ariadne.write("There you are!")
    note = seconds_until(lambda: markos.await_("There you are!"))
    markos.picture("together")
    carries([], "3")
    nikos.tap("Radar")
    time.sleep(4)
    nikos.picture("radar")
    return f"Without the detour it took {note}"


@step("Everybody notices when somebody leaves")
def _():
    markos.sh("svc bluetooth disable")
    note = seconds_until(lambda: ariadne.await_(AWAY))
    nikos.tap("Chats")
    nikos.await_("1 phone in reach", seconds=15)
    return f"It took {note}"


@step("Two who are too far apart talk through the one in between")
def _():
    loses_sight(ariadne, markos)
    loses_sight(markos, ariadne)
    comes(markos)
    for phone in (ariadne, markos):
        phone.await_("In reach through Nikos", seconds=120)
    ariadne.write(CALL)
    there = seconds_until(lambda: markos.await_(CALL))
    ariadne.await_("Read")
    markos.write(REPLY)
    back = seconds_until(lambda: ariadne.await_(REPLY))
    markos.await_("Read")
    ariadne.await_("In reach through Nikos", seconds=5)
    ariadne.picture("through-nikos")
    ariadne.tap(REPLY)
    ariadne.await_("Carried by 1 phone")
    ariadne.sh("input keyevent KEYCODE_BACK; sleep 2")
    is_secret(CALL, ariadne)
    is_secret(REPLY, markos)
    carries([], "5")
    return f"{there} there and {back} back"


@step("Word gets around when the one at the far end leaves")
def _():
    markos.sh("svc bluetooth disable")
    return f"It took {seconds_until(lambda: ariadne.await_(AWAY))}"


step("Nothing crashed")(no_crash)
finish()
