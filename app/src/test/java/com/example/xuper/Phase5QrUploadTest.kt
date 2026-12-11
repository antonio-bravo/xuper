package com.example.xuper

import com.example.xuper.data.LocalListUploadServer
import com.example.xuper.data.QrUploadPayload
import com.example.xuper.util.QrCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5QrUploadTest {

    @Test
    fun `encodeQrMatrix creates square matrix with dark modules`() {
        val matrix = QrCodeGenerator.encodeQrMatrix("http://192.168.1.25:45678/?token=abc123")
        assertTrue(matrix.size >= 21)
        assertTrue(matrix.darkModuleCount() > 0)
    }

    @Test
    fun `parseHttpRequestHeader extracts method, path, queryParams and contentLength`() {
        val parsed = LocalListUploadServer.parseHttpRequestHeader(
            listOf(
                "POST /upload?token=tok123&source=mobile HTTP/1.1",
                "Host: 192.168.1.25:8080",
                "Content-Length: 512"
            )
        )
        assertNotNull(parsed)
        assertEquals("POST", parsed!!.method)
        assertEquals("/upload", parsed.path)
        assertEquals("tok123", parsed.queryParams["token"])
        assertEquals("mobile", parsed.queryParams["source"])
        assertEquals(512, parsed.contentLength)

        assertNull(LocalListUploadServer.parseHttpRequestHeader(emptyList()))
    }

    @Test
    fun `parseUploadJson supports url, m3u and json backup modes`() {
        val urlResult = LocalListUploadServer.parseUploadJson(
            """{"mode":"url","name":"Mi TDT","url":"https://example.com/tv.m3u8"}"""
        )
        assertTrue(urlResult.isSuccess)
        val urlPayload = urlResult.getOrNull() as QrUploadPayload.UrlList
        assertEquals("Mi TDT", urlPayload.name)
        assertEquals("https://example.com/tv.m3u8", urlPayload.url)

        val m3uResult = LocalListUploadServer.parseUploadJson(
            """{"mode":"m3u","name":"Local","content":"#EXTM3U\n#EXTINF:-1,Canal 1\nhttp://example.com/1.m3u8"}"""
        )
        assertTrue(m3uResult.isSuccess)
        val m3uPayload = m3uResult.getOrNull() as QrUploadPayload.M3uFileContent
        assertEquals("Local", m3uPayload.name)
        assertTrue(m3uPayload.content.contains("Canal 1"))

        val jsonResult = LocalListUploadServer.parseUploadJson(
            """{"mode":"json","content":"[{\"name\":\"Deportes\",\"url\":\"https://example.com/s.m3u\",\"enabled\":true}]"}"""
        )
        assertTrue(jsonResult.isSuccess)
        val jsonPayload = jsonResult.getOrNull() as QrUploadPayload.BackupJson
        assertEquals(1, jsonPayload.lists.size)
        assertEquals("Deportes", jsonPayload.lists.first().name)

        val invalidUrl = LocalListUploadServer.parseUploadJson(
            """{"mode":"url","name":"Bad","url":"ftp://example.com/a.m3u"}"""
        )
        assertTrue(invalidUrl.isFailure)
    }
}
