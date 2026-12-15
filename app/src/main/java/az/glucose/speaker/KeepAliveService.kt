package az.glucose.speaker

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Daimi bildirişli ön plan xidməti: tətbiqin prosesini canlı saxlayır ki,
 * sistem (xüsusən Xiaomi/Samsung/Huawei) onu arxa planda öldürməsin.
 * Bildirişdə son dəyər görünür.
 */
class KeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!AppSettings(this).keepAlive) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel(this)
        val n = build(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(ID, n)
            }
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        Speaker.init(applicationContext)
        rebindListenerIfNeeded(this)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "keep_alive"
        private const val ID = 1

        @Volatile
        var running = false
            private set

        fun start(ctx: Context) {
            if (!AppSettings(ctx).keepAlive) return
            try {
                ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAliveService::class.java))
            } catch (e: Exception) {
                // Android 12+: arxa plandan başlatmaq qadağan ola bilər — növbəti fürsətdə yenə cəhd edəcəyik
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, KeepAliveService::class.java))
            running = false
        }

        /** Yeni oxunuşdan sonra bildirişdəki mətni yeniləyir. */
        fun refresh(ctx: Context) {
            if (!running) {
                start(ctx)
                return
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) return
            try {
                NotificationManagerCompat.from(ctx).notify(ID, build(ctx))
            } catch (e: SecurityException) {
                // icazə yoxdur
            }
        }

        fun rebindListenerIfNeeded(ctx: Context) {
            if (GlucoseListenerService.connected) return
            val granted = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
            if (!granted) return
            try {
                NotificationListenerService.requestRebind(
                    ComponentName(ctx, GlucoseListenerService::class.java)
                )
            } catch (e: Exception) {
                // keçirik
            }
        }

        private fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            val ch = NotificationChannel(CHANNEL, "Şəkər Səsi işləyir", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Tətbiqin arxa planda işlədiyini və son dəyəri göstərir"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            nm.createNotificationChannel(ch)
        }

        private fun build(ctx: Context): Notification {
            ensureChannel(ctx)
            val s = AppSettings(ctx)
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val title = when {
                !NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) ->
                    "⚠️ Bildirişlərə giriş icazəsi yoxdur"
                !s.enabled -> "Səsli oxuma söndürülüb"
                else -> Status.shortValue(ctx, s) ?: "Şəkər Səsi işləyir"
            }
            val text = buildString {
                append(if (s.mode == "always") "Hər yeni dəyəri deyir" else "Yalnız aşağı/yüksək dəyərləri deyir")
                if (s.isNight()) append(" · gecə rejimi ${s.nightVolume}%")
            }
            return NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }
}
