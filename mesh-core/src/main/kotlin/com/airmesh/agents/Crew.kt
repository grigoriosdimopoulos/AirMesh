package com.airmesh.agents

import com.airmesh.mesh.Address
import com.airmesh.mesh.NodeId
import java.util.UUID

/** How far two people have got with letting the agent of one work for the other. Stored by [code]. */
enum class Standing(val code: Int) {
    /** Asked, and no answer yet. */
    ASKED(0),
    JOINED(1),
    DECLINED(2),

    /** Was part of it and went. */
    LEFT(3);

    companion object {
        fun of(code: Int) = entries.first { it.code == code }
    }
}

/** Somebody whose agent works for the owner of this phone, or was asked to. */
data class Member(
    val node: NodeId,
    val name: String,
    val address: Address,
    val standing: Standing,
    /** What their agent said about itself the last time. */
    val profile: Profile? = null,
    val since: Long,
)

/** Somebody the agent of this phone works for, or who has asked for it. */
data class Lead(
    val node: NodeId,
    val name: String,
    val address: Address,
    /** [Standing.ASKED] until the owner of this phone has decided. */
    val standing: Standing,
    val since: Long,
)

/** Where a task is on this phone. Stored by [code]. */
enum class Stage(val code: Int) {
    /** The agent splits it into parts for its helpers. */
    PLANNING(0),

    /** The helpers have their parts, and their answers are not all there yet. */
    WAITING(1),

    /** The agent puts the answers together. */
    MERGING(2),

    /** The agent does it by itself. */
    WORKING(3),
    DONE(4),
    FAILED(5),
    CANCELLED(6);

    val open: Boolean get() = this < DONE

    companion object {
        fun of(code: Int) = entries.first { it.code == code }
    }
}

/** Why a task came to nothing. Stored by [code]. */
enum class Trouble(val code: Int) {
    /** This phone has no model, and nobody else answered either. */
    NO_MODEL(1),

    /** The model gave up. */
    BRAIN(2),

    /** Whoever asked had stopped waiting before the agent got to it. */
    TOO_LATE(3);

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code } ?: BRAIN
    }
}

/** Something to do, for the user of this phone or for somebody its agent works for. */
data class Task(
    val id: UUID,
    /** Who gave it. Null for the user of this phone. */
    val from: NodeId? = null,
    val text: String,
    /** The bigger task that this one is a part of, or nothing. */
    val context: String = "",
    /** Everybody gets the whole task, and the answers are compared. Otherwise it is split. */
    val council: Boolean = false,
    /** Those who passed it on before it got here, the one it started with first. */
    val path: List<NodeId> = emptyList(),
    /** How long whoever gave it waits for the answer, zero for as long as it takes. */
    val budgetMs: Long = 0,
    /** How many more times it may be passed on to the helpers of a helper. */
    val hops: Int = 0,
    val stage: Stage,
    val createdAt: Long,
    /** Until when the helpers may take. Nothing while nobody is waited for, or for as long as it takes. */
    val waitUntil: Long? = null,
    val result: String? = null,
    val trouble: Trouble? = null,
    val finishedAt: Long? = null,
    /** How long the model of this phone worked on it. */
    val workMs: Long = 0,
    /** What the agent of this phone did with its tools for it, apart from what is noted with the parts. */
    val deeds: List<Deed> = emptyList(),
    /** What its tools got ready for the owner of this phone to set going. It never leaves the phone. */
    val offers: List<Offer> = emptyList(),
)

/** How far a part of a task has got with the helper it was given to. Stored by [code]. */
enum class Step(val code: Int) {
    /** Still only on this phone. */
    WAITING(0),

    /** At least one other phone carries it. */
    TRAVELLING(1),
    ARRIVED(2),

    /** The helper has said that it is on it. */
    ACCEPTED(3),
    DONE(4),

    /** The agent of this phone does it: it is its own part, or the helper would not or did not in time. */
    OWN(5),

    /** Nobody does it. */
    DROPPED(6);

    /** Still with the helper. */
    val pending: Boolean get() = this < DONE

    companion object {
        fun of(code: Int) = entries.first { it.code == code }
    }
}

/** The part of a task that one helper does. */
data class Part(
    /** Also the id of the task on the phone of the helper. */
    val id: UUID,
    val taskId: UUID,
    val index: Int,
    /** Who it was given to. This phone itself for the part that its own agent takes. */
    val helper: NodeId,
    val helperName: String,
    /** Nothing until the task has been split. */
    val text: String,
    val step: Step,
    /** With how many agents of its own the helper shares it. */
    val shared: Int = 0,
    val result: String? = null,
    val credit: Credit? = null,
    /** Why the helper would not do it, if it said so. */
    val refusal: Refusal? = null,
    /** Null as long as it was not sent to the helper. */
    val sentAt: Long? = null,
    val endedAt: Long? = null,
    /** What was done with tools for it, as far as the one who did it says. */
    val deeds: List<Deed> = emptyList(),
)

/** How the owner of this phone wants their agent to be. */
data class Habits(
    /** Takes tasks from those it works for. */
    val open: Boolean = true,
    /** Shares the tasks it gets with those who work for it. */
    val sharing: Boolean = true,
    /** What it is good at, in the words of its owner. */
    val gift: String = "",
)

/** What an agent has to remember. It has to survive a restart. */
interface AgentStore {
    /** Everything in [block] happens or nothing of it does. */
    suspend fun <T> atOnce(block: suspend () -> T): T

    suspend fun habits(): Habits

    suspend fun members(): List<Member>
    suspend fun member(node: NodeId): Member?
    suspend fun save(member: Member)
    suspend fun removeMember(node: NodeId)

    suspend fun leads(): List<Lead>
    suspend fun lead(node: NodeId): Lead?
    suspend fun save(lead: Lead)
    suspend fun removeLead(node: NodeId)

    suspend fun task(id: UUID): Task?

    /** Tasks that are not over, oldest first. */
    suspend fun openTasks(): List<Task>
    suspend fun save(task: Task)

    /** With its parts. */
    suspend fun removeTask(id: UUID)

    /** Forgets the tasks that were done for others and ended before [endedBefore]. */
    suspend fun removeServed(endedBefore: Long)

    suspend fun parts(taskId: UUID): List<Part>
    suspend fun part(id: UUID): Part?
    suspend fun save(part: Part)
}

/** Sends parcels through the mesh. */
fun interface Post {
    /**
     * Puts [parcel] on its way to [to], where it arrives once at most, however often it is sent with the
     * same [id]. Called inside [AgentStore.atOnce], and has to keep the parcel just as safely.
     */
    suspend fun send(id: UUID, to: Address, parcel: Parcel)
}

/** Something the owner of the phone may want to hear about. */
sealed interface AgencyEvent {
    /** Somebody asks for the agent of this phone. */
    data class Invited(val lead: Lead) : AgencyEvent

    /** Somebody has answered an invitation. */
    data class Answered(val member: Member) : AgencyEvent

    /** A task of the user of this phone is over. */
    data class Finished(val task: Task) : AgencyEvent

    /** The agent has done a task for [lead]. */
    data class Served(val lead: NodeId, val task: Task) : AgencyEvent
}

/** What the model is writing right now, or what the agent is doing instead. */
data class Writing(
    val taskId: UUID,
    /** Set while it does the part of a helper that did not answer. */
    val partId: UUID?,
    val stage: Stage,
    val text: String,
    /** The tool that is being used at this moment. */
    val using: Call? = null,
)
