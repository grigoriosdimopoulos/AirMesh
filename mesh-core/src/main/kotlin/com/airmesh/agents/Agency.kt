package com.airmesh.agents

import com.airmesh.mesh.Address
import com.airmesh.mesh.NodeId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * The agent of one account: the model of its phone, the agents of other phones that work for it, and
 * those it works for in turn.
 *
 * A task of the user is split among the helpers and the agent itself. A helper who has helpers of its
 * own splits its part once more. The answers come back the same way and are put together at every step:
 * what was split becomes one text with a section for every part, and where everybody answered the same
 * task the model makes one answer out of all. Whoever does not answer in time is replaced by the model of
 * the phone that waited, so a task ends even when everybody else has walked away.
 *
 * Everything is written down before anything is sent, and all of it goes on after a restart.
 */
class Agency(
    private val self: NodeId,
    private val name: () -> String,
    private val store: AgentStore,
    private val post: Post,
    /** The model of this phone, or null when it has none. */
    private val brain: () -> Brain?,
    /** Who can be reached at this moment. Nobody else is given a part of a task that somebody waits for. */
    private val near: () -> Set<NodeId>,
    private val clock: () -> Long = System::currentTimeMillis,
    private val tickMs: Long = 15_000,
) {
    /** One thing for the model to do. */
    private class Chore(val task: Task, val part: Part?, val thought: Thought)

    /** What the model is busy with. */
    private class Doing(val taskId: UUID, val partId: UUID?, val job: Job)

    private val running = Mutex()
    private val gate = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val news = ArrayList<AgencyEvent>()
    private var doing: Doing? = null
    private var sweptAt = 0L

    private val _writing = MutableStateFlow<Writing?>(null)

    /** What the model is writing at this moment. */
    val writing: StateFlow<Writing?> = _writing.asStateFlow()

    private val _events = MutableSharedFlow<AgencyEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<AgencyEvent> = _events.asSharedFlow()

    /**
     * Lets the model work on one thing after the other until the calling coroutine is cancelled. Called a
     * second time, it waits for the first to have ended.
     */
    suspend fun run(): Unit = running.withLock {
        try {
            coroutineScope {
                launch {
                    while (isActive) {
                        change { tick() }
                        delay(tickMs)
                    }
                }
                while (isActive) {
                    val job = gate.withLock {
                        val chore = store.atOnce { nextChore() } ?: return@withLock null
                        launch(start = CoroutineStart.LAZY) { perform(chore) }.also { doing = Doing(chore.task.id, chore.part?.id, it) }
                    }
                    if (job == null) {
                        wake.receive()
                        continue
                    }
                    job.join()
                    gate.withLock { doing = null }
                    _writing.value = null
                }
            }
        } finally {
            doing = null
            _writing.value = null
        }
    }

    // The crew -------------------------------------------------------------------------------

    /** Asks [address] to let their agent work for the owner of this phone. */
    suspend fun invite(address: Address, name: String) = change {
        if (address.node == self) return@change
        if (store.member(address.node)?.standing == Standing.JOINED) return@change
        store.save(Member(address.node, name, address, Standing.ASKED, since = clock()))
        post.send(UUID.randomUUID(), address, Parcel.Invite)
    }

    /** Takes [node] out of those who work for the owner of this phone, or takes an invitation back. */
    suspend fun dismiss(node: NodeId) = change {
        val member = store.member(node) ?: return@change
        store.removeMember(node)
        if (member.standing == Standing.ASKED || member.standing == Standing.JOINED) {
            post.send(UUID.randomUUID(), member.address, Parcel.Dismiss)
        }
        withoutHelper(node)
        if (member.standing == Standing.JOINED) tellLeads()
    }

    /** Whether the agent of this phone works for [lead] from now on. */
    suspend fun answer(lead: NodeId, joins: Boolean) = change {
        val asked = store.lead(lead)?.takeIf { it.standing == Standing.ASKED } ?: return@change
        if (joins) store.save(asked.copy(standing = Standing.JOINED, since = clock())) else store.removeLead(lead)
        post.send(UUID.randomUUID(), asked.address, Parcel.Answer(joins, profile()))
    }

    /** The agent of this phone does not work for [lead] any more. */
    suspend fun leave(lead: NodeId) = change {
        val known = store.lead(lead) ?: return@change
        store.removeLead(lead)
        post.send(UUID.randomUUID(), known.address, if (known.standing == Standing.JOINED) Parcel.Leave else Parcel.Answer(false, profile()))
        store.openTasks().filter { it.from == lead }.forEach { stop(it) }
    }

    /** Has to be called when the model or the [Habits] have changed, so that the others hear of it. */
    suspend fun changed() = change { tellLeads() }

    private suspend fun tellLeads() {
        val profile = profile()
        store.leads().filter { it.standing == Standing.JOINED }.forEach {
            post.send(UUID.randomUUID(), it.address, Parcel.News(profile))
        }
    }

    private suspend fun profile(): Profile {
        val habits = store.habits()
        val crew = if (habits.sharing) store.members().count { it.standing == Standing.JOINED } else 0
        return Profile(brain()?.model, habits.gift, habits.open, crew)
    }

    // Tasks of the user ----------------------------------------------------------------------

    /**
     * Starts a task of the user of this phone and returns its id.
     *
     * @param council everybody answers the whole task and the answers are compared, instead of everybody
     *   doing a part of it
     * @param helpers who of those that work for the user takes part. With nobody, the model of this phone
     *   does it alone
     * @param withMe whether the model of this phone takes a part as well, apart from splitting the task
     *   and putting the answers together
     * @param mayShare whether helpers may pass their parts on to helpers of their own
     * @param waitMs how long helpers may take before this phone does their parts itself, zero for as long
     *   as it takes
     */
    suspend fun start(
        text: String,
        council: Boolean = false,
        helpers: List<NodeId> = emptyList(),
        withMe: Boolean = true,
        mayShare: Boolean = true,
        waitMs: Long = DEFAULT_WAIT_MS,
    ): UUID = change {
        val members = helpers.distinct().mapNotNull { store.member(it) }.filter { it.standing == Standing.JOINED }
        val task = Task(
            id = UUID.randomUUID(),
            text = text.trim().take(Parcel.MAX_TEXT),
            council = council,
            budgetMs = waitMs.coerceAtLeast(0),
            hops = if (mayShare) Parcel.MAX_DEPTH else 0,
            stage = Stage.WORKING,
            createdAt = clock(),
        )
        begin(task, members.take(Parcel.MAX_CREW), withMe)
        task.id
    }

    /**
     * Stops waiting. For helpers: what is missing is done by this phone, or left out when it has no model.
     * For the model that makes one answer out of theirs: their answers are taken as they are.
     */
    suspend fun hurry(taskId: UUID) = change {
        val task = store.task(taskId) ?: return@change
        when (task.stage) {
            Stage.WAITING -> {
                store.parts(taskId).filter { it.step.pending }.forEach { giveUp(it, null) }
                settle(task)
            }
            Stage.MERGING -> {
                doing?.takeIf { it.taskId == taskId }?.job?.cancel()
                finish(task, Stage.DONE, together(task, null))
            }
            else -> Unit
        }
    }

    suspend fun cancel(taskId: UUID) = change {
        store.task(taskId)?.takeIf { it.stage.open }?.let { stop(it) }
    }

    suspend fun delete(taskId: UUID) = change {
        store.task(taskId)?.takeIf { it.stage.open }?.let { stop(it) }
        store.removeTask(taskId)
    }

    // From the mesh --------------------------------------------------------------------------

    /** Has stored everything it has to when it returns. The same parcel may come twice. */
    suspend fun receive(from: Address, fromName: String, parcel: Parcel) = change {
        val node = from.node
        when (parcel) {
            Parcel.Invite -> {
                val known = store.lead(node)
                when (known?.standing) {
                    // They may have lost the answer, or the phone they asked from.
                    Standing.JOINED -> post.send(UUID.randomUUID(), from, Parcel.Answer(true, profile()))
                    Standing.ASKED -> store.save(known.copy(name = fromName, address = from))
                    else -> Lead(node, fromName, from, Standing.ASKED, clock()).let {
                        store.save(it)
                        news += AgencyEvent.Invited(it)
                    }
                }
            }
            is Parcel.Answer -> {
                val member = store.member(node)
                if (member == null) {
                    // Said yes to an invitation that was taken back in the meantime.
                    if (parcel.joins) post.send(UUID.randomUUID(), from, Parcel.Dismiss)
                    return@change
                }
                val standing = if (parcel.joins) Standing.JOINED else Standing.DECLINED
                val answered = member.copy(
                    name = fromName,
                    address = from,
                    standing = standing,
                    profile = parcel.profile.takeIf { parcel.joins },
                    since = if (standing == member.standing) member.since else clock(),
                )
                store.save(answered)
                if (standing != member.standing) {
                    news += AgencyEvent.Answered(answered)
                    tellLeads()
                }
                if (!parcel.joins) withoutHelper(node)
            }
            is Parcel.News -> {
                val member = store.member(node)?.takeIf { it.standing == Standing.JOINED }
                if (member == null) {
                    post.send(UUID.randomUUID(), from, Parcel.Dismiss)
                } else {
                    store.save(member.copy(name = fromName, profile = parcel.profile))
                }
            }
            Parcel.Leave -> gone(node)
            Parcel.Dismiss -> if (store.lead(node) != null) {
                store.removeLead(node)
                store.openTasks().filter { it.from == node }.forEach { stop(it) }
            }
            is Parcel.Assign -> take(from, parcel)
            is Parcel.Accept -> store.part(parcel.id)?.takeIf { it.helper == node && it.step.pending }?.let {
                store.save(it.copy(step = Step.ACCEPTED, shared = parcel.shared))
            }
            is Parcel.Result -> {
                val part = store.part(parcel.id)?.takeIf { it.helper == node } ?: return@change
                // Also when this phone has started on it itself in the meantime, as long as it is not done.
                if (!part.step.pending && !(part.step == Step.OWN && part.result == null)) return@change
                val task = store.task(part.taskId)?.takeIf { it.stage == Stage.WAITING } ?: return@change
                if (parcel.text.isBlank()) {
                    if (part.step.pending) giveUp(part, Refusal.FAILED)
                } else {
                    store.save(part.copy(step = Step.DONE, result = parcel.text, credit = parcel.credit, endedAt = clock()))
                    doing?.takeIf { it.partId == part.id }?.job?.cancel()
                }
                settle(task)
            }
            is Parcel.Decline -> {
                val part = store.part(parcel.id)?.takeIf { it.helper == node && it.step.pending }
                val task = part?.let { store.task(it.taskId) }?.takeIf { it.stage == Stage.WAITING }
                if (part != null && task != null) {
                    giveUp(part, parcel.reason)
                    settle(task)
                }
                // It does not work for the owner of this phone any more, and the word of it got lost.
                if (parcel.reason == Refusal.STRANGER && store.member(node)?.standing == Standing.JOINED) gone(node)
            }
            is Parcel.Cancel -> {
                val task = store.task(parcel.id)
                when {
                    task != null -> if (task.from == node && task.stage.open) stop(task)
                    // It overtook the task that it is about, which must not start when it gets here.
                    store.lead(node)?.standing == Standing.JOINED -> store.save(
                        Task(parcel.id, node, text = "", stage = Stage.CANCELLED, createdAt = clock(), finishedAt = clock()),
                    )
                }
            }
            Parcel.Unknown -> Unit
        }
    }

    /** A parcel with this id has left this phone. */
    suspend fun handedOver(messageId: UUID) = change {
        store.part(messageId)?.takeIf { it.step == Step.WAITING }?.let { store.save(it.copy(step = Step.TRAVELLING)) }
    }

    /** A parcel with this id has arrived. */
    suspend fun arrived(messageId: UUID) = change {
        store.part(messageId)?.takeIf { it.step < Step.ARRIVED }?.let { store.save(it.copy(step = Step.ARRIVED)) }
    }

    /** Whoever works for the owner of this phone says that they do not. */
    private suspend fun gone(node: NodeId) {
        val member = store.member(node)?.takeIf { it.standing == Standing.ASKED || it.standing == Standing.JOINED } ?: return
        store.save(member.copy(standing = Standing.LEFT, since = clock()))
        withoutHelper(node)
        if (member.standing == Standing.JOINED) tellLeads()
    }

    private suspend fun take(from: Address, assign: Parcel.Assign) {
        if (store.task(assign.id) != null) return
        suspend fun decline(reason: Refusal) = post.send(derived("decline", assign.id), from, Parcel.Decline(assign.id, reason))
        val habits = store.habits()
        when {
            store.lead(from.node)?.standing != Standing.JOINED -> return decline(Refusal.STRANGER)
            !habits.open -> return decline(Refusal.PAUSED)
            self in assign.path -> return decline(Refusal.LOOP)
            assign.text.isBlank() -> return decline(Refusal.FAILED)
            store.openTasks().count { it.from != null } >= MAX_SERVING -> return decline(Refusal.BUSY)
        }
        val reachable = if (habits.sharing && assign.hops > 0) near() else emptySet()
        val helpers = store.members().filter { member ->
            member.standing == Standing.JOINED && member.node in reachable && member.node != from.node && member.node !in assign.path &&
                member.profile?.let { it.open && (it.model != null || it.crew > 0) } != false
        }.take(Parcel.MAX_CREW)
        if (helpers.isEmpty() && brain() == null) return decline(Refusal.NO_MODEL)

        val task = Task(
            id = assign.id,
            from = from.node,
            text = assign.text,
            context = assign.context,
            council = assign.council,
            path = assign.path,
            budgetMs = assign.budgetMs,
            hops = assign.hops,
            stage = Stage.WORKING,
            createdAt = clock(),
        )
        begin(task, helpers, withMe = true)
        post.send(derived("accept", assign.id), from, Parcel.Accept(assign.id, helpers.size))
    }

    // How a task goes its way -----------------------------------------------------------------

    private suspend fun begin(task: Task, helpers: List<Member>, withMe: Boolean) {
        if (helpers.isEmpty()) return store.save(task.copy(stage = Stage.WORKING))
        val mind = brain() != null
        val parts = helpers.mapIndexedTo(ArrayList()) { index, member ->
            Part(UUID.randomUUID(), task.id, index, member.node, member.name, text = "", step = Step.WAITING)
        }
        if (withMe && mind) parts += Part(UUID.randomUUID(), task.id, parts.size, self, name(), text = "", step = Step.OWN)
        when {
            // Nothing to split when everybody answers all of it, or when there is only one to do it.
            task.council || parts.size == 1 -> handOut(task, parts.map { it.copy(text = task.text) })
            // Without a model nobody could split it. Then everybody gets all of it.
            !mind -> handOut(task.copy(council = true), parts.map { it.copy(text = task.text) })
            else -> {
                store.save(task.copy(stage = Stage.PLANNING))
                parts.forEach { store.save(it) }
            }
        }
    }

    private suspend fun handOut(task: Task, parts: List<Part>) {
        // Whoever passes a task on needs some of the time for itself.
        val wait = if (task.from == null) task.budgetMs else task.budgetMs * 3 / 5
        val now = clock()
        parts.forEach { part ->
            val member = if (part.helper == self) null else store.member(part.helper)?.takeIf { it.standing == Standing.JOINED }
            when {
                part.text.isBlank() -> store.save(part.copy(step = Step.DROPPED, endedAt = now))
                part.helper == self -> store.save(part.copy(step = Step.OWN))
                // Went while the task was being split.
                member == null -> giveUp(part, null)
                else -> {
                    store.save(part.copy(step = Step.WAITING, sentAt = now))
                    post.send(
                        part.id,
                        member.address,
                        Parcel.Assign(
                            id = part.id,
                            text = part.text,
                            context = if (part.text == task.text) task.context else task.text.take(Parcel.MAX_CONTEXT),
                            council = task.council,
                            path = task.path + self,
                            budgetMs = wait,
                            hops = (task.hops - 1).coerceAtLeast(0),
                        ),
                    )
                }
            }
        }
        val waiting = task.copy(stage = Stage.WAITING, waitUntil = if (wait > 0) now + wait else null)
        store.save(waiting)
        settle(waiting)
    }

    /** The helper will not do [part], or not in time. This phone does it if it can. */
    private suspend fun giveUp(part: Part, refusal: Refusal?) {
        val mind = brain() != null
        store.save(part.copy(step = if (mind) Step.OWN else Step.DROPPED, refusal = refusal, endedAt = if (mind) null else clock()))
    }

    private suspend fun withoutHelper(node: NodeId) {
        store.openTasks().filter { it.stage == Stage.WAITING }.forEach { task ->
            val parts = store.parts(task.id).filter { it.helper == node && it.step.pending }
            parts.forEach { giveUp(it, null) }
            if (parts.isNotEmpty()) settle(task)
        }
    }

    /** Goes on with [task] once nobody is expected to answer any more. */
    private suspend fun settle(task: Task) {
        val parts = store.parts(task.id)
        if (parts.any { it.step.pending || (it.step == Step.OWN && it.result == null) }) return
        // Those who were not waited for can stop.
        parts.filter { it.step != Step.DONE && it.sentAt != null && it.refusal == null }.forEach { recall(it) }
        val results = parts.filter { it.result != null }
        when {
            // Nobody has done anything, so it is as if there had been nobody to ask.
            results.isEmpty() -> store.save(task.copy(stage = Stage.WORKING, waitUntil = null))
            results.size == 1 -> finish(task, Stage.DONE, results.single().result)
            // Whoever passes on what others split further has no need to say anything about it.
            !task.council && task.from != null -> finish(task, Stage.DONE, together(task, null))
            else -> store.save(task.copy(stage = Stage.MERGING, waitUntil = null))
        }
    }

    /**
     * The answer to [task] out of what was done for its parts, with what the model had to [say] about it:
     * all of the answer in a council, and a few sentences on top otherwise.
     */
    private suspend fun together(task: Task, say: String?): String {
        val done = store.parts(task.id).filter { it.result != null }
        if (task.council) return say ?: Briefs.side(done.map { it.helperName to it.result!! })
        // What goes on to somebody else has to fit into a parcel.
        val limit = if (task.from == null) Int.MAX_VALUE else Parcel.MAX_TEXT - 100
        val sections = Briefs.assembled(done.map { Briefs.heading(it.text) to it.result!! }, limit)
        return if (say == null) sections else "$say\n\n$sections"
    }

    private suspend fun tick() {
        val now = clock()
        store.openTasks().forEach { task ->
            val busy = doing?.taskId == task.id
            when {
                task.stage == Stage.WAITING -> if (task.waitUntil != null && now >= task.waitUntil) {
                    store.parts(task.id).filter { it.step.pending }.forEach { giveUp(it, null) }
                    settle(task.copy(waitUntil = null).also { store.save(it) })
                }
                // Whoever asked has done it without this phone long ago.
                task.from != null && task.budgetMs > 0 && !busy && now - task.createdAt > task.budgetMs * 2 ->
                    finish(task, Stage.FAILED, trouble = Trouble.TOO_LATE)
            }
        }
        if (now - sweptAt >= SWEEP_EVERY_MS) {
            sweptAt = now
            store.removeServed(now - KEEP_SERVED_MS)
        }
    }

    private suspend fun stop(task: Task) {
        store.save(task.copy(stage = Stage.CANCELLED, waitUntil = null, finishedAt = clock()))
        store.parts(task.id).filter { it.step.pending || (it.step == Step.OWN && it.result == null) }.forEach { part ->
            store.save(part.copy(step = Step.DROPPED, endedAt = clock()))
            if (part.sentAt != null && part.refusal == null) recall(part)
        }
        doing?.takeIf { it.taskId == task.id }?.job?.cancel()
    }

    /** Tells the helper that nobody waits for [part] any more. Those who went have stopped by themselves. */
    private suspend fun recall(part: Part) {
        val member = store.member(part.helper)?.takeIf { it.standing == Standing.JOINED } ?: return
        post.send(derived("cancel", part.id), member.address, Parcel.Cancel(part.id))
    }

    private suspend fun finish(task: Task, stage: Stage, result: String? = null, trouble: Trouble? = null) {
        val finished = task.copy(stage = stage, result = result, trouble = trouble, waitUntil = null, finishedAt = clock())
        store.save(finished)
        if (finished.from == null) {
            news += AgencyEvent.Finished(finished)
            return
        }
        // Somebody who is not worked for any more does not get an answer either.
        val lead = store.lead(finished.from)?.takeIf { it.standing == Standing.JOINED } ?: return
        if (result != null) {
            val helpers = store.parts(task.id).filter { it.step == Step.DONE && it.result != null }
                .map { it.credit ?: Credit(it.helperName, null, 0) }
            val credit = Credit(name(), brain()?.model?.takeIf { finished.workMs > 0 }, finished.workMs, helpers)
            post.send(derived("result", task.id), lead.address, Parcel.Result(task.id, result, credit))
            news += AgencyEvent.Served(lead.node, finished)
        } else if (trouble != Trouble.TOO_LATE) {
            val reason = if (trouble == Trouble.NO_MODEL) Refusal.NO_MODEL else Refusal.FAILED
            post.send(derived("decline", task.id), lead.address, Parcel.Decline(task.id, reason))
        }
    }

    // The model at work ----------------------------------------------------------------------

    /** The tasks of the owner of the phone come before those of others. */
    private suspend fun nextChore(): Chore? {
        val gift = store.habits().gift
        for (task in store.openTasks().sortedBy { it.from != null }) {
            val parts = store.parts(task.id)
            when (task.stage) {
                Stage.PLANNING -> {
                    val gifts = parts.map { if (it.helper == self) gift else store.member(it.helper)?.profile?.gift.orEmpty() }
                    return Chore(task, null, Briefs.plan(task.text, task.context, gifts))
                }
                Stage.WORKING -> {
                    val thought = if (task.from == null) Briefs.alone(task.text, gift) else Briefs.work(task.text, task.context, gift)
                    return Chore(task, null, thought)
                }
                Stage.WAITING -> parts.firstOrNull { it.step == Step.OWN && it.result == null }?.let { part ->
                    val context = if (part.text == task.text) task.context else task.text
                    return Chore(task, part, Briefs.work(part.text, context, gift))
                }
                Stage.MERGING -> {
                    val done = parts.filter { it.result != null }
                    val thought = when {
                        task.council -> Briefs.verdict(task.text, done.map { it.result!! })
                        else -> Briefs.summary(task.text, done.map { Briefs.heading(it.text) to it.result!! })
                    }
                    return Chore(task, null, thought)
                }
                else -> Unit
            }
        }
        return null
    }

    private suspend fun perform(chore: Chore) {
        val brain = brain()
        val started = clock()
        val answer: String? = if (brain == null) null else try {
            val text = StringBuilder()
            _writing.value = Writing(chore.task.id, chore.part?.id, chore.task.stage, "")
            val whole = brain.think(chore.thought) { piece ->
                text.append(piece)
                _writing.value = Writing(chore.task.id, chore.part?.id, chore.task.stage, text.toString())
            }
            (if (chore.thought.asked == Asked.PLAN) whole.trim() else Briefs.tidy(whole)).ifEmpty { null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val ms = clock() - started
        change {
            // What has happened to the task in the meantime decides whether the answer still counts.
            val task = store.task(chore.task.id)?.takeIf { it.stage == chore.task.stage } ?: return@change
            val worked = task.copy(workMs = task.workMs + ms)
            when {
                chore.part != null -> {
                    val part = store.part(chore.part.id)?.takeIf { it.step == Step.OWN && it.result == null } ?: return@change
                    store.save(if (answer != null) part.copy(result = answer, endedAt = clock()) else part.copy(step = Step.DROPPED, endedAt = clock()))
                    store.save(worked)
                    settle(worked)
                }
                task.stage == Stage.PLANNING -> planned(worked, answer)
                task.stage == Stage.WORKING -> when {
                    answer != null -> finish(worked, Stage.DONE, answer)
                    else -> finish(worked, Stage.FAILED, trouble = if (brain == null) Trouble.NO_MODEL else Trouble.BRAIN)
                }
                // When the model has nothing to say, the answers stand for themselves.
                task.stage == Stage.MERGING -> finish(worked, Stage.DONE, together(worked, answer))
            }
        }
    }

    private suspend fun planned(task: Task, plan: String?) {
        val parts = store.parts(task.id)
        val texts = plan?.let { Briefs.parts(it, parts.size) }.orEmpty()
        if (texts.size < 2) {
            // No plan that could be used. Then everybody gets all of it, and the answers are compared.
            return handOut(task.copy(council = true), parts.map { it.copy(text = task.text) })
        }
        handOut(task, parts.mapIndexed { index, part -> part.copy(text = texts.getOrElse(index) { "" }) })
    }

    // ---------------------------------------------------------------------------------------

    private suspend fun <T> change(block: suspend () -> T): T {
        val (result, happened) = gate.withLock {
            try {
                store.atOnce(block) to news.toList()
            } finally {
                news.clear()
            }
        }
        happened.forEach { _events.tryEmit(it) }
        wake.trySend(Unit)
        return result
    }

    companion object {
        /** How long helpers get unless the user says otherwise. */
        const val DEFAULT_WAIT_MS = 15 * 60_000L

        /** How many tasks of others may wait on this phone at a time. */
        const val MAX_SERVING = 12

        private const val SWEEP_EVERY_MS = 3_600_000L
        private const val KEEP_SERVED_MS = 3 * 24 * 3_600_000L

        /** The same id for the same thing, so that saying it twice arrives once. */
        private fun derived(what: String, id: UUID): UUID = UUID.nameUUIDFromBytes("airmesh agents $what $id".toByteArray())
    }
}
