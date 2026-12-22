package com.openminis.app

import com.minispro.core.policy.PolicyTier
import com.minispro.core.skydive.SkyDiveAction
import com.openminis.app.experience.AppShortcutCache
import com.openminis.app.root.RootAuditLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class MinisProAndroidSmokeTest {

    @Test
    fun `root audit log records and persists undo metadata`() {
        val f = Files.createTempFile("root_audit", ".jsonl").toFile()
        try {
            val log = RootAuditLog(f)
            val rec = log.record("s1", "冻结测试应用", "pm disable-user com.example", 0, "pm enable com.example")
            val loaded = log.list()
            assertEquals(1, loaded.size)
            assertEquals(rec.id, loaded[0].id)
            assertEquals("pm enable com.example", loaded[0].undoCommand)
        } finally {
            f.delete()
        }
    }

    @Test
    fun `app shortcut cache ranks repeated successful paths`() {
        val f = Files.createTempFile("app_shortcuts", ".json").toFile()
        try {
            val cache = AppShortcutCache(f)
            val actions = listOf(SkyDiveAction("tap", 500f, 300f, reason = "打开搜索"))
            cache.recordSuccess("com.tencent.mm", "home_v1", listOf("微信", "搜索"), actions)
            cache.recordSuccess("com.tencent.mm", "home_v1", listOf("微信", "搜索"), actions)
            val hit = cache.findBest("com.tencent.mm", "在微信里搜索文件")
            assertNotNull(hit)
            assertEquals(2, hit?.successCount)
        } finally {
            f.delete()
        }
    }

    @Test
    fun `full auto policy tier id round-trips`() {
        assertEquals(PolicyTier.FULL_AUTO, PolicyTier.fromId("full_auto"))
        assertTrue(PolicyTier.FULL_AUTO.bypassesAllApprovals)
    }
}
