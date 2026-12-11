package com.example.xuper.data

import com.example.xuper.model.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.Normalizer
import java.util.Locale

class ChannelRepository(private val channelDao: ChannelDao) {

    companion object {
        const val ALL_LISTS = "__ALL_LISTS__"
        const val ALL_CATEGORIES = "__ALL_CATEGORIES__"
        private val DIACRITICS_REGEX = "\\p{InCombiningDiacriticalMarks}+".toRegex()

        fun normalizeForSearch(input: String): String {
            if (input.isBlank()) return ""
            val decomposed = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
            return DIACRITICS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT)
        }
    }

    val allChannels: Flow<List<Channel>> = channelDao.getAllChannels().map { entities ->
        entities.map { it.toModel() }
    }

    val favoriteChannels: Flow<List<Channel>> = channelDao.getFavoriteChannels().map { entities ->
        entities.map { it.toModel() }
    }

    suspend fun refreshChannels(channels: List<Channel>, sourceName: String) {
        channelDao.replaceChannelsForSource(sourceName, channels.map { it.toEntity(sourceName) })
    }

    suspend fun clearChannelsBySource(sourceName: String) {
        channelDao.deleteChannelsBySource(sourceName)
    }

    suspend fun toggleFavorite(channel: Channel, isFavorite: Boolean) {
        channelDao.updateFavoriteStatus(channel.url, isFavorite)
    }

    fun searchChannels(query: String): Flow<List<Channel>> {
        val normalizedQuery = normalizeForSearch(query)
        return channelDao.searchChannels(normalizedQuery).map { entities ->
            entities.map { it.toModel() }
        }
    }

    fun getFilteredChannels(query: String, category: String, sourceName: String): Flow<List<Channel>> {
        val allLists = sourceName == ALL_LISTS
        val allCategories = category == ALL_CATEGORIES
        val normalizedQuery = normalizeForSearch(query)
        return channelDao.getFilteredChannels(
            query = normalizedQuery,
            category = category,
            sourceName = sourceName,
            allLists = allLists,
            allCategories = allCategories
        ).map { entities ->
            entities.map { it.toModel() }
        }
    }

    private fun ChannelEntity.toModel() = Channel(
        name = name,
        url = url,
        logo = logo,
        category = category,
        sourceListName = sourceListName,
        isFavorite = isFavorite,
        id = id,
    )

    private fun Channel.toEntity(source: String) = ChannelEntity(
        name = name,
        url = url,
        logo = logo,
        category = category,
        sourceListName = source,
        isFavorite = isFavorite,
        normalizedName = normalizeForSearch(name),
    )
}
