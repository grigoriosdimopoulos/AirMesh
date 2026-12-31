#!/usr/bin/env python3
"""
Three emulators whose agents think with a real language model, each with its own copy of it.

Ariadne leads a mesh in which Nikos helps. Nikos has a mesh of his own with Markos in it, so the part
that he gets from Ariadne is split once more. What the model says is not the point here: it is the
smallest there is. The point is that it is computed on the phones, that the parts travel through
Bluetooth, and that an answer made of all of them comes back.

MODEL is the file of the model, in the GGUF format.
"""
import os
import re
import time

from phones import (
    MODEL_NAME as NAME, PACKAGE, PAGE, NotThere, Phone, brings_model, finish, first_minute, gives_task, install, no_crash, saying,
    seconds_until, start, step, thoughts,
)

# The way somebody else gets to see the model: with how much of it is left after it was made small.
LABEL = f"{NAME} · Q4_K_M"
TASK = "Plan a day in Athens"
# What the app puts in front of a parcel for agents, for a phone whose app is too old to know them.
NOTICE = "for the agent of the app"
OVER = re.compile("Done|Came to nothing|Cancelled")

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")
markos = Phone("emulator-5558", "Markos")


def memory(phone):
    """How much the app takes, in MB."""
    found = re.search(r"TOTAL PSS:\s+(\d+)", phone.sh(f"dumpsys meminfo {PACKAGE}"))
    return int(found[1]) // 1024 if found else 0


def befriends(phone, other):
    """A chat is what it takes to ask somebody for their agent."""
    phone.tap("Chats")
    # A message that has just come in is shown on top of the screen for a moment, where the button is.
    time.sleep(6)
    phone.write_to(other.key)
    phone.write(f"Hello {other.name}")
    phone.await_("Delivered", "Read")
    phone.leave_chat()


def invites(lead, helper):
    # Whoever looks at the agents sees the invitation there. Everywhere else they are told.
    helper.tap("Chats")
    lead.tap("Agents")
    lead.scroll_to("Invite")
    lead.tap("Invite")
    lead.await_("Invite to your mesh")
    time.sleep(2)
    lead.picture("invite")
    lead.tap(saying(helper.name))
    helper.await_notification(f"{lead.name} invites you to their mesh", 90)
    lead.await_(saying("Invited"))
    lead.back()
    helper.tap("Agents")
    helper.scroll_to("Join", back=True)
    time.sleep(1)
    helper.picture("invited")
    if helper.notification("invites you"):
        raise NotThere(f"{helper.name} is still told about an invitation that is on the screen")
    helper.tap("Join")
    # The lead hears what the agent thinks with.
    lead.await_(LABEL, seconds=90)


def libraries(phone):
    """Which of its builds of llama.cpp the app of a phone has computed with, as the app has noted it."""
    return set(re.findall(r"AirMeshModel.*computed by (\w+)", phone.log()))


def paces(phone):
    """With how many threads on how many cores the model of a phone has computed, thought by thought."""
    return [(int(threads), int(cores)) for threads, cores in re.findall(r"with (\d+) threads on (\d+) cores", phone.log())]


step("The phones start", vital=True)(start)
step("Installing", vital=True)(install)
step("The first minute with the app", vital=True)(first_minute)


@step("They find each other", vital=True)
def _():
    for phone in (ariadne, nikos, markos):
        phone.await_("2 phones in reach", seconds=180)


@step("Every phone gets a model from a file", vital=True)
def _():
    before = memory(ariadne)
    notes = [f"{phone.name} had it {brings_model(phone)} after picking the file" for phone in (ariadne, nikos, markos)]
    return f"{', '.join(notes)}. A model that rests takes no memory: the app has {memory(ariadne)} MB, and had {before} MB before"


@step("Nikos helps Ariadne, and Markos helps Nikos", vital=True)
def _():
    befriends(ariadne, nikos)
    befriends(nikos, markos)
    invites(nikos, markos)
    invites(ariadne, nikos)
    # Nikos has told her that there is somebody behind him.
    ariadne.await_("Sub-orchestrator of 1 agent", seconds=60)
    time.sleep(1)
    ariadne.picture("mesh")
    nikos.scroll_to("Your agent works for this mesh")
    nikos.picture("both")


@step("A task goes through the mesh and comes back as one answer", vital=True)
def _():
    def with_patience():
        # Emulators without a graphics card think slowly.
        ariadne.await_(saying("Helpers may share"))
        ariadne.tap("1 hour")
        time.sleep(1)
        ariadne.picture("task-new")

    gives_task(ariadne, TASK, with_patience)
    begin = time.time()
    ariadne.picture("task-given")
    # Whoever thinks is shown doing so, on every phone that takes part.
    seen = 0
    while not ariadne.find(OVER):
        if time.time() - begin > 1200:
            raise NotThere(f"The task is not over after 20 minutes: {ariadne.labels()}")
        if seen < 2 and markos.find("Thinking…"):
            seen += 1
            markos.picture("thinking")
        time.sleep(3)
    took = time.time() - begin
    ariadne.picture("task-over")
    if not ariadne.find("Done"):
        raise NotThere(f"The task came to nothing: {ariadne.labels()}")
    ariadne.await_("Answer")
    # The answer of three models is long, and those who wrote it come after it.
    ariadne.scroll_to("Markos", swipes=60, low=PAGE)
    time.sleep(1)
    ariadne.picture("credits")
    labels = ariadne.labels()
    for name in ("Who worked on it", "Ariadne", "Nikos"):
        if name not in labels:
            raise NotThere(f"{name} is not there with Markos: {labels}")
    asked = {phone.name: thoughts(phone) for phone in (ariadne, nikos, markos)}
    # Ariadne splits, does her part and sums up. Nikos splits his part again, and Markos only gets to work.
    if asked["Markos"] != ["PART"] or "PLAN" not in asked["Nikos"] or "SUMMARY" not in asked["Ariadne"]:
        raise NotThere(f"The models were asked for something else than expected: {asked}")
    # The app has faster builds of what it computes with for newer phones. These phones are played by a
    # machine of another kind, which gets the one for everybody. Markos was the last to read his model,
    # so what his app noted about that is certain to be in the log still.
    for phone in (ariadne, nikos, markos):
        if libraries(phone) - {"airmesh_llm"} or not libraries(markos):
            raise NotThere(f"{phone.name} computed with {libraries(phone)}, and Markos with {libraries(markos)}")
    # A model with more threads than there are cores for them takes fifty times as long, so it looks at
    # what the phone leaves it before every step. Two cores stay free for everything else.
    for phone in (ariadne, nikos, markos):
        for threads, cores in paces(phone):
            if not 1 <= threads <= max(1, min(4, cores - 2)):
                raise NotThere(f"The model of {phone.name} computed with {threads} threads on {cores} cores")
    if not paces(markos):
        raise NotThere("The app of Markos has not noted with how many threads its model computed")
    return (
        f"It took {took:.0f} s. The models were asked for {asked}. "
        f"Markos computed with {paces(markos)[-1][0]} threads on {paces(markos)[-1][1]} cores. "
        f"The app of Ariadne has {memory(ariadne)} MB with the model in its memory"
    )


@step("The helpers know what they did")
def _():
    for phone, lead in ((nikos, "Ariadne"), (markos, "Nikos")):
        phone.tap("Agents")
        phone.scroll_to("Your agent has done 1 task for others")
        phone.scroll_to(saying(f"For {lead} · Done"))
        phone.picture("served")
    # The one in the middle can see what it made of its part, and who helped.
    nikos.tap(saying("For Ariadne · Done"))
    nikos.await_("For Ariadne")
    time.sleep(1)
    nikos.picture("in-between")
    nikos.scroll_to("Who does what", swipes=60, low=PAGE)
    nikos.scroll_to("Markos", swipes=60, low=PAGE)
    nikos.picture("in-between-parts")
    nikos.leave_chat()


@step("What agents tell each other is no chat")
def _():
    for phone in (ariadne, nikos, markos):
        # Back to the tabs from wherever it is.
        phone.leave_chat()
        phone.tap("Chats")
        phone.await_(saying("Hello "))
        time.sleep(2)
        if phone.find(saying(NOTICE)) or phone.notification(NOTICE):
            phone.picture("parcel")
            raise NotThere(f"{phone.name} was shown a parcel for agents as a message")
    markos.picture("chats")


@step("The model is still there after the app was killed")
def _():
    before = markos.kill()
    time.sleep(3)
    markos.open()
    markos.await_("Agents", seconds=90)
    after = markos.sh(f"pidof {PACKAGE}")
    if not after or before == after:
        raise NotThere(f"The app was not killed and started again: it was {before} and is {after}")
    markos.tap("Agents")
    markos.scroll_to(NAME)
    if markos.find(saying("was too heavy for this phone")):
        raise NotThere("A model that was not thinking is blamed for the end of the app")
    markos.scroll_to("Your agent has done 1 task for others")
    markos.picture("back")

    def alone():
        # A task without helpers only takes the model of this phone.
        gives_task(markos, "Say hello", lambda: markos.await_("Nobody of your mesh is in reach, so your agent does it alone."))
        markos.await_(OVER, seconds=900)

    note = seconds_until(alone)
    markos.picture("alone")
    if not markos.find("Done"):
        raise NotThere(f"The task came to nothing: {markos.labels()}")
    markos.await_("Answer")
    return f"Alone it took {note}"


@step("An agent has hands and feet")
def _():
    # Nobody has let an agent onto the internet so far, which the switch says further down. Whether a model
    # was asked about tools is up to what the tasks were split into: a part that speaks of a date or of a
    # time may take a tool that needs no internet.
    asked = {phone.name: thoughts(phone).count("TOOLS") for phone in (ariadne, nikos, markos)}
    print(f"    How often the models were asked about tools so far: {asked}", flush=True)
    internet = saying("Internet for the agent")

    def to_the_tools():
        markos.leave_chat()
        markos.tap("Agents")
        # From wherever the page is.
        try:
            markos.scroll_to(internet, swipes=4)
        except NotThere:
            markos.scroll_to(internet, back=True)
        time.sleep(1)

    def did():
        """What the page of a task says that the agent did for it: it stands between the answer and those who wrote it."""
        markos.scroll_to("Who worked on it", swipes=60, low=PAGE)
        time.sleep(1)
        labels = markos.labels()
        return labels[labels.index("What it did") + 1:labels.index("Who worked on it")] if "What it did" in labels else []

    def answered():
        """What the page of a task says that came of it, while its beginning is on the screen."""
        labels = markos.labels()
        if "Answer" not in labels:
            return ""
        end = labels.index("What it did") if "What it did" in labels else len(labels)
        return " ".join(label for label in labels[labels.index("Answer") + 1:end] if label != "Copy")

    to_the_tools()
    markos.picture("tools")
    # What the agent can do is shown by kind, and each kind says on a sheet of its own what it holds.
    kinds = (
        ("With the internet", "These need the internet", ("Weather", "News", "Search", "Wikipedia", "Web page")),
        ("Reckoning and memory", "These work without the internet", ("Calculator", "Dates", "Units")),
    )
    for kind, begins, tools in kinds:
        markos.scroll_to(saying(kind), back=True)
        markos.tap(saying(kind))
        markos.await_(saying(begins))
        time.sleep(2)
        markos.picture(f"tools-{kind.split()[-1]}")
        labels = markos.labels()
        for tool in tools:
            if not any(label.startswith(tool) for label in labels):
                raise NotThere(f"{tool} is not among what the agent of Markos can do {kind.lower()}: {labels}")
        markos.back()
        markos.await_(internet)
    # Nobody is let onto the internet without being asked, which the switch says where a screen can be read that far.
    on = markos.switched(internet)
    if on:
        raise NotThere(f"An agent is on the internet although nobody has let it: {markos.switches}")
    if on is None:
        print(f"    The screen does not say whether the switch is on. It lies in {markos.around(internet)}", flush=True)

    # A calculator needs no internet, and a task with numbers in it may take one.
    def computes():
        gives_task(markos, "How much is 17 times 23?")
        markos.await_(OVER, seconds=900)

    note = f"A sum took {seconds_until(computes)}"
    time.sleep(1)
    markos.picture("sum")
    if not markos.find("Done"):
        raise NotThere(f"The task came to nothing: {markos.labels()}")
    if thoughts(markos).count("TOOLS") != asked["Markos"] + 1:
        raise NotThere(f"The model of Markos was not asked once which tools a sum takes: {thoughts(markos)}")
    answer = answered()
    done = did()
    note += f", for which the agent did {done or 'nothing but think'} and said {answer!r}"
    markos.picture("sum-done")
    # What a model of this size makes of a sum is up to it. What the calculator of the phone made of it is not:
    # it is noted with what came of it, whatever the model thought that would be.
    for at, label in enumerate(done):
        if label == "Calculator" and done[at + 2:at + 3] == ["Done"]:
            sum_ = re.fullmatch(r"(\d+) ([-+*]) (\d+) = (-?\d+)", done[at + 1])
            if " = " not in done[at + 1]:
                raise NotThere(f"What the calculator did does not say what came of it: {done}")
            if sum_ and int(sum_[4]) != {"*": int(sum_[1]) * int(sum_[3]), "+": int(sum_[1]) + int(sum_[3]), "-": int(sum_[1]) - int(sum_[3])}[sum_[2]]:
                raise NotThere(f"The calculator of the phone got it wrong: {done[at + 1]}")

    # Its owner lets it onto the internet. The machine that plays the phones may not have any.
    to_the_tools()
    markos.tap(internet)
    if on is not None:
        markos.wait(lambda: markos.switched(internet), 30, "does not let its agent onto the internet")
    time.sleep(3)
    markos.picture("internet")
    if markos.find("This phone has no connection right now."):
        return note + ". This phone has no way to the internet, so nothing was looked up"

    def looks_up():
        gives_task(markos, "What is the weather in Athens today?")
        markos.await_(OVER, seconds=900)

    note += f". With the internet, the weather took {seconds_until(looks_up)}"
    time.sleep(1)
    markos.picture("weather")
    if not markos.find("Done"):
        raise NotThere(f"The task came to nothing: {markos.labels()}")
    # Nothing in this task is a number: only an agent that is let onto the internet has a tool for it.
    if thoughts(markos).count("TOOLS") < asked["Markos"] + 2:
        raise NotThere(f"The model of Markos was not asked which tools the weather takes: {thoughts(markos)}")
    # Which tool a model of this size reaches for is up to it, and whether the service answers is up to the service.
    answer = answered()
    note += f", for which the agent did {did() or 'nothing but think'} and said {answer!r}"
    markos.picture("weather-done")
    return note


step("Nothing crashed")(no_crash)
finish()
