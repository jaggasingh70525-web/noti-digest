package com.example.notidigest

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject

data class LoggedNotification(
    val id: String, val packageName: String, val appName: String,
    val title: String, val text: String, val timestamp: Long,
    val isRead: Boolean = false, val isFavorite: Boolean = false, val isSystem: Boolean = false
)

class NotiListenerService : NotificationListenerService() {
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, NotiListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val n = sbn.notification ?: return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if ((title.isBlank() && text.isBlank()) || OtpFilter.isOtpOrSensitive(title, text, n.category, n.visibility)) return

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        val isSystem = sbn.packageName.startsWith("com.android.") || sbn.packageName == "android"

        NotificationStore.append(
            applicationContext,
            LoggedNotification("${sbn.key}_${sbn.postTime}", sbn.packageName, appName, title.ifBlank { appName }, text, sbn.postTime, isSystem = isSystem)
        )
    }
}

object NotificationStore {
    private const val PREFS = "noti_digest_prefs"
    private const val KEY = "logs_json"

    fun append(context: Context, item: LoggedNotification) {
        val list = loadAll(context).filterNot { it.id == item.id }.toMutableList().apply { add(0, item) }.take(500)
        saveAll(context, list)
    }

    fun loadAll(context: Context): List<LoggedNotification> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LoggedNotification(
                    o.optString("id"), o.optString("packageName"), o.optString("appName"),
                    o.optString("title"), o.optString("text"), o.optLong("timestamp"),
                    o.optBoolean("isRead"), o.optBoolean("isFavorite"), o.optBoolean("isSystem")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun markAllReadForPackage(context: Context, pkg: String) =
        saveAll(context, loadAll(context).map { if (it.packageName == pkg) it.copy(isRead = true) else it })

    fun toggleFavorite(context: Context, id: String) =
        saveAll(context, loadAll(context).map { if (it.id == id) it.copy(isFavorite = !it.isFavorite) else it })

    fun clearAll(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()

    private fun saveAll(context: Context, items: List<LoggedNotification>) {
        val arr = JSONArray().apply {
            items.forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("packageName", it.packageName); put("appName", it.appName)
                    put("title", it.title); put("text", it.text); put("timestamp", it.timestamp)
                    put("isRead", it.isRead); put("isFavorite", it.isFavorite); put("isSystem", it.isSystem)
                })
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun isListenerEnabled(context: Context) =
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")?.contains(context.packageName) == true

    fun openListenerSettingsIntent() = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
}
