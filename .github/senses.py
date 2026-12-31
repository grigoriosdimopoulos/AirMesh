#!/usr/bin/env python3
"""
One emulator whose agent reads what the phone knows: its calendar, its text messages, its calls, its
contacts, its notifications, where it is, its battery and what it feels.

The phone is filled with things to read first, the way they get there in life where the emulator can
play that: a text message comes in, somebody calls and hangs up, the satellites say where it is. Then
it is looked at what the app promises: that every such tool is closed until its owner switches it on,
that Android is asked for its permission only then, and that the agent answers from what is on the
phone once it may. The model that thinks here is the smallest there is, and for these questions it is
not asked at all: what a tool of the phone is sure about, it answers itself.

MODEL is the file of the model, in the GGUF format.
"""
import re
import time

from phones import (
    ALLOW, PACKAGE, PAGE, NotThere, Phone, brings_model, finish, first_minute, gives_task, install, no_crash, saying, seconds_until, start,
    step, thoughts,
)

OVER = re.compile("Done|Came to nothing|Cancelled")
REFUSE = re.compile("Don.t allow|Deny", re.IGNORECASE)
LISTENER = f"{PACKAGE}/{PACKAGE}.phone.NoticeListener"
# Who writes and who calls. The second one is in the contacts, with the code of a country in front.
STRANGER = "6955551234"
MARIA = "6971234567"
TEXT = "Ferry leaves at nine"
# The Acropolis.
LATITUDE, LONGITUDE, HEIGHT = 37.9715, 23.7267, 150
# What Android wants to be asked for, by the tool that reads it.
PERMISSIONS = {
    "Calendar": ["READ_CALENDAR"], "SMS": ["READ_SMS"], "Calls": ["READ_CALL_LOG"], "Contacts": ["READ_CONTACTS"],
    "Location": ["ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"],
}
# Those that Android has no question for.
FREE = ("Battery", "Compass", "Surroundings", "Device", "Connections", "Alarm clock", "Apps")

daphne = Phone("emulator-5554", "Daphne")
# What was put on the phone, and how: said with the result, for whoever reads why an answer was what it was.
seeded = {}


def row(tool):
    """The line of a tool on a sheet: its name, alone or with what it is asked for example."""
    return re.compile(f"{re.escape(tool)}(?![\\w ]).*", re.DOTALL)


def rows(uri, projection=""):
    """What a part of Android keeps, as the lines that it prints."""
    said = daphne.sh(f"content query --uri {uri}" + (f" --projection {projection}" if projection else ""))
    return [line for line in said.splitlines() if line.startswith("Row:")]


def console(*command):
    """Something that happens to the phone from outside, which only the emulator can play."""
    done = daphne.adb("emu", *command)
    said = (done.stdout.decode(errors="replace") + done.stderr.decode(errors="replace")).strip()
    print(f"    emu {' '.join(command)}: {said or 'nothing said'}", flush=True)
    return "KO" not in said and done.returncode == 0


def granted(permission):
    """Whether Android lets the app do this, as Android says it."""
    said = daphne.sh(f"dumpsys package {PACKAGE}")
    found = re.findall(rf"android\.permission\.{permission}: granted=(\w+)", said)
    return bool(found) and found[-1] == "true"


def to_the_agents():
    daphne.leave_chat()
    daphne.tap("Agents")
    time.sleep(1)


def to_the_tools(kind):
    """Opens the sheet of one kind of tools, from wherever the page of the agents is."""
    to_the_agents()
    try:
        daphne.scroll_to(saying(kind), swipes=5)
    except NotThere:
        daphne.scroll_to(saying(kind), back=True)
    time.sleep(1)
    daphne.tap(saying(kind))


def switch_on(tool, seconds=30):
    """Waits for the switch of a tool to be on. The sheet is longer than the screen, so its row may have to be looked for."""
    if daphne.switched(row(tool)) is None:
        try:
            daphne.scroll_to(row(tool), swipes=4, low=PAGE)
        except NotThere:
            daphne.scroll_to(row(tool), back=True, swipes=6, low=PAGE)
    daphne.wait(lambda: daphne.switched(row(tool)), seconds, f"does not have {tool} switched on: {daphne.switches}")


def answered():
    """What the page of a task says that came of it, while its beginning is on the screen."""
    labels = daphne.labels()
    if "Answer" not in labels:
        return ""
    end = labels.index("What it did") if "What it did" in labels else len(labels)
    return " ".join(" ".join(label.split()) for label in labels[labels.index("Answer") + 1:end] if label != "Copy")


def ask(question, seconds=300):
    """Gives the agent a task, and returns what it answered and what its model was asked for it."""
    to_the_agents()
    before = len(thoughts(daphne))
    gives_task(daphne, question)
    took = seconds_until(lambda: daphne.await_(OVER, seconds=seconds))
    time.sleep(1)
    if not daphne.find("Done"):
        raise NotThere(f"The task came to nothing: {daphne.labels()}")
    daphne.await_("Answer")
    answer = answered()
    asked = thoughts(daphne)[before:]
    print(f"    {question!r} took {took}{', with the model asked for ' + str(asked) if asked else ', and no model was asked'}: {answer!r}", flush=True)
    return answer, asked


def sure(question, *parts, either=()):
    """
    Asks something that a tool of the phone is sure about. The answer has to say all of [parts] and one of
    [either], and it has to be the tool's own: no model is asked for it, so it is the same on every phone.
    """
    answer, asked = ask(question)
    low = answer.lower()
    missing = [part for part in parts if part.lower() not in low]
    if missing or (either and not any(part.lower() in low for part in either)):
        raise NotThere(f"{question!r} was not answered with {missing or either}, but with {answer!r}")
    if asked:
        raise NotThere(f"The model was asked for {asked} about {question!r}, which a tool of the phone knows by itself")
    return answer


step("The phone starts", vital=True)(start)


@step("Things happen on the phone")
def _():
    # A keyboard on the screen, as phones have it. An emulator with keys of its own may show none, and then
    # going back, which puts a keyboard away, closes the page that is being written on.
    daphne.sh("settings put secure show_ime_with_hard_keyboard 1")
    # The battery, as the phone itself tells every app.
    daphne.sh("dumpsys battery unplug; dumpsys battery set level 67")
    seeded["battery"] = " ".join(daphne.sh("dumpsys battery | grep -E 'level|powered'").split())

    # A calendar that belongs to no account, and something in it tomorrow at ten where the phone is.
    now = int(daphne.sh("date +%s"))
    zone = daphne.sh("date +%z")
    ahead = (int(zone[1:3]) * 3600 + int(zone[3:5]) * 60) * (-1 if zone.startswith("-") else 1)
    midnight = ((now + ahead) // 86400 + 1) * 86400 - ahead
    daphne.sh(
        "content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=daphne&account_type=LOCAL'"
        " --bind account_name:s:daphne --bind account_type:s:LOCAL --bind name:s:Mine --bind calendar_displayName:s:Mine"
        " --bind calendar_color:i:-14575885 --bind calendar_access_level:i:700 --bind ownerAccount:s:daphne --bind visible:i:1 --bind sync_events:i:1"
    )
    calendars = rows("content://com.android.calendar/calendars", "_id")
    if calendars:
        calendar = re.search(r"_id=(\d+)", calendars[-1])[1]
        daphne.sh(
            f"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{calendar} --bind title:s:Dentist"
            f" --bind eventLocation:s:Marousi --bind dtstart:l:{(midnight + 10 * 3600) * 1000} --bind dtend:l:{(midnight + 11 * 3600) * 1000}"
            f" --bind eventTimezone:s:UTC"
        )
    seeded["calendar"] = rows("content://com.android.calendar/events", "title:dtstart")

    # Somebody in the contacts, with a number and a birthday.
    daphne.sh("content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:")
    people = rows("content://com.android.contacts/raw_contacts", "_id")
    if people:
        person = max(int(found[1]) for found in (re.search(r"_id=(\d+)", line) for line in people) if found)
        data = "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:%d --bind mimetype:s:vnd.android.cursor.item/%s --bind data1:s:%s"
        daphne.sh(data % (person, "name", "Maria"))
        daphne.sh(data % (person, "phone_v2", f"+30{MARIA}") + " --bind data2:i:2")
        daphne.sh(data % (person, "contact_event", "1990-03-14") + " --bind data2:i:3")
    seeded["contacts"] = rows("content://com.android.contacts/data", "mimetype:data1")

    # A text message comes in the way they do. Where the emulator cannot play that, it is written into the list.
    console("sms", "send", STRANGER, TEXT)
    try:
        daphne.wait(lambda: rows("content://sms/inbox", "address:body"), 40, "did not get the text message")
        seeded["sms"] = "came in over the air"
    except NotThere as lost:
        print(f"    {lost}", flush=True)
        daphne.sh(f"content insert --uri content://sms/inbox --bind address:s:{STRANGER} --bind 'body:s:{TEXT}' --bind read:i:0 --bind date:l:{now * 1000}")
        seeded["sms"] = "written into the list"
    seeded["sms"] += f": {rows('content://sms/inbox', 'address:body:read')}"

    # Somebody calls and gives up.
    console("gsm", "call", MARIA)
    time.sleep(8)
    daphne.picture("rings")
    console("gsm", "cancel", MARIA)
    try:
        daphne.wait(lambda: rows("content://call_log/calls", "number:type"), 30, "did not note the call")
        seeded["calls"] = "rang"
    except NotThere as lost:
        print(f"    {lost}", flush=True)
        daphne.sh(f"content insert --uri content://call_log/calls --bind number:s:{MARIA} --bind type:i:3 --bind date:l:{now * 1000} --bind duration:i:0 --bind new:i:1")
        seeded["calls"] = "written into the list"
    seeded["calls"] += f": {rows('content://call_log/calls', 'number:type')}"

    # Where the phone is, and what it feels.
    daphne.sh("settings put secure location_mode 3; cmd location set-location-enabled true")
    console("geo", "fix", str(LONGITUDE), str(LATITUDE), str(HEIGHT))
    console("sensor", "set", "light", "320")
    console("sensor", "set", "pressure", "1009.5")

    # And something that another app has to say. Not every Android lets the one that is asked here say it.
    daphne.sh("pm grant com.android.shell android.permission.POST_NOTIFICATIONS")
    said = daphne.sh("cmd notification post -S bigtext -t 'Harbour' ferry 'Gate_seven_opens_at_eight'")
    seeded["notification"] = said or "posted"
    daphne.sh("input keyevent KEYCODE_HOME")
    time.sleep(3)
    daphne.picture("filled")
    return "; ".join(f"{what}: {how}" for what, how in seeded.items())[:1500]


step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)
step("A model moves in", vital=True)(lambda: brings_model(daphne))


@step("Nothing on the phone is read before its owner says so")
def _():
    # The first minute asked for what the mesh takes, and for nothing that a tool reads.
    early = [permission for permissions in PERMISSIONS.values() for permission in permissions if granted(permission)]
    if early or LISTENER in daphne.sh("settings get secure enabled_notification_listeners"):
        raise NotThere(f"Android lets the app read before anybody was asked: {early}")
    to_the_tools("From your phone")
    daphne.await_(row("Calendar"))
    time.sleep(2)
    daphne.picture("tools-closed")
    on = [tool for tool, state in daphne.switches.items() if state]
    if on:
        raise NotThere(f"Tools are switched on that nobody has switched on: {on}")
    known = [tool for tool in (*PERMISSIONS, "Notifications", *FREE) if daphne.switched(row(tool)) is None]
    if known:
        print(f"    The screen does not say how these stand: {known}. It lies in {daphne.around(row('Calendar'))}", flush=True)
    daphne.back()
    # Asked about one of them, the agent says that it is closed, in words that no model has made.
    answer, asked = ask("How much battery do I have?")
    if 'The tool "Battery" is switched off.' not in answer or asked:
        raise NotThere(f"A closed tool was answered with {answer!r}, and the model was asked for {asked}")
    return answer


@step("A switch opens a tool, and Android is asked only then")
def _():
    to_the_tools("From your phone")
    daphne.await_(row("Calendar"))
    time.sleep(1)
    # What Android has no question for is open at once.
    daphne.scroll_to(row("Battery"), low=PAGE)
    daphne.tap(row("Battery"))
    switch_on("Battery")
    if daphne.find(ALLOW):
        raise NotThere(f"Android asks something for the battery: {daphne.labels()}")

    # The calendar: Android asks, and the owner says no at first.
    daphne.scroll_to(row("Calendar"), low=PAGE)
    daphne.tap(row("Calendar"))
    daphne.await_(ALLOW)
    question = [label for label in daphne.labels() if "calendar" in label.lower()]
    daphne.picture("asks")
    if not question:
        raise NotThere(f"Android does not ask for the calendar, but: {daphne.labels()}")
    daphne.tap(REFUSE)
    daphne.await_(saying("Android does not give the permission"))
    time.sleep(1)
    daphne.picture("refused")
    if daphne.switched(row("Calendar")) or granted("READ_CALENDAR"):
        raise NotThere(f"The calendar is open after a no: {daphne.switches}")
    # Asked again, they say yes.
    daphne.tap(row("Calendar"))
    daphne.allow_until(row("Calendar"))
    switch_on("Calendar")
    if not granted("READ_CALENDAR") or granted("READ_CONTACTS"):
        raise NotThere("Android was asked for something else than the calendar")

    # All the others at once: one question after the other, and nothing for what needs none.
    daphne.scroll_to("Switch all on", low=PAGE)
    daphne.tap("Switch all on")
    daphne.await_(ALLOW)
    daphne.picture("asks-all")
    daphne.allow_until(row("Calendar"))
    for tool in ("SMS", "Calls", "Contacts", "Location", *FREE):
        switch_on(tool)
    time.sleep(1)
    daphne.picture("tools-open")
    missing = [permissions[0] for tool, permissions in PERMISSIONS.items() if not any(granted(permission) for permission in permissions)]
    if missing:
        raise NotThere(f"Android did not hear the yes for {missing}")
    # Nobody is sent to a page of the settings for having asked for everything.
    daphne.scroll_to(row("Notifications"), back=True, low=PAGE)
    if daphne.switched(row("Notifications")) is not False:
        raise NotThere("The notifications are open although nobody went to the settings for them")
    steps = daphne.switched(row("Steps"))
    return f"question for the calendar: {question}. Steps: {'no counter on this phone' if steps is None else 'switched on' if steps else 'closed'}"


@step("The notifications take a page of Android's settings")
def _():
    to_the_tools("From your phone")
    daphne.await_(row("Calendar"))
    daphne.scroll_to(row("Notifications"), low=PAGE)
    daphne.tap(row("Notifications"))
    # First it is said what this is, and nothing has happened yet.
    daphne.await_(saying("Android gives this access only on a page of its own settings"))
    daphne.scroll_to("Open the settings", low=PAGE)
    time.sleep(1)
    daphne.picture("notices-explained")
    if LISTENER in daphne.sh("settings get secure enabled_notification_listeners"):
        raise NotThere("The app reads notifications before its owner was on the page for it")
    daphne.tap("Open the settings")
    how = "on the page of Android"
    try:
        access = re.compile("Allow notification access", re.IGNORECASE)
        place = daphne.await_(access, saying("AirMesh"), seconds=30)
        time.sleep(2)
        daphne.picture("notices-page")
        if not daphne.find(access):
            # The list of all who may listen, on an Android without a page for each.
            daphne.tap_at(place)
        daphne.tap(access, seconds=30)
        daphne.tap(ALLOW, seconds=30)
        daphne.wait(lambda: LISTENER in daphne.sh("settings get secure enabled_notification_listeners"), 20, "did not hear the yes")
    except NotThere as lost:
        # A page that this test does not understand. What the owner would have done there is done for them.
        print(f"    {lost}", flush=True)
        daphne.picture("notices-page-not-understood")
        daphne.sh(f"cmd notification allow_listener {LISTENER}")
        how = "by a command, because the page was not understood"
    # Back to the sheet. The page of Android has a line called "Notifications" as well, so it is known by its neighbour.
    for _ in range(4):
        if daphne.find(row("Location")):
            break
        daphne.back()
        time.sleep(2)
    # Back in the app, the tool is open without another word.
    switch_on("Notifications", 40)
    time.sleep(1)
    daphne.picture("notices-open")
    daphne.back()
    return f"Allowed {how}"


@step("Notes and lists are switched on like the others, and Android has no question for them")
def _():
    to_the_tools("Reckoning and memory")
    daphne.await_(saying("These work without the internet"))
    for tool in ("Notes", "Lists"):
        daphne.scroll_to(row(tool), low=PAGE)
        daphne.tap(row(tool))
        switch_on(tool)
    if daphne.find(ALLOW):
        raise NotThere(f"Android asks something for a note: {daphne.labels()}")
    time.sleep(1)
    daphne.picture("tools-memory")
    daphne.back()


@step("The agent reads the battery and the calendar")
def _():
    sure("How much battery do I have?", "67%")
    return sure("What is on my calendar tomorrow?", "Dentist", "10:00")


@step("The agent reads the contacts")
def _():
    answer = sure("What is Maria's phone number?", "Maria")
    if MARIA not in re.sub(r"\D", "", answer):
        raise NotThere(f"The number is not in {answer!r}")
    return sure("When is Maria's birthday?", "14 March")


@step("The agent reads the text messages and the calls")
def _():
    sure("Do I have unread SMS?", TEXT)
    return sure("Do I have any missed calls?", "missed", either=("Maria", MARIA))


@step("The agent says where the phone is")
def _():
    # The satellites say it again, for a phone that has only now been allowed to listen.
    console("geo", "fix", str(LONGITUDE), str(LATITUDE), str(HEIGHT))
    return sure("Where am I?", str(LATITUDE)[:5], str(LONGITUDE)[:5])


@step("The agent reads the notifications")
def _():
    # What other apps say right now: the one from above where Android showed it, and what the phone itself
    # says about the text message and the call.
    return sure("What notifications do I have?", "Notifications right now", either=("Harbour", TEXT, "Missed call"))


@step("The agent tells about the phone itself")
def _():
    said = [
        sure("What model is this phone?", f"Android {daphne.sh('getprop ro.build.version.release')}", "Storage"),
        sure("Which apps do I have?", "AirMesh"),
        sure("Is Bluetooth on?", "Bluetooth", "Wi-Fi"),
        # What an emulator feels and when it wakes somebody is up to the emulator: the answers are for whoever reads this.
        sure("How bright is it here?"),
        sure("Which way am I facing?"),
        sure("When does my alarm ring?"),
    ]
    return " | ".join(said)


@step("The agent keeps a note and a list")
def _():
    sure("Remember that the door code is 4821", "Noted", "4821")
    sure("What did I tell you about the door?", "4821")
    sure("Add eggs and cheese to the shopping list", "eggs", "cheese")
    return sure("What is on my shopping list?", "eggs", "cheese")


@step("What is only reckoned needs no switch")
def _():
    sure("Convert 5 miles to km", "8.04672")
    return sure("When is Easter next year?", "Easter Sunday")


@step("A switch that is turned off closes the tool again")
def _():
    to_the_tools("From your phone")
    daphne.await_(row("Calendar"))
    daphne.scroll_to(row("Contacts"), low=PAGE)
    daphne.tap(row("Contacts"))
    daphne.wait(lambda: daphne.switched(row("Contacts")) is False, 30, f"still has the contacts switched on: {daphne.switches}")
    daphne.back()
    answer, asked = ask("How many contacts do I have?")
    if 'The tool "Contacts" is switched off.' not in answer or asked:
        raise NotThere(f"A tool that was closed again was answered with {answer!r}, and the model was asked for {asked}")
    return answer


step("Nothing crashed")(no_crash)
finish()
