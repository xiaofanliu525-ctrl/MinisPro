package com.openminis.app.tools

import com.openminis.app.data.model.AgentToolDefinition
import com.openminis.app.data.model.AgentToolParam

/**
 * MinisPro extension tool definitions registered cleanly alongside AgentTools.
 */
object MinisProTools {

    fun allDefinitions(rootAvailable: Boolean, skydiveEnabled: Boolean = true): List<AgentToolDefinition> = buildList {
        add(applyPatchDefinition())
        add(hashlineEditDefinition())
        if (skydiveEnabled) add(skydiveControlDefinition())
        add(memoryV2QueryDefinition())
        add(experienceLearnDefinition())
        if (rootAvailable) add(rootToolDefinition())
    }

    fun applyPatchDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "apply_patch",
        description = "Apply a tolerant multi-file diff patch using Codex format (*** Begin Patch / *** Add File / *** Update File / *** Delete File / *** End Patch). Safer and cleaner than repeated single-string replacements.",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "patch" to AgentToolParam("string", "Full patch payload enclosed by *** Begin Patch and *** End Patch"),
        ),
        required = listOf("tool_title", "patch"),
    )

    fun hashlineEditDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "hashline_edit",
        description = "Replace an inclusive line range verified by short content-hash anchors (e.g. 12#k4p). Rejects stale edits if the file changed.",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "path" to AgentToolParam("string", "Absolute Linux path to edit"),
            "start_ref" to AgentToolParam("string", "Start anchor like 12#k4p"),
            "end_ref" to AgentToolParam("string", "End anchor like 18#m2q"),
            "replacement" to AgentToolParam("string", "Replacement text for the range"),
        ),
        required = listOf("tool_title", "path", "start_ref", "end_ref", "replacement"),
    )

    fun rootToolDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "root_tool",
        description = "Execute curated Root operations (freeze/unfreeze app, keep-alive whitelist, app data backup, diagnostics, logs, or raw su command). Respects the active 4-tier policy switch (incl. FULL_AUTO) and writes reversible audit entries.",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "action" to AgentToolParam("string", "Operation to perform", enumValues = listOf("exec", "freeze", "unfreeze", "keepalive", "backup_app", "diagnostics", "logs")),
            "package_name" to AgentToolParam("string", "Target package name for freeze/unfreeze/backup_app"),
            "command" to AgentToolParam("string", "Shell command for action=exec"),
            "justification" to AgentToolParam("string", "Plain-language reason shown in approval dialog and audit log"),
        ),
        required = listOf("tool_title", "action"),
    )

    fun skydiveControlDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "skydive_control",
        description = "Control the real-time Skydive phone automation engine (adaptive screen-diff stream, AI cursor overlay, voice barge-in, touch yield, or Root hidden virtual display so the main screen stays free).",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "action" to AgentToolParam("string", "Skydive action", enumValues = listOf("start", "steer", "pause", "resume", "stop", "status")),
            "goal" to AgentToolParam("string", "Task goal for start or steering instruction for steer"),
            "display_mode" to AgentToolParam("string", "main_screen or root_virtual_display", enumValues = listOf("main_screen", "root_virtual_display")),
        ),
        required = listOf("tool_title", "action"),
    )

    fun memoryV2QueryDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "memory_v2_query",
        description = "Search MinisPro Memory v2 (Chinese jieba FTS5 + bi-temporal facts + knowledge graph expansion + visual screenshots) with optional time-travel timestamp.",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "query" to AgentToolParam("string", "Natural language query"),
            "as_of_ms" to AgentToolParam("integer", "Optional Unix ms timestamp for time-travel recall"),
        ),
        required = listOf("tool_title", "query"),
    )

    fun experienceLearnDefinition(): AgentToolDefinition = AgentToolDefinition(
        name = "experience_learn",
        description = "Distill a reusable SKILL.md experience draft from the solved workflow so future similar tasks succeed directly without repeating trial-and-error.",
        parameters = mapOf(
            "tool_title" to AgentToolParam("string", "简短中文动作标题"),
            "slug" to AgentToolParam("string", "Short kebab-case skill id"),
            "title" to AgentToolParam("string", "Human-readable Chinese title"),
            "when_to_use" to AgentToolParam("string", "Trigger description"),
            "steps" to AgentToolParam("string", "Newline-separated reusable steps"),
            "pitfalls" to AgentToolParam("string", "Optional newline-separated pitfalls to avoid"),
        ),
        required = listOf("tool_title", "slug", "title", "when_to_use", "steps"),
    )
}
