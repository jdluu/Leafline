package com.jdluu.leafline.settings

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ProblemReportTest {

    @Test
    fun theVersionSurvivesTheUrl() {
        val url = Uri.parse(problemReportUrl("0.9.4+dev", "16"))

        assertTrue(url.toString().contains("0.9.4%2Bdev"))
        assertEquals("0.9.4+dev", url.getQueryParameter("version"))
        assertEquals("16", url.getQueryParameter("android"))
    }

    @Test
    fun everyFilledFieldExistsInTheForm() {
        val url = Uri.parse(problemReportUrl("1", "16"))
        val form = File("../.github/ISSUE_TEMPLATE", url.getQueryParameter("template")!!).readText()

        (url.queryParameterNames - "template").forEach { assertTrue("no field $it", form.contains("id: $it\n")) }
    }
}
