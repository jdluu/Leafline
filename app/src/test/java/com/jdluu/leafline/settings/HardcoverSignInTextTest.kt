package com.jdluu.leafline.settings

import android.content.Context
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.jdluu.leafline.hardcover.HardcoverOAuthException
import com.jdluu.leafline.hardcover.SignInProblem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a reader is told when Hardcover sign-in does not finish. */
@RunWith(RobolectricTestRunner::class)
class HardcoverSignInTextTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun decliningOnHardcoverIsSaidAsAChoice() {
        val declined = HardcoverOAuthException(
            "denied",
            errorCode = "access_denied",
            problem = SignInProblem.REFUSED
        )
        assertEquals(
            "Access wasn't allowed on Hardcover, so Leafline isn't connected. Try again if you meant to connect.",
            resources.hardcoverSignInProblemText(declined)
        )
    }

    @Test
    fun anotherRefusalNeverShowsTheRedirectsText() {
        val refused = HardcoverOAuthException(
            "refused",
            errorCode = "server_error",
            problem = SignInProblem.REFUSED
        )
        assertEquals(
            "Hardcover didn't let Leafline connect. Try connecting again.",
            resources.hardcoverSignInProblemText(refused)
        )
    }

    @Test
    fun anUnreadableProfileNeverShowsHardcoversErrorText() {
        val unreadable = HardcoverOAuthException(
            "Field 'me' is not defined on query_root",
            problem = SignInProblem.PROFILE_UNREADABLE
        )
        assertEquals(
            "Leafline couldn't read your Hardcover profile. Try connecting again.",
            resources.hardcoverSignInProblemText(unreadable)
        )
    }

    @Test
    fun anUnclassifiedFailureNeverShowsTheExceptionText() {
        assertEquals(
            "Hardcover didn't finish signing you in. Try again.",
            resources.hardcoverSignInProblemText(HardcoverOAuthException("java.lang.IllegalStateException: internal"))
        )
    }
}
