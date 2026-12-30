// From Piracola/Pixiv-Patched v1.9.4 (https://github.com/Piracola/Pixiv-Patched), GPL-3.0.
// Modified for SledgeSune patches since 2026-12-25.
package app.sledgesune.extension.pixiv.history

import android.view.View
import android.view.ViewTreeObserver
import androidx.viewpager.widget.ViewPager
import app.sledgesune.extension.pixiv.aiflag.AiDetectionHelper
import java.lang.reflect.Field
import java.util.WeakHashMap
import kotlin.math.abs

/**
 * Turns the works the app hands to the detail screens into [HistoryStore] entries.
 *
 * Everything here is reflective on purpose: the app's domain classes are obfuscated, so field and
 * method lookups fall back to the readable Kotlin property names R8 keeps inside toString().
 */
object HistoryRecorder {

    private val USER_NAME = Regex("""name=([^,)\]]+)""")
    private val IMAGE_URL = Regex("""(?:square|medium|large|url)=(https?://[^,)\]\s"]+)""")

    /** A novel reader screen is open; only novels built while it is are worth recording. */
    @Volatile
    private var novelScreenOpen = false

    @Volatile
    private var novelRecordedOnScreen = false

    /** The work each detail screen's bottom bar shows. Main thread only. */
    private val works = WeakHashMap<View, Any>()

    /**
     * Hook: DetailBottomBarView.setWork. Pixiv's pager also builds the pages next to the one that was opened, so
     * the work is only recorded once its page is the one showing.
     */
    @JvmStatic
    fun recordIllust(bar: View, work: Any?) {
        if (work == null) return
        try {
            if (works.put(bar, work) == null) Watcher(bar).start()
        } catch (_: Throwable) {
        }
    }

    private class Watcher(private val bar: View) : View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        private var recorded: Any? = null

        fun start() {
            bar.addOnAttachStateChangeListener(this)
            if (bar.isAttachedToWindow) onViewAttachedToWindow(bar)
        }

        override fun onViewAttachedToWindow(view: View) = bar.viewTreeObserver.addOnPreDrawListener(this)

        override fun onViewDetachedFromWindow(view: View) = bar.viewTreeObserver.removeOnPreDrawListener(this)

        override fun onPreDraw(): Boolean {
            try {
                // Forgotten when the page is swiped away, so coming back to it moves the work up again.
                val work = if (isShowing(bar)) works[bar] else null
                if (work !== recorded) {
                    recorded = work
                    if (work != null) record(work)
                }
            } catch (_: Throwable) {
            }
            return true
        }
    }

    /** False on a page of a pager that isn't the current one; true on screens without a pager. */
    private fun isShowing(view: View): Boolean {
        var page = view
        while (true) {
            val parent = page.parent as? View ?: return true
            if (parent is ViewPager) return isCurrentPage(page.left - parent.paddingLeft, parent.scrollX, parent.width)
            page = parent
        }
    }

    /** A page counts once the pager has (nearly) come to rest on it, not while it is dragged into view. */
    internal fun isCurrentPage(left: Int, scroll: Int, width: Int): Boolean = abs(left - scroll) * 20 < width

    private fun record(work: Any) {
        try {
            val context = AiDetectionHelper.getContext() ?: return
            val id = (invokeNoArg(work, "getId") as? Number)?.toLong() ?: return
            val title = invokeNoArg(work, "getTitle") as? String
            val text = runCatching { work.toString() }.getOrNull().orEmpty()
            val author = USER_NAME.find(text)?.groupValues?.get(1)
            val thumb = IMAGE_URL.find(text)?.groupValues?.get(1)
            // The same bottom bar also serves novel details, so novels have to be told apart here.
            val kind = if (isNovel(work, thumb)) HistoryStore.KIND_NOVEL else HistoryStore.KIND_ILLUST
            HistoryStore.record(context, id, kind, title, author, thumb)
        } catch (_: Throwable) {
        }
    }

    private fun isNovel(work: Any, thumb: String?): Boolean =
        thumb?.contains("/novel-cover") == true ||
            work.javaClass.simpleName.contains("Novel", ignoreCase = true)

    @JvmStatic
    fun enterNovelScreen() {
        novelScreenOpen = true
        novelRecordedOnScreen = false
    }

    @JvmStatic
    fun leaveNovelScreen() {
        novelScreenOpen = false
        novelRecordedOnScreen = false
    }

    /**
     * Called for every novel the reader serialises to its web view, including the related works in
     * the sidebar. Only the first one after the reader opens is the novel the user actually opened.
     */
    @JvmStatic
    fun recordNovel(id: Long, title: String?, user: Any?) {
        if (!novelScreenOpen || novelRecordedOnScreen || id <= 0L) return
        novelRecordedOnScreen = true
        try {
            val context = AiDetectionHelper.getContext() ?: return
            // Recorded before, maybe by a detail screen together with its cover image: keep that image.
            val known = HistoryStore.entries(context).find { it.id == id && it.kind == HistoryStore.KIND_NOVEL }
            val author = readField(user, "name") as? String
            HistoryStore.record(context, id, HistoryStore.KIND_NOVEL, title, author ?: known?.author, known?.thumb)
        } catch (_: Throwable) {
        }
    }

    private fun invokeNoArg(target: Any, name: String): Any? = try {
        target.javaClass.getMethod(name).invoke(target)
    } catch (_: Throwable) {
        null
    }

    private fun readField(target: Any?, name: String): Any? {
        if (target == null) return null
        return try {
            var clazz: Class<*>? = target.javaClass
            while (clazz != null) {
                val field: Field? = runCatching { clazz.getDeclaredField(name) }.getOrNull()
                if (field != null) {
                    field.isAccessible = true
                    return field.get(target)
                }
                clazz = clazz.superclass
            }
            null
        } catch (_: Throwable) {
            null
        }
    }
}
