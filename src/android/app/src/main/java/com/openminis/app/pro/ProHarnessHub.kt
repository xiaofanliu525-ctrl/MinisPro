package com.openminis.app.pro

import android.content.Context
import com.minispro.core.guard.StuckDetectorV2
import com.minispro.core.plugin.PluginKernel
import com.minispro.core.policy.AuditEntry
import com.minispro.core.policy.PolicyEngine
import com.minispro.core.policy.PolicyTier
import com.minispro.core.runtime.EffortLevel
import com.minispro.core.runtime.ExecutionMode
import com.minispro.core.workspace.ChecklistState
import com.minispro.core.workspace.PlanModePlugin
import com.openminis.app.experience.AppShortcutCache
import com.openminis.app.experience.ExperienceDistiller
import com.openminis.app.memory.v2.MemoryV2Store
import com.openminis.app.root.NativeChrootRuntime
import com.openminis.app.root.RootAuditLog
import com.openminis.app.root.RootToolbox
import com.openminis.app.root.RootVirtualDisplay
import com.openminis.app.thinking.ThinkingTraceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

/**
 * Central process-wide coordinator for all MinisPro capabilities, cleanly
 * decoupled from the legacy 23k-line `ChatViewModel.kt`.
 */
class ProHarnessHub private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("minispro_prefs", Context.MODE_PRIVATE)

    private val _policyTier = MutableStateFlow(PolicyTier.fromId(prefs.getString("policy_tier", PolicyTier.SMART.id)))
    val policyTier: StateFlow<PolicyTier> = _policyTier.asStateFlow()

    private val _executionMode = MutableStateFlow(ExecutionMode.fromId(prefs.getString("exec_mode", ExecutionMode.CHAT.id)))
    val executionMode: StateFlow<ExecutionMode> = _executionMode.asStateFlow()

    private val _manualEffortLock = MutableStateFlow<EffortLevel?>(
        prefs.getString("effort_lock", null)?.let { EffortLevel.fromId(it) },
    )
    val manualEffortLock: StateFlow<EffortLevel?> = _manualEffortLock.asStateFlow()

    private val _checklist = MutableStateFlow(ChecklistState())
    val checklist: StateFlow<ChecklistState> = _checklist.asStateFlow()

    private val _recentAudits = MutableStateFlow<List<AuditEntry>>(emptyList())
    val recentAudits: StateFlow<List<AuditEntry>> = _recentAudits.asStateFlow()

    val policyEngine = PolicyEngine(
        tier = _policyTier.value,
        onAudit = { entry ->
            _recentAudits.value = (listOf(entry) + _recentAudits.value).take(200)
        },
    )

    val kernel = PluginKernel().also { k ->
        runBlocking {
            k.register(policyEngine)
            k.register(PlanModePlugin())
        }
    }

    val stuckDetector = StuckDetectorV2()
    val memoryV2 = MemoryV2Store(appContext)
    val traceStore = ThinkingTraceStore(appContext)
    val experienceDistiller = ExperienceDistiller(appContext)
    val shortcutCache = AppShortcutCache(appContext)
    val rootAuditLog = RootAuditLog(appContext)
    val rootToolbox = RootToolbox(appContext, rootAuditLog, policyEngine)
    val rootVirtualDisplay = RootVirtualDisplay()
    val nativeChroot = NativeChrootRuntime(appContext)

    fun setPolicyTier(tier: PolicyTier) {
        _policyTier.value = tier
        policyEngine.tier = tier
        prefs.edit().putString("policy_tier", tier.id).apply()
    }

    fun setExecutionMode(mode: ExecutionMode) {
        _executionMode.value = mode
        prefs.edit().putString("exec_mode", mode.id).apply()
    }

    fun setManualEffortLock(level: EffortLevel?) {
        _manualEffortLock.value = level
        prefs.edit().putString("effort_lock", level?.id).apply()
    }

    fun updateChecklist(state: ChecklistState) {
        _checklist.value = state
    }

    fun pinnedSlashIds(): Set<String> =
        prefs.getStringSet("pinned_slash", emptySet()).orEmpty()

    fun togglePinnedSlash(id: String) {
        val cur = pinnedSlashIds().toMutableSet()
        if (!cur.add(id)) cur.remove(id)
        prefs.edit().putStringSet("pinned_slash", cur).apply()
    }

    companion object {
        @Volatile private var instance: ProHarnessHub? = null

        fun get(context: Context): ProHarnessHub =
            instance ?: synchronized(this) {
                instance ?: ProHarnessHub(context).also { instance = it }
            }
    }
}
