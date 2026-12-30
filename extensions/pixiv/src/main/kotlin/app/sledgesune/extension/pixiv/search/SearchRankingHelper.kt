// From Piracola/Pixiv-Patched v1.9.4 (https://github.com/Piracola/Pixiv-Patched), GPL-3.0.
// Modified for SledgeSune patches since 2026-12-25.
package app.sledgesune.extension.pixiv.search

import app.sledgesune.extension.pixiv.withBody
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fills the Popular search tab on accounts Pixiv will not rank for.
 *
 * Pixiv ignores `sort=popular_desc` for a non-premium account and answers with the date order, so
 * the tab is indistinguishable from "Newest". This interceptor takes over that one request and asks
 * Pixiv's free preview endpoint instead, which is a real popularity ranking of about thirty works.
 *
 * Everything else - image loading, every other API call - passes straight through untouched.
 */
object SearchRankingHelper {

    private const val POPULAR_SORT = "popular_desc"


    private class Target(val searchPath: String, val previewPath: String, val itemsKey: String)

    private val TARGETS = listOf(
        Target("/v1/search/illust", "/v1/search/popular-preview/illust", "illusts"),
        Target("/v1/search/novel", "/v1/search/popular-preview/novel", "novels")
    )

    /** The parameters carried over from the search request to the preview request. */
    private val PREVIEW_PARAMS = listOf(
        "word",
        "search_target",
        "search_ai_type",
        "start_date",
        "end_date",
        "filter",
        "include_translated_tag_results",
        "merge_plain_keyword_results"
    )

    /**
     * Installed from the patched `OkHttpClient.<init>(Builder)`, so every client the app builds
     * carries it. It is installed regardless of the current mode and decides per request, so
     * switching the mode in the Pixiv-Patched page takes effect without restarting the app.
     */
    @JvmStatic
    fun install(builder: OkHttpClient.Builder) {
        try {
            // Added first so the bookmark floor wraps this interceptor: it decides from the search
            // URL, and the page this interceptor builds from the preview endpoint is filtered too.
            BookmarkThreshold.install(builder)

            // `interceptors` is internal in okhttp's Kotlin API but published as a plain method.
            val alreadyInstalled = runCatching {
                val method = OkHttpClient.Builder::class.java.getMethod("interceptors")
                (method.invoke(builder) as? List<*>)?.any { it is SearchRankingInterceptor } == true
            }.getOrDefault(false)
            if (alreadyInstalled) return
            builder.addInterceptor(SearchRankingInterceptor())
        } catch (_: Throwable) {
        }
    }

    /** The type, size and shape filters of [search]: the preview endpoint doesn't take them, so they are applied here. */
    internal fun matches(work: JSONObject, search: HttpUrl): Boolean {
        // "illust_and_ugoira" and the like; the parts are the values of a work's own type.
        val types = search.queryParameter("content_type")?.split("_and_")
        if (types != null && work.optString("type") !in types) return false
        fun within(size: Int, name: String): Boolean =
            size >= (search.queryParameter("${name}_min")?.toIntOrNull() ?: 0) &&
                size <= (search.queryParameter("${name}_max")?.toIntOrNull() ?: Int.MAX_VALUE)
        val width = work.optInt("width")
        val height = work.optInt("height")
        if (!within(width, "width") || !within(height, "height")) return false
        return when (search.queryParameter("ratio_pattern")) {
            "portrait" -> height > width
            "landscape" -> width > height
            "square" -> width == height
            else -> true
        }
    }

    private class SearchRankingInterceptor : Interceptor {

        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val url = request.url
            SearchRankingConfig.ensureLoaded()
            if (SearchRankingConfig.current != SearchRankingConfig.MODE_PREVIEW) {
                return chain.proceed(request)
            }

            val target = TARGETS.firstOrNull { it.searchPath == url.encodedPath }
                ?: return chain.proceed(request)

            val sort = url.queryParameter("sort")
            if (sort != POPULAR_SORT) {
                return chain.proceed(request)
            }

            val previewUrl = url.newBuilder()
                .encodedPath(target.previewPath)
                .query(null)
                .apply {
                    PREVIEW_PARAMS.forEach { name ->
                        url.queryParameter(name)?.let { value -> addQueryParameter(name, value) }
                    }
                }
                .build()

            val response = chain.proceed(request.newBuilder().url(previewUrl).build())
            return response.serveAsSearchPage(target.itemsKey, url)
        }

        /**
         * Turns a preview payload (`{items, search_span_limit}`) into the search payload the caller
         * expects (`{items, next_url}`). The body is always rebuilt because reading it consumes the
         * stream; a read failure is left to propagate the way any other broken response would.
         */
        private fun Response.serveAsSearchPage(itemsKey: String, search: HttpUrl): Response {
            val contentType = body?.contentType()
            val text = body?.string() ?: return this

            val rewritten = try {
                val root = JSONObject(text)
                val container = root.optJSONObject("body") ?: root
                val items = container.optJSONArray(itemsKey) ?: return withBody(text, contentType)
                val kept = if (itemsKey != "illusts") items else JSONArray(
                    (0 until items.length()).map(items::getJSONObject).filter { matches(it, search) }
                )
                container.put(itemsKey, kept)
                container.put("next_url", JSONObject.NULL)
                root.toString()
            } catch (_: Throwable) {
                text
            }

            return withBody(rewritten, contentType)
        }
    }
}
