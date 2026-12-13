package com.jdluu.leafline.settings

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KoreaderSignInStatusTest {

    private val res = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun aSaveTheServerAcceptsNamesTheAccount() {
        assertEquals(
            SettingsStatus("Saved. Signed in as reader.", StatusKind.SUCCESS),
            signInCheckStatus(res, SignInCheck.Accepted, "reader", afterSave = true)
        )
    }

    @Test
    fun aSaveTheServerRefusesSaysTheDetailsWereStillSaved() {
        assertEquals(
            SettingsStatus("Saved, but the server didn't accept this username and password.", StatusKind.FAILURE),
            signInCheckStatus(res, SignInCheck.Rejected, "reader", afterSave = true)
        )
    }

    @Test
    fun aSaveThatCannotReachTheServerGivesTheReason() {
        assertEquals(
            SettingsStatus("Saved, but the sign-in couldn't be checked. Couldn't reach the server.", StatusKind.FAILURE),
            signInCheckStatus(res, SignInCheck.Failed("Couldn't reach the server."), "reader", afterSave = true)
        )
    }

    @Test
    fun aTestOnItsOwnDoesNotClaimASave() {
        assertEquals(
            SettingsStatus("Signed in as reader.", StatusKind.SUCCESS),
            signInCheckStatus(res, SignInCheck.Accepted, "reader", afterSave = false)
        )
        assertEquals(
            SettingsStatus("The server didn't accept this username and password.", StatusKind.FAILURE),
            signInCheckStatus(res, SignInCheck.Rejected, "reader", afterSave = false)
        )
    }
}
