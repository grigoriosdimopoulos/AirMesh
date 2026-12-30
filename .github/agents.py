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

from phones import PACKAGE, NotThere, Phone, finish, first_minute, install, no_crash, seconds_until, start, step

MODEL = os.environ["MODEL"]
# What the phones call the file, and what the model says it is called.
FILE = "smollm2-135m.gguf"
NAME = "SmolLM2 135M Instruct"
# The way somebody else gets to see it: with how much of it is left after it was made small.
LABEL = f"{NAME} · Q4_K_M"
TASK = "Plan a day in Athens"
# What the app puts in front of a parcel for agents, for a phone whose app is too old to know them.
NOTICE = "for the agent of the app"
OVER = re.compile("Done|Came to nothing|Cancelled")
# How far down the page of a task goes: it has no tabs below it, only the keys of Android.
PAGE = 0.95

ariadne = Phone("emulator-5554", "Ariadne")
nikos = Phone("emulator-5556", "Nikos")
markos = Phone("emulator-5558", "Markos")


def saying(text):
    """Something that says this, alone or among other things: a row that can be tapped is read out as one."""
    return re.compile(f".*{re.escape(text)}.*", re.DOTALL)


def memory(phone):
    """How much the app takes, in MB."""
    found = re.search(r"TOTAL PSS:\s+(\d+)", phone.sh(f"dumpsys meminfo {PACKAGE}"))
    return int(found[1]) // 1024 if found else 0


def brings_model(phone):
    """The file lies where downloads end up, and the user picks it there."""
    pushed = phone.adb("push", MODEL, f"/sdcard/Download/{FILE}", timeout=300)
    if pushed.returncode != 0:
        raise NotThere(f"{phone.name} did not take the file: {pushed.stdout.decode()} {pushed.stderr.decode()}")
    phone.tap("Agents")
    phone.await_("No model yet")
    time.sleep(2)
    phone.picture("agents")
    if phone.find("New task"):
        raise NotThere("A task is offered although there is nobody who could do it")
    phone.scroll_to("Add a model file")
    phone.tap("Add a model file")
    phone.await_("Models in this phone")
    phone.await_("Nothing here yet")
    time.sleep(2)
    phone.tap("Add a model file")
    try:
        phone.tap(FILE, seconds=40)
    except NotThere as lost:
        # The picker of this Android did not start where it was asked to.
        print(f"    {lost}", flush=True)
        phone.picture("picker")
        phone.tap(re.compile("Show roots|Open navigation drawer"))
        phone.tap("Downloads")
        phone.tap(FILE)
    note = seconds_until(lambda: phone.await_(saying("Chosen"), seconds=180))
    time.sleep(1)
    phone.picture("model")
    phone.back()
    phone.await_(NAME)
    phone.await_("Resting")
    return note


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


def thoughts(phone):
    """What the model of a phone was asked for, as the app has noted it. What it answered is in no log."""
    return re.findall(r"AirMeshModel.*: (\w+) took \d+ ms", phone.log())


def libraries(phone):
    """Which of its builds of llama.cpp the app of a phone has computed with, as the app has noted it."""
    return set(re.findall(r"AirMeshModel.*computed by (\w+)", phone.log()))


def paces(phone):
    """With how many threads on how many cores the model of a phone has computed, thought by thought."""
    return [(int(threads), int(cores)) for threads, cores in re.findall(r"with (\d+) threads on (\d+) cores", phone.log())]


def gives_task(phone, text, before=lambda: None):
    """Writes a task into the sheet for it and sends it off. [before] changes what the sheet suggests."""
    phone.scroll_to("New task", back=True)
    phone.tap("New task")
    phone.await_("Who works on it")
    time.sleep(2)
    phone.fill("What should the mesh do?", text)
    if not phone.keyboard():
        raise NotThere(f"{phone.name} has no keyboard to write with")
    phone.hide_keyboard()
    # Going back is for the keyboard alone. The sheet stays, and so does what was written.
    if not phone.find(text) or not phone.find("Who works on it"):
        raise NotThere(f"Going back with the keyboard up took the task away that was being written: {phone.labels()}")
    before()
    phone.tap("Start")
    phone.await_("Task")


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
    # Nothing so far had a number in it, and nobody has let an agent onto the internet: no tool could
    # have helped, so no model was asked which ones a task takes.
    for phone in (ariadne, nikos, markos):
        if "TOOLS" in thoughts(phone):
            raise NotThere(f"The model of {phone.name} was asked about tools that could not help: {thoughts(phone)}")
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
    labels = markos.labels()
    for tool in ("Hands and feet", "Calculator", "Weather", "News", "Search", "Wikipedia", "Web page"):
        if tool not in labels:
            raise NotThere(f"{tool} is not among what the agent of Markos can do: {labels}")
    # That no model was asked about tools so far says that nobody is let onto the internet without being asked.
    # The switch says it as well, where a screen can be read that far.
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
    if thoughts(markos).count("TOOLS") != 1:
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
    if thoughts(markos).count("TOOLS") < 2:
        raise NotThere(f"The model of Markos was not asked which tools the weather takes: {thoughts(markos)}")
    # Which tool a model of this size reaches for is up to it, and whether the service answers is up to the service.
    answer = answered()
    note += f", for which the agent did {did() or 'nothing but think'} and said {answer!r}"
    markos.picture("weather-done")
    return note


step("Nothing crashed")(no_crash)
finish()
