package com.minispro.core.edit

/**
 * Codex-style tolerant `apply_patch` parser and 4-stage fuzzy hunk applier.
 *
 * Supported format:
 * ```
 * *** Begin Patch
 * *** Add File: path/to/new.txt
 * +hello
 * *** Update File: path/to/existing.txt
 * @@
 *  context
 * -old
 * +new
 * *** Delete File: path/to/old.txt
 * *** End Patch
 * ```
 */
object ApplyPatchEngine {

    sealed interface PatchOp {
        val path: String

        data class AddFile(override val path: String, val content: String) : PatchOp
        data class DeleteFile(override val path: String) : PatchOp
        data class UpdateFile(override val path: String, val hunks: List<Hunk>) : PatchOp
    }

    data class Hunk(
        val oldLines: List<String>,
        val newLines: List<String>,
        val contextHint: String? = null,
    )

    data class ApplyResult(
        val ok: Boolean,
        val updatedContent: String? = null,
        val stageUsed: String = "none",
        val error: String? = null,
    )

    fun parse(patchText: String): Result<List<PatchOp>> {
        val lines = patchText.replace("\r\n", "\n").replace("\r", "\n").lines()
        val startIdx = lines.indexOfFirst { it.trim() == "*** Begin Patch" }
        val endIdx = lines.indexOfLast { it.trim() == "*** End Patch" }
        if (startIdx < 0 || endIdx <= startIdx) {
            return Result.failure(IllegalArgumentException("缺少 *** Begin Patch / *** End Patch 边界"))
        }

        val ops = mutableListOf<PatchOp>()
        var i = startIdx + 1
        while (i < endIdx) {
            val line = lines[i]
            when {
                line.startsWith("*** Add File:") -> {
                    val path = line.removePrefix("*** Add File:").trim()
                    val body = mutableListOf<String>()
                    i++
                    while (i < endIdx && !lines[i].startsWith("*** ")) {
                        if (lines[i].startsWith("+")) body.add(lines[i].substring(1))
                        i++
                    }
                    ops.add(PatchOp.AddFile(path, body.joinToString("\n")))
                }
                line.startsWith("*** Delete File:") -> {
                    ops.add(PatchOp.DeleteFile(line.removePrefix("*** Delete File:").trim()))
                    i++
                }
                line.startsWith("*** Update File:") -> {
                    val path = line.removePrefix("*** Update File:").trim()
                    val hunks = mutableListOf<Hunk>()
                    i++
                    while (i < endIdx && !lines[i].startsWith("*** ")) {
                        if (lines[i].startsWith("@@")) {
                            val hint = lines[i].removePrefix("@@").trim().ifEmpty { null }
                            val oldL = mutableListOf<String>()
                            val newL = mutableListOf<String>()
                            i++
                            while (i < endIdx && !lines[i].startsWith("@@") && !lines[i].startsWith("*** ")) {
                                val hl = lines[i]
                                when {
                                    hl.startsWith("+") -> newL.add(hl.substring(1))
                                    hl.startsWith("-") -> oldL.add(hl.substring(1))
                                    hl.startsWith(" ") -> {
                                        oldL.add(hl.substring(1))
                                        newL.add(hl.substring(1))
                                    }
                                    hl.isEmpty() -> {
                                        oldL.add("")
                                        newL.add("")
                                    }
                                }
                                i++
                            }
                            if (oldL.isNotEmpty() || newL.isNotEmpty()) {
                                hunks.add(Hunk(oldL, newL, hint))
                            }
                        } else {
                            i++
                        }
                    }
                    ops.add(PatchOp.UpdateFile(path, hunks))
                }
                else -> i++
            }
        }
        return Result.success(ops)
    }

    /**
     * Applies update hunks using 4-stage tolerant matching:
     * 1. exact
     * 2. ignore trailing whitespace
     * 3. trim both sides (indent-tolerant)
     * 4. normalized internal whitespace
     */
    fun applyUpdate(originalContent: String, hunks: List<Hunk>): ApplyResult {
        val usesCrlf = originalContent.contains("\r\n")
        val normalized = originalContent.replace("\r\n", "\n").replace("\r", "\n")
        val hadTrailingNl = normalized.endsWith("\n")
        val lines = normalized.lines().let { if (hadTrailingNl && it.lastOrNull() == "") it.dropLast(1) else it }.toMutableList()
        var searchCursor = 0
        var highestStage = "exact"

        for ((idx, hunk) in hunks.withIndex()) {
            if (hunk.oldLines.isEmpty()) {
                lines.addAll(hunk.newLines)
                continue
            }
            val match = findHunk(lines, hunk.oldLines, searchCursor)
                ?: findHunk(lines, hunk.oldLines, 0)
                ?: return ApplyResult(false, error = "第 ${idx + 1} 个补丁块未找到匹配内容")

            val (pos, stage) = match
            if (stageRank(stage) > stageRank(highestStage)) highestStage = stage

            val adjustedNew = if (stage == "trim_both") {
                preserveBaseIndent(lines.subList(pos, pos + hunk.oldLines.size), hunk.oldLines, hunk.newLines)
            } else {
                hunk.newLines
            }

            repeat(hunk.oldLines.size) { lines.removeAt(pos) }
            lines.addAll(pos, adjustedNew)
            searchCursor = pos + adjustedNew.size
        }

        val sep = if (usesCrlf) "\r\n" else "\n"
        val out = lines.joinToString(sep) + if (hadTrailingNl) sep else ""
        return ApplyResult(true, updatedContent = out, stageUsed = highestStage)
    }

    private fun stageRank(s: String): Int = when (s) {
        "exact" -> 0
        "trim_end" -> 1
        "trim_both" -> 2
        "collapse_ws" -> 3
        else -> 9
    }

    private fun findHunk(haystack: List<String>, needle: List<String>, startFrom: Int): Pair<Int, String>? {
        val stages: List<Pair<String, (String) -> String>> = listOf(
            "exact" to { it },
            "trim_end" to { it.trimEnd() },
            "trim_both" to { it.trim() },
            "collapse_ws" to { it.trim().replace(Regex("\\s+"), " ") },
        )
        for ((name, norm) in stages) {
            val normNeedle = needle.map(norm)
            val maxPos = haystack.size - needle.size
            for (pos in startFrom.coerceAtLeast(0)..maxPos) {
                var ok = true
                for (j in needle.indices) {
                    if (norm(haystack[pos + j]) != normNeedle[j]) {
                        ok = false
                        break
                    }
                }
                if (ok) return pos to name
            }
        }
        return null
    }

    private fun preserveBaseIndent(
        actualOld: List<String>,
        patchOld: List<String>,
        patchNew: List<String>,
    ): List<String> {
        val actualIndent = actualOld.firstOrNull { it.isNotBlank() }?.takeWhile { it == ' ' || it == '\t' }.orEmpty()
        val patchIndent = patchOld.firstOrNull { it.isNotBlank() }?.takeWhile { it == ' ' || it == '\t' }.orEmpty()
        if (actualIndent == patchIndent) return patchNew
        return patchNew.map { line ->
            when {
                line.isBlank() -> line
                line.startsWith(patchIndent) -> actualIndent + line.removePrefix(patchIndent)
                else -> actualIndent + line.trimStart()
            }
        }
    }
}
