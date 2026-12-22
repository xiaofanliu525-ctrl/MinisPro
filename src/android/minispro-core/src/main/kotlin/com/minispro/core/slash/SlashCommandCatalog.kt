package com.minispro.core.slash

import com.minispro.core.runtime.FeatureFlags
import kotlinx.serialization.Serializable

@Serializable
enum class SlashCategory(val id: String, val labelZh: String) {
    SESSION("session", "会话与回退"),
    MODE("mode", "模式与规划"),
    THINKING("thinking", "思考与模型"),
    MEMORY("memory", "记忆与经验"),
    DEVICE_ROOT("device", "手机与 Root"),
    SYSTEM("system", "系统与安全"),
}

@Serializable
data class SlashCommandSpec(
    val id: String,
    val command: String, // e.g. "plan" (displayed as /plan)
    val titleZh: String,
    val subtitleZh: String,
    val category: SlashCategory,
    val aliases: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val requiresRoot: Boolean = false,
    val defaultPinned: Boolean = false,
)

/**
 * Full desktop-class slash command catalog for MinisPro.
 * Powers BOTH hand-typed `/...` fuzzy autocomplete AND the categorized visual
 * picker sheet so users never have to memorize command names.
 */
object SlashCommandCatalog {

    private val fullCatalog: List<SlashCommandSpec> = listOf(
        // Session & rewind
        SlashCommandSpec("new", "new", "新建对话", "开始一个干净的新会话", SlashCategory.SESSION, listOf("reset")),
        SlashCommandSpec("rewind", "rewind", "回退一步", "把对话和工作区文件一起退回之前某一步", SlashCategory.SESSION, listOf("undo"), listOf("后悔药", "撤销", "快照"), defaultPinned = true),
        SlashCommandSpec("branch", "branch", "开分叉", "从当前节点分出新路线做对比", SlashCategory.SESSION, listOf("fork"), listOf("分支")),
        SlashCommandSpec("diff", "diff", "查看改动", "查看 AI 本轮修改了哪些文件与具体变化", SlashCategory.SESSION, keywords = listOf("对比", "修改")),
        SlashCommandSpec("compact", "compact", "压缩上下文", "总结旧消息以释放更多对话空间", SlashCategory.SESSION, keywords = listOf("总结", "省空间")),
        SlashCommandSpec("export", "export", "导出会话", "导出当前会话为 Markdown 或 JSON", SlashCategory.SESSION, keywords = listOf("保存")),
        SlashCommandSpec("clear", "clear", "清空消息", "清除当前聊天记录", SlashCategory.SESSION, keywords = listOf("删除")),

        // Mode & planning
        SlashCommandSpec("plan", "plan", "先出方案", "切到只读规划模式，确认后再动手", SlashCategory.MODE, keywords = listOf("规划", "计划"), defaultPinned = true),
        SlashCommandSpec("build", "build", "执行模式", "解锁完整工具开始干活并自动留备份", SlashCategory.MODE, listOf("act"), keywords = listOf("动手", "执行")),
        SlashCommandSpec("auto", "auto", "长程自治", "多步自动推进并在结束前自我复核", SlashCategory.MODE, keywords = listOf("自动")),
        SlashCommandSpec("steps", "steps", "任务进度", "展开当前多步任务清单与焦点阶段", SlashCategory.MODE, keywords = listOf("清单", "步骤")),
        SlashCommandSpec("artifacts", "artifacts", "方案与报告", "查看执行方案、改动报告与总结卡片", SlashCategory.MODE, keywords = listOf("文档", "报告")),
        SlashCommandSpec(
            "stop", "stop", "一键急停",
            if (FeatureFlags.SKYDIVE_ENABLED) "立刻停止当前运行中的任务和手机操控" else "立刻停止当前运行中的任务",
            SlashCategory.MODE, listOf("halt"), keywords = listOf("暂停", "中断"),
        ),

        // Thinking & model
        SlashCommandSpec("brain", "brain", "思考透视", "打开 AI 实时思维流程图与历史回放", SlashCategory.THINKING, listOf("xray", "trace"), listOf("大脑", "思考", "可视化"), defaultPinned = true),
        SlashCommandSpec("thinking", "thinking", "思考力度", "切换关 / 低 / 中 / 高 / 满血或自动", SlashCategory.THINKING, listOf("effort"), listOf("推理", "深度")),
        SlashCommandSpec("model", "model", "切换模型", "在 DeepSeek / Claude / GPT / 本地模型间切换", SlashCategory.THINKING, keywords = listOf("大模型")),

        // Memory & experience
        SlashCommandSpec("memory", "memory", "记忆透视", "打开关系网图、时间滑块与截图相册", SlashCategory.MEMORY, listOf("mem"), listOf("图谱", "记忆", "可视化"), defaultPinned = true),
        SlashCommandSpec("consolidate", "consolidate", "立即整理记忆", "把近期对话和截图精炼进关系图与事实库", SlashCategory.MEMORY, listOf("dream"), listOf("复盘", "整理")),
        SlashCommandSpec("recall", "recall", "搜旧账", "用中文全文与关系图快速查历史记忆", SlashCategory.MEMORY, listOf("search"), listOf("查找")),
        SlashCommandSpec("learn", "learn", "沉淀经验", "把刚才成功解决的流程整理成可复用技能", SlashCategory.MEMORY, listOf("distill"), listOf("总结", "技能", "复用")),

        // Device & Root
        SlashCommandSpec("skydive", "skydive", "实时操控手机", "边看实时屏幕边操作，随时插话打断", SlashCategory.DEVICE_ROOT, listOf("dive", "gui"), listOf("点屏幕", "自动化"), defaultPinned = true),
        SlashCommandSpec("vdisplay", "vdisplay", "后台副屏干活", "用 Root 开隐藏虚拟副屏，不抢主屏", SlashCategory.DEVICE_ROOT, listOf("bgscreen"), listOf("副屏", "后台"), requiresRoot = true),
        SlashCommandSpec("root", "root", "Root 工具箱", "查看环境、数据备份、系统日志与撤销记录", SlashCategory.DEVICE_ROOT, listOf("su"), listOf("权限", "原生"), requiresRoot = true),
        SlashCommandSpec("freeze", "freeze", "冻结/解冻应用", "用 Root 快速冻结或恢复指定 App", SlashCategory.DEVICE_ROOT, keywords = listOf("停用", "应用"), requiresRoot = true),

        // System & safety
        SlashCommandSpec("policy", "policy", "安全档位", "切换严格 / 谨慎 / 省心 / 完全权限（免审批）", SlashCategory.SYSTEM, listOf("perm", "yolo"), listOf("审批", "完全权限", "权限"), defaultPinned = true),
        SlashCommandSpec("skills", "skills", "技能库", "管理已安装与待确认入库的经验技能", SlashCategory.SYSTEM, keywords = listOf("经验")),
        SlashCommandSpec("mcp", "mcp", "外部工具", "查看和开关 MCP 扩展服务", SlashCategory.SYSTEM, keywords = listOf("插件")),
        SlashCommandSpec("hooks", "hooks", "自动化钩子", "管理触发脚本与篡改校验状态", SlashCategory.SYSTEM, keywords = listOf("脚本")),
        SlashCommandSpec("terminal", "terminal", "交互终端", "打开本地 Linux 终端会话（自动选原生/PRoot）", SlashCategory.SYSTEM, listOf("sh", "pty"), listOf("命令行")),
    )

    val all: List<SlashCommandSpec> = fullCatalog.filter {
        FeatureFlags.SKYDIVE_ENABLED || (it.id != "skydive" && it.id != "vdisplay")
    }

    fun byId(id: String): SlashCommandSpec? = all.firstOrNull { it.id == id }

    fun byCategory(): Map<SlashCategory, List<SlashCommandSpec>> =
        SlashCategory.entries.associateWith { cat -> all.filter { it.category == cat } }

    fun pinned(customPinnedIds: Set<String> = emptySet()): List<SlashCommandSpec> {
        val ids = customPinnedIds.ifEmpty { all.filter { it.defaultPinned }.map { it.id }.toSet() }
        return all.filter { it.id in ids }
    }

    /**
     * Fuzzy matches command name, aliases, Chinese title, subtitle, and keywords.
     */
    fun search(query: String): List<SlashCommandSpec> {
        val q = query.trim().removePrefix("/").removePrefix("／").lowercase()
        if (q.isEmpty()) return all
        return all.mapNotNull { spec ->
            val score = when {
                spec.command.lowercase() == q -> 100
                spec.aliases.any { it.lowercase() == q } -> 95
                spec.command.lowercase().startsWith(q) -> 90
                spec.aliases.any { it.lowercase().startsWith(q) } -> 85
                spec.titleZh.lowercase().contains(q) -> 75
                spec.keywords.any { it.lowercase().contains(q) } -> 70
                spec.command.lowercase().contains(q) -> 60
                spec.subtitleZh.lowercase().contains(q) -> 50
                else -> 0
            }
            if (score > 0) spec to score else null
        }.sortedWith(compareByDescending<Pair<SlashCommandSpec, Int>> { it.second }.thenBy { it.first.command })
            .map { it.first }
    }
}
