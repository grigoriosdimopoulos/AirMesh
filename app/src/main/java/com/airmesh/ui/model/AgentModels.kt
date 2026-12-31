package com.airmesh.ui.model

import com.airmesh.phone.Gate
import com.airmesh.agents.Call
import com.airmesh.agents.Credit
import com.airmesh.agents.Deed
import com.airmesh.agents.Fit
import com.airmesh.agents.Habits
import com.airmesh.agents.ImportException
import com.airmesh.agents.Mind
import com.airmesh.agents.ModelFile
import com.airmesh.agents.Offer
import com.airmesh.agents.Refusal
import com.airmesh.agents.Stage
import com.airmesh.agents.Standing
import com.airmesh.agents.Step
import com.airmesh.agents.Trouble
import com.airmesh.data.ChatSummary
import com.airmesh.data.LeadEntity
import com.airmesh.data.MemberEntity
import com.airmesh.data.PartEntity
import com.airmesh.data.TaskEntity
import com.airmesh.mesh.NodeId

/** A model on the phone, the way the list of models shows it. */
data class ModelLine(
    val file: String,
    val title: String,
    /** How fine its numbers are and how large it is. */
    val precision: String?,
    val bytes: Long,
    val fit: Fit,
    val converses: Boolean,
    val chosen: Boolean,
)

/** Somebody whose agent works for the user, or was asked to. */
data class CrewLine(
    val node: String,
    val name: String,
    val standing: Standing,
    /** What their agent thinks with. Null without a model, or as long as it has said nothing. */
    val model: String? = null,
    val introduced: Boolean = false,
    /** Takes tasks at the moment. */
    val open: Boolean = false,
    /** How many agents work for it in turn, which makes it a coordinator of its own. */
    val crew: Int = 0,
    val near: Boolean = false,
    /** The tools that its phone lends to the agent of the user. */
    val hands: List<String> = emptyList(),
) {
    val joined: Boolean get() = standing == Standing.JOINED

    /** The agent of the user can use its tools right now. */
    val lends: Boolean get() = joined && near && hands.isNotEmpty()

    /** Can be given a part of a task right now. */
    val ready: Boolean get() = joined && near && open && (model != null || crew > 0)
}

/** Somebody the agent of the user works for, or who has asked for it. */
data class LeadLine(val node: String, val name: String, val standing: Standing, val near: Boolean = false)

/** One task in the list. */
data class TaskLine(
    val id: String,
    val text: String,
    val stage: Stage,
    val council: Boolean,
    val at: Long,
    /** It is over and has not been looked at since. */
    val unseen: Boolean = false,
    /** How many take part in it, and how many of them have answered. */
    val parts: Int = 0,
    val answered: Int = 0,
    /** Who gave it, when it was not the user. */
    val from: String? = null,
)

/** Somebody who could be asked for their agent. */
data class Contact(
    val chatId: Long,
    val name: String,
    val near: Boolean,
    /** Their phone has been around, without which there is no way to reach them. */
    val heard: Boolean,
    /** Null as long as they were not asked. */
    val standing: Standing? = null,
)

data class Importing(val copied: Long, val total: Long)

/** Where a tool stands among the others on screen, and the order of those that the app knows. */
enum class ToolGroup(private val order: List<String>) {
    /** It reads something on the phone of the user. */
    PHONE(listOf("calendar", "sms", "calls", "contacts", "notifications", "location", "battery", "steps", "compass", "sensors", "device", "network", "alarm", "apps")),

    /** What AirMesh itself knows. */
    MESH(listOf("nearby", "chats", "mesh")),

    /** It does something: on the phone at once, or made ready for the owner to set going with a tap. */
    ACTS(listOf("remind", "torch", "sound", "timer", "dial", "text", "message", "event", "open", "navigate")),

    /** Computed, or kept in mind, without the internet. */
    COUNTS(listOf("calculator", "dates", "time", "units", "holidays", "sun", "loan", "random", "words", "notes", "lists")),

    /** It needs the internet. */
    ONLINE(listOf("weather", "news", "search", "wikipedia", "page", "currency", "crypto", "air", "sea", "quakes", "place", "route", "dictionary", "onthisday", "around", "outside"));

    /** The tools of this kind as they are shown. One that this app has not heard of comes after the others. */
    fun of(tools: List<ToolLine>): List<ToolLine> =
        tools.filter { it.group == this }.sortedBy { tool -> order.indexOf(tool.name).let { if (it < 0) order.size else it } }

    companion object {
        fun of(name: String, online: Boolean): ToolGroup = when {
            name in PHONE.order -> PHONE
            name in MESH.order -> MESH
            name in ACTS.order -> ACTS
            online || name in ONLINE.order -> ONLINE
            else -> COUNTS
        }
    }
}

/** Something the agent can do besides thinking. */
data class ToolLine(
    /** What the agents call it among themselves, see [com.airmesh.ui.screens.toolName] for what people call it. */
    val name: String,
    /** It needs the internet. */
    val online: Boolean,
    /** This phone can use it right now. */
    val ready: Boolean,
    /** Somebody whose agent works for the user would do it for them right now. */
    val lent: Boolean = false,
    val group: ToolGroup = ToolGroup.of(name, online),
    /** It reads something of the user, who therefore switches it on and off themselves. */
    val switched: Boolean = false,
    /** They have switched it on. */
    val on: Boolean = false,
    /** Android lets the app look. */
    val granted: Boolean = true,
    /** The phone has nothing that it could read, or this copy of the app was made without it. */
    val missing: Boolean = false,
    /** The second of the two: the phone has it, and the app leaves it alone. */
    val leftOut: Boolean = false,
    /** Something to ask that takes it: in English, and in Greek. */
    val example: Pair<String, String>? = null,
) {
    val usable: Boolean get() = ready || lent

    /** Switched on, and Android does not let it look. */
    val refused: Boolean get() = switched && on && !granted && !missing
}

/** The tools of the agent, and whether it may go online for them. */
data class ToolsState(
    /** The user lets the agent use the internet. */
    val online: Boolean = false,
    /** The phone has a way there at this moment. */
    val connected: Boolean = false,
    val tools: List<ToolLine> = emptyList(),
    /** Those who lend theirs right now. */
    val lenders: List<String> = emptyList(),
)

data class AgentsState(
    val loaded: Boolean = false,
    /** Of the user. */
    val name: String = "",
    val mind: Mind = Mind(null),
    /** The model that was too much for this phone. */
    val fallen: String? = null,
    val models: List<ModelLine> = emptyList(),
    val importing: Importing? = null,
    val importError: ImportException.Reason? = null,
    val habits: Habits = Habits(),
    val tools: ToolsState = ToolsState(),
    val crew: List<CrewLine> = emptyList(),
    val leads: List<LeadLine> = emptyList(),
    val tasks: List<TaskLine> = emptyList(),
    /** How many tasks the agent has done for others lately, and the latest of them. */
    val served: Int = 0,
    val servedTasks: List<TaskLine> = emptyList(),
    val contacts: List<Contact> = emptyList(),
) {
    val hasModel: Boolean get() = mind.model != null

    /** Something is on its way between the agents. */
    val busy: Boolean get() = tasks.any { it.stage.open }

    /** What waits for the user: invitations and answers nobody has read. */
    val news: Int get() = leads.count { it.standing == Standing.ASKED } + tasks.count { it.unseen }
}

/** What one helper does for a task. */
data class PartLine(
    val id: String,
    val helper: String,
    /** The agent of the user does it. */
    val own: Boolean,
    val text: String,
    val step: Step,
    val shared: Int = 0,
    val result: String? = null,
    val credit: Credit? = null,
    val refusal: Refusal? = null,
    /** What the model of this phone has written of it so far, while it writes. */
    val writing: String? = null,
    /** The tool that the agent of this phone is using for it at this moment. */
    val using: Call? = null,
    /** What was done with tools for it. */
    val deeds: List<Deed> = emptyList(),
)

data class TaskState(
    val loaded: Boolean = false,
    val text: String = "",
    val council: Boolean = false,
    val stage: Stage = Stage.WORKING,
    val trouble: Trouble? = null,
    val result: String? = null,
    val parts: List<PartLine> = emptyList(),
    /** What the model of this phone is writing for the task as a whole: its plan or its last words. */
    val writing: String? = null,
    /** The tool that the agent of this phone is using for the task as a whole at this moment. */
    val using: Call? = null,
    /** What the agent of this phone did with its tools for it. */
    val deeds: List<Deed> = emptyList(),
    val createdAt: Long = 0,
    val finishedAt: Long? = null,
    /** How long the model of this phone worked on it. */
    val workMs: Long = 0,
    /** Of the user. */
    val name: String = "",
    val model: String? = null,
    /** Who gave the task, when it was not the user. */
    val from: String? = null,
    /** What the agent got ready for the user to set going with a tap. */
    val offers: List<Offer> = emptyList(),
    /** Those of them that the phone would not take when they were tapped. */
    val stuck: Set<Offer> = emptySet(),
)

fun ModelFile.toLine(chosen: String?) = ModelLine(file, title, precision, bytes, fit, converses, chosen = file == chosen)

fun MemberEntity.toLine(near: Set<NodeId>) = CrewLine(
    node = node,
    name = name,
    standing = Standing.of(standing),
    model = model.takeIf { introduced },
    introduced = introduced,
    open = open,
    crew = crew,
    near = NodeId.parse(node) in near,
    hands = if (introduced) hands.split(' ').filter { it.isNotEmpty() } else emptyList(),
)

/**
 * What the agent can do: on this phone, or through one of the [crew]. Of the tools that read something of
 * the user, those in [switches] are the ones they have switched on, [granted] tells whether Android lets
 * the app look, and for those in [missing] the phone has nothing to read.
 */
fun toolsOf(
    own: List<com.airmesh.agents.Tool>,
    online: Boolean,
    connected: Boolean,
    crew: List<CrewLine>,
    switches: Set<String> = emptySet(),
    granted: (String) -> Boolean = { true },
    missing: Set<String> = emptySet(),
    leftOut: Set<String> = emptySet(),
): ToolsState {
    val lenders = crew.filter { it.lends }
    val absent = missing + leftOut
    return ToolsState(
        online = online,
        connected = connected,
        tools = own.map { tool ->
            val switched = tool.name in Gate.switched
            val on = tool.name in switches
            val may = !switched || tool.name in absent || granted(tool.name)
            // One that goes online for something of the user takes both: the way there, and its own switch.
            val ready = (!tool.online || online && connected) && (!switched || tool.name in absent || (on && may))
            ToolLine(
                tool.name, tool.online, ready,
                lent = !ready && tool.online && lenders.any { tool.name in it.hands },
                switched = switched, on = on, granted = may, missing = tool.name in absent, leftOut = tool.name in leftOut,
                example = tool.shown.takeIf { it.size >= 2 }?.let { it[0].first to it[1].first },
            )
        },
        lenders = if (online && connected) emptyList() else lenders.map { it.name },
    )
}

fun LeadEntity.toLine(near: Set<NodeId>) = LeadLine(node, name, Standing.of(standing), NodeId.parse(node) in near)

fun TaskEntity.toLine(parts: List<PartEntity>, from: String? = null) = TaskLine(
    id = id,
    text = text,
    stage = Stage.of(stage),
    council = council,
    at = finishedAt ?: createdAt,
    unseen = unseen,
    parts = parts.size,
    answered = parts.count { it.result != null },
    from = from,
)

/** Those the user has a chat with, the ones in reach first. */
fun contactsOf(chats: List<ChatSummary>, crew: List<MemberEntity>, near: Set<NodeId>): List<Contact> {
    val standings = crew.associate { it.node to Standing.of(it.standing) }
    return chats.filter { it.code != null }.map { chat ->
        Contact(chat.id, chat.name, near = NodeId.parse(chat.node) in near, heard = chat.node != null, standing = standings[chat.node])
    }.sortedWith(compareByDescending<Contact> { it.near }.thenByDescending { it.heard }.thenBy { it.name.lowercase() })
}
