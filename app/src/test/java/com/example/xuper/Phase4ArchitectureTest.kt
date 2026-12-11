package com.example.xuper

import com.example.xuper.data.NetworkClient
import com.example.xuper.util.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4ArchitectureTest {

    @Test
    fun `NetworkClient clientWithTimeout configures custom connect and read timeouts`() {
        val client = NetworkClient.clientWithTimeout(connectSeconds = 4, readSeconds = 9)
        assertEquals(4_000, client.connectTimeoutMillis)
        assertEquals(9_000, client.readTimeoutMillis)
    }

    @Test
    fun `UpdateManager parseReleaseJson extracts releaseNotes and selects matching apk`() {
        val releaseJson = """
            {
              "tag_name": "v2.0.0",
              "html_url": "https://github.com/antonio-bravo/xuper/releases/tag/v2.0.0",
              "body": "- Mejoras de reproductor\n- Subida por QR",
              "assets": [
                {
                  "name": "xuper-v2.0.0_debug.apk",
                  "browser_download_url": "https://example.com/xuper-v2.0.0_debug.apk"
                },
                {
                  "name": "xuper-v2.0.0.apk",
                  "browser_download_url": "https://example.com/xuper-v2.0.0.apk"
                }
              ]
            }
        """.trimIndent()

        val debugUpdate = UpdateManager.parseReleaseJson(releaseJson, currentVersion = "1.0.0", isDebugBuild = true)
        assertNotNull(debugUpdate)
        assertEquals("2.0.0", debugUpdate!!.version)
        assertEquals("xuper-v2.0.0_debug.apk", debugUpdate.fileName)
        assertTrue(debugUpdate.releaseNotes.contains("Subida por QR"))

        val releaseUpdate = UpdateManager.parseReleaseJson(releaseJson, currentVersion = "1.0.0", isDebugBuild = false)
        assertNotNull(releaseUpdate)
        assertEquals("xuper-v2.0.0.apk", releaseUpdate!!.fileName)

        val upToDate = UpdateManager.parseReleaseJson(releaseJson, currentVersion = "2.0.0", isDebugBuild = false)
        assertNull(upToDate)
    }
}
