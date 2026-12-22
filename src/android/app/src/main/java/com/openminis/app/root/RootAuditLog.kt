package com.openminis.app.root

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class RootAuditRecord(
    val id: String,
    val sessionId: String,
    val summaryZh: String,
    val command: String,
    val exitCode: Int,
    val undoCommand: String? = null,
    val undone: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Append-only non-blocking audit log for every Root action (including FULL_AUTO mode),
 * with one-tap undo for reversible operations (freeze/unfreeze, settings, keep-alive).
 */
class RootAuditLog(private val storeFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "minispro/root_audit.jsonl"))

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()

    init {
        storeFile.parentFile?.mkdirs()
    }

    fun record(
        sessionId: String,
        summaryZh: String,
        command: String,
        exitCode: Int,
        undoCommand: String? = null,
    ): RootAuditRecord = synchronized(lock) {
        val entry = RootAuditRecord(
            id = "ra_${UUID.randomUUID().toString().take(8)}",
            sessionId = sessionId,
            summaryZh = summaryZh,
            command = command,
            exitCode = exitCode,
            undoCommand = undoCommand,
        )
        storeFile.appendText(json.encodeToString(entry) + "\n", Charsets.UTF_8)
        entry
    }

    fun list(limit: Int = 100): List<RootAuditRecord> = synchronized(lock) {
        if (!storeFile.isFile) return emptyList()
        storeFile.readLines(Charsets.UTF_8)
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { json.decodeFromString<RootAuditRecord>(it) }.getOrNull() }
            .asReversed()
            .take(limit)
    }

    suspend fun undo(entryId: String): Result<RootCommandResult> {
        val target = list(500).firstOrNull { it.id == entryId }
            ?: return Result.failure(IllegalArgumentException("未找到该 Root 操作记录"))
        val undoCmd = target.undoCommand
            ?: return Result.failure(IllegalStateException("此操作不支持自动撤销"))
        if (target.undone) {
            return Result.failure(IllegalStateException("此操作已经撤销过了"))
        }
        val res = RootShellManager.exec(undoCmd, summaryZh = "撤销：${target.summaryZh}")
        if (res.ok) markUndone(entryId)
        return Result.success(res)
    }

    private fun markUndone(entryId: String) = synchronized(lock) {
        if (!storeFile.isFile) return
        val updated = storeFile.readLines(Charsets.UTF_8).map { line ->
            if (line.isBlank()) return@map line
            val rec = runCatching { json.decodeFromString<RootAuditRecord>(line) }.getOrNull() ?: return@map line
            if (rec.id == entryId) json.encodeToString(rec.copy(undone = true)) else line
        }
        storeFile.writeText(updated.joinToString("\n") + "\n", Charsets.UTF_8)
    }
}
