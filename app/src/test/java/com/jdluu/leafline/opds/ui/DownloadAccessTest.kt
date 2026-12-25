package com.jdluu.leafline.opds.ui

import com.jdluu.leafline.opds.QueuedDownload
import com.jdluu.leafline.opds.model.DownloadFailure
import com.jdluu.leafline.opds.model.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadAccessTest {

    @Test
    fun `the system prompt is used while Android will still show it`() {
        assertEquals(NotificationRequest.SYSTEM_PROMPT, notificationRequestFor(33, alreadyRequested = false, systemWillAskAgain = false))
        assertEquals(NotificationRequest.SYSTEM_PROMPT, notificationRequestFor(33, alreadyRequested = true, systemWillAskAgain = true))
    }

    @Test
    fun `after a final no, or before Android 13, settings open instead`() {
        assertEquals(NotificationRequest.APP_SETTINGS, notificationRequestFor(33, alreadyRequested = true, systemWillAskAgain = false))
        assertEquals(NotificationRequest.APP_SETTINGS, notificationRequestFor(32, alreadyRequested = false, systemWillAskAgain = false))
    }

    @Test
    fun `the list puts books that need attention before finished ones`() {
        fun item(name: String, status: DownloadStatus) = QueuedDownload(name, name, null, status)
        val order = inListOrder(
            listOf(
                item("done", DownloadStatus.Success("id")),
                item("waiting", DownloadStatus.Waiting),
                item("failed", DownloadStatus.Error(DownloadFailure.FAILED)),
                item("running", DownloadStatus.Downloading(0.5f))
            )
        ).map { it.title }
        assertEquals(listOf("running", "failed", "waiting", "done"), order)
    }

    @Test
    fun `waiting is explained by the missing network`() {
        assertEquals(WaitReason.CONNECTION, NetworkState(connected = false, metered = false).waitReason(wifiOnly = true))
        assertEquals(WaitReason.WIFI, NetworkState(connected = true, metered = true).waitReason(wifiOnly = true))
        assertNull(NetworkState(connected = true, metered = true).waitReason(wifiOnly = false))
        assertNull(NetworkState(connected = true, metered = false).waitReason(wifiOnly = true))
    }
}
