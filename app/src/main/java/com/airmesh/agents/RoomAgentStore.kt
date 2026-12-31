package com.airmesh.agents

import androidx.room.withTransaction
import com.airmesh.data.AirMeshDatabase
import com.airmesh.data.HabitsEntity
import com.airmesh.data.LeadEntity
import com.airmesh.data.MemberEntity
import com.airmesh.data.PartEntity
import com.airmesh.data.TaskCore
import com.airmesh.data.TaskEntity
import com.airmesh.mesh.NodeId
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

/** Keeps what the agent of an account knows in the file with its chats. */
class RoomAgentStore(
    private val database: AirMeshDatabase,
    /** Called whenever something has been written for good. */
    private val written: () -> Unit = {},
) : AgentStore {
    private val dao = database.agents()

    override suspend fun <T> atOnce(block: suspend () -> T): T = database.withTransaction { block() }.also { written() }

    override suspend fun habits(): Habits = dao.habits()?.toHabits() ?: Habits()

    override suspend fun members(): List<Member> = dao.members().mapNotNull { it.toMember() }
    override suspend fun member(node: NodeId): Member? = dao.member(node.toString())?.toMember()
    override suspend fun save(member: Member) = dao.save(member.toEntity())
    override suspend fun removeMember(node: NodeId) = dao.removeMember(node.toString())

    override suspend fun leads(): List<Lead> = dao.leads().mapNotNull { it.toLead() }
    override suspend fun lead(node: NodeId): Lead? = dao.lead(node.toString())?.toLead()
    override suspend fun save(lead: Lead) = dao.save(lead.toEntity())
    override suspend fun removeLead(node: NodeId) = dao.removeLead(node.toString())

    override suspend fun task(id: UUID): Task? = dao.task(id.toString())?.toTask()
    override suspend fun openTasks(): List<Task> = dao.openTasks().map { it.toTask() }
    override suspend fun save(task: Task) = dao.save(task.toCore())
    override suspend fun removeTask(id: UUID) = dao.removeTask(id.toString())
    override suspend fun removeServed(endedBefore: Long) = dao.removeServed(endedBefore)

    override suspend fun parts(taskId: UUID): List<Part> = dao.parts(taskId.toString()).mapNotNull { it.toPart() }
    override suspend fun part(id: UUID): Part? = dao.part(id.toString())?.toPart()
    override suspend fun save(part: Part) = dao.save(part.toEntity())
}

fun HabitsEntity.toHabits() = Habits(open = open, sharing = sharing, gift = gift)

fun MemberEntity.toMember(): Member? {
    val node = NodeId.parse(node) ?: return null
    return Member(
        node = node,
        name = name,
        address = address,
        standing = Standing.of(standing),
        profile = if (introduced) Profile(model, gift, open, crew, hands.split(' ').filter { it.isNotEmpty() }) else null,
        since = since,
    )
}

fun Member.toEntity() = MemberEntity(
    node = node.toString(),
    name = name,
    address = address,
    standing = standing.code,
    introduced = profile != null,
    model = profile?.model,
    gift = profile?.gift.orEmpty(),
    open = profile?.open ?: false,
    crew = profile?.crew ?: 0,
    since = since,
    // A name is one word of letters, and whatever else arrives is not kept.
    hands = profile?.hands.orEmpty().filter { name -> name.isNotEmpty() && name.all { it.isLetterOrDigit() } }.joinToString(" "),
)

fun LeadEntity.toLead(): Lead? {
    val node = NodeId.parse(node) ?: return null
    return Lead(node, name, address, Standing.of(standing), since)
}

fun Lead.toEntity() = LeadEntity(node.toString(), name, address, standing.code, since)

fun TaskEntity.toTask() = Task(
    id = UUID.fromString(id),
    from = fromNode?.let(NodeId::parse),
    text = text,
    context = context,
    council = council,
    path = path.split(' ').mapNotNull { NodeId.parse(it) },
    budgetMs = budgetMs,
    hops = hops,
    stage = Stage.of(stage),
    createdAt = createdAt,
    waitUntil = waitUntil,
    result = result,
    trouble = trouble?.let(Trouble::of),
    finishedAt = finishedAt,
    workMs = workMs,
    deeds = Deed.read(deeds),
    offers = Offer.read(offers),
)

fun Task.toCore() = TaskCore(
    id = id.toString(),
    fromNode = from?.toString(),
    text = text,
    context = context,
    council = council,
    path = path.joinToString(" "),
    budgetMs = budgetMs,
    hops = hops,
    stage = stage.code,
    createdAt = createdAt,
    waitUntil = waitUntil,
    result = result,
    trouble = trouble?.code,
    finishedAt = finishedAt,
    workMs = workMs,
    deeds = Deed.write(deeds),
    offers = Offer.write(offers),
)

fun PartEntity.toPart(): Part? {
    val helper = NodeId.parse(helper) ?: return null
    return Part(
        id = UUID.fromString(id),
        taskId = UUID.fromString(taskId),
        index = position,
        helper = helper,
        helperName = helperName,
        text = text,
        step = Step.of(step),
        shared = shared,
        result = result,
        credit = credit?.let(Credits::read),
        refusal = refusal?.let(Refusal::of),
        sentAt = sentAt,
        endedAt = endedAt,
        deeds = Deed.read(deeds),
    )
}

fun Part.toEntity() = PartEntity(
    id = id.toString(),
    taskId = taskId.toString(),
    position = index,
    helper = helper.toString(),
    helperName = helperName,
    text = text,
    step = step.code,
    shared = shared,
    result = result,
    credit = credit?.let(Credits::write),
    refusal = refusal?.code,
    sentAt = sentAt,
    endedAt = endedAt,
    deeds = Deed.write(deeds),
)

/** Who worked on something, and who worked for them, as text. */
object Credits {
    fun write(credit: Credit): String = json(credit).toString()

    fun read(text: String): Credit? = try {
        credit(JSONObject(text), depth = 0)
    } catch (e: JSONException) {
        null
    }

    private fun json(credit: Credit): JSONObject = JSONObject()
        .put("n", credit.name)
        .put("m", credit.model ?: JSONObject.NULL)
        .put("t", credit.ms)
        .put("h", JSONArray(credit.helpers.map(::json)))

    private fun credit(json: JSONObject, depth: Int): Credit {
        val helpers = json.optJSONArray("h")?.takeIf { depth < Parcel.MAX_DEPTH + 1 }
        return Credit(
            name = json.getString("n"),
            model = if (json.isNull("m")) null else json.getString("m"),
            ms = json.getLong("t"),
            helpers = List(helpers?.length() ?: 0) { credit(helpers!!.getJSONObject(it), depth + 1) },
        )
    }
}
