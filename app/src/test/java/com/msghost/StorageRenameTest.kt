package com.msghost

import com.msghost.core.Preferences
import com.msghost.data.MessageDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * The storage rename (v0.2.1): settings live in MSGhost_Prefs and the log DB in MSGhost_Logs.db.
 * No migration (he accepted the one-time wipe); learned command ids are untouched because they
 * live in msghost_ids.json, not in these files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageRenameTest {

    private val ctx get() = RuntimeEnvironment.getApplication()

    @Test
    fun prefsUseNewName() {
        Preferences.init(ctx)
        Preferences.setNoSeenEnabled(false)
        val dir = File(ctx.applicationInfo.dataDir, "shared_prefs")
        // Robolectric writes on apply; give it a beat if needed.
        val newFile = File(dir, "MSGhost_Prefs.xml")
        var waited = 0
        while (!newFile.exists() && waited < 2000) { Thread.sleep(50); waited += 50 }
        assertTrue("MSGhost_Prefs.xml should exist", newFile.exists())
        assertTrue(!File(dir, "MessengerZ_Prefs.xml").exists())
        assertEquals(false, Preferences.isNoSeenEnabled)
        Preferences.setNoSeenEnabled(true)
    }

    @Test
    fun logDatabaseUsesNewName() {
        val db = MessageDatabase(ctx)
        db.upsert("m1", "chat1", "sam", "s1", "hello", 123L)
        val path = ctx.getDatabasePath("MSGhost_Logs.db")
        assertTrue("MSGhost_Logs.db should exist", path.exists())
        val items = db.recentDeleted(10)
        assertTrue(items.isEmpty()) // not marked deleted yet, but readable = schema fine
        db.close()
    }
}
