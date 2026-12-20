package com.jdluu.leafline.library.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LastBackupStoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theDateSurvivesANewStore() {
        assertNull(LastBackupStore.fromContext(context).load())

        LastBackupStore.fromContext(context).save(1_766_000_000_000L)

        assertEquals(1_766_000_000_000L, LastBackupStore.fromContext(context).load())
    }
}
