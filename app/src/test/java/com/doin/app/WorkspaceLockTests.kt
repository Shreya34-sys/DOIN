package com.doin.app

import android.app.Application
import android.content.Context
import com.doin.app.data.accountFile
import com.doin.app.data.isLegacyWorkspaceLocked
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WorkspaceLockTests {
    @Test fun priorLocksStayScopedToTheOriginalAccount() {
        val app = RuntimeEnvironment.getApplication()
        val locks = app.getSharedPreferences("deletion_state", Context.MODE_PRIVATE)
        assertFalse(isLegacyWorkspaceLocked(app, "one"))
        for (status in listOf("pending", "completed", "unavailable")) {
            locks.edit().putString(accountFile("one"), status).apply()
            assertTrue(isLegacyWorkspaceLocked(app, "one"))
            assertFalse(isLegacyWorkspaceLocked(app, "two"))
            assertEquals(mapOf(accountFile("one") to status), locks.all)
        }
    }
}
