package app.sledgesune.extension.pixiv.listsort

import app.sledgesune.extension.pixiv.listsort.ListSort.Options
import app.sledgesune.extension.pixiv.listsort.ListSort.Sort
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListSortTest {
    private fun work(id: Int, day: Int, marks: Int, title: String, tag: String, translated: String? = null) = JSONObject(
        """{"id":$id,"create_date":"2025-01-0${day}T10:00:00+09:00","total_bookmarks":$marks,
        "user":{"name":"Artist"},"series":null}""",
    ).put("title", title).put(
        "tags",
        JSONArray().put(JSONObject().put("name", tag).put("translated_name", translated ?: JSONObject.NULL)),
    )

    private val works = listOf(
        work(1, 2, 50, "Summer", "初音ミク", "Hatsune Miku"),
        work(2, 3, 900, "ＡＢＣ", "original"),
        work(3, 1, 200, "Winter", "初音ミク", "Hatsune Miku"),
    )

    private fun ids(sort: Sort, query: String = "") = ListSort.arrange(works, Options(sort, query)).map { it.getInt("id") }

    @Test
    fun sortsAndSearches() {
        assertEquals(listOf(1, 2, 3), ids(Sort.PIXIV))
        assertEquals(listOf(2, 1, 3), ids(Sort.NEWEST))
        assertEquals(listOf(3, 1, 2), ids(Sort.OLDEST))
        assertEquals(listOf(2, 3, 1), ids(Sort.BOOKMARKS))
        assertEquals("translated tag, sorted", listOf(3, 1), ids(Sort.BOOKMARKS, "miku"))
        assertEquals("every word", listOf(1), ids(Sort.PIXIV, " MIKU  summer "))
        assertEquals("full-width letters", listOf(2), ids(Sort.PIXIV, "abc"))
        assertEquals("a missing translation is not text", emptyList<Int>(), ids(Sort.PIXIV, "null"))
    }

    @Test
    fun pagesFollowEachOtherAndEnd() {
        val many = (1..65).map { JSONObject().put("id", it) }
        var url: String? = "https://app-api.pixiv.net/v1/user/illusts?user_id=5&sledgesune_list=0"
        val seen = mutableListOf<Int>()
        var pages = 0
        while (url != null) {
            val at = url.toHttpUrl()
            val from = at.queryParameter("sledgesune_from")?.toInt() ?: 0
            val page = JSONObject(ListSort.pageOf("""{"user":{"id":5},"total":900,"next_url":"x"}""", "illusts", many, from, at))
            assertEquals(5, page.getJSONObject("user").getInt("id"))
            assertEquals(65, page.getInt("total"))
            val items = page.getJSONArray("illusts")
            for (i in 0 until items.length()) seen += items.getJSONObject(i).getInt("id")
            url = if (page.isNull("next_url")) null else page.getString("next_url")
            assertTrue(++pages <= 3)
        }
        assertEquals((1..65).toList(), seen)
    }
}
