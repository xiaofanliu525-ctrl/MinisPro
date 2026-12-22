package com.openminis.app.experience

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class ExperienceDraft(
    val id: String,
    val name: String,
    val titleZh: String,
    val descriptionZh: String,
    val skillMarkdown: String,
    val sourceSessionId: String,
    val status: String = "pending", // pending | promoted | dismissed
    val createdAtMs: Long = System.currentTimeMillis(),
)

/**
 * Distills reusable `SKILL.md` experience cards from completed multi-step runs
 * (or manual `/learn`), staging them for one-tap promotion into `/var/minis/skills/`.
 */
class ExperienceDistiller(private val context: Context) {

    private val draftsDir = File(context.filesDir, "minispro/experience_drafts").apply { mkdirs() }
    private val skillsHostDir = File(context.filesDir, "minis-global/skills").apply { mkdirs() }
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun createDraft(
        sessionId: String,
        slug: String,
        titleZh: String,
        whenToUseZh: String,
        steps: List<String>,
        pitfalls: List<String>,
        helperScript: String? = null,
    ): ExperienceDraft {
        val cleanSlug = slug.lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').ifEmpty { "lesson-${System.currentTimeMillis() % 10000}" }
        val md = buildString {
            appendLine("---")
            appendLine("name: $cleanSlug")
            appendLine("description: $whenToUseZh")
            appendLine("---")
            appendLine()
            appendLine("# $titleZh")
            appendLine()
            appendLine("## 适用场景")
            appendLine(whenToUseZh)
            appendLine()
            appendLine("## 标准步骤")
            steps.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
            if (pitfalls.isNotEmpty()) {
                appendLine()
                appendLine("## 避坑提醒")
                pitfalls.forEach { appendLine("- $it") }
            }
            if (!helperScript.isNullOrBlank()) {
                appendLine()
                appendLine("## 可复用脚本")
                appendLine("```sh")
                appendLine(helperScript.trim())
                appendLine("```")
            }
        }
        val draft = ExperienceDraft(
            id = "exp_${UUID.randomUUID().toString().take(8)}",
            name = cleanSlug,
            titleZh = titleZh,
            descriptionZh = whenToUseZh,
            skillMarkdown = md,
            sourceSessionId = sessionId,
        )
        File(draftsDir, "${draft.id}.json").writeText(json.encodeToString(draft), Charsets.UTF_8)
        return draft
    }

    fun listPendingDrafts(): List<ExperienceDraft> =
        draftsDir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { runCatching { json.decodeFromString<ExperienceDraft>(it.readText(Charsets.UTF_8)) }.getOrNull() }
            ?.filter { it.status == "pending" }
            ?.sortedByDescending { it.createdAtMs }
            .orEmpty()

    /** Promotes a draft directly into OpenMinis's native skill folder (`/var/minis/skills/<name>/SKILL.md`). */
    fun promoteToSkill(draftId: String): Result<File> {
        val file = File(draftsDir, "$draftId.json")
        if (!file.isFile) return Result.failure(IllegalArgumentException("经验草稿不存在"))
        val draft = json.decodeFromString<ExperienceDraft>(file.readText(Charsets.UTF_8))
        val targetDir = File(skillsHostDir, draft.name).apply { mkdirs() }
        val skillFile = File(targetDir, "SKILL.md")
        skillFile.writeText(draft.skillMarkdown, Charsets.UTF_8)
        file.writeText(json.encodeToString(draft.copy(status = "promoted")), Charsets.UTF_8)
        return Result.success(skillFile)
    }

    fun dismissDraft(draftId: String) {
        val file = File(draftsDir, "$draftId.json")
        if (!file.isFile) return
        val draft = runCatching { json.decodeFromString<ExperienceDraft>(file.readText(Charsets.UTF_8)) }.getOrNull() ?: return
        file.writeText(json.encodeToString(draft.copy(status = "dismissed")), Charsets.UTF_8)
    }
}
