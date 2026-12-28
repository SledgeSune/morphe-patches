package app.sledgesune.extension.pixiv.search

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingHelperTest {
    private val works = listOf(
        JSONObject("""{"id":1,"type":"illust","width":3000,"height":4000}"""),
        JSONObject("""{"id":2,"type":"manga","width":1200,"height":1000}"""),
        JSONObject("""{"id":3,"type":"ugoira","width":600,"height":600}"""),
    )

    private fun kept(filters: String): List<Int> {
        val url = "https://app-api.pixiv.net/v1/search/illust?word=cat&sort=popular_desc$filters".toHttpUrl()
        return works.filter { SearchRankingHelper.matches(it, url) }.map { it.getInt("id") }
    }

    @Test
    fun appliesTypeSizeAndShape() {
        assertEquals(listOf(1, 2, 3), kept(""))
        assertEquals(listOf(1, 2, 3), kept("&content_type=illust_and_manga_and_ugoira"))
        assertEquals(listOf(1, 3), kept("&content_type=illust_and_ugoira"))
        assertEquals(listOf(2), kept("&content_type=manga"))
        assertEquals(listOf(1), kept("&width_min=3000&height_min=3000"))
        assertEquals(listOf(2), kept("&width_min=1000&width_max=2999&height_min=1000&height_max=2999"))
        assertEquals(listOf(3), kept("&width_max=999&height_max=999"))
        assertEquals(listOf(1), kept("&ratio_pattern=portrait"))
        assertEquals(listOf(2), kept("&ratio_pattern=landscape"))
        assertEquals(listOf(3), kept("&ratio_pattern=square"))
        assertEquals(emptyList<Int>(), kept("&content_type=manga&ratio_pattern=square"))
    }
}
