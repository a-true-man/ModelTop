package iam699030.gmail.modeltop.xposed

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Receives rate-limit notifications sent by the Xposed module running in the target app's process.
 * Delivers the event to any registered [HookStatusListener] in the main app.
 */
class HookStatusReceiver : BroadcastReceiver() {

    interface HookStatusListener {
        fun onHookRateLimited(packageName: String, hookKey: String)
    }

    companion object {
        private val listeners = mutableListOf<HookStatusListener>()

        fun addListener(listener: HookStatusListener) {
            if (!listeners.contains(listener)) listeners.add(listener)
        }

        fun removeListener(listener: HookStatusListener) {
            listeners.remove(listener)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ModuleEntry.ACTION_RATE_LIMITED) return
        val hookKey = intent.getStringExtra(ModuleEntry.EXTRA_HOOK_KEY) ?: return
        val packageName = intent.getStringExtra(ModuleEntry.EXTRA_PACKAGE) ?: return
        Log.w("ModelTop", "Rate limit hit — hook disabled: $hookKey (pkg=$packageName)")
        listeners.forEach { it.onHookRateLimited(packageName, hookKey) }
    }
}
