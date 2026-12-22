package com.minispro.core.edit

import java.util.zip.CRC32

/**
 * oh-my-pi-inspired Hashline editing engine.
 * Every line read carries a compact 3-char base32 content-hash anchor (e.g. `12#k4p|...`).
 * Edits referencing stale hashes are rejected loudly with fresh context so weaker
 * models never silently corrupt drifted files.
 */
object HashlineEditEngine {

    private const val BASE32 = "0123456789abcdefghjkmnpqrstvwxyz"
    private val REF_REGEX = Regex("""^\s*L?(\d+)#([0-9a-hjkmnp-tv-z]{3})\s*$""", RegexOption.IGNORE_CASE)

    data class LineRef(val lineNumber: Int, val hash: String)

    data class EditResult(
        val ok: Boolean,
        val updatedContent: String? = null,
        val message: String,
    )

    fun hashLine(line: String): String {
        val crc = CRC32()
        crc.update(line.trimEnd('\r').toByteArray(Charsets.UTF_8))
        val v = (crc.value and 0x7FFF).toInt() // 15 bits -> 3 base32 chars
        return buildString(3) {
            append(BASE32[(v ushr 10) and 0x1F])
            append(BASE32[(v ushr 5) and 0x1F])
            append(BASE32[v and 0x1F])
        }
    }

    fun formatWithHashes(content: String, startLine: Int = 1): String {
        val lines = splitLinesPreservingStructure(content)
        return lines.mapIndexed { idx, line ->
            val lineNo = startLine + idx
            "L$lineNo#${hashLine(line)}|$line"
        }.joinToString("\n")
    }

    fun parseRef(ref: String): LineRef? {
        val m = REF_REGEX.matchEntire(ref) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        if (n < 1) return null
        return LineRef(n, m.groupValues[2].lowercase())
    }

    /**
     * Replaces inclusive range [startRef..endRef] with [replacement].
     * Uses \n line endings normalized to the file's predominant ending.
     */
    fun applyRangeEdit(
        originalContent: String,
        startRefStr: String,
        endRefStr: String,
        replacement: String,
    ): EditResult {
        val startRef = parseRef(startRefStr)
            ?: return EditResult(false, message = "无效的起始行锚点 '$startRefStr'，格式应为 如 12#k4p")
        val endRef = parseRef(endRefStr)
            ?: return EditResult(false, message = "无效的结束行锚点 '$endRefStr'，格式应为 如 18#m2q")
        if (endRef.lineNumber < startRef.lineNumber) {
            return EditResult(false, message = "结束行 ${endRef.lineNumber} 小于起始行 ${startRef.lineNumber}")
        }

        val usesCrlf = originalContent.contains("\r\n")
        val lines = splitLinesPreservingStructure(originalContent).toMutableList()
        if (lines.isEmpty()) {
            return EditResult(false, message = "文件为空，无法按行锚点编辑")
        }
        if (startRef.lineNumber > lines.size || endRef.lineNumber > lines.size) {
            return EditResult(
                false,
                message = "行号越界：文件共 ${lines.size} 行，请求范围 ${startRef.lineNumber}..${endRef.lineNumber}",
            )
        }

        val actualStartHash = hashLine(lines[startRef.lineNumber - 1])
        val actualEndHash = hashLine(lines[endRef.lineNumber - 1])
        if (actualStartHash != startRef.hash || actualEndHash != endRef.hash) {
            val from = maxOf(1, startRef.lineNumber - 2)
            val to = minOf(lines.size, endRef.lineNumber + 2)
            val snippet = (from..to).joinToString("\n") { ln ->
                "L$ln#${hashLine(lines[ln - 1])}|${lines[ln - 1]}"
            }
            return EditResult(
                false,
                message = "行哈希已过期（文件可能刚被改动），已拒绝修改。" +
                    "期望 start=${startRef.lineNumber}#${startRef.hash}/end=${endRef.lineNumber}#${endRef.hash}，" +
                    "实际 start=${startRef.lineNumber}#$actualStartHash/end=${endRef.lineNumber}#$actualEndHash。\n" +
                    "当前最新片段：\n$snippet",
            )
        }

        val replacementLines = if (replacement.isEmpty()) emptyList() else splitLinesPreservingStructure(replacement)
        val newLines = ArrayList<String>(lines.size - (endRef.lineNumber - startRef.lineNumber + 1) + replacementLines.size)
        newLines.addAll(lines.subList(0, startRef.lineNumber - 1))
        newLines.addAll(replacementLines)
        newLines.addAll(lines.subList(endRef.lineNumber, lines.size))

        val sep = if (usesCrlf) "\r\n" else "\n"
        val trailingNewline = originalContent.endsWith("\n")
        val body = newLines.joinToString(sep)
        val updated = if (trailingNewline && newLines.isNotEmpty() && !body.endsWith(sep)) body + sep else body

        return EditResult(
            ok = true,
            updatedContent = updated,
            message = "已安全替换 L${startRef.lineNumber}..L${endRef.lineNumber}（替换为 ${replacementLines.size} 行）",
        )
    }

    private fun splitLinesPreservingStructure(content: String): List<String> {
        val normalized = content.replace("\r\n", "\n").replace("\r", "\n")
        if (normalized.isEmpty()) return emptyList()
        val raw = normalized.split("\n")
        return if (normalized.endsWith("\n") && raw.lastOrNull()?.isEmpty() == true) {
            raw.dropLast(1)
        } else {
            raw
        }
    }
}
