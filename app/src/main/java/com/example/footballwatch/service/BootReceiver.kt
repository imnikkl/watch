package com.example.footballwatch.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.footballwatch.data.PassiveMonitoringManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Re-registers passive auto-detection after the watch reboots, so the app keeps
 * watching for football without the user opening it.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                PassiveMonitoringManager(appContext).register()
            } finally {
                pending.finish()
            }
        }
    }
}
