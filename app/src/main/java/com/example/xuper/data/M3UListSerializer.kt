package com.example.xuper.data

import com.example.xuper.model.M3UList
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object M3UListSerializer {
    fun encodeListsToJson(lists: List<M3UList>): String {
        val arr = JSONArray()
        lists.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("url", item.url)
                    put("enabled", item.enabled)
                }
            )
        }
        return arr.toString(2)
    }

    fun decodeListsFromJson(json: String): List<M3UList> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr = JSONArray(trimmed)
        val result = mutableListOf<M3UList>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url", "").trim()
            if (url.isEmpty()) continue
            val id = obj.optString("id", "").trim().ifEmpty { UUID.randomUUID().toString() }
            val name = obj.optString("name", "").trim().ifEmpty { "Lista ${i + 1}" }
            val enabled = obj.optBoolean("enabled", true)
            result.add(M3UList(id = id, name = name, url = url, enabled = enabled))
        }
        return result
    }

    fun mergeImportedLists(existing: List<M3UList>, imported: List<M3UList>): List<M3UList> {
        if (imported.isEmpty()) return existing
        val merged = existing.toMutableList()
        val existingUrls = existing.map { it.url.trim().lowercase() }.toMutableSet()
        for (item in imported) {
            val normalizedUrl = item.url.trim()
            if (normalizedUrl.isEmpty()) continue
            if (existingUrls.add(normalizedUrl.lowercase())) {
                merged.add(item.copy(id = item.id.ifBlank { UUID.randomUUID().toString() }, url = normalizedUrl))
            }
        }
        return merged
    }
}
