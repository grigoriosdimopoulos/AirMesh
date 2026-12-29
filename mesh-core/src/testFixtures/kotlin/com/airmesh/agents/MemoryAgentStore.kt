package com.airmesh.agents

import com.airmesh.mesh.NodeId
import java.util.UUID

/** Remembers everything for as long as the test runs. */
class MemoryAgentStore(var habits: Habits = Habits()) : AgentStore {
    val members = LinkedHashMap<NodeId, Member>()
    val leads = LinkedHashMap<NodeId, Lead>()
    val tasks = LinkedHashMap<UUID, Task>()
    val parts = LinkedHashMap<UUID, Part>()

    override suspend fun <T> atOnce(block: suspend () -> T): T = block()
    override suspend fun habits() = habits

    override suspend fun members() = members.values.toList()
    override suspend fun member(node: NodeId) = members[node]
    override suspend fun save(member: Member) {
        members[member.node] = member
    }
    override suspend fun removeMember(node: NodeId) {
        members.remove(node)
    }

    override suspend fun leads() = leads.values.toList()
    override suspend fun lead(node: NodeId) = leads[node]
    override suspend fun save(lead: Lead) {
        leads[lead.node] = lead
    }
    override suspend fun removeLead(node: NodeId) {
        leads.remove(node)
    }

    override suspend fun task(id: UUID) = tasks[id]
    override suspend fun openTasks() = tasks.values.filter { it.stage.open }.sortedBy { it.createdAt }
    override suspend fun save(task: Task) {
        tasks[task.id] = task
    }
    override suspend fun removeTask(id: UUID) {
        tasks.remove(id)
        parts.values.removeAll { it.taskId == id }
    }

    override suspend fun removeServed(endedBefore: Long) {
        tasks.values.filter { it.from != null && !it.stage.open && (it.finishedAt ?: 0) < endedBefore }.forEach { removeTask(it.id) }
    }

    override suspend fun parts(taskId: UUID) = parts.values.filter { it.taskId == taskId }.sortedBy { it.index }
    override suspend fun part(id: UUID) = parts[id]
    override suspend fun save(part: Part) {
        parts[part.id] = part
    }
}
