package az.glucose.speaker

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * SiBionics tətbiqinin bildirişlərini oxuyur. Heç bir bildirişi silmir/dəyişmir —
 * rəsmi tətbiqin alarmları olduğu kimi qalır.
 */
class GlucoseListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        AppSettings.migrate(this)
        Speaker.init(applicationContext)
        KeepAliveService.start(this)
    }

    /** Sistem dinləyicini ayırsa (məs. yaddaş azlığı), dərhal yenidən qoşulmağı xahiş edirik. */
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        connected = false
        try {
            requestRebind(ComponentName(this, GlucoseListenerService::class.java))
        } catch (e: Throwable) {
            // icazə geri alınıbsa, heç nə etmirik
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            handle(sbn)
        } catch (e: Throwable) {
            // xidmət heç vaxt çökməməlidir
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val s = AppSettings(this)
        val matches = s.matchesSource(pkg)
        if (!matches && !s.debugAll) return

        val n = sbn.notification ?: return
        var text = NotificationText.fromExtras(n)
        var reading = if (matches) GlucoseParser.parse(text, s.unitMg) else null
        if (matches && reading == null) {
            val viewText = NotificationText.fromViews(this, n)
            if (viewText.isNotEmpty()) {
                text = listOf(text, viewText).filter { it.isNotEmpty() }.joinToString(" | ")
                reading = GlucoseParser.parse(viewText, s.unitMg)
                    ?: GlucoseParser.parse(text, s.unitMg)
            }
        }

        if (s.debugAll) Status.addDebug(this, pkg, text)
        if (!matches) return

        Status.saveLast(this, pkg, text, reading)
        if (reading != null) {
            try {
                Db.get(this).addSensor(reading.mmol)
                Sync.kick(this)
            } catch (e: Throwable) { }
        }
        KeepAliveService.refresh(this)
        if (!s.enabled || reading == null) return
        Announcer.handle(this, s, reading)
    }

    override fun onDestroy() {
        connected = false
        super.onDestroy()
    }

    companion object {
        @Volatile
        var connected = false
            private set
    }
}
