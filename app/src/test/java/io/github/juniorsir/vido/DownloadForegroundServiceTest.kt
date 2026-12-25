package io.github.juniorsir.vido

import android.content.Intent
import io.github.juniorsir.vido.service.DownloadForegroundService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadForegroundServiceTest {

    @Test
    fun `onCreate immediately promotes service to foreground before tasks emit`() {
        val controller = Robolectric.buildService(
            DownloadForegroundService::class.java,
            Intent().apply { action = DownloadForegroundService.ACTION_START }
        )
        val service = controller.create().get()
        val shadowService = shadowOf(service)

        assertNotNull(
            "DownloadForegroundService must call startForeground() inside onCreate()",
            shadowService.lastForegroundNotification
        )
        assertEquals(
            DownloadForegroundService.NOTIFICATION_ID,
            shadowService.lastForegroundNotificationId
        )
        controller.destroy()
    }
}
