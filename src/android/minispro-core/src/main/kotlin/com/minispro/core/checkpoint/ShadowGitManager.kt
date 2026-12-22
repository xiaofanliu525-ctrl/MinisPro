package com.minispro.core.checkpoint

import java.io.File

/**
 * Cline / Gemini CLI-inspired Shadow Git checkpoint manager.
 *
 * Maintains a HIDDEN bare git repo separate from the workspace so the user's
 * own `.git` history, branch, and staging area are never touched.
 * Enables one-tap `/rewind` restoring both conversation branch and workspace files.
 */
class ShadowGitManager(
    private val shadowGitDir: File,
    private val workTreeDir: File,
    private val gitExecutable: String = "git",
) {
    data class CheckpointInfo(
        val id: String,
        val label: String,
        val commitHash: String,
        val changedFilesCount: Int,
        val createdAtMs: Long = System.currentTimeMillis(),
    )

    data class CommandOutcome(val exitCode: Int, val stdout: String, val stderr: String)

    private val excludePatterns = listOf(
        ".git/",
        ".git",
        "node_modules/",
        ".gradle/",
        "build/",
        "__pycache__/",
        ".mypy_cache/",
        "offloads/",
        "*.apk",
        "*.tar.gz",
    )

    fun isInitialized(): Boolean = File(shadowGitDir, "HEAD").isFile

    fun ensureInitialized(): Result<Unit> {
        if (isInitialized()) return Result.success(Unit)
        shadowGitDir.mkdirs()
        workTreeDir.mkdirs()
        val init = runRaw(listOf(gitExecutable, "init", "--bare", shadowGitDir.absolutePath))
        if (init.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git init 失败: ${init.stderr}"))
        }
        val infoExclude = File(shadowGitDir, "info/exclude")
        infoExclude.parentFile?.mkdirs()
        infoExclude.writeText(excludePatterns.joinToString("\n") + "\n")
        runShadow(listOf("config", "user.name", "MinisPro Checkpoint"))
        runShadow(listOf("config", "user.email", "checkpoint@minispro.local"))
        runShadow(listOf("config", "core.quotepath", "false"))
        return Result.success(Unit)
    }

    fun createCheckpoint(label: String, checkpointId: String = "cp_${System.currentTimeMillis()}"): Result<CheckpointInfo> {
        ensureInitialized().getOrElse { return Result.failure(it) }
        val add = runShadow(listOf("add", "-A"))
        if (add.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git add 失败: ${add.stderr}"))
        }
        val changedOut = runShadow(listOf("diff", "--cached", "--name-only"))
        val changedCount = changedOut.stdout.lines().count { it.isNotBlank() }

        val commit = runShadow(
            listOf("commit", "--allow-empty", "-m", "$checkpointId | $label"),
        )
        if (commit.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git commit 失败: ${commit.stderr}"))
        }
        val rev = runShadow(listOf("rev-parse", "HEAD"))
        if (rev.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git rev-parse 失败: ${rev.stderr}"))
        }
        return Result.success(
            CheckpointInfo(
                id = checkpointId,
                label = label,
                commitHash = rev.stdout.trim(),
                changedFilesCount = changedCount,
            ),
        )
    }

    fun diffBetween(fromCommit: String, toCommit: String = "HEAD"): Result<String> {
        if (!isInitialized()) return Result.success("")
        val res = runShadow(listOf("diff", "--stat", "-p", fromCommit, toCommit))
        return if (res.exitCode == 0) Result.success(res.stdout)
        else Result.failure(IllegalStateException("Shadow git diff 失败: ${res.stderr}"))
    }

    fun diffAgainstWorkingTree(commitHash: String): Result<String> {
        if (!isInitialized()) return Result.success("")
        val res = runShadow(listOf("diff", "--stat", "-p", commitHash))
        return if (res.exitCode == 0) Result.success(res.stdout)
        else Result.failure(IllegalStateException("Shadow git diff 失败: ${res.stderr}"))
    }

    /**
     * Restores the work tree strictly to [commitHash] without touching any user `.git` folder.
     */
    fun restoreCheckpoint(commitHash: String): Result<Unit> {
        if (!isInitialized()) return Result.failure(IllegalStateException("尚未创建任何隐藏快照"))
        val checkout = runShadow(listOf("checkout", "--force", commitHash, "--", "."))
        if (checkout.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git checkout 失败: ${checkout.stderr}"))
        }
        // Clean untracked files added after checkpoint (respecting info/exclude).
        val clean = runShadow(listOf("clean", "-fd"))
        if (clean.exitCode != 0) {
            return Result.failure(IllegalStateException("Shadow git clean 失败: ${clean.stderr}"))
        }
        return Result.success(Unit)
    }

    fun listCheckpoints(limit: Int = 50): List<CheckpointInfo> {
        if (!isInitialized()) return emptyList()
        val res = runShadow(listOf("log", "-n", limit.toString(), "--format=%H%x09%ct%x09%s"))
        if (res.exitCode != 0) return emptyList()
        return res.stdout.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split("\t", limit = 3)
            if (parts.size < 3) return@mapNotNull null
            val subject = parts[2]
            val idPart = subject.substringBefore(" | ", parts[0].take(10))
            val labelPart = subject.substringAfter(" | ", subject)
            CheckpointInfo(
                id = idPart,
                label = labelPart,
                commitHash = parts[0],
                changedFilesCount = -1,
                createdAtMs = (parts[1].toLongOrNull() ?: 0L) * 1000L,
            )
        }
    }

    private fun runShadow(args: List<String>): CommandOutcome {
        val full = mutableListOf(
            gitExecutable,
            "--git-dir=${shadowGitDir.absolutePath}",
            "--work-tree=${workTreeDir.absolutePath}",
        )
        full.addAll(args)
        return runRaw(full)
    }

    private fun runRaw(cmd: List<String>): CommandOutcome {
        val proc = ProcessBuilder(cmd)
            .directory(workTreeDir.takeIf { it.exists() })
            .start()
        val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
        val stderr = proc.errorStream.bufferedReader(Charsets.UTF_8).readText()
        val code = proc.waitFor()
        return CommandOutcome(code, stdout, stderr)
    }
}
