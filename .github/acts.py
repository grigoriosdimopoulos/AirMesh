#!/usr/bin/env python3
"""
One emulator whose agent does things on the phone: it reminds, it changes the volume, and it makes a
call, a text message, an alarm, a timer, an entry for the calendar, an app and a route ready.

It is looked at what the app promises about them: that every such tool is closed until its owner
switches it on, that what touches nobody else happens at once, and that everything else is only made
ready, as a button under the answer, so that nothing reaches another person or another app before the
owner of the phone has tapped. What comes of a tap is read from the apps of Android themselves: the
number is in the dialler, the words are in the text message and nothing has been sent, the alarm is in
the clock, the entry is in the calendar. A reminder has to come at its minute, and one that was set
before the phone was restarted has to come all the same.

The model that thinks here is the smallest there is, and it is not asked at all: an order is understood
by the tool that carries it out, or not at all.

MODEL is the file of the model, in the GGUF format.
"""
import re
import time

from phones import ALLOW, PACKAGE, PAGE, NotThere, Owner, Phone, brings_model, finish, first_minute, install, no_crash, row, saying, seconds_until, start, step

# Who is called and written to. She is in the contacts, with the code of a country in front.
MARIA = "6971234567"
# What a text message says, and what goes into the calendar.
LATE = "I am running late"
DINNER = "Dinner with Maria"
# The calendar that comes with an emulator.
CALENDAR = "com.android.calendar"
# The kinds of sound that a phone has, as Android numbers them: this one is music.
MUSIC = 3
# All of them, in the order of their sheet. Android has a question for the two that look somebody up.
ACTIONS = (
    "Reminders", "Flashlight", "Volume and music", "Alarm and timer", "Call", "New SMS", "Message in AirMesh", "New calendar entry",
    "Open an app", "Navigation",
)

daphne = Phone("emulator-5554", "Daphne")
owner = Owner(daphne)
rows, granted, to_the_tools, switch_on, ask, sure = owner.rows, owner.granted, owner.to_the_tools, owner.switch_on, owner.ask, owner.sure
# What was put on the phone, and how: said with the result, for whoever reads why an answer was what it was.
seeded = {}


def loudness(stream=MUSIC):
    """How loud a kind of sound is, and how loud it can be, as Android says it."""
    said = daphne.sh(f"cmd media_session volume --stream {stream} --get")
    found = re.search(r"volume is (\d+) in range \[(\d+)\.\.(\d+)\]", said)
    if not found:
        raise NotThere(f"Android does not say how loud it is, but: {' '.join(said.split())[:300]}")
    return int(found[1]), int(found[3])


def naming(labels, number):
    """What on a screen says this number, however it is written there."""
    return [label for label in labels if number in re.sub(r"\D", "", label)]


def sent():
    """The text messages that have left this phone, and the calls that it has made."""
    return rows("content://sms/sent", "address:body") + [call for call in rows("content://call_log/calls", "number:type") if "type=2" in call]


def closed(tool, order):
    """An order for a tool that is switched off is answered in words that no model has made, and nothing is made ready."""
    answer, asked = ask(order)
    if f'The tool "{tool}" is switched off.' not in answer or asked or "Ready for you" in daphne.labels():
        raise NotThere(f"A closed tool was answered with {answer!r}, and the model was asked for {asked}: {daphne.labels()}")
    return answer


step("The phone starts", vital=True)(start)


@step("Somebody to call, and a calendar to write into")
def _():
    # A keyboard on the screen, as phones have it. An emulator with keys of its own may show none, and then
    # going back, which puts a keyboard away, closes the page that is being written on.
    daphne.sh("settings put secure show_ime_with_hard_keyboard 1")
    seeded["contacts"] = owner.knows("Maria", f"+30{MARIA}")
    seeded["calendar"] = f"number {owner.calendar()}"
    # Music at a fifth of what it can be, to see it change.
    daphne.sh(f"cmd media_session volume --stream {MUSIC} --set 3")
    seeded["music"] = "%d of %d" % loudness()
    seeded["apps for it"] = " ".join(daphne.sh("pm list packages | grep -E 'dialer|messaging|deskclock|calendar|gallery'").split())
    return "; ".join(f"{what}: {how}" for what, how in seeded.items())[:1500]


step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)
step("A model moves in", vital=True)(lambda: brings_model(daphne))


@step("Nothing is done before its owner says so")
def _():
    if granted("READ_CONTACTS"):
        raise NotThere("Android lets the app read the contacts before anybody was asked")
    to_the_tools("Actions")
    daphne.await_(row("Reminders"))
    time.sleep(2)
    daphne.picture("acts-closed")
    on = [tool for tool, state in daphne.switches.items() if state]
    if on:
        raise NotThere(f"Actions are switched on that nobody has switched on: {on}")
    daphne.back()
    before = loudness()
    answer = closed("Volume and music", "Set the volume to 50%")
    if loudness() != before:
        raise NotThere(f"The volume went from {before} to {loudness()} although its tool is closed")
    closed("Call", "Call Maria")
    return answer


@step("A switch opens an action, and Android is asked only for the two that look somebody up")
def _():
    to_the_tools("Actions")
    daphne.await_(row("Reminders"))
    time.sleep(1)
    # What touches nothing of anybody's is open at once. Notifications were allowed in the first minute.
    for tool in ("Flashlight", "Volume and music", "Reminders"):
        daphne.scroll_to(row(tool), low=PAGE)
        daphne.tap(row(tool))
        switch_on(tool)
        if daphne.find(ALLOW):
            raise NotThere(f"Android asks something for {tool}: {daphne.labels()}")
    # A call is for somebody in the contacts, so Android asks for them, and for nothing else.
    daphne.scroll_to(row("Call"), low=PAGE)
    daphne.tap(row("Call"))
    daphne.await_(ALLOW)
    question = [label for label in daphne.labels() if "contacts" in label.lower()]
    daphne.picture("asks")
    if not question:
        raise NotThere(f"Android does not ask for the contacts, but: {daphne.labels()}")
    daphne.allow_until(row("Call"))
    switch_on("Call")
    if not granted("READ_CONTACTS"):
        raise NotThere("Android did not hear the yes for the contacts")
    # The text message needs the same permission, and is closed still: a switch opens its own tool only.
    daphne.scroll_to(row("New SMS"), low=PAGE)
    if daphne.switched(row("New SMS")) is not False:
        raise NotThere(f"The switch of the call has opened the text message as well: {daphne.switches}")
    # All the others at once, and Android has nothing more to ask.
    daphne.scroll_to("Switch all on", low=PAGE)
    daphne.tap("Switch all on")
    for tool in ACTIONS:
        switch_on(tool)
    if daphne.find(ALLOW):
        raise NotThere(f"Android asks something more: {daphne.labels()}")
    time.sleep(1)
    daphne.picture("acts-open")
    daphne.back()
    asked_for = [permission for permission in ("CALL_PHONE", "SEND_SMS", "WRITE_CALENDAR", "CAMERA") if f"android.permission.{permission}" in daphne.sh(f"dumpsys package {PACKAGE}")]
    if asked_for:
        raise NotThere(f"The app can ask Android for {asked_for}, which it has no use for: it calls nobody and sends nothing by itself")
    return f"question for the call: {question}"


@step("The volume and the flashlight change at once")
def _():
    before, most = loudness()
    answer = sure("Set the volume to 50%", "music and media")
    after, _ = loudness()
    if abs(after * 2 - most) > 1 or f"{round(100 * after / most)}%" not in answer:
        raise NotThere(f"The volume went from {before} to {after} of {most}, and the answer was {answer!r}")
    # Not every emulator has a flashlight. One that has none is told so, in the words of the tool.
    light = sure("Turn on the flashlight", either=("The flashlight is on", "This phone has no flashlight"))
    if "is on" in light:
        sure("Turn off the flashlight", "The flashlight is off")
    return f"{answer} | {light}"


@step("A reminder comes at its minute")
def _():
    sure("Remind me in 1 minute to water the basil", "I will remind you", "Water the basil")
    note = seconds_until(lambda: daphne.await_notification("Water the basil", 150))
    time.sleep(2)
    daphne.picture("reminded")
    # What has been shown is over: it is not kept, and it does not come again.
    listed = sure("What reminders do I have?", "No reminder is set")
    return f"It came {note} after the answer had been read. {listed}"


@step("A call is made ready, and its owner starts it")
def _():
    before = sent()
    sure("Call Maria", "A call to Maria", "is ready")
    app, shown = owner.takes("Call Maria")
    daphne.picture("dialler")
    if not naming(shown, MARIA):
        raise NotThere(f"{app} came to the front without the number of Maria in it: {shown}")
    owner.comes_back()
    if sent() != before:
        raise NotThere(f"Somebody was called or written to: {sent()}")
    return f"{app} shows {naming(shown, MARIA)}"


@step("A text message is made ready, and nothing is sent")
def _():
    before = sent()
    sure(f"Send an SMS to Maria that {LATE}", "An SMS to Maria", LATE)
    app, shown = owner.takes("SMS to Maria")
    daphne.picture("text-message")
    if not any(LATE in label for label in shown):
        raise NotThere(f"{app} came to the front without the words in it: {shown}")
    owner.comes_back()
    if sent() != before:
        raise NotThere(f"Somebody was called or written to: {sent()}")
    return f"{app} shows the words, for {(naming(shown, MARIA) + [label for label in shown if 'Maria' in label])[:3]}"


@step("An alarm is set in the clock of the phone by a tap, and a timer starts there")
def _():
    # The tool that reads the next alarm tells what the clock made of it.
    to_the_tools("From your phone")
    daphne.await_(row("Calendar"))
    daphne.scroll_to(row("Alarm clock"), low=PAGE)
    daphne.tap(row("Alarm clock"))
    switch_on("Alarm clock")
    daphne.back()
    still = sure("When does my alarm ring?", "No alarm is set")
    # Made ready is not set: the clock hears of it when the button is tapped, and not before.
    sure("Set an alarm for 7:30", "An alarm for", "07:30", "is ready")
    clock, shown = owner.takes("Alarm at")
    daphne.picture("alarm")
    owner.comes_back()
    rings = sure("When does my alarm ring?", "The next alarm rings", either=("07:30", "7:30"))
    sure("Set a timer for 10 minutes", "A timer for 10 minutes is ready")
    timer, counting = owner.takes("Timer: 10 minutes")
    daphne.picture("timer")
    owner.comes_back()
    return f"Before: {still} After the tap, {clock} shows {shown[:12]}, and: {rings} The timer: {timer} shows {counting[:12]}"


@step("An entry for the calendar is made ready, and the calendar of the phone is handed it")
def _():
    events = "content://com.android.calendar/events"
    # Tomorrow at eight in the evening, where the phone is.
    now = int(daphne.sh("date +%s"))
    zone = daphne.sh("date +%z")
    ahead = (int(zone[1:3]) * 3600 + int(zone[3:5]) * 60) * (-1 if zone.startswith("-") else 1)
    begins = (((now + ahead) // 86400 + 1) * 86400 - ahead + 20 * 3600) * 1000
    sure("Put dinner with Maria in the calendar tomorrow at 8 in the evening", "Ready for the calendar", DINNER, "20:00")
    if any(DINNER in event for event in rows(events, "title")):
        raise NotThere(f"It is in the calendar before anybody has tapped: {rows(events, 'title')}")
    broken, _ = owner.broke(CALENDAR)
    try:
        app, shown = owner.takes(f"Into the calendar: {DINNER}")
    except NotThere:
        # The calendar that an emulator comes with names a page for a new entry and has none: it ends the moment Android
        # opens it there. That Android took the entry and found the calendar for it is what this app has to see to, and
        # that is seen here. Whether it is saved from there is seen on a phone whose calendar works.
        ended, how = owner.broke(CALENDAR)
        if ended <= broken:
            raise
        if owner.front() != PACKAGE:
            owner.comes_back()
        if any(DINNER in event for event in rows(events, "title")):
            raise NotThere(f"It is in the calendar, and nobody has saved it: {rows(events, 'title')}")
        handed = owner.handed("android.intent.action.INSERT") or "something that it did not write down"
        return f"Android was handed {handed}, and opened the calendar of this phone with it. That calendar has no page for a new entry and ended, so nothing was saved: {how}"
    daphne.picture("calendar-entry")
    if not any(DINNER in label for label in shown):
        raise NotThere(f"{app} came to the front without the entry in it: {shown}")
    # Its owner saves it there, where this test finds the button for that.
    save = daphne.find(re.compile("done|save", re.IGNORECASE))
    saved = "The button to save it was not found among what the calendar shows"
    if save:
        daphne.tap_at(save)
        try:
            daphne.wait(lambda: any(DINNER in event for event in rows(events, "title")), 30, "did not save the entry")
            kept = [event for event in rows(events, "title:dtstart:dtend") if DINNER in event][-1]
            if f"dtstart={begins}" not in kept or f"dtend={begins + 3600 * 1000}" not in kept:
                raise NotThere(f"The entry was saved for another time than tomorrow at 20:00, which is {begins}: {kept}")
            saved = f"Saved as {kept}"
        except NotThere as lost:
            if "another time" in str(lost):
                raise
            saved = f"{lost}: {daphne.labels()[:20]}"
    owner.comes_back()
    return f"{app} shows {shown[:14]}. {saved}"


@step("An app is opened by a tap, and a route is made ready")
def _():
    sure("Open the gallery", 'The app "Gallery" is ready')
    app, shown = owner.takes("Open Gallery")
    daphne.picture("app")
    owner.comes_back()
    # Which maps a phone has is not up to this app, and an emulator has none: the button is there, and that is all.
    sure("Take me to the port of Piraeus", 'The way to "port of Piraeus" is ready')
    daphne.scroll_to(saying("Route to port of Piraeus"), low=PAGE)
    time.sleep(1)
    daphne.picture("route")
    return f"{app} came to the front with {shown[:6]}"


@step("A switch that is turned off closes the action again")
def _():
    to_the_tools("Actions")
    daphne.await_(row("Reminders"))
    daphne.scroll_to(row("Volume and music"), low=PAGE)
    daphne.tap(row("Volume and music"))
    daphne.wait(lambda: daphne.switched(row("Volume and music")) is False, 30, f"still has the volume switched on: {daphne.switches}")
    daphne.back()
    before = loudness()
    answer = closed("Volume and music", "Set the volume to 20%")
    if loudness() != before:
        raise NotThere(f"The volume went from {before} to {loudness()} although its tool is closed again")
    return answer


@step("A reminder outlasts a restart of the phone")
def _():
    sure("Remind me in 6 minutes to call the harbour", "I will remind you", "Call the harbour")
    # Its minute is six of them after the tool heard of it, which was up to a minute before its answer had been read.
    read = time.time()
    daphne.sh("input keyevent KEYCODE_HOME")
    daphne.reboot()
    back = time.time() - read
    if back < 240 and daphne.notification("Call the harbour"):
        raise NotThere(f"The reminder is shown {back:.0f} s after it was asked for, which is too early")
    daphne.await_notification("Call the harbour", 720)
    came = time.time() - read
    daphne.sh("wm dismiss-keyguard")
    time.sleep(2)
    daphne.picture("reminded-after-restart")
    # A phone that was still starting at that minute shows it as soon as the app is there again.
    if came < 270 or came > max(480, back + 240):
        raise NotThere(f"The reminder came {came:.0f} s after its answer had been read, and the phone was back after {back:.0f} s")
    return f"The phone was back {back:.0f} s after the answer had been read, and the reminder came after {came:.0f} s: it was set for six minutes"


step("Nothing crashed")(no_crash)
finish()
