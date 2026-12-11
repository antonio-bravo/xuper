package com.example.xuper

import com.example.xuper.data.ChannelRepository
import com.example.xuper.data.M3UListSerializer
import com.example.xuper.model.Channel
import com.example.xuper.model.M3UList
import com.example.xuper.ui.state.XuperAppState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3FeaturesTest {

    @Test
    fun `normalizeForSearch removes accents and normalizes whitespace and case`() {
        assertEquals("futbol espanol", ChannelRepository.normalizeForSearch("  Fútbol Español "))
        assertEquals("telecinco hd", ChannelRepository.normalizeForSearch("Telecinco HD"))
        assertEquals("m+ la liga campeones", ChannelRepository.normalizeForSearch("M+ La Líga Campeónes"))
        assertEquals("", ChannelRepository.normalizeForSearch("   "))
    }

    @Test
    fun `M3UListSerializer round-trips JSON and merges without duplicate URLs`() {
        val original = listOf(
            M3UList(id = "1", name = "TDT", url = "https://example.com/tdt.m3u8", enabled = true),
            M3UList(id = "2", name = "Deportes", url = "https://example.com/sports.m3u", enabled = false)
        )
        val encoded = M3UListSerializer.encodeListsToJson(original)
        val decoded = M3UListSerializer.decodeListsFromJson(encoded)

        assertEquals(2, decoded.size)
        assertEquals("TDT", decoded[0].name)
        assertEquals(false, decoded[1].enabled)

        val imported = listOf(
            M3UList(id = "99", name = "TDT Duplicada", url = "https://example.com/tdt.m3u8", enabled = true),
            M3UList(id = "3", name = "Cine", url = "https://example.com/movies.m3u", enabled = true)
        )
        val merged = M3UListSerializer.mergeImportedLists(original, imported)
        assertEquals(3, merged.size)
        assertEquals("Cine", merged[2].name)
    }

    @Test
    fun `recent channels history keeps newest first, deduplicates and caps at max 10`() {
        var history = emptyList<Channel>()
        for (i in 1..12) {
            history = XuperAppState.pushRecentChannel(
                history,
                Channel(name = "Canal $i", url = "https://example.com/$i.m3u8")
            )
        }
        assertEquals(10, history.size)
        assertEquals("Canal 12", history.first().name)
        assertEquals("Canal 3", history.last().name)

        // Re-ver Canal 5 lo mueve al inicio sin duplicarlo
        history = XuperAppState.pushRecentChannel(
            history,
            Channel(name = "Canal 5", url = "https://example.com/5.m3u8")
        )
        assertEquals(10, history.size)
        assertEquals("Canal 5", history.first().name)
        assertEquals(1, history.count { it.url == "https://example.com/5.m3u8" })

        val json = XuperAppState.encodeRecentChannels(history)
        val restored = XuperAppState.decodeRecentChannels(json)
        assertEquals(10, restored.size)
        assertTrue(restored.first().name == "Canal 5")
    }
}
