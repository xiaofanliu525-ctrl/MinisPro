package com.openminis.app.experience

import android.content.Context
import com.minispro.core.skydive.SkyDiveAction
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AppUiShortcut(
    val id: String,
    val packageName: String,
    val screenSignature: String,
    val goalKeywords: List<String>,
    val actions: List<SkyDiveAction>,
    val successCount: Int = 1,
    val lastUsedMs: Long = System.currentTimeMillis(),
)

/**
 * Caches proven multi-step UI navigation paths per App so SkyDive gets
 * faster and more reliable every time it revisits a known app screen.
 */
class AppShortcutCache(private val storeFile: File) {

    constructor(context: Context) : this(File(context.filesDir, "minispro/app_shortcuts.json"))

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val lock = Any()

    init {
        storeFile.parentFile?.mkdirs()
    }

    fun recordSuccess(
        packageName: String,
        screenSignature: String,
        goalKeywords: List<String>,
        actions: List<SkyDiveAction>,
    ) = synchronized(lock) {
        val all = loadAll().toMutableList()
        val existingIdx = all.indexOfFirst {
            it.packageName == packageName && it.screenSignature == screenSignature && it.goalKeywords.toSet() == goalKeywords.toSet()
        }
        if (existingIdx >= 0) {
            val prev = all[existingIdx]
            all[existingIdx] = prev.copy(
                actions = actions,
                successCount = prev.successCount + 1,
                lastUsedMs = System.currentTimeMillis(),
            )
        } else {
            all.add(
                AppUiShortcut(
                    id = "sc_${System.currentTimeMillis()}",
                    packageName = packageName,
                    screenSignature = screenSignature,
                    goalKeywords = goalKeywords.map { it.lowercase() },
                    actions = actions,
                ),
            )
        }
        storeFile.writeText(json.encodeToString(all.takeLast(300)), Charsets.UTF_8)
    }

    fun findBest(packageName: String, goalText: String): AppUiShortcut? = synchronized(lock) {
        val lower = goalText.lowercase()
        loadAll()
            .filter { it.packageName == packageName && it.goalKeywords.any { kw -> lower.contains(kw) } }
            .maxByOrNull { it.successCount * 1000L + (it.lastUsedMs / 100_000L) }
    }

    private fun loadAll(): List<AppUiShortcut> {
        if (!storeFile.isFile) return emptyList()
        return runCatching { json.decodeFromString<List<AppUiShortcut>>(storeFile.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
    }
}
