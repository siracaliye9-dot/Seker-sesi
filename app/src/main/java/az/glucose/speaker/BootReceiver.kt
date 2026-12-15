package az.glucose.speaker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Telefon yenidən açılanda və tətbiq yenilənəndə xidməti avtomatik başladır. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                AppSettings.migrate(context)
                KeepAliveService.start(context)
                KeepAliveService.rebindListenerIfNeeded(context)
            }
        }
    }
}
