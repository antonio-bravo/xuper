package com.example.xuper

import com.example.xuper.data.ZicoTvManager
import com.example.xuper.ui.screens.buildZicoCategories
import com.example.xuper.ui.screens.matchesZicoCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZicoTvDaznChannelsTest {

    @Test
    fun daznF1HasSpainEpgUrl() {
        val channel = ZicoTvManager.CANALES_FIJOS[11]

        assertEquals("DAZN F1", channel?.name)
        assertEquals("Motor", channel?.group)
        assertNotNull(channel?.epgUrl)
        assertEquals(
            "https://www.dazn.com/es-ES/epg-fixture/dh5fydcxhi4azr2umw5fo4d7b/ng4ei1s4tvvk182ndxjeaj08p",
            channel?.epgUrl
        )
    }

    @Test
    fun daznLaLiga1HasSpainEpgUrl() {
        val channel = ZicoTvManager.CANALES_FIJOS[1]

        assertEquals("DAZN LaLiga", channel?.name)
        assertEquals("Fútbol", channel?.group)
        assertNotNull(channel?.epgUrl)
        assertEquals(
            "https://www.dazn.com/es-ES/epg-fixture/2wtuigi6bdoqk0p5g9f620e6d/g4xuuh9i2y2b13yamobxm8men",
            channel?.epgUrl
        )
    }

    @Test
    fun daznEpgCatalogContainsAllProvidedChannels() {
        val expectedNames = listOf(
            "Eurosport 1",
            "Eurosport 2",
            "DAZN LaLiga",
            "LaLiga TV Hypermotion",
            "NFL Network",
            "DAZN F1",
            "FIBA TV",
            "Red Bull TV",
            "Unbeaten",
            "DAZN 1",
            "DAZN 2",
            "Primera Federación",
            "Fox Footy",
            "Fox League"
        )

        val daznChannels = ZicoTvManager.CANALES_FIJOS
            .filterValues { it.epgOnly }
            .values

        val daznNames = ZicoTvManager.CANALES_FIJOS.values
            .filter { it.epgUrl != null }
            .map { it.name }
            .toSet()

        assertEquals(expectedNames.toSet(), daznNames)
        assertEquals(expectedNames.size, daznNames.size)
    }

    @Test
    fun zicoCategoriesPutDaznLaLigaAndLigaDeCampeonesFirst() {
        val categories = buildZicoCategories(ZicoTvManager.CANALES_FIJOS.values.toList())

        assertEquals(
            listOf("Todos", "DAZN", "La Liga", "Liga de Campeones"),
            categories.take(4)
        )
        assertEquals(1, categories.count { it.equals("DAZN", ignoreCase = true) })
    }

    @Test
    fun zicoCategoryFilterMatchesDaznLaLigaAndLigaDeCampeones() {
        val daznLaLiga = ZicoTvManager.CANALES_FIJOS.getValue(1)
        val daznF1 = ZicoTvManager.CANALES_FIJOS.getValue(11)
        val laLigaBar = ZicoTvManager.CANALES_FIJOS.getValue(4)
        val champions = ZicoTvManager.CANALES_FIJOS.getValue(6)
        val multiChampions = ZicoTvManager.CANALES_FIJOS.getValue(32)
        val ufc = ZicoTvManager.CANALES_FIJOS.getValue(21)

        assertTrue(matchesZicoCategory(daznLaLiga, "DAZN"))
        assertTrue(matchesZicoCategory(daznF1, "DAZN"))
        assertFalse(matchesZicoCategory(laLigaBar, "DAZN"))

        assertTrue(matchesZicoCategory(daznLaLiga, "La Liga"))
        assertTrue(matchesZicoCategory(laLigaBar, "La Liga"))
        assertFalse(matchesZicoCategory(champions, "La Liga"))

        assertTrue(matchesZicoCategory(champions, "Liga de Campeones"))
        assertTrue(matchesZicoCategory(multiChampions, "Liga de Campeones"))
        assertFalse(matchesZicoCategory(ufc, "Liga de Campeones"))
    }
}
