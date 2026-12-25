package app.stackview.reader.core.model

import org.json.JSONObject

enum class ShelfKind(val wire: String) {
    TEXT("text"),
    IMAGE("image");

    companion object {
        fun fromWire(value: String): ShelfKind = when (value) {
            "image" -> IMAGE
            else -> TEXT
        }
    }
}

sealed interface ProgressLocator {
    data class CharOffset(val offset: Int) : ProgressLocator
    data class PageOffset(val pageIndex: Int, val ratio: Float) : ProgressLocator

    fun toJson(): JSONObject = when (this) {
        is CharOffset -> JSONObject().put("unit", "char_offset").put("char_offset", offset)
        is PageOffset -> JSONObject()
            .put("unit", "page_offset")
            .put("page_index", pageIndex)
            .put("page_ratio", ratio.toDouble().coerceIn(0.0, 1.0))
    }

    companion object {
        fun fromJson(obj: JSONObject): ProgressLocator {
            return when (obj.getString("unit")) {
                "page_offset" -> PageOffset(
                    pageIndex = obj.getInt("page_index"),
                    ratio = obj.getDouble("page_ratio").toFloat().coerceIn(0f, 1f),
                )
                else -> CharOffset(obj.getInt("char_offset"))
            }
        }
    }
}

data class SavedProgress(
    val chapterIndex: Int,
    val locator: ProgressLocator,
    val updatedAtMs: Long,
) {
    companion object {
        fun fromJson(obj: JSONObject?): SavedProgress? {
            if (obj == null || obj.length() == 0) return null
            return SavedProgress(
                chapterIndex = obj.getInt("chapter_index"),
                locator = ProgressLocator.fromJson(obj.getJSONObject("locator")),
                updatedAtMs = obj.optLong("updated_at_ms", 0L),
            )
        }
    }
}

data class ShelfBook(
    val id: String,
    val kind: ShelfKind,
    val title: String,
    val author: String?,
    val coverPath: String?,
    val chapterCount: Int,
    val pageCountTotal: Long?,
    val charCountTotal: Long?,
    val updatedAtMs: Long,
    val lastReadAtMs: Long?,
    val progress: SavedProgress?,
) {
    companion object {
        fun fromJson(obj: JSONObject, progressMap: JSONObject? = null): ShelfBook {
            val id = obj.getString("id")
            val inlineProgress = SavedProgress.fromJson(
                if (obj.has("progress") && !obj.isNull("progress")) obj.optJSONObject("progress") else null,
            )
            val progress = inlineProgress ?: SavedProgress.fromJson(progressMap?.optJSONObject(id))
            return ShelfBook(
                id = id,
                kind = ShelfKind.fromWire(obj.getString("kind")),
                title = obj.getString("title"),
                author = if (obj.isNull("author")) null else obj.getString("author").ifEmpty { null },
                coverPath = if (obj.isNull("cover_path")) null else obj.getString("cover_path").ifEmpty { null },
                chapterCount = obj.optInt("chapter_count", 0),
                pageCountTotal = if (obj.isNull("page_count_total")) null else obj.optLong("page_count_total"),
                charCountTotal = if (obj.isNull("char_count_total")) null else obj.optLong("char_count_total"),
                updatedAtMs = obj.optLong("updated_at_ms", 0L),
                lastReadAtMs = if (obj.isNull("last_read_at_ms")) null else obj.optLong("last_read_at_ms"),
                progress = progress,
            )
        }
    }
}

data class ChapterSummary(
    val index: Int,
    val title: String,
    val charCount: Long,
    val pageCount: Int,
) {
    companion object {
        fun fromJson(obj: JSONObject): ChapterSummary = ChapterSummary(
            index = obj.getInt("chapter_index"),
            title = obj.getString("title"),
            charCount = obj.optLong("char_count", 0L),
            pageCount = obj.optInt("page_count", 0),
        )
    }
}

data class ChapterContent(
    val index: Int,
    val title: String,
    val charCount: Long,
    val text: String,
    val pages: List<String>,
    val pageCount: Int,
) {
    companion object {
        fun fromJson(obj: JSONObject?): ChapterContent? {
            if (obj == null) return null
            val arr = obj.optJSONArray("pages")
            val pages = ArrayList<String>(arr?.length() ?: 0)
            if (arr != null) {
                for (i in 0 until arr.length()) pages.add(arr.getString(i))
            }
            return ChapterContent(
                index = obj.getInt("chapter_index"),
                title = obj.getString("title"),
                charCount = obj.optLong("char_count", 0L),
                text = obj.optString("content_text", ""),
                pages = pages,
                pageCount = obj.optInt("page_count", pages.size),
            )
        }
    }
}
