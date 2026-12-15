package az.glucose.speaker

import android.app.Notification
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/** Bildirişin görünən mətnini toplayır. */
object NotificationText {

    fun fromExtras(n: Notification): String {
        val e = n.extras ?: return n.tickerText?.toString() ?: ""
        val parts = ArrayList<String>()
        for (key in listOf(
            Notification.EXTRA_TITLE, Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT, Notification.EXTRA_INFO_TEXT,
            Notification.EXTRA_SUMMARY_TEXT
        )) {
            e.getCharSequence(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
        }
        e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { line ->
            line?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
        }
        n.tickerText?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
        return parts.distinct().joinToString(" | ")
    }

    /**
     * Bəzi CGM tətbiqləri dəyəri xüsusi (custom) görünüşdə göstərir və mətn sahələrini boş qoyur.
     * Belə halda RemoteViews-u “şişirdib” içindəki TextView-ları oxuyuruq.
     */
    @Suppress("DEPRECATION")
    fun fromViews(ctx: Context, n: Notification): String {
        val out = LinkedHashSet<String>()
        for (rv in listOfNotNull(n.contentView, n.bigContentView, n.headsUpContentView)) {
            try {
                val v = rv.apply(ctx, FrameLayout(ctx))
                collect(v, out)
            } catch (e: Throwable) {
                // başqa tətbiqin görünüşü açılmadı — keçirik
            }
        }
        return out.joinToString(" | ")
    }

    private fun collect(v: View, out: MutableSet<String>) {
        if (v.visibility == View.VISIBLE && v is TextView) {
            v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i), out)
    }
}
